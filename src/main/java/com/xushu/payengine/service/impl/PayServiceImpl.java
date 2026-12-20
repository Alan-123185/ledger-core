package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.common.*;
import com.xushu.payengine.dto.*;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.*;
import com.xushu.payengine.schema.*;
import com.xushu.payengine.service.LedgerService;
import com.xushu.payengine.service.PayService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PayServiceImpl implements PayService {

    private static final String ACCOUNT_NO_RESERVE = "A_RESERVE";
    private static final String ACCOUNT_NO_FEE_INCOME = "A_FEE_INCOME";
    private static final int FEE_RULE_STATUS_ENABLED = 1;
    private static final long DEFAULT_FEE_RULE_MERCHANT_ID = 0L;
    private static final int STATUS_SUCCESS = 2;
    private static final int STATUS_PROCESSING = 1;
    private static final int PAY_MODE_WALLET = 1;
    private static final int PAY_MODE_DIRECT = 2;

    private final PayOrderMapper payOrderMapper;
    private final FeeRuleMapper feeRuleMapper;
    private final AccountMapper accountMapper;
    private final IdempotentRecordMapper idempotentRecordMapper;
    private final LedgerService ledgerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayResponse pay(PayRequest request) {
        //输入校验
        if (request.getPayMode() != PAY_MODE_DIRECT && request.getPayMode() != PAY_MODE_WALLET) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付方式不合法");
        }
        if (request.getPayNo() == null || request.getPayNo().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付单号不能为空");
        }
        if (request.getAmount() == null || request.getAmount() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付金额必须大于0");
        }
        if (request.getUserId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户ID不能为空");
        }
        if (request.getMerchantId() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "商户ID不能为空");
        }

        //获取各方信息
        //用户余额账户（钱包模式使用）
        Account userAccount = accountMapper.selectByOwnerTypeAndOwnerIdAndAccountType(
                OwnerType.USER.getCode(),
                request.getUserId(),
                AccountType.USER_BALANCE.getCode());
        if (userAccount == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户余额账户不存在");
        }
        //商户待结算账户
        Account merchantPendingAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getOwnerType, OwnerType.MERCHANT.getCode())
                        .eq(Account::getOwnerId, request.getMerchantId())
                        .eq(Account::getAccountType, AccountType.MERCHANT_PENDING.getCode()));
        if (merchantPendingAccount == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "商户待结算账户不存在");
        }
        //备付金账户（直接支付模式使用）
        Account reserveAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getAccountNo, ACCOUNT_NO_RESERVE));
        if (reserveAccount == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "备付金账户不存在");
        }
        //手续费收入账户
        Account feeIncomeAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getAccountNo, ACCOUNT_NO_FEE_INCOME));
        if (feeIncomeAccount == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "手续费收入账户不存在");
        }
        //手续费规则：先查商户专属规则，没有则取默认规则
        FeeRule feeRule = feeRuleMapper.selectOne(
                new LambdaQueryWrapper<FeeRule>()
                        .eq(FeeRule::getMerchantId, request.getMerchantId())
                        .eq(FeeRule::getStatus, FEE_RULE_STATUS_ENABLED));
        if (feeRule == null) {
            feeRule = feeRuleMapper.selectOne(
                    new LambdaQueryWrapper<FeeRule>()
                            .eq(FeeRule::getMerchantId, DEFAULT_FEE_RULE_MERCHANT_ID)
                            .eq(FeeRule::getStatus, FEE_RULE_STATUS_ENABLED));
        }
        if (feeRule == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "未找到配置好的手续费规则");
        }

        //计算手续费
        BigDecimal feeRate = feeRule.getFeeRate();
        BigDecimal amount = BigDecimal.valueOf(request.getAmount());
        Long feeAmount = amount.multiply(feeRate).setScale(0, RoundingMode.UP).longValue(); //向上取整到分

        //查询幂等记录
        IdempotentRecord existRecord = idempotentRecordMapper.selectOne(
                new LambdaQueryWrapper<IdempotentRecord>()
                        .eq(IdempotentRecord::getBizType, BizType.PAY.getCode())
                        .eq(IdempotentRecord::getBizNo, request.getPayNo()));
        if (existRecord != null) {
            if (existRecord.getStatus() == STATUS_SUCCESS) {
                PayOrder existOrder = payOrderMapper.selectOne(
                        new LambdaQueryWrapper<PayOrder>()
                                .eq(PayOrder::getPayNo, request.getPayNo()));
                return new PayResponse(existOrder.getPayNo(), existOrder.getFeeAmount(), existOrder.getVoucherId());
            }
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该支付请求正在处理中,请稍后重试");
        }

        //插入幂等记录
        IdempotentRecord idempotentRecord = new IdempotentRecord();
        idempotentRecord.setBizType(BizType.PAY.getCode());
        idempotentRecord.setBizNo(request.getPayNo());
        idempotentRecord.setCreatedAt(LocalDateTime.now());
        idempotentRecord.setStatus(STATUS_PROCESSING);
        try {
            idempotentRecordMapper.insert(idempotentRecord);
        } catch (DuplicateKeyException e) {
            IdempotentRecord existRecord1 = idempotentRecordMapper.selectOne(
                    new LambdaQueryWrapper<IdempotentRecord>()
                            .eq(IdempotentRecord::getBizType, BizType.PAY.getCode())
                            .eq(IdempotentRecord::getBizNo, request.getPayNo())
                            .last("FOR UPDATE"));  //这里要加上FOR UPDATE锁住记录，防止读到旧视图的幂等记录
            if (existRecord1 == null || existRecord1.getStatus() != STATUS_SUCCESS) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该支付请求正在处理中,请稍后重试");
            }
            PayOrder existOrder = payOrderMapper.selectOne(
                    new LambdaQueryWrapper<PayOrder>()
                            .eq(PayOrder::getPayNo, request.getPayNo())
                            .last("FOR UPDATE"));
            return new PayResponse(existOrder.getPayNo(), existOrder.getFeeAmount(), existOrder.getVoucherId());
        }

        //添加支付订单
        PayOrder payOrder = new PayOrder();
        payOrder.setPayNo(request.getPayNo());
        payOrder.setUserId(request.getUserId());
        payOrder.setMerchantId(request.getMerchantId());
        payOrder.setPayMode(request.getPayMode());
        payOrder.setAmount(request.getAmount());
        payOrder.setFeeAmount(feeAmount);
        payOrder.setStatus(STATUS_PROCESSING);
        payOrderMapper.insert(payOrder);

        //构造EntryParam 平台

        List<EntryParam> entries=new ArrayList<>();

        if(request.getPayMode()==PAY_MODE_WALLET) {
            //借 用户余额
            EntryParam userDebitEntry = new EntryParam();
            userDebitEntry.setAccountId(userAccount.getId());
            userDebitEntry.setDirection(Direction.DEBIT.getCode()); //借
            userDebitEntry.setAmount(request.getAmount());
            //贷 商户待结算
            EntryParam merchantCreditEntry = new EntryParam();
            merchantCreditEntry.setAccountId(merchantPendingAccount.getId());
            merchantCreditEntry.setDirection(Direction.CREDIT.getCode()); //贷
            merchantCreditEntry.setAmount(request.getAmount() - feeAmount);
            //贷 净收入
            EntryParam feeCreditEntry = new EntryParam();
            feeCreditEntry.setAccountId(feeIncomeAccount.getId());
            feeCreditEntry.setDirection(Direction.CREDIT.getCode()); //贷
            feeCreditEntry.setAmount(feeAmount);

            entries.add(userDebitEntry);
            entries.add(merchantCreditEntry);
            entries.add(feeCreditEntry);

        }
        else if(request.getPayMode()==PAY_MODE_DIRECT) {
            //借 备付金
            EntryParam reserveDebitEntry = new EntryParam();
            reserveDebitEntry.setAccountId(reserveAccount.getId());
            reserveDebitEntry.setDirection(Direction.DEBIT.getCode()); //借
            reserveDebitEntry.setAmount(request.getAmount());
            //贷 商户待结算
            EntryParam merchantCreditEntry = new EntryParam();
            merchantCreditEntry.setAccountId(merchantPendingAccount.getId());
            merchantCreditEntry.setDirection(Direction.CREDIT.getCode()); //贷
            merchantCreditEntry.setAmount(request.getAmount() - feeAmount);
            //贷 净收入
            EntryParam feeCreditEntry = new EntryParam();
            feeCreditEntry.setAccountId(feeIncomeAccount.getId());
            feeCreditEntry.setDirection(Direction.CREDIT.getCode()); //贷
            feeCreditEntry.setAmount(feeAmount);

            entries.add(reserveDebitEntry);
            entries.add(merchantCreditEntry);
            entries.add(feeCreditEntry);
        }
        Voucher voucher = ledgerService.post(BizType.PAY.getCode(), payOrder.getPayNo(), entries);

        payOrder.setVoucherId(voucher.getId());
        payOrder.setStatus(STATUS_SUCCESS);
        payOrder.setPaidAt(LocalDateTime.now());
        payOrderMapper.updateById(payOrder);

        //更新幂等记录
        idempotentRecord.setStatus(STATUS_SUCCESS);
        idempotentRecordMapper.updateById(idempotentRecord);

        return new PayResponse(payOrder.getPayNo(),feeAmount,voucher.getId());
    }


    //预授权暂时不做
//    @Override
//    @Transactional(rollbackFor = Exception.class)
//    public void freeze (FreezeRequest request){
//
//    }
//
//    @Override
//    @Transactional(rollbackFor = Exception.class)
//    public void unfreeze (FreezeRequest request){
//
//    }

}
