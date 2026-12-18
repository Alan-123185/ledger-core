package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 幂等记录
 */
@Getter
@Setter
@TableName("idempotent_record")
public class IdempotentRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer bizType;
    private String bizNo;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
