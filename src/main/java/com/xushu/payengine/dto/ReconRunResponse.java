package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 执行对账响应
 */
@Getter
@Setter
public class ReconRunResponse {
    private LocalDate reconDate;
    private Integer diffCount;
}
