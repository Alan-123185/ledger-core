package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.common.AccountType;
import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.Direction;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.common.OwnerType;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RechargeResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.IdempotentRecordMapper;
import com.xushu.payengine.mapper.RechargeOrderMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.IdempotentRecord;
import com.xushu.payengine.schema.RechargeOrder;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.LedgerService;
import com.xushu.payengine.service.RechargeService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RechargeServiceImpl implements RechargeService {

    private static final String ACCOUNT_NO_RESERVE = "A_RESERVE";
    private static final int STATUS_PROCESSING = 1;
    private static final int STATUS_SUCCESS = 2;

    private final RechargeOrderMapper rechargeOrderMapper;
    private final AccountMapper accountMapper;
    private final LedgerService ledgerService;
    private final IdempotentRecordMapper idempotentRecordMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RechargeResponse recharge(RechargeRequest request) {
        //输入校验
        if(request.getUserId()==null){
            throw new BusinessException(ErrorCode.BAD_REQUEST,"用户ID不能为空");
        }
        if (request.getRechargeNo() == null || request.getRechargeNo().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "充值单号不能为空");
        }
        if(request.getAmount()==null || request.getAmount()<=0){
            throw new BusinessException(ErrorCode.BAD_REQUEST,"充值金额必须大于0");
        }
        //获取账户
        Account userAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getOwnerType, OwnerType.USER.getCode())
                        .eq(Account::getOwnerId, request.getUserId())
                        .eq(Account::getAccountType, AccountType.USER_BALANCE.getCode()));
        if (userAccount == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户余额账户不存在");
        }
        Account reserveAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getAccountNo, ACCOUNT_NO_RESERVE));
        if (reserveAccount == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "备付金账户不存在");
        }
        //判断是否已经有了幂等记录
        IdempotentRecord existRecord = idempotentRecordMapper.selectOne(
                new LambdaQueryWrapper<IdempotentRecord>()
                        .eq(IdempotentRecord::getBizType, BizType.RECHARGE.getCode())
                        .eq(IdempotentRecord::getBizNo,request.getRechargeNo()));    //这里不需要用for update 因为会上锁并发情况下可能引起死锁
        if (existRecord != null) {
            if (existRecord.getStatus() == STATUS_SUCCESS) {
                RechargeOrder existOrder = rechargeOrderMapper.selectOne(
                        new LambdaQueryWrapper<RechargeOrder>()
                                .eq(RechargeOrder::getRechargeNo, request.getRechargeNo()));
                return new RechargeResponse(existOrder.getRechargeNo(), existOrder.getVoucherId());
            }
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该充值请求正在处理中,请稍后重试");
        }
        //插入幂等记录
        IdempotentRecord idempotentRecord = new IdempotentRecord();
        idempotentRecord.setBizType(BizType.RECHARGE.getCode());
        idempotentRecord.setBizNo(request.getRechargeNo());
        idempotentRecord.setCreatedAt(LocalDateTime.now());
        idempotentRecord.setStatus(STATUS_PROCESSING);
        try {
            idempotentRecordMapper.insert(idempotentRecord);
        } catch (DuplicateKeyException e) {
            IdempotentRecord existRecord1 = idempotentRecordMapper.selectOne(
                    new LambdaQueryWrapper<IdempotentRecord>()
                            .eq(IdempotentRecord::getBizType, BizType.RECHARGE.getCode())
                            .eq(IdempotentRecord::getBizNo, request.getRechargeNo())
                            .last("FOR UPDATE"));  //这里要加上FOR UPDATE锁住记录，防止读到旧视图的幂等记录
            if (existRecord1 == null || existRecord1.getStatus() != STATUS_SUCCESS) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该充值请求正在处理中,请稍后重试");
            }
            RechargeOrder existOrder = rechargeOrderMapper.selectOne(
                    new LambdaQueryWrapper<RechargeOrder>()
                            .eq(RechargeOrder::getRechargeNo, request.getRechargeNo())
                            .last("FOR UPDATE"));
            return new RechargeResponse(existOrder.getRechargeNo(), existOrder.getVoucherId());
        }

        //添加充值订单
        RechargeOrder rechargeOrder = new RechargeOrder();
        rechargeOrder.setAmount(request.getAmount());
        rechargeOrder.setUserId(request.getUserId());
        rechargeOrder.setAccountId(userAccount.getId());
        rechargeOrder.setRechargeNo(request.getRechargeNo());
        rechargeOrder.setStatus(STATUS_PROCESSING);
        rechargeOrderMapper.insert(rechargeOrder);

        //2. 生成凭证并入账
        EntryParam debitEntry = new EntryParam();
        debitEntry.setAccountId(reserveAccount.getId());
        debitEntry.setDirection(Direction.DEBIT.getCode());
        debitEntry.setAmount(request.getAmount());

        EntryParam creditEntry = new EntryParam();
        creditEntry.setAccountId(userAccount.getId());
        creditEntry.setDirection(Direction.CREDIT.getCode());
        creditEntry.setAmount(request.getAmount());

        Voucher voucher = ledgerService.post(BizType.RECHARGE.getCode(), rechargeOrder.getRechargeNo(), List.of(debitEntry, creditEntry));

        rechargeOrder.setVoucherId(voucher.getId());
        rechargeOrder.setStatus(STATUS_SUCCESS);
        rechargeOrder.setCompletedAt(LocalDateTime.now());
        rechargeOrderMapper.updateById(rechargeOrder);

        //更新幂等记录
        idempotentRecord.setStatus(STATUS_SUCCESS);
        idempotentRecordMapper.updateById(idempotentRecord);

        //3. 返回结果
        return new RechargeResponse(rechargeOrder.getRechargeNo(), voucher.getId());
    }
}
