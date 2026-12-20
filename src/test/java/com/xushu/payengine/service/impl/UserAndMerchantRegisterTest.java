package com.xushu.payengine.service.impl;

import com.xushu.payengine.common.ErrorCode;
import com.xushu.payengine.dto.MerchantRegisterRequest;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.dto.RegisterRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.exception.BusinessException;
import com.xushu.payengine.service.MerchantService;
import com.xushu.payengine.service.UserService;
import com.xushu.payengine.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("用户与商户注册")
class UserAndMerchantRegisterTest extends IntegrationTestSupport {

    @Autowired
    private UserService userService;

    @Autowired
    private MerchantService merchantService;

    @Test
    @DisplayName("用户注册成功：创建用户、余额账户和余额记录")
    void registerUser_success() {
        RegisterRequest request = new RegisterRequest();
        request.setUserName("  张三  ");

        RegisterResponse response = userService.register(request);

        assertTrue(response.getUserNo().startsWith("U"));
        assertTrue(response.getAccountNo().startsWith("A"));
        assertEquals("张三", jdbcTemplate.queryForObject(
                "SELECT user_name FROM user WHERE id = ?", String.class, response.getUserId()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT owner_type FROM account WHERE account_no = ?", Integer.class, response.getAccountNo()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT account_type FROM account WHERE account_no = ?", Integer.class, response.getAccountNo()));
        assertEquals(0, availableBalance(response.getAccountNo()));
    }

    @Test
    @DisplayName("用户注册参数校验：用户名不能为空或超长")
    void registerUser_invalidName() {
        RegisterRequest empty = new RegisterRequest();
        empty.setUserName("   ");
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BusinessException.class, () -> userService.register(empty)).getErrorCode());

        RegisterRequest nullName = new RegisterRequest();
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BusinessException.class, () -> userService.register(nullName)).getErrorCode());

        RegisterRequest tooLong = new RegisterRequest();
        tooLong.setUserName("a".repeat(65));
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BusinessException.class, () -> userService.register(tooLong)).getErrorCode());
        assertEquals(0, count("user"));
    }

    @Test
    @DisplayName("商户注册成功：创建商户、可用账户和待结算账户")
    void registerMerchant_success() {
        MerchantRegisterRequest request = new MerchantRegisterRequest();
        request.setMerchantName(" 商户A ");

        MerchantRegisterResponse response = merchantService.register(request);

        assertTrue(response.getMerchantNo().startsWith("M"));
        assertEquals("商户A", jdbcTemplate.queryForObject(
                "SELECT merchant_name FROM merchant WHERE id = ?", String.class, response.getMerchantId()));
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT account_type FROM account WHERE account_no = ?", Integer.class, response.getAvailableAccountNo()));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT account_type FROM account WHERE account_no = ?", Integer.class, response.getPendingAccountNo()));
        assertEquals(0, availableBalance(response.getAvailableAccountNo()));
        assertEquals(0, availableBalance(response.getPendingAccountNo()));
    }

    @Test
    @DisplayName("商户注册参数校验：名称不能为空或超长")
    void registerMerchant_invalidName() {
        MerchantRegisterRequest empty = new MerchantRegisterRequest();
        empty.setMerchantName("");
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BusinessException.class, () -> merchantService.register(empty)).getErrorCode());

        MerchantRegisterRequest tooLong = new MerchantRegisterRequest();
        tooLong.setMerchantName("a".repeat(65));
        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(BusinessException.class, () -> merchantService.register(tooLong)).getErrorCode());
        assertEquals(0, count("merchant"));
    }
}
