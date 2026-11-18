# tools/ —— 评测工具链与模型服务

这个目录**不是系统的一部分**（只有 `rerank_server.py` 和 `ocr_server.py` 是）。系统本体在 `src/main/java`。

## 一、运行时组件（目录里仅有的两个 Python 服务）

| 文件 | 作用 | 说明 |
|---|---|---|
| `rerank_server.py` | bge-reranker-base（ONNX int8）重排服务，监听 8010 | Java 侧 `RerankClient` 调它；挂了自动降级，不影响问答 |
| `ocr_server.py` | RapidOCR 扫描件识别服务，监听 8011 | Java 侧 `OcrClient` 调它；只在「Tika 抽不出正文」时触发，挂了表现为扫描件入库为空 |

```bash
PYTHONIOENCODING=utf-8 RERANK_THREADS=12 \
  C:/Users/27443/.workbuddy/binaries/python/envs/rerank/Scripts/python.exe tools/rerank_server.py

PYTHONIOENCODING=utf-8 \
  C:/Users/27443/.workbuddy/binaries/python/envs/ocr/Scripts/python.exe tools/ocr_server.py
```

为什么它们是 Python：ONNX 推理（onnxruntime + tokenizers）和 OCR（rapidocr + opencv）
在 Python 上是现成的，Java 侧等价实现要引入 DJL / ONNX Runtime Java 绑定并重写预处理，
收益为零——它们都是独立进程，对系统运行时没有影响。

**OCR 什么时候会触发**：文件是 PDF 或图片，且 Tika 抽出的正文既少于 `rag.ocr.min-chars`
（默认 500 字），或每页平均少于 `min-chars-per-page`（默认 60 字）。
两道判据取并集，第二条是防「带页码书签的扫描件」——总字数过线但正文为空。
关掉它设 `OCR` 服务的 `rag.ocr.enabled=false`，系统退回「扫描件入库为空白」的旧行为，可用于对比演示。

`RERANK_THREADS` / `RERANK_BATCH_SIZE` / `RERANK_MAX_LENGTH` / `RERANK_TRIM` 均可覆盖，
取值依据见 `Demo/启动说明.md` 十五、十六两节。OCR 侧对应 `OCR_MAX_PAGES` / `OCR_DPI` / `OCR_MIN_CONF`。

## 二、评测工具链（Java，在 `src/main/java/org/example/demo/tools/`）

评测与建标的六个工具用 Java 写成 main 类，和系统共用同一份代码：

- **归一化规则只有一份**：标题比对直接调 `TemporalRanker.titleKey()`，
  不再像 Python 版那样每个脚本抄一遍正则，规则改了评测自动跟着变；
- **JDBC 直连数据库**：不再借道 `docker exec psql`，Windows 下 psql 客户端
  按本地代码页解释中文导致静默匹配不上的坑（`PGCLIENTENCODING`）整个消失；
- **HttpClient 不走系统代理**：本机开 HTTP_PROXY 时 127.0.0.1 被送进代理导致 502 的坑（Python 版踩过）也不存在。

### 编译与运行

```bash
cd Demo
mvn -q -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt

# Git Bash 下 $(cat ...) 会把分号 classpath 交给 MSYS 路径转换，必须排除转换：
MSYS2_ARG_CONV_EXCL="*" java -Dstdout.encoding=UTF-8 \
  -cp "target/classes;$(cat target/cp.txt)" org.example.demo.tools.EvalRetrieval --trace --tag v5
```

| 类 | 替代的旧脚本 | 作用 |
|---|---|---|
| `EvalRetrieval` | eval_retrieval.py | Hit@1/3/5 + MRR + 耗时；`--trace` 只测检索不生成（快 4 倍）；`--judge` 按问题指向性分层；`--replay` 离线重算 |
| `JudgeGold` | judge_gold.py | 判断 gold 里的问题本身是否足以定位到唯一一份文件（SPECIFIC / GENERIC） |
| `BuildGold` | build_gold.py | 从语料随机抽文档 → LLM 出题 → 证据回查 → 指向性门槛，产出 gold set |
| `EvalAnswerable` | eval_answerable.py | 语义可答率：返回的资料里到底有没有答案 |
| `TraceGold` | trace_gold.py | 逐条追踪 gold 文档死在检索的哪一步 |
| `AnalyzeMiss` | _analyze_miss.py | 未命中样本的两字窗口覆盖率归因（问题不可判 vs 真错） |

**生成侧指标 `eval_ragas.py`（只有 Python 版，不迁 Java）**

RAGAS 四项：faithfulness / answer_relevancy / context_precision / context_recall。
上面这些工具测的都是「检索有没有找对」「资料里有没有答案」，唯独没测
**生成的答案本身站不站得住**——答案有没有编造、有没有答偏、引用的资料够不够。这一项补的就是这个缺口。

没迁到 Java，是因为它除了调后端接口，还要调 Ollama 的裁判模型、用 bge-m3 算嵌入、
`docker exec psql` 取金标文档全文。这三件事在 Java 里都得再造一遍客户端，而评测只在本地跑，
不值得。

```bash
python tools/eval_ragas.py --limit 40 --tag base    # 采集 → 参考答案 → 判定，三段一起跑
python tools/eval_ragas.py --only collect --limit 120   # 只采数据，可以挂着慢慢跑
python tools/eval_ragas.py --only judge --tag base  # 只重算分数，不重跑接口
```

三个阶段各自落盘（`_ragas_raw.jsonl` / `_ragas_ref.jsonl` / `_ragas_<tag>.json`），
按 qid 断点续跑，中途中断不会白跑。

### 常用命令

```bash
TOOL() { MSYS2_ARG_CONV_EXCL="*" java -Dstdout.encoding=UTF-8 -cp "target/classes;$(cat target/cp.txt)" "org.example.demo.tools.$1"; }

TOOL EvalRetrieval --trace --gold tools/_gold_v5.jsonl --tag v5     # 全集评测（约 4 分钟）
TOOL EvalRetrieval --trace --gold tools/_gold_colloq.jsonl --tag c  # 口语子集
TOOL EvalRetrieval --replay v5_syn_on --judge tools/_gold_judge_gold_v5.json  # 离线重算 + 分层
TOOL JudgeGold --gold tools/_gold_v5.jsonl                          # 打指向性标
TOOL BuildGold --sample 120 --out tools/_gold_v6.jsonl              # 重建 gold set（约 12 分钟）
TOOL AnalyzeMiss v5_syn_on 12                                       # 未命中归因
TOOL TraceGold --qids G001,G005                                     # 单条链路追踪
```

**为什么要分层**：120 条 gold 里有一部分问句不带限定（「投标截止时间是什么时候？」），
学校语料里几十份招标公告都能回答，金标却只认其中一份。实测这两层的 Hit@5 相差 20 多个点，
混在一起报一个总数，等于用测不出差别的分母去评价优化。

**口语化子集 `_gold_colloq.jsonl`（8 条）**：口语问法 + 公文金标（饭卡/wifi/寝室…），
专门用来测同义词扩展（`TermExpansion`）——公文式全集（v4/v5）里口语词出现次数为 0，
映射表在那里测出来永远是 0（见启动说明第十九节）。

**等价性验证**：Java 版重写后用口语子集逐条对比过，120 条全集与 8 条子集的 rank
与 Python 版完全一致，产物 `_eval_java_smoke.json` 可复查。

### 重录切块 `rechunk_docs.py`

切块逻辑改动后，**只对新上传的文档生效**，库里已有的块仍是旧逻辑切的。
全量重跑要重算十万条向量，代价太大；这个脚本只处理指定的少数几篇：

```bash
python tools/rechunk_docs.py --dry-run        # 先看改哪几篇、现在多少块、最长多少字
python tools/rechunk_docs.py                  # 真跑：上传 → 审核通过 → 核对块长 → 删旧文档
python tools/rechunk_docs.py --only 16114     # 只处理一篇
```

目标列表写在脚本顶部的 `TARGETS` 里（旧文档 id + 原文件路径）。
**先上传成功、再删旧文档**，中途失败不会把资料删没；新文档审核通过才会向量化，
所以块长核对发生在写入之后。用它重录过 4 篇表格与公示：最长块从 3192 字降到 400 字整。

`_eval_pc_a5/a3/b.json`、`_ans_ans_a3/ans_b3.json` 是父子块改造的 A/B 留档，
对照结论见 `启动说明.md` 相关小节。

## 三、迁移工具（换电脑用）

`migrate/` 下两个 PowerShell 脚本，只在换机器时跑一次，与评测无关。完整步骤见 `Demo/迁移部署.md`。

| 脚本 | 作用 | 实测 |
|---|---|---|
| `migrate/export.ps1` | `pg_dump` 出库 + 生成 MANIFEST（体积清单、运行时版本、模型列表） | 1 分 25 秒，1891MB → 563MB |
| `migrate/import.ps1` | 起容器 → 重建库 → `pg_restore -j4` → `ANALYZE` → 校验计数/索引 | 4 分 49 秒 |

`requirements-rerank.txt` 是重排服务的 Python 依赖清单。新机器没有旧的 venv，建在 `Demo\.venv`
（自举会按这个路径探测解释器）：

```powershell
python -m venv .venv
.venv\Scripts\pip install -r tools\requirements-rerank.txt
```

两个脚本的坑记在这里，免得下次重写又踩：

- **备份不能走 shell 重定向**：PowerShell 的 `>` 是文本流，会把二进制 dump 写坏。
  实际做法是容器内 `pg_dump -f /tmp/x.dump`，再 `docker cp` 取出来。
- **脚本必须是 UTF-8 with BOM + CRLF**：PS 5.1 按 ANSI 读无 BOM 的 UTF-8 会中文乱码；
  LF 换行的 here-string 还会把空行吃掉，清单黏成一坨。
- **`java -version` / `ollama --version` 打在 stderr**：脚本开了 `$ErrorActionPreference="Stop"`，
  直接 `&` 调用会被当成 `NativeCommandError` 抛出来。要 `cmd /c "... 2>&1"` 包一层。
- **`psql` 的 NOTICE 同理**：`DROP DATABASE` 遇到库不存在会报一条 NOTICE，
  用 `PGOPTIONS=-c client_min_messages=warning` 压掉，只看退出码。

## 四、已删除的一次性脚本

抓取（crawl_site / jwc_* / jwgl_*）、平台普查（survey/probe/assess/estimate/build_platform_report）、
入库（import_docs / import_fast / backfill_embedding）、数据治理（dedup_* / merge_backfill）、
数据集构建（build_dataset / build_campus_data / build_summary / select_corpus / corpus_report）
与一次性基准（_bench_rerank / _bench_trim / ab_probe）共 35 个脚本的历史使命已完成，
2026-10-28 打包为 `Demo/tools_py_backup_20261028.zip` 后删除，需要复现采集过程时解包即可。

## 目录约定

```
tools/
├── rerank_server.py      运行时组件（重排服务）
├── requirements-rerank.txt  重排服务的 Python 依赖（新机器建 venv 用）
├── ocr_server.py         运行时组件（扫描件 OCR 服务）
├── requirements-ocr.txt      OCR 服务的 Python 依赖
├── crawl_links.py        按链接清单定向补抓（复用 crawl_site 的正文抽取 + 链接卡片页兜底）
├── migrate/              换电脑时的一次性脚本（export / import），平时不碰
├── runs/                 抓取过程的历史临时产物（脚本已删，目录保留）
├── _eval_*.json          ★ 评测结果，实验证据
├── _gold_*.jsonl         ★ gold set 各版本
├── _gold_judge_*.json    ★ 指向性判定结果
├── _trace_*.json         ★ 链路追踪结果
├── _ans_*.json           ★ 语义可答率结果
├── _ab_*.json            ★ 消融对比数据
├── _dedup_plan.csv       ★ 去重方案（含 doc_id → keep_id 映射，可回滚）
├── _dedup_chunks_backup.csv        ★ 去重前的正文备份
├── _rerank_samples.txt   ★ 重排基准的固定采样（40 条真实分块）
├── _form.js / _homepage.html / _menu2.xml …
│                         jwgl 抓取时留下的页面样本（脚本已删，作为样本留存）
└── _chrome_profile/      抓取过程的历史临时产物，可整体删除
```

## 踩过的坑

- **不能用重复字符造测试文本**：BPE 会把「长长长长」压成极少 token，测出的耗时是假的。
  基准一律用 `_rerank_samples.txt` 里的真实分块。
- **消融参数名写错会静默失效**：`payload["mode"]` 与 `ChatRequest.retrievalMode` 不是一个字段，
  Jackson 直接丢未知字段，两组「消融」跑的是同一条链路、数字分毫不差。
  两组结果完全一致时先怀疑参数，而不是庆祝。EvalRetrieval 里保留了这条校验。
- **文件名尾号不是 doc_id**：`xxx_2265.txt` 里的 2265 是网站文章 id。查库前先从 filename 反查。
- **`ILIKE '%词%'` 在中文上是全表扫**：pg_trgm 索引的是三元组，两字词没有完整三元组可用。
  已有改造见 `ChunkSearchMapper` 注释。
- **ollama 托盘不带 OLLAMA_MODELS**：开机自启的托盘实例模型列表是空的，
  报 `model 'bge-m3' not found`。手工带环境变量重启 serve 即可（见启动说明第二节）。
