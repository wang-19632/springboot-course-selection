package com.example.booking.controller;

import com.example.booking.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public Result<String> health() {
        return Result.ok("ok");
    }

    // 验证应用能连上 MySQL。返回 1 说明数据源配置正确。
    @GetMapping("/health/db")
    public Result<Integer> db() {
        return Result.ok(jdbcTemplate.queryForObject("SELECT 1", Integer.class));
    }
}
