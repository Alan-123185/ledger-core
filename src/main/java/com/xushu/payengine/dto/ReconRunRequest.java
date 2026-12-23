package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * 执行对账请求
 */
@Getter
@Setter
public class ReconRunRequest {
    private LocalDate reconDate;
}
