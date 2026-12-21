package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 结算批次详情响应
 */
@Getter
@Setter
public class SettleBatchDetailResponse {
    private String batchNo;
    private Integer status;
    private List<SettleOrderResponse> orders;
}
