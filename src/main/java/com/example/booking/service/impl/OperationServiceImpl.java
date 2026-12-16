package com.example.booking.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.booking.common.PageResult;
import com.example.booking.entity.OperationLog;
import com.example.booking.mapper.OperationLogMapper;
import com.example.booking.service.OperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class OperationServiceImpl implements OperationLogService {

    @Autowired
    private OperationLogMapper operationLogMapper;

    /**
     * 写 条审计记录，内部try-catch，失败只打 warn
     *
     * @param record
     */
    @Override
    public void record(OperationLog record) {
        try {
            operationLogMapper.insert(record);
        } catch (Exception e) {
            log.warn("写审计日志失败 action={}", record.getAction(), e);
        }


    }

    /**
     * 管理员查审计日志，可按动作筛选
     *
     * @param page
     * @param size
     * @param action
     * @return
     */
    @Override
    public PageResult<OperationLog> page(int page, int size, String action) {
        int current = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);

        LambdaQueryWrapper<OperationLog> qw = new LambdaQueryWrapper<>();
        if (action != null && !action.isBlank()) {
            qw.eq(OperationLog::getAction, action);
        }
        qw.orderByDesc(OperationLog::getId);

        Page<OperationLog> mpPage = new Page<>(current, pageSize);

        operationLogMapper.selectPage(mpPage, qw);
        return PageResult.of(mpPage);
    }
}
