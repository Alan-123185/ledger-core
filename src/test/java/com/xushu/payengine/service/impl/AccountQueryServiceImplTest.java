package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.BalanceResponse;
import com.xushu.payengine.dto.EntryQueryResponse;
import com.xushu.payengine.dto.PageResponse;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.service.AccountQueryService;
import com.xushu.payengine.service.RechargeService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("账户与流水查询 AccountQueryService")
class AccountQueryServiceImplTest extends IntegrationTestSupport {

    @Autowired
    private AccountQueryService accountQueryService;

    @Autowired
    private RechargeService rechargeService;

    private void recharge(Long userId, long amount, String rechargeNo) {
        RechargeRequest request = new RechargeRequest();
        request.setUserId(userId);
        request.setAmount(amount);
        request.setRechargeNo(rechargeNo);
        rechargeService.recharge(request);
    }

    @Test
    @DisplayName("查询余额：返回账户号、可用余额和冻结余额")
    void getBalance_success() {
        RegisterResponse user = registerUser("张三");
        recharge(user.getUserId(), 5000, "R001");

        BalanceResponse response = accountQueryService.getBalance(user.getAccountNo());

        assertEquals(user.getAccountNo(), response.getAccountNo());
        assertEquals(5000L, response.getAvailableBalance());
        assertEquals(0L, response.getFrozenBalance());
    }

    @Test
    @DisplayName("查询余额：账户号为空或账户不存在时返回参数错误")
    void getBalance_invalidAccount() {
        BusinessException ex1 = assertThrows(BusinessException.class,
                () -> accountQueryService.getBalance(null));
        assertEquals(ErrorCode.BAD_REQUEST, ex1.getErrorCode());

        BusinessException ex2 = assertThrows(BusinessException.class,
                () -> accountQueryService.getBalance("  "));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());

        BusinessException ex3 = assertThrows(BusinessException.class,
                () -> accountQueryService.getBalance("A_NOT_EXIST"));
        assertEquals(ErrorCode.BAD_REQUEST, ex3.getErrorCode());
        assertEquals("账户不存在", ex3.getMessage());
    }

    @Test
    @DisplayName("流水分页：按时间倒序返回，总数正确")
    void listEntries_pagination() {
        RegisterResponse user = registerUser("张三");
        recharge(user.getUserId(), 1000, "R001");
        recharge(user.getUserId(), 2000, "R002");
        recharge(user.getUserId(), 3000, "R003");

        PageResponse<EntryQueryResponse> page1 = accountQueryService.listEntries(user.getAccountNo(), 1, 2);
        assertEquals(3L, page1.getTotal());
        assertEquals(2, page1.getRecords().size());

        PageResponse<EntryQueryResponse> page2 = accountQueryService.listEntries(user.getAccountNo(), 2, 2);
        assertEquals(3L, page2.getTotal());
        assertEquals(1, page2.getRecords().size());

        List<EntryQueryResponse> all = new java.util.ArrayList<>(page1.getRecords());
        all.addAll(page2.getRecords());
        // 倒序：最近一笔在最前
        assertEquals(3000L, all.get(0).getAmount());
        assertEquals(2000L, all.get(1).getAmount());
        assertEquals(1000L, all.get(2).getAmount());
        for (EntryQueryResponse record : all) {
            assertNotNull(record.getEntryId());
            assertNotNull(record.getVoucherNo());
            assertTrue(record.getVoucherNo().startsWith("V"));
            assertEquals(2, record.getDirection());
            assertNotNull(record.getCreatedAt());
        }
    }

    @Test
    @DisplayName("流水分页：无数据返回空列表，页码和每页条数边界处理")
    void listEntries_edgeCases() {
        RegisterResponse user = registerUser("张三");

        PageResponse<EntryQueryResponse> empty = accountQueryService.listEntries(user.getAccountNo(), 1, 20);
        assertEquals(0L, empty.getTotal());
        assertTrue(empty.getRecords().isEmpty());

        recharge(user.getUserId(), 1000, "R001");
        // page < 1 按第 1 页处理
        PageResponse<EntryQueryResponse> pageZero = accountQueryService.listEntries(user.getAccountNo(), 0, 20);
        assertEquals(1, pageZero.getRecords().size());
        // size < 1 按默认 20 处理
        PageResponse<EntryQueryResponse> sizeZero = accountQueryService.listEntries(user.getAccountNo(), 1, 0);
        assertEquals(1, sizeZero.getRecords().size());
        // size 超上限按 100 处理
        PageResponse<EntryQueryResponse> sizeHuge = accountQueryService.listEntries(user.getAccountNo(), 1, 1000);
        assertEquals(1, sizeHuge.getRecords().size());
        // 超出总页数返回空记录但 total 不变
        PageResponse<EntryQueryResponse> outOfRange = accountQueryService.listEntries(user.getAccountNo(), 5, 20);
        assertEquals(1L, outOfRange.getTotal());
        assertTrue(outOfRange.getRecords().isEmpty());
    }
}
