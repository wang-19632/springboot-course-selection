package com.example.booking.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CourseStudentVO {
    private Long studentId;
    private String username;
    private String realName;
//    选课时间，对应 enrollment.created_at
    private LocalDateTime selectedAt;
}

