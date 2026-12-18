package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 手续费规则
 */
@Getter
@Setter
@TableName("fee_rule")
public class FeeRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long merchantId;
    private BigDecimal feeRate;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
