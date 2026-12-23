package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 对账差异响应
 */
@Getter
@Setter
public class ReconDiffResponse {
    private Integer diffType;
    private String bizNo;
    private Long diffAmount;
    private String description;
    private Integer status;
}
