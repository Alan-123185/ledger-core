package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.dto.PayRequest;
import com.xushu.payengine.dto.PayResponse;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.service.PayService;
import com.xushu.payengine.service.RechargeService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("消费支付 PayService.pay")
class PayServiceImplTest extends IntegrationTestSupport {

    @Autowired
    private PayService payService;

    @Autowired
    private RechargeService rechargeService;

    private PayRequest request(String payNo, Integer payMode, Long userId, Long merchantId, long amount) {
        PayRequest request = new PayRequest();
        request.setPayNo(payNo);
        request.setPayMode(payMode);
        request.setUserId(userId);
        request.setMerchantId(merchantId);
        request.setAmount(amount);
        return request;
    }

    private void recharge(Long userId, long amount, String rechargeNo) {
        RechargeRequest request = new RechargeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setRechargeNo(rechargeNo);
        rechargeService.recharge(request);
    }

    @Test
    @DisplayName("钱包模式支付成功：扣用户余额，贷商户待结算和手续费收入")
    void pay_wallet_success() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 10000, "R001");

        PayResponse response = payService.pay(request("P001", 1, user.getUserId(), merchant.getMerchantId(), 10000));

        assertEquals("P001", response.getPayNo());
        assertEquals(60L, response.getFeeAmount());
        assertNotNull(response.getVoucherId());
        // 默认费率 0.6%：10000 * 0.006 = 60
        assertEquals(60, availableBalance("A_FEE_INCOME"));
        assertEquals(9940, availableBalance(merchant.getPendingAccountNo()));
        assertEquals(0, availableBalance(user.getAccountNo()));
        assertEquals(10000, availableBalance("A_RESERVE"));

        Map<String, Object> order = jdbcTemplate.queryForMap(
                "SELECT status, pay_mode, fee_amount, voucher_id, paid_at FROM pay_order WHERE pay_no = ?", "P001");
        assertEquals(2, ((Number) order.get("status")).intValue());
        assertEquals(1, ((Number) order.get("pay_mode")).intValue());
        assertEquals(60L, ((Number) order.get("fee_amount")).longValue());
        assertEquals(response.getVoucherId(), ((Number) order.get("voucher_id")).longValue());
        assertNotNull(order.get("paid_at"));

        List<Map<String, Object>> entries = jdbcTemplate.queryForList(
                "SELECT account_id, direction, amount FROM entry WHERE voucher_id = ? ORDER BY direction, amount",
                response.getVoucherId());
        assertEquals(3, entries.size());
    }

    @Test
    @DisplayName("直接支付模式支付成功：借备付金，不校验用户余额，贷商户待结算和手续费收入")
    void pay_direct_success() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");

        PayResponse response = payService.pay(request("P002", 2, user.getUserId(), merchant.getMerchantId(), 10000));

        assertEquals(60L, response.getFeeAmount());
        assertEquals(60, availableBalance("A_FEE_INCOME"));
        assertEquals(9940, availableBalance(merchant.getPendingAccountNo()));
        assertEquals(10000, availableBalance("A_RESERVE"));
        assertEquals(0, availableBalance(user.getAccountNo()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pay_order WHERE pay_no = ? AND pay_mode = 2 AND status = 2", Integer.class, "P002"));
    }

    @Test
    @DisplayName("手续费向上取整到分")
    void pay_fee_roundUp() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 1000, "R002");

        // 100 * 0.006 = 0.6 分，向上取整为 1 分
        PayResponse response = payService.pay(request("P003", 1, user.getUserId(), merchant.getMerchantId(), 100));

        assertEquals(1L, response.getFeeAmount());
        assertEquals(1, availableBalance("A_FEE_INCOME"));
        assertEquals(99, availableBalance(merchant.getPendingAccountNo()));
        assertEquals(900, availableBalance(user.getAccountNo()));
    }

    @Test
    @DisplayName("商户专属手续费规则优先于默认规则")
    void pay_merchantFeeRulePreferred() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        jdbcTemplate.update("INSERT INTO fee_rule (merchant_id, fee_rate, status) VALUES (?, ?, ?)",
                merchant.getMerchantId(), 0.01, 1);
        recharge(user.getUserId(), 10000, "R003");

        PayResponse response = payService.pay(request("P004", 1, user.getUserId(), merchant.getMerchantId(), 10000));

        assertEquals(100L, response.getFeeAmount());
        assertEquals(100, availableBalance("A_FEE_INCOME"));
        assertEquals(9900, availableBalance(merchant.getPendingAccountNo()));
    }

    @Test
    @DisplayName("钱包模式余额不足：抛业务异常，事务回滚，不留下订单、凭证和幂等记录")
    void pay_wallet_insufficientBalance_rollback() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payService.pay(request("P005", 1, user.getUserId(), merchant.getMerchantId(), 10000)));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("账户余额不足", ex.getMessage());
        assertEquals(0, count("voucher"));
        assertEquals(0, count("entry"));
        assertEquals(0, count("pay_order"));
        assertEquals(0, count("idempotent_record"));
        assertEquals(0, availableBalance("A_FEE_INCOME"));
        assertEquals(0, availableBalance(merchant.getPendingAccountNo()));
    }

    @Test
    @DisplayName("同一支付单号重复提交：幂等返回同一凭证，不重复扣款")
    void pay_idempotent() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 20000, "R004");

        PayResponse first = payService.pay(request("P006", 1, user.getUserId(), merchant.getMerchantId(), 10000));
        PayResponse second = payService.pay(request("P006", 1, user.getUserId(), merchant.getMerchantId(), 10000));

        assertEquals(first.getVoucherId(), second.getVoucherId());
        assertEquals(first.getFeeAmount(), second.getFeeAmount());
        assertEquals(1, count("pay_order"));
        // 充值 1 张 + 支付 1 张
        assertEquals(2, count("voucher"));
        assertEquals(10000, availableBalance(user.getAccountNo()));
        assertEquals(9940, availableBalance(merchant.getPendingAccountNo()));
    }

    @Test
    @DisplayName("幂等记录处理中：返回业务失败，不重复入账")
    void pay_processing_rejected() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        recharge(user.getUserId(), 20000, "R005");
        jdbcTemplate.update(
                "INSERT INTO idempotent_record (biz_type, biz_no, status) VALUES (?, ?, ?)",
                BizType.PAY.getCode(), "P007", 1);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payService.pay(request("P007", 1, user.getUserId(), merchant.getMerchantId(), 10000)));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals(0, count("pay_order"));
        assertEquals(20000, availableBalance(user.getAccountNo()));
    }

    @Test
    @DisplayName("参数校验：支付方式非法、单号为空、金额非正、用户/商户为空")
    void pay_invalidArguments_rejected() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");

        assertBadRequest(() -> payService.pay(request("P008", 99, user.getUserId(), merchant.getMerchantId(), 100)));
        assertBadRequest(() -> payService.pay(request("", 1, user.getUserId(), merchant.getMerchantId(), 100)));
        assertBadRequest(() -> payService.pay(request(null, 1, user.getUserId(), merchant.getMerchantId(), 100)));
        assertBadRequest(() -> payService.pay(request("P009", 1, user.getUserId(), merchant.getMerchantId(), 0)));
        assertBadRequest(() -> payService.pay(request("P010", 1, user.getUserId(), merchant.getMerchantId(), -1)));
        assertBadRequest(() -> payService.pay(request("P011", 1, null, merchant.getMerchantId(), 100)));
        assertBadRequest(() -> payService.pay(request("P012", 1, user.getUserId(), null, 100)));
        assertEquals(0, count("voucher"));
    }

    @Test
    @DisplayName("用户余额账户或商户待结算账户不存在：返回参数错误")
    void pay_accountNotFound() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");

        BusinessException ex1 = assertThrows(BusinessException.class,
                () -> payService.pay(request("P013", 2, 999999L, merchant.getMerchantId(), 100)));
        assertEquals(ErrorCode.BAD_REQUEST, ex1.getErrorCode());
        assertEquals("用户余额账户不存在", ex1.getMessage());

        BusinessException ex2 = assertThrows(BusinessException.class,
                () -> payService.pay(request("P014", 2, user.getUserId(), 999999L, 100)));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());
        assertEquals("商户待结算账户不存在", ex2.getMessage());
        assertEquals(0, count("voucher"));
    }

    @Test
    @DisplayName("找不到任何生效的手续费规则：返回业务失败")
    void pay_feeRuleMissing() {
        RegisterResponse user = registerUser("张三");
        MerchantRegisterResponse merchant = registerMerchant("商户A");
        jdbcTemplate.update("UPDATE fee_rule SET status = 0");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payService.pay(request("P015", 2, user.getUserId(), merchant.getMerchantId(), 100)));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("未找到配置好的手续费规则", ex.getMessage());
        assertEquals(0, count("voucher"));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BusinessException ex = assertThrows(BusinessException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }
}
