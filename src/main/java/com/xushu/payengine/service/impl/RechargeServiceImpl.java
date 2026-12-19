package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RechargeResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.RechargeOrderMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.RechargeOrder;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.LedgerService;
import com.xushu.payengine.service.RechargeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RechargeServiceImpl implements RechargeService {

    private final RechargeOrderMapper rechargeOrderMapper;
    private final AccountMapper accountMapper;
    private final LedgerService ledgerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RechargeResponse recharge(RechargeRequest request) {
        //输入校验
        if(request.getUserId()==null){
            throw new BusinessException(ErrorCode.BAD_REQUEST,"用户ID不能为空");
        }
        if(request.getAmount()==null || request.getAmount()<=0){
            throw new BusinessException(ErrorCode.BAD_REQUEST,"充值金额必须大于0");
        }
        //获取账户
        Account userAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getOwnerType, 1)
                        .eq(Account::getOwnerId, request.getUserId())
                        .eq(Account::getAccountType, 1));
        if (userAccount == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "用户余额账户不存在");
        }
        Account reserveAccount = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>()
                        .eq(Account::getAccountNo, "A_RESERVE"));
        if (reserveAccount == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "备付金账户不存在");
        }
        //添加充值订单
        RechargeOrder rechargeOrder = new RechargeOrder();
        rechargeOrder.setAmount(request.getAmount());
        rechargeOrder.setUserId(request.getUserId());
        rechargeOrder.setAccountId(userAccount.getId());
        rechargeOrder.setRechargeNo("R" + IdWorker.getIdStr());
        rechargeOrder.setStatus(1);
        rechargeOrderMapper.insert(rechargeOrder);

        //2. 生成凭证并入账
        EntryParam debitEntry = new EntryParam();
        debitEntry.setAccountId(reserveAccount.getId());
        debitEntry.setDirection(1);
        debitEntry.setAmount(request.getAmount());

        EntryParam creditEntry = new EntryParam();
        creditEntry.setAccountId(userAccount.getId());
        creditEntry.setDirection(2);
        creditEntry.setAmount(request.getAmount());

        Voucher voucher = ledgerService.post(1, rechargeOrder.getRechargeNo(), List.of(debitEntry, creditEntry));

        rechargeOrder.setVoucherId(voucher.getId());
        rechargeOrder.setStatus(2);
        rechargeOrder.setCompletedAt(LocalDateTime.now());
        rechargeOrderMapper.updateById(rechargeOrder);

        //3. 返回结果
        return new RechargeResponse(rechargeOrder.getRechargeNo(), voucher.getId());
    }
}
