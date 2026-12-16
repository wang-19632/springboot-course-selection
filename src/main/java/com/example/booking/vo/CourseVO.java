package com.example.booking.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
public class CourseVO {

    private Long id;
    private String code;
    private String name;
    private BigDecimal credit;
    private Integer capacity;
    private Integer enrolled;
    private String status;
    private String semester;
    private Integer dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private String location;
    private LocalDateTime createdAt;

    private Long teacherId;
    private  String teacherName;

    private Integer remaining;


}
