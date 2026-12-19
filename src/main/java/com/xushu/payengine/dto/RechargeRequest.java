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
    private String rechargeNo;   //让调用端传入雪花id 然后给幂等记录更新从而保持幂等
}
