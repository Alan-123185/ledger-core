package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 结算明细响应
 */
@Getter
@Setter
public class SettleOrderResponse {
    private Long merchantId;
    private Long amount;
    private Integer status;
    private Long voucherId;
}
