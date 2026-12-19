package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 记账分录参数
 */
@Getter
@Setter
public class EntryParam {
    private Long accountId;
    private Integer direction;
    private Long amount;
    private String currency;
}
