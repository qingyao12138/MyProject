package org.example.demo.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.demo.entity.OperationLog;

public interface OperationLogService {

    /**
     * 分页查询审计日志。
     *
     * @param module   模块筛选（AUTH/KNOWLEDGE/USER），空则不限
     * @param username 用户名模糊匹配，空则不限
     * @param result   1 成功 / 0 失败，null 则不限
     * @param start    起始日期 yyyy-MM-dd（含当天），空则不限
     * @param end      结束日期 yyyy-MM-dd（含当天），空则不限
     */
    Page<OperationLog> page(long page, long size, String module, String username,
                            Integer result, String start, String end);
}
