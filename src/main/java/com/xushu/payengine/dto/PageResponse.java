package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 分页响应
 */
@Getter
@Setter
public class PageResponse<T> {
    private Long total;
    private List<T> records;

    public PageResponse() {
    }

    public PageResponse(Long total, List<T> records) {
        this.total = total;
        this.records = records;
    }
}
