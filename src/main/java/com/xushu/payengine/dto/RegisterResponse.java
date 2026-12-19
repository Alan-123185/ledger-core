package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户注册响应
 */
@Getter
@Setter
public class RegisterResponse {
    private Long userId;
    private String userNo;
    private String accountNo;

    public RegisterResponse() {
    }

    public RegisterResponse(Long userId, String userNo, String accountNo) {
        this.userId = userId;
        this.userNo = userNo;
        this.accountNo = accountNo;
    }
}
