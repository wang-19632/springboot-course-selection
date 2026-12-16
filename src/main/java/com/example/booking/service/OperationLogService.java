package com.example.booking.service;

import com.example.booking.common.PageResult;
import com.example.booking.entity.OperationLog;

public interface OperationLogService {

    /**
     * 写 条审计记录，内部try-catch，失败只打 warn
     * @param log
     */
    void record(OperationLog record);

    /**
     * 管理员查审计日志，可按动作筛选
     * @param page
     * @param size
     * @param action
     * @return
     */
    PageResult<OperationLog> page(int page, int size, String action);
}
