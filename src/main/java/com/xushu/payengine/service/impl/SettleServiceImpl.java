package com.xushu.payengine.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xushu.payengine.common.AccountType;
import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.Direction;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.common.OwnerType;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.dto.SettleBatchDetailResponse;
import com.xushu.payengine.dto.SettleBatchRequest;
import com.xushu.payengine.dto.SettleBatchResponse;
import com.xushu.payengine.dto.SettleOrderResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.mapper.AccountMapper;
import com.xushu.payengine.mapper.PayOrderMapper;
import com.xushu.payengine.mapper.SettleBatchMapper;
import com.xushu.payengine.mapper.SettleOrderMapper;
import com.xushu.payengine.schema.Account;
import com.xushu.payengine.schema.PayOrder;
import com.xushu.payengine.schema.SettleBatch;
import com.xushu.payengine.schema.SettleOrder;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.LedgerService;
import com.xushu.payengine.service.SettleService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SettleServiceImpl implements SettleService {

    private static final int PAY_STATUS_SUCCESS = 2;
    private static final int BATCH_STATUS_PENDING = 1;
    private static final int BATCH_STATUS_PROCESSING = 2;
    private static final int BATCH_STATUS_DONE = 3;
    private static final int ORDER_STATUS_PENDING = 1;
    private static final int ORDER_STATUS_SUCCESS = 2;

    private final SettleBatchMapper settleBatchMapper;
    private final SettleOrderMapper settleOrderMapper;
    private final PayOrderMapper payOrderMapper;
    private final AccountMapper accountMapper;
    private final LedgerService ledgerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SettleBatchResponse createBatch(SettleBatchRequest request) {
        //1.校验 settleDate
        if(request.getSettleDate() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,"结算日期不能为空");
        }
        if(!request.getSettleDate().isBefore(LocalDate.now())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,"结算日期必须小于当前日期");
        }

        //2.查询当天是否已有批次，有则直接返回
        SettleBatch existBatch = settleBatchMapper.selectOne(
                new LambdaQueryWrapper<SettleBatch>()
                        .eq(SettleBatch::getSettleDate, request.getSettleDate()));
        if (existBatch != null) {
            return toBatchResponse(existBatch);
        }

        //3.查询当天成功的支付单，按商户汇总待结算金额（amount - feeAmount）
        LocalDateTime dayStart = request.getSettleDate().atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        List<PayOrder> paidOrders = payOrderMapper.selectList(
                new LambdaQueryWrapper<PayOrder>()
                        .eq(PayOrder::getStatus, PAY_STATUS_SUCCESS)
                        .ge(PayOrder::getPaidAt, dayStart)
                        .lt(PayOrder::getPaidAt, dayEnd));
        Map<Long, Long> merchantAmountMap = new LinkedHashMap<>();
        for (PayOrder order : paidOrders) {
            long netAmount = order.getAmount() - order.getFeeAmount();
            merchantAmountMap.merge(order.getMerchantId(), netAmount, Long::sum);
        }
        //4.插入 settle_batch 和 settle_order
        long totalAmount = 0L;
        for (Long merchantAmount : merchantAmountMap.values()) {
            totalAmount += merchantAmount;
        }
        SettleBatch settleBatch = new SettleBatch();
        settleBatch.setBatchNo("B" + IdWorker.getIdStr());  //这张表的列唯一性由settleDate保证，batchNo只是为了方便查询,不需要外部传入
        settleBatch.setSettleDate(request.getSettleDate());
        settleBatch.setStatus(BATCH_STATUS_PENDING);
        settleBatch.setTotalCount(merchantAmountMap.size());
        settleBatch.setTotalAmount(totalAmount);
        settleBatch.setCreatedAt(LocalDateTime.now());
        try {
            settleBatchMapper.insert(settleBatch);
        } catch (DuplicateKeyException e) {
            SettleBatch existBatch1 = settleBatchMapper.selectOne(
                    new LambdaQueryWrapper<SettleBatch>()
                            .eq(SettleBatch::getSettleDate, request.getSettleDate())
                            .last("FOR UPDATE"));
            return toBatchResponse(existBatch1);
        }

        for (Map.Entry<Long, Long> entry : merchantAmountMap.entrySet()) {
            SettleOrder settleOrder = new SettleOrder();
            settleOrder.setBatchId(settleBatch.getId());
            settleOrder.setMerchantId(entry.getKey());
            settleOrder.setSettleDate(request.getSettleDate());
            settleOrder.setAmount(entry.getValue());
            settleOrder.setStatus(ORDER_STATUS_PENDING);
            settleOrder.setCreatedAt(LocalDateTime.now());
            settleOrderMapper.insert(settleOrder);
        }

        return toBatchResponse(settleBatch);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SettleBatchResponse execute(String batchNo) {
        if (batchNo == null || batchNo.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "批次号不能为空");
        }
        //1.查询并校验批次状态（已完成直接返回，待结算才执行）
        SettleBatch settleBatch = settleBatchMapper.selectOne(
                new LambdaQueryWrapper<SettleBatch>()
                        .eq(SettleBatch::getBatchNo, batchNo)
                        .last("FOR UPDATE"));
        if (settleBatch == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "批次不存在");
        }
        if (settleBatch.getStatus() == BATCH_STATUS_DONE) {
            return toBatchResponse(settleBatch);
        }
        if (settleBatch.getStatus() != BATCH_STATUS_PENDING) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前批次状态不能执行结算");
        }
        settleBatch.setStatus(BATCH_STATUS_PROCESSING);
        settleBatchMapper.updateById(settleBatch);

        //2.逐条明细组装分录（借 商户待结算，贷 商户可用），调用 ledgerService.post
        List<SettleOrder> settleOrders = settleOrderMapper.selectList(
                new LambdaQueryWrapper<SettleOrder>()
                        .eq(SettleOrder::getBatchId, settleBatch.getId()));
        for (SettleOrder order : settleOrders) {
            Account pendingAccount = accountMapper.selectByOwnerTypeAndOwnerIdAndAccountType(
                    OwnerType.MERCHANT.getCode(), order.getMerchantId(), AccountType.MERCHANT_PENDING.getCode());
            if (pendingAccount == null) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "商户待结算账户不存在");
            }
            Account availableAccount = accountMapper.selectByOwnerTypeAndOwnerIdAndAccountType(
                    OwnerType.MERCHANT.getCode(), order.getMerchantId(), AccountType.MERCHANT_AVAILABLE.getCode());
            if (availableAccount == null) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "商户可用账户不存在");
            }

            //借 商户待结算
            EntryParam debitEntry = new EntryParam();
            debitEntry.setAccountId(pendingAccount.getId());
            debitEntry.setDirection(Direction.DEBIT.getCode());
            debitEntry.setAmount(order.getAmount());
            //贷 商户可用
            EntryParam creditEntry = new EntryParam();
            creditEntry.setAccountId(availableAccount.getId());
            creditEntry.setDirection(Direction.CREDIT.getCode());
            creditEntry.setAmount(order.getAmount());

            Voucher voucher = ledgerService.post(
                    BizType.SETTLE.getCode(),
                    settleBatch.getBatchNo() + "-" + order.getMerchantId(),
                    List.of(debitEntry, creditEntry));

            //3.回写明细 voucherId、状态，全部成功后批次置为已完成
            order.setVoucherId(voucher.getId());
            order.setStatus(ORDER_STATUS_SUCCESS);
            settleOrderMapper.updateById(order);
        }

        settleBatch.setStatus(BATCH_STATUS_DONE);
        settleBatch.setFinishedAt(LocalDateTime.now());
        settleBatchMapper.updateById(settleBatch);
        return toBatchResponse(settleBatch);
    }

    @Override
    public SettleBatchDetailResponse getBatch(String batchNo) {
        if (batchNo == null || batchNo.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "批次号不能为空");
        }
        //查询批次及明细
        SettleBatch settleBatch = settleBatchMapper.selectOne(
                new LambdaQueryWrapper<SettleBatch>()
                        .eq(SettleBatch::getBatchNo, batchNo));
        if (settleBatch == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "批次不存在");
        }
        List<SettleOrder> settleOrders = settleOrderMapper.selectList(
                new LambdaQueryWrapper<SettleOrder>()
                        .eq(SettleOrder::getBatchId, settleBatch.getId()));
        List<SettleOrderResponse> orders = new ArrayList<>(settleOrders.size());
        for (SettleOrder settleOrder : settleOrders) {
            SettleOrderResponse orderResponse = new SettleOrderResponse();
            orderResponse.setMerchantId(settleOrder.getMerchantId());
            orderResponse.setAmount(settleOrder.getAmount());
            orderResponse.setStatus(settleOrder.getStatus());
            orderResponse.setVoucherId(settleOrder.getVoucherId());
            orders.add(orderResponse);
        }
        SettleBatchDetailResponse response = new SettleBatchDetailResponse();
        response.setBatchNo(settleBatch.getBatchNo());
        response.setStatus(settleBatch.getStatus());
        response.setOrders(orders);
        return response;
    }



    private SettleBatchResponse toBatchResponse(SettleBatch settleBatch) {
        SettleBatchResponse response = new SettleBatchResponse();
        response.setBatchNo(settleBatch.getBatchNo());
        response.setSettleDate(settleBatch.getSettleDate());
        response.setStatus(settleBatch.getStatus());
        response.setTotalCount(settleBatch.getTotalCount());
        response.setTotalAmount(settleBatch.getTotalAmount());
        return response;
    }


}
