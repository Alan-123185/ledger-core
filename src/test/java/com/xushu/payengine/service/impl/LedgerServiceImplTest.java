package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.BizType;
import com.xushu.payengine.common.Direction;
import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.EntryParam;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.schema.Voucher;
import com.xushu.payengine.service.LedgerService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("账本内核 LedgerService.post")
class LedgerServiceImplTest extends IntegrationTestSupport {

    @Autowired
    private LedgerService ledgerService;

    private Long userAccountId() {
        RegisterResponse user = registerUser("张三");
        return accountId(user.getAccountNo());
    }

    @Test
    @DisplayName("正常记账：生成凭证和分录，余额按账户方向增减")
    void post_success() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");

        Voucher voucher = ledgerService.post(BizType.RECHARGE.getCode(), "R001", List.of(
                entryParam(reserveId, Direction.DEBIT, 1000),
                entryParam(userAccountId, Direction.CREDIT, 1000)));

        assertEquals("R001", voucher.getBizNo());
        assertEquals(BizType.RECHARGE.getCode(), voucher.getBizType());
        assertEquals(1, voucher.getStatus());
        assertTrue(voucher.getVoucherNo().startsWith("V"));

        assertEquals(1, count("voucher"));
        assertEquals(2, count("entry"));
        // 备付金账户方向为借(1)，借方分录同向，余额增加
        assertEquals(1000, availableBalance("A_RESERVE"));
        // 用户余额账户方向为贷(2)，贷方分录同向，余额增加
        assertEquals(1000, jdbcTemplate.queryForObject(
                "SELECT available_balance FROM account_balance WHERE account_id = ?", Long.class, userAccountId));

        List<Map<String, Object>> entries = jdbcTemplate.queryForList(
                "SELECT account_id, direction, amount FROM entry WHERE voucher_id = ? ORDER BY id", voucher.getId());
        assertEquals(2, entries.size());
        assertEquals(reserveId, ((Number) entries.get(0).get("account_id")).longValue());
        assertEquals(Direction.DEBIT.getCode(), ((Number) entries.get(0).get("direction")).intValue());
        assertEquals(1000L, ((Number) entries.get(0).get("amount")).longValue());
        assertEquals(userAccountId, ((Number) entries.get(1).get("account_id")).longValue());
        assertEquals(Direction.CREDIT.getCode(), ((Number) entries.get(1).get("direction")).intValue());
        assertEquals(1000L, ((Number) entries.get(1).get("amount")).longValue());
    }

    @Test
    @DisplayName("借贷合计不相等：拒绝记账，不产生凭证")
    void post_unbalanced_rejected() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");

        BusinessException ex = assertThrows(BusinessException.class, () -> ledgerService.post(
                BizType.RECHARGE.getCode(), "R002", List.of(
                        entryParam(reserveId, Direction.DEBIT, 1000),
                        entryParam(userAccountId, Direction.CREDIT, 900))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("借方合计与贷方合计不相等", ex.getMessage());
        assertEquals(0, count("voucher"));
        assertEquals(0, count("entry"));
        assertEquals(0, availableBalance("A_RESERVE"));
    }

    @Test
    @DisplayName("余额不足：抛出业务异常，事务回滚，不留下凭证和分录")
    void post_insufficientBalance_rollback() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");

        // 用户余额账户方向为贷，借方分录会扣减余额，此时余额为 0
        BusinessException ex = assertThrows(BusinessException.class, () -> ledgerService.post(
                BizType.PAY.getCode(), "P001", List.of(
                        entryParam(userAccountId, Direction.DEBIT, 500),
                        entryParam(reserveId, Direction.CREDIT, 500))));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("账户余额不足", ex.getMessage());
        assertEquals(0, count("voucher"));
        assertEquals(0, count("entry"));
        assertEquals(0, availableBalance("A_RESERVE"));
    }

    @Test
    @DisplayName("同一业务单号重复记账：拒绝且不重复扣款")
    void post_duplicateBizNo_rejected() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");
        List<EntryParam> entries = List.of(
                entryParam(reserveId, Direction.DEBIT, 1000),
                entryParam(userAccountId, Direction.CREDIT, 1000));
        ledgerService.post(BizType.RECHARGE.getCode(), "R003", entries);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> ledgerService.post(BizType.RECHARGE.getCode(), "R003", entries));

        assertEquals(ErrorCode.BUSINESS_ERROR, ex.getErrorCode());
        assertEquals("该业务已记账,不能重复记账", ex.getMessage());
        assertEquals(1, count("voucher"));
        assertEquals(2, count("entry"));
        assertEquals(1000, availableBalance("A_RESERVE"));
    }

    @Test
    @DisplayName("入口参数校验：空业务类型/单号、非法业务类型、分录不足两条")
    void post_invalidArguments_rejected() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");
        List<EntryParam> entries = List.of(
                entryParam(reserveId, Direction.DEBIT, 1000),
                entryParam(userAccountId, Direction.CREDIT, 1000));

        assertBadRequest(() -> ledgerService.post(null, "R004", entries));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), null, entries));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "", entries));
        assertBadRequest(() -> ledgerService.post(99, "R005", entries));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R006", null));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R007",
                List.of(entryParam(reserveId, Direction.DEBIT, 1000))));
        assertEquals(0, count("voucher"));
    }

    @Test
    @DisplayName("分录参数校验：账户为空/不存在、方向非法、金额非正")
    void post_invalidEntries_rejected() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");

        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R008", List.of(
                entryParam(null, Direction.DEBIT, 1000),
                entryParam(userAccountId, Direction.CREDIT, 1000))));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R009", List.of(
                entryParam(999999L, Direction.DEBIT, 1000),
                entryParam(userAccountId, Direction.CREDIT, 1000))));
        EntryParam nullDirection = new EntryParam();
        nullDirection.setAccountId(reserveId);
        nullDirection.setAmount(1000L);
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R010", List.of(
                nullDirection,
                entryParam(userAccountId, Direction.CREDIT, 1000))));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R011", List.of(
                entryParam(reserveId, Direction.DEBIT, 0),
                entryParam(userAccountId, Direction.CREDIT, 0))));
        assertBadRequest(() -> ledgerService.post(BizType.RECHARGE.getCode(), "R012", List.of(
                entryParam(reserveId, Direction.DEBIT, -1),
                entryParam(userAccountId, Direction.CREDIT, -1))));
        assertEquals(0, count("voucher"));
    }

    @Test
    @DisplayName("账户状态异常：不可记账")
    void post_inactiveAccount_rejected() {
        Long userAccountId = userAccountId();
        Long reserveId = accountId("A_RESERVE");
        jdbcTemplate.update("UPDATE account SET status = 0 WHERE id = ?", userAccountId);

        BusinessException ex = assertThrows(BusinessException.class, () -> ledgerService.post(
                BizType.RECHARGE.getCode(), "R013", List.of(
                        entryParam(reserveId, Direction.DEBIT, 1000),
                        entryParam(userAccountId, Direction.CREDIT, 1000))));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertEquals("账户状态异常,不可记账", ex.getMessage());
        assertEquals(0, count("voucher"));
    }

    private void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        BusinessException ex = assertThrows(BusinessException.class, executable);
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }
}
