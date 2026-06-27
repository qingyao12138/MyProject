import pandas as pd
import matplotlib.pyplot as plt
from matplotlib.patches import Circle, Rectangle, Arc
from matplotlib.colors import LogNorm
from sklearn.model_selection import train_test_split
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix

FILE = "data.csv"

REQ = [
    #投篮是否命中        投篮类型               投篮距离            投篮横向坐标   投篮总想坐标
    "shot_made_flag", "combined_shot_type", "shot_distance", "loc_x", "loc_y",
    # 赛季     是否季后赛    投篮区域             节次
    "season", "playoffs", "shot_zone_basic", "period",
    #剩余分钟              #剩余秒
    "minutes_remaining", "seconds_remaining"
]
# 投篮距离 投篮横向坐标 投篮纵向坐标 第几节比赛 剩余分钟数 剩余秒数
MODEL_FEATURES = ["shot_distance", "loc_x", "loc_y", "period", "minutes_remaining", "seconds_remaining"]
# ... existing code ...


#图表美化
def set_style():
    plt.rcParams.update({
        "font.sans-serif": ["SimHei", "Microsoft YaHei", "Arial Unicode MS"],
        "axes.unicode_minus": False,
        "figure.dpi": 120,
        "savefig.dpi": 300,
        "axes.facecolor": "#FAFAFA",
        "figure.facecolor": "white",
        "axes.edgecolor": "#333333",
        "axes.labelsize": 11,
        "axes.titlesize": 15,
        "xtick.labelsize": 10,
        "ytick.labelsize": 10,
    })

#读取数据
def read_data(path=FILE):
    #读取数据并检查
    try:
        data = pd.read_csv(path)
    except FileNotFoundError:
        raise FileNotFoundError(f"错误：未找到数据文件 {path}，请确认文件路径正确。")
    except pd.errors.EmptyDataError:
        raise ValueError(f"错误：{path} 文件为空。")

    missing = [c for c in REQ if c not in data.columns]
    if missing:
        raise KeyError(f"数据文件缺少以下必要列：{missing}")
                            #删除投篮是否命中的缺失值
    return data, data.dropna(subset=["shot_made_flag"]).copy()#原始数据及清洗后的数据

#按指定列分组统计出手次数、命中次数和命中率
def rate_table(df, by, made=True, ascending=False):
                       #是否命中
    agg = {"出手次数": ("shot_made_flag", "count"), "命中率": ("shot_made_flag", "mean")}
    if made:
        agg = {"出手次数": ("shot_made_flag", "count"), "命中次数": ("shot_made_flag", "sum"), "命中率": ("shot_made_flag", "mean")}
    return df.groupby(by).agg(**agg).sort_values("命中率", ascending=ascending)


def finish(save_name=None, legend=False, rotate=0):
    if legend:#是否显示图例
        plt.legend()
    if rotate:#是否旋转x轴
        plt.xticks(rotation=rotate)
    plt.tight_layout()#自动调整间距
    if save_name:
        plt.savefig(save_name, dpi=300, bbox_inches="tight")
    plt.show()


#在柱状图的每根柱子上方（或右端）添加数值标签
def add_bar_labels(bars, texts=None, horizontal=False):
    for i, b in enumerate(bars):
        v = b.get_width() if horizontal else b.get_height()
        text = texts[i] if texts else f"{v:.1%}"
        if horizontal:
            plt.text(v + 0.01, b.get_y() + b.get_height() / 2, text, va="center", fontsize=9)
        else:
            plt.text(b.get_x() + b.get_width() / 2, v + 0.01, text, ha="center", va="bottom", fontsize=10)



#画出球场图
def draw_court(ax=None, color="#555555", lw=1.4):
    ax = ax or plt.gca()
    items = [
        Circle((0, 0), 7.5, fill=False, linewidth=lw, color=color),
        Rectangle((-30, -7.5), 60, -1, linewidth=lw, color=color),
        Rectangle((-80, -47.5), 160, 190, fill=False, linewidth=lw, color=color),
        Rectangle((-60, -47.5), 120, 190, fill=False, linewidth=lw, color=color),
        Arc((0, 142.5), 120, 120, theta1=0, theta2=180, linewidth=lw, color=color),
        Arc((0, 142.5), 120, 120, theta1=180, theta2=360, linewidth=lw, linestyle="--", color=color),
        Rectangle((-220, -47.5), 0, 140, linewidth=lw, color=color),
        Rectangle((220, -47.5), 0, 140, linewidth=lw, color=color),
        Arc((0, 0), 475, 475, theta1=22, theta2=158, linewidth=lw, color=color),
        Arc((0, 422.5), 120, 120, theta1=180, theta2=360, linewidth=lw, color=color),
        Arc((0, 422.5), 40, 40, theta1=180, theta2=360, linewidth=lw, color=color),
    ]
    for item in items:
        ax.add_patch(item)
    return ax

#固定坐标轴的显示范围
def court_limits():
    plt.xlim(-250, 250)
    plt.ylim(-50, 450)

#打印数据基本情况
def print_basic_info(data, df):
    print(data.shape)
    print(data.head())
    data.info()
    print("清洗前数据量：", len(data))
    print("清洗后数据量：", len(df))
    print("总出手次数：", len(df))
    print("总命中次数：", int(df["shot_made_flag"].sum()))
    print("整体命中率：", round(df["shot_made_flag"].mean(), 4))

#画图，柱状图，每种投篮类型的命中率
def plot_shot_type(df):
    t = rate_table(df, "combined_shot_type")#投篮类型
    plt.figure(figsize=(9, 5))#创建画布
    bars = plt.bar(t.index, t["命中率"], color="#4C78A8", edgecolor="#2F4B7C", linewidth=1)
    plt.title("科比不同投篮类型命中率对比", fontweight="bold")
    plt.xlabel("投篮类型")
    plt.ylabel("命中率")
    plt.ylim(0, t["命中率"].max() + 0.12)
    plt.grid(axis="y", linestyle="--", alpha=0.35)#网格线显示
    add_bar_labels(bars)
    finish()


def plot_distance(df):
    d = rate_table(df, "shot_distance", made=False).reset_index()#按投篮距离分组
    d = d[d["出手次数"] >= 20].sort_values("shot_distance")#只保留出手次数大于20的距离
    plt.figure(figsize=(10, 5))
    plt.plot(d["shot_distance"], d["命中率"], marker="o", linewidth=2.2, markersize=5, color="#F58518")
    plt.title("科比投篮距离与命中率关系", fontweight="bold")
    plt.xlabel("投篮距离，单位：英尺")
    plt.ylabel("命中率")
    plt.grid(True, linestyle="--", alpha=0.35)
    #三个区域背景色
    for x1, x2, c, lab in [(0, 8, "#54A24B", "近距离区域"), (8, 23, "#4C78A8", "中距离区域"), (23, d["shot_distance"].max(), "#E45756", "远距离区域")]:
        plt.axvspan(x1, x2, alpha=0.12 if x1 == 0 else 0.10, color=c, label=lab)
    finish()

#热力图
def plot_heatmap(df):
    s = df.dropna(subset=["loc_x", "loc_y"])#去掉没有位置的投篮数据
    plt.figure(figsize=(8.5, 7.5))
    ax = plt.gca()
    # 使用六边形                      分为42个格子    颜色从黄→橙→红  至少有一个颜色                 透明度88
    hb = ax.hexbin(s["loc_x"], s["loc_y"], gridsize=42, cmap="YlOrRd", mincnt=1, norm=LogNorm(), alpha=0.88)
    draw_court(ax, color="#444444")#画出球场
    plt.title("科比职业生涯投篮位置热力图", fontsize=18, fontweight="bold", pad=15)
    plt.xlabel("球场横向位置 loc_x：负值表示左侧，正值表示右侧", fontsize=12)
    plt.ylabel("球场纵向位置 loc_y：数值越大表示离篮筐越远", fontsize=12)
    court_limits()#设置坐标轴范围
    plt.colorbar(hb).set_label("该区域出手次数，颜色越深表示出手越集中", fontsize=12)
    plt.text(-240, 430, "说明：每个六边形代表一个球场区域\n颜色越深，表示科比在该区域出手次数越多",
             fontsize=10, bbox=dict(facecolor="white", edgecolor="#BBBBBB", alpha=0.92))
    plt.grid(False)#关闭默认网格线
    finish()


def plot_scatter(df):
    s = df.dropna(subset=["loc_x", "loc_y"])
    #将命中与未命中分类
    made, missed = s[s["shot_made_flag"] == 1], s[s["shot_made_flag"] == 0]
    plt.figure(figsize=(8, 7))
    ax = plt.gca()
    #画出散点图
    plt.scatter(missed["loc_x"], missed["loc_y"], s=10, alpha=0.18, color="#0000FF", label="未命中投篮")
    plt.scatter(made["loc_x"], made["loc_y"], s=10, alpha=0.22, color="#2CA02C", label="命中投篮")
    draw_court(ax)#画出球场
    plt.title("科比命中与未命中投篮位置对比", fontweight="bold")
    plt.xlabel("球场横向位置 loc_x")
    plt.ylabel("球场纵向位置 loc_y")
    court_limits()#设置坐标轴范围x: [-250, 250]、y: [-50, 450]
    plt.legend(loc="upper right", frameon=True, facecolor="white", edgecolor="#CCCCCC")
    plt.text(-240, 420, "绿色点：命中投篮\n蓝色点：未命中投篮", fontsize=10,
             bbox=dict(facecolor="white", edgecolor="#CCCCCC", alpha=0.9))
    finish()


def plot_season(df):
    #按赛季分组
    s = rate_table(df, "season").reset_index().sort_values("season")
    plt.figure(figsize=(12, 5))
    #绘制折线图
    plt.plot(s["season"], s["命中率"], marker="o", linewidth=2.2, markersize=6, color="#4C78A8", label="赛季命中率")
    avg = df["shot_made_flag"].mean()#平均命中率
    #画出基准线，表示总体平均命中率
    plt.axhline(avg, linestyle="--", linewidth=1.8, color="#E45756", label=f"总体平均命中率：{avg:.1%}")
    plt.title("科比不同赛季命中率变化趋势", fontweight="bold")
    plt.xlabel("赛季")
    plt.ylabel("命中率")
    plt.grid(axis="y", linestyle="--", alpha=0.35)
    #图例
    for name, row, dy in [("最高", s.loc[s["命中率"].idxmax()], 0.03), ("最低", s.loc[s["命中率"].idxmin()], -0.06)]:
        plt.annotate(f"{name}：{row['season']}\n{row['命中率']:.1%}", xy=(row["season"], row["命中率"]),
                     xytext=(row["season"], row["命中率"] + dy), arrowprops=dict(arrowstyle="->", color="#333333"), ha="center")
    finish(legend=True, rotate=45)

#常规赛与季后赛对比
def plot_playoffs(df):
    # 按照是否季后赛分组
    p = rate_table(df, "playoffs").reset_index().sort_values("playoffs")
    p["比赛类型"] = p["playoffs"].map({0: "常规赛", 1: "季后赛"})#中文图例
    plt.figure(figsize=(7, 5))
    #柱状图绘制
    bars = plt.bar(p["比赛类型"], p["命中率"], color=["#4C78A8", "#F58518"], edgecolor="#333333", linewidth=1)
    plt.title("科比常规赛与季后赛命中率对比", fontweight="bold")
    plt.xlabel("比赛类型")
    plt.ylabel("命中率")
    #y轴加0.12
    plt.ylim(0, p["命中率"].max() + 0.12)
    plt.grid(axis="y", linestyle="--", alpha=0.35)#绘制网格线
    #给柱子加标签
    add_bar_labels(bars, [f"{r.命中率:.1%}\n出手 {int(r.出手次数)} 次" for r in p.itertuples()])
    finish()

#横向柱状图，区域与命中率
def plot_zone(df):
    #按投篮区域划分
    z = rate_table(df, "shot_zone_basic", made=False, ascending=True)
    plt.figure(figsize=(9, 6))
    #画出横向柱状图
    bars = plt.barh(z.index, z["命中率"], color="#72B7B2", edgecolor="#333333", linewidth=0.8)
    plt.title("科比不同投篮区域命中率对比", fontweight="bold")
    plt.xlabel("命中率")
    plt.ylabel("投篮区域")
    plt.grid(axis="x", linestyle="--", alpha=0.35)
    #添加标签
    add_bar_labels(bars, [f"{r.命中率:.1%}，{int(r.出手次数)}次" for r in z.itertuples()], horizontal=True)
    finish()


def train_model(df):
    #去掉有缺失值的列
    mdf = df.dropna(subset=MODEL_FEATURES)
    #划分训练集和测试集
    x_train, x_test, y_train, y_test = train_test_split(
        mdf[MODEL_FEATURES], mdf["shot_made_flag"], test_size=0.2, random_state=42
    )
    #创建模型
    model = RandomForestClassifier(n_estimators=100, random_state=42)
    #开始训练
    model.fit(x_train, y_train)
    #训练测试
    y_pred = model.predict(x_test)

    print("\n========== 投篮命中预测模型结果 ==========")
    print("模型名称：随机森林分类模型")
    print("模型准确率：", round(accuracy_score(y_test, y_pred), 4))
    print("\n分类报告：")
    print(classification_report(y_test, y_pred))
    print("\n混淆矩阵：")
    print(confusion_matrix(y_test, y_pred))


def main():
    set_style()
    data, df = read_data()
    print_basic_info(data, df)
    for func in [plot_shot_type, plot_distance, plot_heatmap, plot_scatter, plot_season, plot_playoffs, plot_zone, train_model]:
        func(df)


if __name__ == "__main__":
    main()
