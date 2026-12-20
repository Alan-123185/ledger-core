package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RechargeResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.service.RechargeService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("充值 RechargeService.recharge")
class RechargeServiceImplTest extends IntegrationTestSupport {

    @Autowired
    private RechargeService rechargeService;

    private RechargeRequest request(Long userId, Long amount, String rechargeNo) {
        RechargeRequest request = new RechargeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setRechargeNo(rechargeNo);
        return request;
    }

    @Test
    @DisplayName("充值成功：生成凭证，备付金增加、用户余额增加，订单和幂等记录置为成功")
    void recharge_success() {
        RegisterResponse user = registerUser("张三");

        RechargeResponse response = rechargeService.recharge(request(user.getUserId(), 5000L, "R001"));

        assertEquals("R001", response.getRechargeNo());
        assertNotNull(response.getVoucherId());
        assertEquals(5000, availableBalance("A_RESERVE"));
        assertEquals(5000, availableBalance(user.getAccountNo()));

        Map<String, Object> order = jdbcTemplate.queryForMap(
                "SELECT status, voucher_id, account_id, amount FROM recharge_order WHERE recharge_no = ?", "R001");
        assertEquals(2, ((Number) order.get("status")).intValue());
        assertEquals(response.getVoucherId(), ((Number) order.get("voucher_id")).longValue());
        assertEquals(5000L, ((Number) order.get("amount")).longValue());

        Map<String, Object> record = jdbcTemplate.queryForMap(
                "SELECT status FROM idempotent_record WHERE biz_type = ? AND biz_no = ?",
                BizType.RECHARGE.getCode(), "R001");
        assertEquals(2, ((Number) record.get("status")).intValue());
        assertEquals(1, count("voucher"));
        assertEquals(2, count("entry"));
    }

    @Test
    @DisplayName("同一充值单号重复提交：幂等返回同一凭证，不重复入账")
    void recharge_idempotent() {
        RegisterResponse user = registerUser("张三");
        RechargeResponse first = rechargeService.recharge(request(user.getUserId(), 5000L, "R002"));
        RechargeResponse second = rechargeService.recharge(request(user.getUserId(), 5000L, "R002"));

        assertEquals(first.getVoucherId(), second.getVoucherId());
        assertEquals(1, count("voucher"));
        assertEquals(2, count("entry"));
        assertEquals(5000, availableBalance("A_RESERVE"));
        assertEquals(5000, availableBalance(user.getAccountNo()));
    }

    @Test
    @DisplayName("幂等记录处理中：返回业务失败，不重复入账")
    void recharge_processing_rejected() {
        RegisterResponse user = registerUser("张三");
        jdbcTemplate.update(
                "INSERT INTO idempotent_record (biz_type, biz_no, status) VALUES (?, ?, ?)",
                BizType.RECHARGE.getCode(), "R003", 1);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> rechargeService.recharge(request(user.getUserId(), 5000L, "R003")));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals(0, count("voucher"));
        assertEquals(0, availableBalance("A_RESERVE"));
    }

    @Test
    @DisplayName("参数校验：用户ID为空、单号为空、金额非正")
    void recharge_invalidArguments_rejected() {
        RegisterResponse user = registerUser("张三");

        assertBadRequest(() -> rechargeService.recharge(request(null, 5000L, "R004")));
        assertBadRequest(() -> rechargeService.recharge(request(user.getUserId(), 5000L, null)));
        assertBadRequest(() -> rechargeService.recharge(request(user.getUserId(), 5000L, "")));
        assertBadRequest(() -> rechargeService.recharge(request(user.getUserId(), 0L, "R005")));
        assertBadRequest(() -> rechargeService.recharge(request(user.getUserId(), -1L, "R006")));
        assertBadRequest(() -> rechargeService.recharge(request(user.getUserId(), null, "R007")));
        assertEquals(0, count("voucher"));
    }

    @Test
    @DisplayName("用户余额账户不存在：返回参数错误")
    void recharge_userAccountNotFound() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> rechargeService.recharge(request(999999L, 5000L, "R008")));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("用户余额账户不存在", ex.getMessage());
        assertEquals(0, count("voucher"));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BusinessException ex = assertThrows(BusinessException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }
}
