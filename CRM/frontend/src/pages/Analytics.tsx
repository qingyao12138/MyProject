/** 仪表盘（04 §2.10，P4）：指标卡 + 来源柱状 + 等级环 + 月度折线 + 活跃TOP。
 *
 * 图表规范（dataviz）：名义类目单色柱、有序档位序数梯度、单系列折线；
 * 直接标注+数据表孪生；网格发丝线、细标记、圆角数据端。
 */

import { useEffect, useRef, useState } from "react";
import { Card, Col, message, Row, Table, Typography } from "antd";
import * as echarts from "echarts";
import { client, errMsg } from "../api/client";

// 单系列配色跟随全站主色（墨青），与 styles.css --accent 一致
const SERIES_1 = "#B4551F";
const INK_MUTED = "#898781";
const GRID = "#e1e0d9";

interface Stats {
  customer_total: number;
  customers_this_month: number;
  month_sales: number;
  source_dist: { value: string; count: number }[];
  monthly_amount: { month: string; amount: number }[];
  active_top: { customer_id: number; name: string; activity_count: number; total_amount: number }[];
}

function useChart(option: echarts.EChartsOption | null) {
  const ref = useRef<HTMLDivElement>(null);
  const chartRef = useRef<echarts.ECharts>();
  // 黑盒 NEW-03：容器晚于数据挂载时，初始化与 setOption 必须在同一 effect 中
  // （旧写法 [] 只在首帧跑一次，div 未挂载 → init 跳过 → 图表永久空白）
  useEffect(() => {
    if (!ref.current) return;
    if (!chartRef.current) {
      chartRef.current = echarts.init(ref.current);
    }
    if (option) chartRef.current.setOption(option);
    const onResize = () => chartRef.current?.resize();
    window.addEventListener("resize", onResize);
    return () => window.removeEventListener("resize", onResize);
  }, [option]);
  useEffect(() => () => chartRef.current?.dispose(), []);
  return ref;
}

const axisCommon = {
  axisLine: { lineStyle: { color: GRID } },
  axisTick: { show: false },
  axisLabel: { color: INK_MUTED, fontSize: 11 },
};

export default function Analytics() {
  const [stats, setStats] = useState<Stats | null>(null);

  useEffect(() => {
    client
      .get<Stats>("/dashboard/stats")
      .then((r) => setStats(r.data))
      .catch((e) => message.error(errMsg(e)));
  }, []);

  const sourceOption: echarts.EChartsOption | null = stats && {
    // 柱顶已经标了数值，悬停提示是重复信息，整块关掉（顺带去掉那圈背景灰带）
    tooltip: { show: false },
    grid: { left: 8, right: 16, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: "category",
      data: stats.source_dist.map((s) => s.value),
      ...axisCommon,
    },
    yAxis: { type: "value", ...axisCommon, splitLine: { lineStyle: { color: GRID, width: 1 } } },
    series: [
      {
        type: "bar",
        data: stats.source_dist.map((s) => s.count),
        itemStyle: { color: SERIES_1, borderRadius: [4, 4, 0, 0] },
        barWidth: 24,
        emphasis: { disabled: true },
        label: { show: true, position: "top", color: "#52514e", fontSize: 11 },
      },
    ],
  };


  const monthlyOption: echarts.EChartsOption | null = stats && {
    tooltip: { trigger: "axis", axisPointer: { type: "none" } },
    grid: { left: 8, right: 24, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: "category",
      data: stats.monthly_amount.map((m) => m.month),
      ...axisCommon,
      boundaryGap: false,
    },
    yAxis: {
      type: "value",
      ...axisCommon,
      splitLine: { lineStyle: { color: GRID, width: 1 } },
      axisLabel: { color: INK_MUTED, fontSize: 11, formatter: (v: number) => `${(v / 10000).toFixed(1)}万` },
    },
    series: [
      {
        name: "销售金额（折后）",
        type: "line",
        data: stats.monthly_amount.map((m) => m.amount),
        smooth: false,
        symbol: "circle",
        symbolSize: 8,
        lineStyle: { color: SERIES_1, width: 2 },
        itemStyle: { color: SERIES_1 },
        areaStyle: { color: SERIES_1, opacity: 0.08 },
        emphasis: { disabled: true },
      },
    ],
  };

  const sourceRef = useChart(sourceOption);
  const monthlyRef = useChart(monthlyOption);

  if (!stats) return <div className="page">加载中…</div>;

  return (
    <div className="page">
      <Typography.Title level={4}>仪表盘</Typography.Title>

      {/* KPI 行：单值用统计瓦片，不用图 */}
      <Row gutter={[16, 16]}>
        <Col xs={24} sm={8}>
          <Card>
            <div className="stat-label">客户总数</div>
            <div className="stat-value">{stats.customer_total.toLocaleString()}</div>
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card>
            <div className="stat-label">本月新增客户</div>
            <div className="stat-value">{stats.customers_this_month.toLocaleString()}</div>
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card>
            <div className="stat-label">本月销售额（折后）</div>
            <div className="stat-value">¥{stats.month_sales.toLocaleString()}</div>
          </Card>
        </Col>
      </Row>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} lg={12}>
          <Card title="客户来源分布">
            <div ref={sourceRef} style={{ height: 280 }} />
          </Card>
        </Col>
        <Col xs={24} lg={12}>
          <Card title="月度销售金额（折后）">
            <div ref={monthlyRef} style={{ height: 280 }} />
          </Card>
        </Col>
        <Col xs={24}>
          <Card title="活跃客户 TOP（近 30 天跟进）">
            <Table
              rowKey="customer_id"
              size="small"
              pagination={false}
              dataSource={stats.active_top}
          scroll={{ x: 900 }}
              columns={[
                { title: "客户", dataIndex: "name" },
                { title: "跟进次数", dataIndex: "activity_count" },
                {
                  title: "累计成交额",
                  dataIndex: "total_amount",
                  render: (v: number) => `¥${(v || 0).toLocaleString()}`,
                },
              ]}
            />
          </Card>
        </Col>
      </Row>

      {/* 数据表孪生（可访问性：图表值均有表格等价物） */}
      <Card title="数据表（图表等价视图）" style={{ marginTop: 16 }}>
        <Table
          size="small"
          pagination={false}
          rowKey="value"
          dataSource={stats.source_dist}
          scroll={{ x: 900 }}
          columns={[
            { title: "来源", dataIndex: "value" },
            { title: "客户数", dataIndex: "count" },
          ]}
          style={{ marginBottom: 16 }}
        />
        <Table
          size="small"
          pagination={false}
          rowKey="month"
          dataSource={stats.monthly_amount}
          scroll={{ x: 900 }}
          columns={[
            { title: "月份", dataIndex: "month" },
            {
              title: "销售金额（折后）",
              dataIndex: "amount",
              render: (v: number) => `¥${v.toLocaleString()}`,
            },
          ]}
        />
      </Card>
    </div>
  );
}

