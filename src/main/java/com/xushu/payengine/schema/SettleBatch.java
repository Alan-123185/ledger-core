package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 结算批次
 */
@Getter
@Setter
@TableName("settle_batch")
public class SettleBatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private LocalDate settleDate;
    private Integer status;
    private Integer totalCount;
    private Long totalAmount;
    private LocalDateTime finishedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
