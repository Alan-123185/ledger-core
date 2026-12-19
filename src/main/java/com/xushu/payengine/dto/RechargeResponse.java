package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 充值响应
 */
@Getter
@Setter
public class RechargeResponse {
    private String rechargeNo;
    private Long voucherId;

    public RechargeResponse() {
    }

    public RechargeResponse(String rechargeNo, Long voucherId) {
        this.rechargeNo = rechargeNo;
        this.voucherId = voucherId;
    }
}
