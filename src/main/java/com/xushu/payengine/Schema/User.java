package com.xushu.payengine.schema;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * 用户
 */
@Getter
@Setter
@TableName("user")
public class User {
    private String id;
    private String userNo;
    private String userName;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
