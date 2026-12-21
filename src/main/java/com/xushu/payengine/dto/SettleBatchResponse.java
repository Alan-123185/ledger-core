package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 结算批次响应
 */
@Getter
@Setter
public class SettleBatchResponse {
    private String batchNo;
    private LocalDate settleDate;
    private Integer status;
    private Integer totalCount;
    private Long totalAmount;
}
