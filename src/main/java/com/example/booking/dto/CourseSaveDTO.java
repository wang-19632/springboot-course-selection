package com.example.booking.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 创建和修改共用，是业务要用的
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CourseSaveDTO {

    @NotBlank(message = "课程编号不能为空")
    @Size(max = 30, message = "课程编号最长 30 个字符")
    private String code;

    @NotBlank(message = "课程名称不能为空")
    @Size(max = 100, message = "课程名称最长 100 个字符")
    private String name;

    /** 教师创建时忽略；管理员创建时必填，且必须是 TEACHER 角色 */
    private Long teacherId;

//    高精度十进制数值类 ，属于 java.math 包，是 引用类型（对象） ，不是基本类型
    @NotNull(message = "学分不能为空")
    @DecimalMin(value = "0.5", message = "学分不能小于 0.5")
    @DecimalMax(value = "10.0", message = "学分不能大于 10")
    private BigDecimal credit;

    @NotNull(message = "容量不能为空")
    @Min(value = 1, message = "容量至少为 1")
    @Max(value = 500, message = "容量最多为 500")
    private Integer capacity;

    @NotBlank(message = "学期不能为空")
    private String semester;

    @NotNull(message = "上课星期不能为空")
    @Min(value = 1, message = "上课星期取值为 1-7")
    @Max(value = 7, message = "上课星期取值为 1-7")
    private Integer dayOfWeek;

    @NotNull(message = "开始时间不能为空")
    private LocalTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalTime endTime;

    @Size(max = 100, message = "上课地点最长 100 个字符")
    private String location;
}
