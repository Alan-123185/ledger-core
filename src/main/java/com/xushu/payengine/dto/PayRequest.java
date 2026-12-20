package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 消费支付请求
 */
@Getter
@Setter
public class PayRequest {
    private String payNo;
    private Long userId;
    private Long merchantId;
    private Long amount;
    private Integer payMode;
}
