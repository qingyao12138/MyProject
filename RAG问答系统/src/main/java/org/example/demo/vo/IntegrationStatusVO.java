package org.example.demo.vo;

import java.util.List;

/**
 * 「数据库接入」页面所需的全部状态，一次返回，前端 2 秒轮询它。
 *
 * @param enabled     管理员是否已启用（持久化开关）
 * @param running     当前是否有一次接入在跑
 * @param exporter    导出器地址（给页面显示"连的是谁"）
 * @param exporterUp  导出器是否可达
 * @param outputDir   导出器输出目录（可达时才有）
 * @param state       IDLE / RUNNING / SUCCESS / FAILED
 * @param message     一句话说明，失败时是原因
 * @param startedAt   本次开始时间（ISO-8601）
 * @param finishedAt  本次结束时间
 * @param totalTables 本次涉及的表数
 * @param doneTables  已完成（成功 + 失败）的表数
 * @param rows        已导入行数
 * @param chunks      已写入分块数
 * @param tables      每张表的明细
 */
public record IntegrationStatusVO(
        boolean enabled,
        boolean running,
        String exporter,
        boolean exporterUp,
        String outputDir,
        String state,
        String message,
        String startedAt,
        String finishedAt,
        int totalTables,
        int doneTables,
        long rows,
        long chunks,
        List<TableRow> tables) {

    /** 单表进度 */
    public record TableRow(String table, String state, long rows, int chunks, String error) {
    }
}
