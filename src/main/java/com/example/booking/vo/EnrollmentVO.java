package com.example.booking.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EnrollmentVO {

    private Long enrollmentId;
    private Long courseId;
    private String code;
    private String name;
    private String teacherName;
    private BigDecimal credit;
    private Integer dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private String location;
    private String status;

    /** 以下三个字段只在管理员全量查询时有值 */
    private Long studentId;
    private String username;
    private String realName;
    private LocalDateTime createdAt;

}
