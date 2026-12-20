package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 消费支付响应
 */
@Getter
@Setter
public class PayResponse {
    private String payNo;
    private Long feeAmount;
    private Long voucherId;

    public PayResponse() {
    }

    public PayResponse(String payNo, Long feeAmount, Long voucherId) {
        this.payNo = payNo;
        this.feeAmount = feeAmount;
        this.voucherId = voucherId;
    }
}
