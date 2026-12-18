package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 账户
 */
@Getter
@Setter
@TableName("account")
public class Account {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String accountNo;
    private Integer ownerType;
    private Long ownerId;
    private Integer accountType;
    private Integer direction;
    private String currency;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
