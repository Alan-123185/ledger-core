package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 余额查询响应
 */
@Getter
@Setter
public class BalanceResponse {
    private String accountNo;
    private Long availableBalance;
    private Long frozenBalance;

    public BalanceResponse() {
    }

    public BalanceResponse(String accountNo, Long availableBalance, Long frozenBalance) {
        this.accountNo = accountNo;
        this.availableBalance = availableBalance;
        this.frozenBalance = frozenBalance;
    }
}
