package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 结算明细
 */
@Getter
@Setter
@TableName("settle_order")
public class SettleOrder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long merchantId;
    private LocalDate settleDate;
    private Long amount;
    private String currency;
    private Integer status;
    private Long voucherId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
