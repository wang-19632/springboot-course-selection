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
@NoArgsConstructor
@AllArgsConstructor
@TableName("system_config")
public class SystemConfig {
//    主键是字符串，不用自增
    @TableId(value = "config_key",type = IdType.INPUT)
    private String configKey;
    @TableField("config_value")
    private String configValue;         //值，统一按字符串存
    private String description;         //说明
    @TableField("updated_at")
    private LocalDateTime updatedAt;    //更新时间
}
