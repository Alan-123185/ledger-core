package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 流水查询单条记录
 */
@Getter
@Setter
public class EntryQueryResponse {
    private Long entryId;
    private String voucherNo;
    private Integer direction;
    private Long amount;
    private LocalDateTime createdAt;

    public EntryQueryResponse() {
    }

    public EntryQueryResponse(Long entryId, String voucherNo, Integer direction, Long amount, LocalDateTime createdAt) {
        this.entryId = entryId;
        this.voucherNo = voucherNo;
        this.direction = direction;
        this.amount = amount;
        this.createdAt = createdAt;
    }
}
