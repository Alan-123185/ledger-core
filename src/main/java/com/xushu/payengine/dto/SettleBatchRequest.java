package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 创建结算批次请求
 */
@Getter
@Setter
public class SettleBatchRequest {
    private LocalDate settleDate;
}
