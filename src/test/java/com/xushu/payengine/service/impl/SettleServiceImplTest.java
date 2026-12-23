package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.dto.PayRequest;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.dto.SettleBatchDetailResponse;
import com.xushu.payengine.dto.SettleBatchRequest;
import com.xushu.payengine.dto.SettleBatchResponse;
import com.xushu.payengine.dto.SettleOrderResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.service.PayService;
import com.xushu.payengine.service.RechargeService;
import com.xushu.payengine.service.SettleService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("结算 SettleService")
class SettleServiceImplTest extends IntegrationTestSupport {

    @Autowired
    private SettleService settleService;

    @Autowired
    private PayService payService;

    @Autowired
    private RechargeService rechargeService;

    private SettleBatchRequest request(LocalDate settleDate) {
        SettleBatchRequest request = new SettleBatchRequest();
        request.setSettleDate(settleDate);
        return request;
    }

    private void recharge(Long userId, long amount, String rechargeNo) {
        RechargeRequest request = new RechargeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setRechargeNo(rechargeNo);
        rechargeService.recharge(request);
    }

    private void pay(String payNo, Long userId, Long merchantId, long amount) {
        PayRequest request = new PayRequest();
        request.setPayNo(payNo);
        request.setPayMode(1);
        request.setUserId(userId);
        request.setMerchantId(merchantId);
        request.setAmount(amount);
        payService.pay(request);
    }

    private void movePaidAt(String payNo, LocalDate date) {
        jdbcTemplate.update("UPDATE pay_order SET paid_at = ? WHERE pay_no = ?",
                Timestamp.valueOf(date.atTime(12, 0)), payNo);
    }

    @Test
    @DisplayName("创建批次：只汇总结算日当天成功的支付单，按商户汇总 amount-feeAmount")
    void createBatch_success() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchantA = registerMerchant("商户A");
        MerchantRegisterResponse merchantB = registerMerchant("商户B");
        recharge(user.getUserId(), 50000, "R001");

        pay("P001", user.getUserId(), merchantA.getMerchantId(), 10000);
        pay("P002", user.getUserId(), merchantA.getMerchantId(), 5000);
        pay("P003", user.getUserId(), merchantB.getMerchantId(), 20000);
        pay("P004", user.getUserId(), merchantA.getMerchantId(), 7000);

        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        movePaidAt("P002", settleDate);
        movePaidAt("P003", settleDate);
        // P004 当天成功但改成非成功状态，不应计入
        jdbcTemplate.update("UPDATE pay_order SET status = 3 WHERE pay_no = ?", "P004");

        SettleBatchResponse response = settleService.createBatch(request(settleDate));

        assertTrue(response.getBatchNo().startsWith("B"));
        assertEquals(settleDate, response.getSettleDate());
        assertEquals(1, response.getStatus());
        assertEquals(2, response.getTotalCount());
        // 商户A：9940 + 4970 = 14910；商户B：19880
        assertEquals(14910L + 19880L, response.getTotalAmount());
        assertEquals(1, count("settle_batch"));
        assertEquals(2, count("settle_order"));

        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "SELECT merchant_id, settle_date, amount, status, voucher_id FROM settle_order ORDER BY merchant_id");
        for (Map<String, Object> order : orders) {
            assertEquals(1, ((Number) order.get("status")).intValue());
            assertNull(order.get("voucher_id"));
            assertEquals(java.sql.Date.valueOf(settleDate), order.get("settle_date"));
        }
        assertEquals(merchantA.getMerchantId(), ((Number) orders.get(0).get("merchant_id")).longValue());
        assertEquals(14910L, ((Number) orders.get(0).get("amount")).longValue());
        assertEquals(merchantB.getMerchantId(), ((Number) orders.get(1).get("merchant_id")).longValue());
        assertEquals(19880L, ((Number) orders.get(1).get("amount")).longValue());
    }

    @Test
    @DisplayName("创建批次：当天没有成功支付单，生成笔数和金额都为 0 的批次")
    void createBatch_noOrders() {
        LocalDate settleDate = LocalDate.now().minusDays(1);

        SettleBatchResponse response = settleService.createBatch(request(settleDate));

        assertEquals(1, response.getStatus());
        assertEquals(0, response.getTotalCount());
        assertEquals(0L, response.getTotalAmount());
        assertEquals(1, count("settle_batch"));
        assertEquals(0, count("settle_order"));
    }

    @Test
    @DisplayName("创建批次：同一结算日重复创建直接返回已有批次，不重复生成明细")
    void createBatch_existingReturned() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");
        pay("P001", user.getUserId(), merchant.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);

        SettleBatchResponse first = settleService.createBatch(request(settleDate));
        SettleBatchResponse second = settleService.createBatch(request(settleDate));

        assertEquals(first.getBatchNo(), second.getBatchNo());
        assertEquals(first.getStatus(), second.getStatus());
        assertEquals(first.getTotalCount(), second.getTotalCount());
        assertEquals(first.getTotalAmount(), second.getTotalAmount());
        assertEquals(1, count("settle_batch"));
        assertEquals(1, count("settle_order"));
    }

    @Test
    @DisplayName("创建批次：结算日期为空、当天或未来日期返回参数错误")
    void createBatch_invalidDate() {
        LocalDate today = LocalDate.now();

        assertBadRequest(() -> settleService.createBatch(request(null)));
        assertBadRequest(() -> settleService.createBatch(request(today)));
        assertBadRequest(() -> settleService.createBatch(request(today.plusDays(1))));
        assertEquals(0, count("settle_batch"));
        assertEquals(0, count("settle_order"));
    }

    @Test
    @DisplayName("执行结算成功：待结算转入可用，写结算凭证，批次和明细状态更新为已完成")
    void execute_success() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");
        pay("P001", user.getUserId(), merchant.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));
        assertEquals(9940, availableBalance(merchant.getPendingAccountNo()));

        SettleBatchResponse response = settleService.execute(batch.getBatchNo());

        assertEquals(batch.getBatchNo(), response.getBatchNo());
        assertEquals(3, response.getStatus());
        Map<String, Object> batchRow = jdbcTemplate.queryForMap(
                "SELECT status, finished_at FROM settle_batch WHERE batch_no = ?", batch.getBatchNo());
        assertEquals(3, ((Number) batchRow.get("status")).intValue());
        assertNotNull(batchRow.get("finished_at"));

        assertEquals(0, availableBalance(merchant.getPendingAccountNo()));
        assertEquals(9940, availableBalance(merchant.getAvailableAccountNo()));

        Map<String, Object> order = jdbcTemplate.queryForMap(
                "SELECT status, voucher_id FROM settle_order WHERE merchant_id = ?", merchant.getMerchantId());
        assertEquals(2, ((Number) order.get("status")).intValue());
        long voucherId = ((Number) order.get("voucher_id")).longValue();

        Map<String, Object> voucher = jdbcTemplate.queryForMap(
                "SELECT biz_type, biz_no FROM voucher WHERE id = ?", voucherId);
        assertEquals(BizType.SETTLE.getCode(), ((Number) voucher.get("biz_type")).intValue());
        assertEquals(batch.getBatchNo() + "-" + merchant.getMerchantId(), voucher.get("biz_no"));

        Long pendingAccountId = accountId(merchant.getPendingAccountNo());
        Long availableAccountId = accountId(merchant.getAvailableAccountNo());
        Map<String, Object> debit = jdbcTemplate.queryForMap(
                "SELECT account_id, amount FROM entry WHERE voucher_id = ? AND direction = 1", voucherId);
        assertEquals(pendingAccountId, ((Number) debit.get("account_id")).longValue());
        assertEquals(9940L, ((Number) debit.get("amount")).longValue());
        Map<String, Object> credit = jdbcTemplate.queryForMap(
                "SELECT account_id, amount FROM entry WHERE voucher_id = ? AND direction = 2", voucherId);
        assertEquals(availableAccountId, ((Number) credit.get("account_id")).longValue());
        assertEquals(9940L, ((Number) credit.get("amount")).longValue());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM entry WHERE voucher_id = ?", Integer.class, voucherId));
        // 充值 1 张 + 支付 1 张 + 结算 1 张
        assertEquals(3, count("voucher"));
    }

    @Test
    @DisplayName("执行结算：批次已完成时重复执行直接返回，不重复记账")
    void execute_alreadyDoneReturned() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");
        pay("P001", user.getUserId(), merchant.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));

        SettleBatchResponse first = settleService.execute(batch.getBatchNo());
        SettleBatchResponse second = settleService.execute(batch.getBatchNo());

        assertEquals(3, first.getStatus());
        assertEquals(first.getBatchNo(), second.getBatchNo());
        assertEquals(first.getStatus(), second.getStatus());
        assertEquals(3, count("voucher"));
        assertEquals(9940, availableBalance(merchant.getAvailableAccountNo()));
    }

    @Test
    @DisplayName("执行结算：批次不存在或状态不是待结算时返回错误")
    void execute_invalidBatch() {
        assertBadRequest(() -> settleService.execute(null));
        assertBadRequest(() -> settleService.execute(""));
        assertBadRequest(() -> settleService.execute("B_NOT_EXIST"));

        LocalDate settleDate = LocalDate.now().minusDays(1);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));
        jdbcTemplate.update("UPDATE settle_batch SET status = 2 WHERE batch_no = ?", batch.getBatchNo());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> settleService.execute(batch.getBatchNo()));
        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("当前批次状态不能执行结算", ex.getMessage());
    }

    @Test
    @DisplayName("执行结算：某商户待结算余额不足，整批回滚，不留下凭证")
    void execute_insufficientBalance_rollback() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchantA = registerMerchant("商户A");
        MerchantRegisterResponse merchantB = registerMerchant("商户B");
        recharge(user.getUserId(), 30000, "R001");
        pay("P001", user.getUserId(), merchantA.getMerchantId(), 10000);
        pay("P002", user.getUserId(), merchantB.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        movePaidAt("P002", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));
        // 人为把商户B待结算余额清零，模拟余额不足
        jdbcTemplate.update("UPDATE account_balance SET available_balance = 0 WHERE account_id = ?",
                accountId(merchantB.getPendingAccountNo()));
        int voucherBefore = count("voucher");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> settleService.execute(batch.getBatchNo()));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("账户余额不足", ex.getMessage());
        assertEquals(voucherBefore, count("voucher"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM settle_batch WHERE batch_no = ?", Integer.class, batch.getBatchNo()));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM settle_order WHERE status = 2 OR voucher_id IS NOT NULL", Integer.class));
        assertEquals(0, availableBalance(merchantA.getAvailableAccountNo()));
        assertEquals(0, availableBalance(merchantB.getAvailableAccountNo()));
        assertEquals(9940, availableBalance(merchantA.getPendingAccountNo()));
    }

    @Test
    @DisplayName("执行结算：商户待结算账户不存在时返回业务失败并回滚")
    void execute_pendingAccountNotFound() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");
        pay("P001", user.getUserId(), merchant.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));

        jdbcTemplate.update("DELETE FROM account WHERE id = ?", accountId(merchant.getPendingAccountNo()));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> settleService.execute(batch.getBatchNo()));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("商户待结算账户不存在", ex.getMessage());
        // 充值 1 张 + 支付 1 张，结算未生成凭证
        assertEquals(2, count("voucher"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM settle_batch WHERE batch_no = ?", Integer.class, batch.getBatchNo()));
    }

    @Test
    @DisplayName("执行结算：商户可用账户不存在时返回业务失败并回滚")
    void execute_availableAccountNotFound() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");
        pay("P001", user.getUserId(), merchant.getMerchantId(), 10000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));

        jdbcTemplate.update("DELETE FROM account WHERE id = ?", accountId(merchant.getAvailableAccountNo()));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> settleService.execute(batch.getBatchNo()));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("商户可用账户不存在", ex.getMessage());
        // 充值 1 张 + 支付 1 张，结算未生成凭证
        assertEquals(2, count("voucher"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM settle_batch WHERE batch_no = ?", Integer.class, batch.getBatchNo()));
    }

    @Test
    @DisplayName("查询批次详情：返回批次状态和明细，执行后明细带凭证ID")
    void getBatch_success() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchantA = registerMerchant("商户A");
        MerchantRegisterResponse merchantB = registerMerchant("商户B");
        recharge(user.getUserId(), 30000, "R001");
        pay("P001", user.getUserId(), merchantA.getMerchantId(), 10000);
        pay("P002", user.getUserId(), merchantB.getMerchantId(), 5000);
        LocalDate settleDate = LocalDate.now().minusDays(1);
        movePaidAt("P001", settleDate);
        movePaidAt("P002", settleDate);
        SettleBatchResponse batch = settleService.createBatch(request(settleDate));

        SettleBatchDetailResponse before = settleService.getBatch(batch.getBatchNo());
        assertEquals(batch.getBatchNo(), before.getBatchNo());
        assertEquals(1, before.getStatus());
        assertEquals(2, before.getOrders().size());
        for (SettleOrderResponse order : before.getOrders()) {
            assertEquals(1, order.getStatus());
            assertNull(order.getVoucherId());
            assertNotNull(order.getMerchantId());
            assertTrue(order.getAmount() > 0);
        }

        settleService.execute(batch.getBatchNo());
        SettleBatchDetailResponse after = settleService.getBatch(batch.getBatchNo());
        assertEquals(3, after.getStatus());
        assertEquals(2, after.getOrders().size());
        long total = 0;
        for (SettleOrderResponse order : after.getOrders()) {
            assertEquals(2, order.getStatus());
            assertNotNull(order.getVoucherId());
            total += order.getAmount();
        }
        assertEquals(9940L + 4970L, total);
    }

    @Test
    @DisplayName("查询批次详情：批次号为空或批次不存在时返回参数错误")
    void getBatch_invalid() {
        assertBadRequest(() -> settleService.getBatch(null));
        assertBadRequest(() -> settleService.getBatch(""));
        assertBadRequest(() -> settleService.getBatch("B_NOT_EXIST"));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BusinessException ex = assertThrows(BusinessException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }
}
