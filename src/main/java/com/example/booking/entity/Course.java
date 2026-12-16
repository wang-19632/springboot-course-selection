package com.example.booking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@TableName("course")
public class Course {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 课程编号，与学期共同唯一 */
    private String code;

    private String name;

    @TableField("teacher_id")
    private Long teacherId;

    private BigDecimal credit;

    /** 容量上限 */
    private Integer capacity;

    /** 已选人数，只能通过条件更新维护，不要直接 set */
    private Integer enrolled;

    /** DRAFT 草稿 / PUBLISHED 已发布 / CLOSED 已下架 */
    private String status;

    private String semester;

    /** 1-7 表示周一到周日 */
    @TableField("day_of_week")
    private Integer dayOfWeek;

    @TableField("start_time")
    private LocalTime startTime;

    @TableField("end_time")
    private LocalTime endTime;

    private String location;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
