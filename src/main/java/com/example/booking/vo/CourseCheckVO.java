package com.example.booking.vo;

import lombok.Data;

@Data
public class CourseCheckVO {
    private Long id;
    private String code;
    private String name;
//    数据库里记录的已选人数
    private Integer enrolled;
//    enrollment 表里实际 SELECTED 的行数
    private Integer actual;
}
