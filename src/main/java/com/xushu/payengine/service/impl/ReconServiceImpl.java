package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.DiffStatus;
import com.xushu.payengine.common.DiffType;
import com.xushu.payengine.common.Direction;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.common.OrderStatus;
import com.xushu.payengine.dto.ReconDiffResponse;
import com.xushu.payengine.dto.ReconRunRequest;
import com.xushu.payengine.dto.ReconRunResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountBalanceMapper;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.EntryMapper;
import com.xushu.payengine.mapper.PayOrderMapper;
import com.xushu.payengine.mapper.RechargeOrderMapper;
import com.xushu.payengine.mapper.ReconciliationDiffMapper;
import com.xushu.payengine.mapper.SettleBatchMapper;
import com.xushu.payengine.mapper.SettleOrderMapper;
import com.xushu.payengine.mapper.VoucherMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.AccountBalance;
import com.xushu.payengine.schema.Entry;
import com.xushu.payengine.schema.PayOrder;
import com.xushu.payengine.schema.RechargeOrder;
import com.xushu.payengine.schema.ReconciliationDiff;
import com.xushu.payengine.schema.SettleBatch;
import com.xushu.payengine.schema.SettleOrder;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.ReconService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReconServiceImpl implements ReconService {

    private final ReconciliationDiffMapper reconciliationDiffMapper;
    private final VoucherMapper voucherMapper;
    private final EntryMapper entryMapper;
    private final AccountMapper accountMapper;
    private final AccountBalanceMapper accountBalanceMapper;
    private final RechargeOrderMapper rechargeOrderMapper;
    private final PayOrderMapper payOrderMapper;
    private final SettleOrderMapper settleOrderMapper;
    private final SettleBatchMapper settleBatchMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReconRunResponse run(ReconRunRequest request) {
        if (request.getReconDate() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "对账日期不能为空");
        }
        LocalDate reconDate = request.getReconDate();
        LocalDateTime dayStart = reconDate.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        // 对账是整体重算，先删除当天已有差异，避免重复执行产生重复记录
        reconciliationDiffMapper.delete(
                new LambdaQueryWrapper<ReconciliationDiff>()
                        .eq(ReconciliationDiff::getReconDate, reconDate));
        int diffCount = 0;

        //1. 账本平衡校验：当天每张凭证借方合计 = 贷方合计
        List<Voucher> vouchers = voucherMapper.selectList(
                new LambdaQueryWrapper<Voucher>()
                        .ge(Voucher::getVoucherTime, dayStart)
                        .lt(Voucher::getVoucherTime, dayEnd));
        Map<Long, Long> debitTotalMap = new HashMap<>();
        Map<Long, Long> creditTotalMap = new HashMap<>();
        if (!vouchers.isEmpty()) {
            List<Long> voucherIds = new ArrayList<>(vouchers.size());
            for (Voucher voucher : vouchers) {
                voucherIds.add(voucher.getId());
            }
            List<Entry> entries = entryMapper.selectList(
                    new LambdaQueryWrapper<Entry>()
                            .in(Entry::getVoucherId, voucherIds));
            for (Entry entry : entries) {
                if (entry.getDirection() == Direction.DEBIT.getCode()) {
                    debitTotalMap.merge(entry.getVoucherId(), entry.getAmount(), Long::sum);
                } else {
                    creditTotalMap.merge(entry.getVoucherId(), entry.getAmount(), Long::sum);
                }
            }
        }
        for (Voucher voucher : vouchers) {
            long debitTotal = debitTotalMap.getOrDefault(voucher.getId(), 0L);
            long creditTotal = creditTotalMap.getOrDefault(voucher.getId(), 0L);
            if (debitTotal != creditTotal) {
                insertDiff(reconDate, DiffType.UNBALANCED.getCode(), voucher.getBizType(), voucher.getBizNo(),
                        Math.abs(debitTotal - creditTotal),
                        "凭证借贷不平衡：借方合计=" + debitTotal + "，贷方合计=" + creditTotal);
                diffCount++;
            }
        }

        //2. 业务单据与凭证对应关系校验
        //2.1 业务无凭证：当天成功的业务单没有对应凭证
        List<RechargeOrder> rechargeOrders = rechargeOrderMapper.selectList(
                new LambdaQueryWrapper<RechargeOrder>()
                        .eq(RechargeOrder::getStatus, OrderStatus.SUCCESS.getCode())
                        .ge(RechargeOrder::getCompletedAt, dayStart)
                        .lt(RechargeOrder::getCompletedAt, dayEnd));
        for (RechargeOrder order : rechargeOrders) {
            long voucherCount = voucherMapper.selectCount(
                    new LambdaQueryWrapper<Voucher>()
                            .eq(Voucher::getBizType, BizType.RECHARGE.getCode())
                            .eq(Voucher::getBizNo, order.getRechargeNo()));
            if (voucherCount == 0) {
                insertDiff(reconDate, DiffType.BIZ_NO_VOUCHER.getCode(), BizType.RECHARGE.getCode(),
                        order.getRechargeNo(), order.getAmount(), "充值单无对应凭证");
                diffCount++;
            }
        }

        List<PayOrder> payOrders = payOrderMapper.selectList(
                new LambdaQueryWrapper<PayOrder>()
                        .eq(PayOrder::getStatus, OrderStatus.SUCCESS.getCode())
                        .ge(PayOrder::getPaidAt, dayStart)
                        .lt(PayOrder::getPaidAt, dayEnd));
        for (PayOrder order : payOrders) {
            long voucherCount = voucherMapper.selectCount(
                    new LambdaQueryWrapper<Voucher>()
                            .eq(Voucher::getBizType, BizType.PAY.getCode())
                            .eq(Voucher::getBizNo, order.getPayNo()));
            if (voucherCount == 0) {
                insertDiff(reconDate, DiffType.BIZ_NO_VOUCHER.getCode(), BizType.PAY.getCode(),
                        order.getPayNo(), order.getAmount(), "支付单无对应凭证");
                diffCount++;
            }
        }

        // 结算明细没有完成时间字段，用 updated_at 判断是否为当天完成的结算
        List<SettleOrder> settleOrders = settleOrderMapper.selectList(
                new LambdaQueryWrapper<SettleOrder>()
                        .eq(SettleOrder::getStatus, OrderStatus.SUCCESS.getCode())
                        .ge(SettleOrder::getUpdatedAt, dayStart)
                        .lt(SettleOrder::getUpdatedAt, dayEnd));
        Map<Long, String> batchNoMap = new HashMap<>();
        if (!settleOrders.isEmpty()) {
            Set<Long> batchIds = new HashSet<>();
            for (SettleOrder order : settleOrders) {
                batchIds.add(order.getBatchId());
            }
            List<SettleBatch> batches = settleBatchMapper.selectList(
                    new LambdaQueryWrapper<SettleBatch>()
                            .in(SettleBatch::getId, batchIds));
            for (SettleBatch batch : batches) {
                batchNoMap.put(batch.getId(), batch.getBatchNo());
            }
        }
        for (SettleOrder order : settleOrders) {
            String batchNo = batchNoMap.get(order.getBatchId());
            String bizNo = (batchNo == null ? String.valueOf(order.getBatchId()) : batchNo)
                    + "-" + order.getMerchantId();
            long voucherCount = voucherMapper.selectCount(
                    new LambdaQueryWrapper<Voucher>()
                            .eq(Voucher::getBizType, BizType.SETTLE.getCode())
                            .eq(Voucher::getBizNo, bizNo));
            if (voucherCount == 0) {
                insertDiff(reconDate, DiffType.BIZ_NO_VOUCHER.getCode(), BizType.SETTLE.getCode(),
                        bizNo, order.getAmount(), "结算明细无对应凭证");
                diffCount++;
            }
        }

        //2.2 凭证无业务：当天凭证找不到对应的成功业务单
        for (Voucher voucher : vouchers) {
            boolean exists;
            if (voucher.getBizType() == BizType.RECHARGE.getCode()) {
                exists = rechargeOrderMapper.selectCount(
                        new LambdaQueryWrapper<RechargeOrder>()
                                .eq(RechargeOrder::getRechargeNo, voucher.getBizNo())
                                .eq(RechargeOrder::getStatus, OrderStatus.SUCCESS.getCode())) > 0;
            } else if (voucher.getBizType() == BizType.PAY.getCode()) {
                exists = payOrderMapper.selectCount(
                        new LambdaQueryWrapper<PayOrder>()
                                .eq(PayOrder::getPayNo, voucher.getBizNo())
                                .eq(PayOrder::getStatus, OrderStatus.SUCCESS.getCode())) > 0;
            } else if (voucher.getBizType() == BizType.SETTLE.getCode()) {
                exists = settleOrderMapper.selectCount(
                        new LambdaQueryWrapper<SettleOrder>()
                                .eq(SettleOrder::getVoucherId, voucher.getId())
                                .eq(SettleOrder::getStatus, OrderStatus.SUCCESS.getCode())) > 0;
            } else {
                exists = false;
            }
            if (!exists) {
                insertDiff(reconDate, DiffType.VOUCHER_NO_BIZ.getCode(), voucher.getBizType(), voucher.getBizNo(),
                        debitTotalMap.getOrDefault(voucher.getId(), 0L), "凭证无对应业务单据");
                diffCount++;
            }
        }

        //3. 余额校验：所有账户按分录重算余额，与 account_balance 比较
        List<Account> accounts = accountMapper.selectList(new LambdaQueryWrapper<>());
        List<AccountBalance> balances = accountBalanceMapper.selectList(new LambdaQueryWrapper<>());
        List<Entry> allEntries = entryMapper.selectList(new LambdaQueryWrapper<>());
        Map<Long, Account> accountMap = new HashMap<>();
        for (Account account : accounts) {
            accountMap.put(account.getId(), account);
        }
        Map<Long, Long> balanceMap = new HashMap<>();
        for (AccountBalance balance : balances) {
            balanceMap.put(balance.getAccountId(), balance.getAvailableBalance());
        }
        Map<Long, Long> recomputedMap = new HashMap<>();
        for (Entry entry : allEntries) {
            Account account = accountMap.get(entry.getAccountId());
            if (account == null) {
                continue;
            }
            // 分录方向与账户方向一致则增加，反之减少
            long delta = entry.getDirection().equals(account.getDirection())
                    ? entry.getAmount() : -entry.getAmount();
            recomputedMap.merge(entry.getAccountId(), delta, Long::sum);
        }
        for (Account account : accounts) {
            long actual = balanceMap.getOrDefault(account.getId(), 0L);
            long expected = recomputedMap.getOrDefault(account.getId(), 0L);
            if (actual != expected) {
                insertDiff(reconDate, DiffType.BALANCE_MISMATCH.getCode(), null, account.getAccountNo(),
                        Math.abs(actual - expected),
                        "账户余额与分录重算不一致：账面余额=" + actual + "，重算余额=" + expected);
                diffCount++;
            }
        }

        ReconRunResponse response = new ReconRunResponse();
        response.setReconDate(reconDate);
        response.setDiffCount(diffCount);
        return response;
    }

    @Override
    public List<ReconDiffResponse> listDiffs(LocalDate reconDate) {
        if (reconDate == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "对账日期不能为空");
        }
        List<ReconciliationDiff> diffs = reconciliationDiffMapper.selectList(
                new LambdaQueryWrapper<ReconciliationDiff>()
                        .eq(ReconciliationDiff::getReconDate, reconDate)
                        .orderByAsc(ReconciliationDiff::getId));
        List<ReconDiffResponse> responses = new ArrayList<>(diffs.size());
        for (ReconciliationDiff diff : diffs) {
            ReconDiffResponse response = new ReconDiffResponse();
            response.setDiffType(diff.getDiffType());
            response.setBizNo(diff.getBizNo());
            response.setDiffAmount(diff.getDiffAmount());
            response.setDescription(diff.getDescription());
            response.setStatus(diff.getStatus());
            responses.add(response);
        }
        return responses;
    }

    private void insertDiff(LocalDate reconDate, int diffType, Integer bizType, String bizNo,
                            long diffAmount, String description) {
        ReconciliationDiff diff = new ReconciliationDiff();
        diff.setReconDate(reconDate);
        diff.setBizType(bizType);
        diff.setBizNo(bizNo);
        diff.setDiffType(diffType);
        diff.setDiffAmount(diffAmount);
        diff.setDescription(description);
        diff.setStatus(DiffStatus.PENDING.getCode());
        reconciliationDiffMapper.insert(diff);
    }
}
