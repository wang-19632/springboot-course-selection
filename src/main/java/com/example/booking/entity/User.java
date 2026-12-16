package com.example.booking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@TableName("user")
public class User {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String username;

    /** BCrypt 密文，任何日志和响应里都不要输出 */
    private String password;

    /** STUDENT / TEACHER / ADMIN */
    private String role;

    @TableField("real_name")
    private String realName;

    /** 1 正常 0 禁用 */
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
