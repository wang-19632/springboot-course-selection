package com.example.booking.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserVO {
    private Long id;
    /** 属性名必须与 User.username 一致，BeanUtils.copyProperties 才复制得过来 */
    private String username;
    private String realName;
    private String role;
    /** 与 User.status 同为 Integer，String 会被 BeanUtils 静默跳过 */
    private Integer status;
    private LocalDateTime createdAt;
}
