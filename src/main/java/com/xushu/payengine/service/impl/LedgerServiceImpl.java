package com.xushu.payengine.service.impl;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountBalanceMapper;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.EntryMapper;
import com.xushu.payengine.mapper.VoucherMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.Entry;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.LedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LedgerServiceImpl implements LedgerService {

    private static final int DIRECTION_DEBIT = 1;
    private static final int DIRECTION_CREDIT = 2;
    private static final int STATUS_NORMAL = 1;
    private static final int BIZ_TYPE_RECHARGE = 1;
    private static final int BIZ_TYPE_PAY = 2;
    private static final int BIZ_TYPE_SETTLE = 3;

    private final VoucherMapper voucherMapper;
    private final EntryMapper entryMapper;
    private final AccountMapper accountMapper;
    private final AccountBalanceMapper accountBalanceMapper;


    /**
     * 给一张已经写好借贷分录的“凭证”入账
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Voucher post(Integer bizType, String bizNo, List<EntryParam> entries) {
        //1. 输入校验
        if (bizType == null || bizNo == null || bizNo.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "业务类型,业务id不能为空");
        }
        if (bizType != BIZ_TYPE_RECHARGE && bizType != BIZ_TYPE_PAY && bizType != BIZ_TYPE_SETTLE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "业务类型只能是充值(1)、消费支付(2)或结算(3)");
        }
        if (entries == null || entries.size() < 2) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "分录至少两条");
        }
        Map<Long,Account> accountMap=new HashMap<>();

        long debitTotal = 0;
        long creditTotal = 0;
        String currency = null;
        for (EntryParam entry : entries) {
            if (entry == null || entry.getAccountId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录账户不能为空");
            }
            if (entry.getDirection() == null
                    || (entry.getDirection() != DIRECTION_DEBIT && entry.getDirection() != DIRECTION_CREDIT)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录方向只能是借(1)或贷(2)");
            }
            if (entry.getAmount() == null || entry.getAmount() <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录金额必须大于0");
            }
            if (entry.getCurrency() == null || entry.getCurrency().isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录币种不能为空");
            }
            if (currency == null) {
                currency = entry.getCurrency();
            } else if (!currency.equals(entry.getCurrency())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录币种必须一致");
            }
            if (entry.getDirection() == DIRECTION_DEBIT) {
                debitTotal += entry.getAmount();
            } else {
                creditTotal += entry.getAmount();
            }

            Account account = accountMap.get(entry.getAccountId());
            if (account == null) {
                account = accountMapper.selectById(entry.getAccountId());
                if (account == null) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "账户不存在");
                }
                accountMap.put(entry.getAccountId(), account);
            }
            if (account.getStatus() != STATUS_NORMAL) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "账户状态异常,不可记账");
            }
            if (!currency.equals(account.getCurrency())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分录币种与账户币种不一致");
            }
        }
        if (debitTotal != creditTotal) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "借方合计与贷方合计不相等");
        }

        // 1. 创建凭证
        //生成凭证号（"V" + IdWorker.getIdStr()，和现有 "U"+.../"A"+... 风格一致），status = 1，voucherTime = now，插入 voucher
        Voucher voucher = new Voucher();
        voucher.setVoucherNo("V" + IdWorker.getIdStr());
        voucher.setBizType(bizType);
        voucher.setBizNo(bizNo);
        voucher.setStatus(STATUS_NORMAL);
        voucher.setVoucherTime(LocalDateTime.now());
        try {
            voucherMapper.insert(voucher);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该业务已记账,不能重复记账");
        }

        //创建entry分录
        for (EntryParam ety : entries) {
            Entry entry=new Entry();
            entry.setDirection(ety.getDirection());
            entry.setAccountId(ety.getAccountId());
            entry.setAmount(ety.getAmount());
            entry.setCurrency(ety.getCurrency());
            entry.setVoucherId(voucher.getId());
            entryMapper.insert(entry);
        }

        //逐条更新 account_balance（按 accountId 排序，避免并发时加锁顺序不一致导致死锁）
        List<EntryParam> sortedEntries = new ArrayList<>(entries);
        sortedEntries.sort(Comparator.comparing(EntryParam::getAccountId));
        for (EntryParam ety : sortedEntries) {
            Account ac = accountMap.get(ety.getAccountId());
            //更新余额：分录方向与账户方向一致则增加，反之减少
            if (ety.getDirection().equals(ac.getDirection())) {
                int rows = accountBalanceMapper.increaseAvailableBalance(ety.getAccountId(), ety.getAmount());
                if (rows == 0) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "账户余额记录不存在");
                }
            } else {
                int rows = accountBalanceMapper.decreaseAvailableBalance(ety.getAccountId(), ety.getAmount());
                if (rows == 0) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "账户余额不足");
                }
            }
        }
        return voucher;
    }
}
