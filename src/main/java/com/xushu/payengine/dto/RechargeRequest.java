package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 充值请求
 */
@Getter
@Setter
public class RechargeRequest {
    private Long userId;
    private Long amount;
}
