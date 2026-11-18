package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.demo.entity.OperationLog;
import org.example.demo.mapper.OperationLogMapper;
import org.example.demo.service.OperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements OperationLogService {

    private final OperationLogMapper operationLogMapper;

    @Override
    public Page<OperationLog> page(long page, long size, String module, String username,
                                   Integer result, String start, String end) {
        // 上限 100：日志表会持续增长，一次拉太多既慢又没人看得完
        Page<OperationLog> p = new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size)));

        LambdaQueryWrapper<OperationLog> q = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(module)) {
            q.eq(OperationLog::getModule, module.trim());
        }
        if (StringUtils.hasText(username)) {
            q.like(OperationLog::getUsername, username.trim());
        }
        if (result != null) {
            q.eq(OperationLog::getResult, result);
        }
        // 结束日期用「次日 0 点小于」而不是「当天 23:59:59 小于等于」，
        // 后者会漏掉 23:59:59.5 这类带毫秒的记录
        if (StringUtils.hasText(start)) {
            q.ge(OperationLog::getCreateTime, parseDate(start).atStartOfDay());
        }
        if (StringUtils.hasText(end)) {
            q.lt(OperationLog::getCreateTime, parseDate(end).plusDays(1).atStartOfDay());
        }
        q.orderByDesc(OperationLog::getCreateTime).orderByDesc(OperationLog::getId);
        return operationLogMapper.selectPage(p, q);
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd：" + text);
        }
    }
}
