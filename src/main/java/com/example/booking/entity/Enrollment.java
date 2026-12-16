package com.example.booking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@TableName("enrollment")
@AllArgsConstructor
@NoArgsConstructor
public class Enrollment {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("student_id")
    private Long studentId;

    @TableField("course_id")
    private Long courseId;

    /** SELECTED 已选 / DROPPED 已退；退课改状态，不删记录 */
    private String status;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("dropped_at")
    private LocalDateTime droppedAt;
}
