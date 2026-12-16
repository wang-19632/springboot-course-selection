package com.example.booking.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 用于CourseController接受前端传过来的请求
 * changeStatus里面代替targetstatus
 */
@Data
public class CourseStatusDTO {
    @NotBlank(message = "目标状态不能为空")
    String status;
}
