package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 账户余额
 */
@Getter
@Setter
@TableName("account_balance")
public class AccountBalance {
    @TableId("account_id")
    private Long accountId;
    private Long availableBalance;
    private Long frozenBalance;
    private LocalDateTime updatedAt;
}
