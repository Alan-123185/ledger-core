package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 对账差异
 */
@Getter
@Setter
@TableName("reconciliation_diff")
public class ReconciliationDiff {
    @TableId(type = IdType.AUTO)
    private Long id;
    private LocalDate reconDate;
    private Integer bizType;
    private String bizNo;
    private Integer diffType;
    private Long diffAmount;
    private String description;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
