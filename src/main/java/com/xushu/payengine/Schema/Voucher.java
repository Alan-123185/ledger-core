package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 凭证
 */
@Getter
@Setter
@TableName("voucher")
public class Voucher {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String voucherNo;
    private Integer bizType;
    private String bizNo;
    private Integer status;
    private LocalDateTime voucherTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
