package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 分录
 */
@Getter
@Setter
@TableName("entry")
public class Entry {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long voucherId;
    private Long accountId;
    private Integer direction;
    private Long amount;
    private String currency;
    private LocalDateTime createdAt;
}
