package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.BasicExtractionAlgorithm;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;
import org.example.demo.client.OcrClient;
import org.example.demo.config.RagProperties;
import org.example.demo.service.DocumentParseService;
import org.example.demo.vo.StructuredTable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 文档解析与切分。
 * <p>
 * 切分采用「结构优先」策略：先按「第X章 / 第X条」这类条文标记找出语义边界，
 * 再把相邻条款合并成合适大小的块，并给每块带上所属章节。这样做的原因是固定长度硬切
 * 会把章节标题和正文切散，产生「只有标题、没有内容」的块——这种块对任何问题都能匹配上，
 * 会污染检索结果。
 * <p>
 * 扫描件兜底：Tika 只能抽「文字层」，红头文件扫描件抽出来是空的或者只剩页眉页码，
 * 但它不会报错——文档照常入库，只是内容是空的，事后极难发现。所以正文过短时
 * 转给 OCR 服务重抽一遍，见 {@link #shouldOcr}。
 * <p>
 * 表格保真：Excel 由 POI 逐 sheet 输出 Markdown 表格（不走 Tika）；
 * 切块时连续表格行合并为原子段，超长按行分组且每段重复表头，
 * 避免“表被切成两半、行列关系断裂”。见 {@link #excelToMarkdown}、{@link #splitTableRows}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentParseServiceImpl implements org.example.demo.service.DocumentParseService {

    private final OcrClient ocrClient;
    private final RagProperties ragProperties;


    /**
     * 目标块大小（字符），条文类文档单条通常在 60~200 字
     */
    private static final int MAX_CHUNK_SIZE = 400;

    /**
     * 块的最小长度，过短的块没有独立语义，会并入上一块
     */
    private static final int MIN_CHUNK_SIZE = 40;

    /**
     * Excel 单 sheet 的行数上限。30MB 的 xlsx 展开后可以是上百万行，
     * 全部读进内存再整表序列化成单个 jsonb INSERT，一次上传就能 OOM。
     * 真实校园表格最多几千行，2 万已是极宽的余量。
     */
    private static final int EXCEL_MAX_ROWS = 20000;

    /** 单份 PDF 的页数上限：超过就拒绝，避免多页文件把请求线程钉死（测评 SEC-13） */
    private static final int MAX_PDF_PAGES = 300;

    /** OOXML（docx/xlsx/pptx）解压后的总大小与条目数上限，防压缩炸弹 */
    private static final long MAX_UNCOMPRESSED_BYTES = 200L * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 5000;

    /**
     * 章节标题，如「第一章 奖学金申请」「第二节 申请流程」
     */
    private static final Pattern CHAPTER_PATTERN = Pattern.compile(
            "^第[一二三四五六七八九十百零〇0-9]{1,4}[章篇部节]\\s*\\S*.*$");

    /**
     * 条款标题，如「第五条 学生证遗失补办流程：…」
     */
    private static final Pattern CLAUSE_PATTERN = Pattern.compile(
            "^第[一二三四五六七八九十百零〇0-9]{1,4}条\\s*\\S*.*$");

    /**
     * markdown 标题行，且行内自带正文，如「* ### 王长顺 党委书记 陕西乾县人，…」。
     * <p>
     * 这类条目本身就是一条完整信息（一个人、一项配置、一个要点），行内已含姓名/职务/简介，
     * 必须独立成块。否则相邻条目会被当成普通正文累积进同一块——《现任领导》里
     * 王长顺那一长串履历（286 字）把李佼瑞（校长，78 字）挤到块尾，
     * 问「校长是谁」时这块的语义主体是「党委书记王长顺」，排不过满篇「副校长」的块，
     * 加上重排只看得到块开头的 512 token，答案在块尾直接丢失。
     * <p>
     * 只用长度门槛（≥40 字）区分「自带正文的条目」与「纯导航标题」：
     * 「### 学校简介」这种十几字的目录项没有正文，维持原样与相邻正文合并，
     * 不会因为被切成碎块而被最小块长过滤掉。
     */
    private static final Pattern MARKDOWN_ENTRY_PATTERN = Pattern.compile(
            "^\\*?\\s*#{1,6}\\s+\\S.*$");

    /**
     * 自带正文的 markdown 条目最短长度：低于这个值当作普通标题，跟随后续正文
     */
    private static final int MARKDOWN_ENTRY_MIN_LEN = 40;

    /**
     * 递归切分的分隔符优先级：从「最像语义边界」到「只能硬切」。
     * <p>
     * 逐级尝试，某一级切出来的片段仍然超长，就对那一段用下一级再切，最后一级是空串——
     * 按字符硬切，保证任何输入都不会产出超长块。
     * <p>
     * 这套顺序是踩过坑定下来的：
     * <ul>
     *   <li>{@code \t} 放在句号之前。OCR 兜底和部分老格式会吐出「单元格\t单元格」的
     *       无换行长行（Excel 现在已改走 POI 输出 Markdown 表，见 {@link #excelToMarkdown}），
     *       缺了这级就会整行塞进一个块（实测出现过 19276 字的块）。</li>
     *   <li>逗号排在句号之后。逗号切开的两半语义上仍连着，能不用就不用。</li>
     *   <li>末位空串必须有。没有兜底层时，遇到无标点的长串（网址表、编号列）会原样返回超长块。</li>
     * </ul>
     */
    private static final String[] SEPARATORS = {"\n\n", "\n", "\t", "。", "；", "！", "？", "，", "、", " ", ""};

    private final Tika tika = new Tika();

    @Override
    public ParseResult parseDocument(MultipartFile file) {
        String filename = file.getOriginalFilename();
        try {
            // 【按真实类型分流，不信扩展名】先整读进内存（上传上限 30MB，可接受），
            // 用 Tika 的 magic bytes 检测决定走哪条解析通道。
            // 背景：Tika 2.9.1 存在 CVE-2025-66516（CVSS 10.0，PDF 内嵌 XFA 的 XXE），
            // 攻击面在于把构造过的 PDF 改名成 .docx/.txt——扩展名白名单拦不住，
            // Tika 的 DefaultDetector 会按 %PDF 魔数识别并送进 tika-parser-pdf-module。
            // 改成 MIME 分流后，所有 PDF（无论叫什么名字）都走 PDFBox+tabula 专用通道，
            // 不再触碰 Tika 的 PDF 解析器；Tika 2.9.4 本身也已修复该 CVE，双保险。
            // Excel 同理：xlsx 是 zip 容器、xls 是 OLE2 容器，Tika 都能按内容精确识别。
            byte[] bytes = file.getBytes();
            String mime = tika.detect(bytes, filename == null ? "" : filename);
            log.info("文档真实类型检测：{} -> {}", filename, mime);

            // docx/xlsx/pptx 本质是 zip：解析前先看解压后体积与条目数。
            // 高压缩比的小文件可以解出几十 GB，属于典型的解析型 DoS（测评 SEC-13）
            checkZipBomb(bytes, filename);

            // Excel 不走 Tika：Tika 把工作簿拍平成「单元格\t单元格」的无标点长行，
            // 行列关系全丢（实测出现过 19276 字的块，模型根本读不出“哪行是哪栋楼”）。
            // 改用 POI 逐 sheet 输出 Markdown 表格，保住行列语义，见 excelParse。
            if (mime.startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml")
                    || mime.equals("application/vnd.ms-excel")) {
                ExcelParsed parsed = excelParse(new ByteArrayInputStream(bytes));
                log.info("Excel 解析完成（POI），文件名：{}，文本长度：{}，结构化表：{} 张",
                        filename, parsed.text().length(), parsed.tables().size());
                List<String> chunks = splitText(parsed.text(), titleOf(filename));
                log.info("文本切分完成，共{}个分块", chunks.size());
                return new ParseResult(chunks, parsed.tables());
            }

            // PDF 也不走 Tika：Tika 对 PDF 只是调 pdfbox 抽纯文本流，表格被压成
            // 「单元格 单元格」的散行，行列关系丢失。这里自己按页抽文本，
            // 再用 tabula 把每页的表格区域抽成 Markdown 追加在页文本后。
            // 页文本里的表格散行保留不动（多一路召回），表格本体另成原子块（见 splitText）。
            // 分支条件是检测出的 MIME 而不是扩展名——改名 PDF 在这里被强制
            // 走 pdfbox 通道（它没有 CVE-2025-66516 的 XFA XXE 面）。
            if (mime.equals("application/pdf")) {
                PdfParsed parsed = pdfToTextWithTables(bytes);
                log.info("PDF 解析完成（pdfbox+tabula），文件名：{}，{} 页，文本长度：{}，结构化表：{} 张",
                        filename, parsed.pages(), parsed.text().length(), parsed.tables().size());
                String text = parsed.text();
                if (shouldOcr(filename, text, parsed.pages())) {
                    text = ocrFallback(bytes, filename, text);
                }
                List<String> chunks = splitText(text, titleOf(filename));
                log.info("文本切分完成，共{}个分块", chunks.size());
                return new ParseResult(chunks, parsed.tables());
            }

            // 其余类型交给 Tika 兜底。走到这里已确认不是 PDF/Excel（含改名伪装的），
            // 不会再命中 PDF 解析器的 XXE 面；Tika 本体升到 2.9.4 后剩余风险也已修复。
            Metadata metadata = new Metadata();
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);

            String text = tika.parseToString(new ByteArrayInputStream(bytes), metadata);
            log.info("文档解析完成（Tika），文件名：{}，检测类型：{}，文本长度：{}",
                    filename, mime, text.length());

            int pages = pageCountOf(metadata);
            if (shouldOcr(file.getOriginalFilename(), text, pages)) {
                text = ocrFallback(bytes, file.getOriginalFilename(), text);
            }

            List<String> chunks = splitText(text, titleOf(file.getOriginalFilename()));
            log.info("文本切分完成，共{}个分块", chunks.size());
            return ParseResult.of(chunks);

        } catch (Exception e) {
            log.error("文档解析失败：{}", file.getOriginalFilename(), e);
            throw new RuntimeException("文档解析失败：" + e.getMessage());
        }
    }

    /**
     * Excel → Markdown 表格文本 + 结构化表格（NL2SQL 数据源）。
     * <p>
     * 规则：
     * <ul>
     *   <li>非空 cell 数 ≥ 2 的行按 Markdown 表格行输出（{@code | a | b |}），保住行列对应关系；</li>
     *   <li>只有一个非空 cell 的行（大标题、备注）按普通文本输出；</li>
     *   <li>多个 sheet 时，每个 sheet 前输出「第N章 sheet名」——恰好命中 {@link #CHAPTER_PATTERN}，
     *       sheet 名会自动进入块前缀【文档 · sheet名】，检索时“哪个 sheet”的信号得以保留；
     *       单 sheet 工作簿不加（「第1章 Sheet1」是纯噪音）。</li>
     *   <li>单元格内取显示值（DataFormatter），数字不会变成 12.0，公式取缓存计算结果。</li>
     * </ul>
     */
    private ExcelParsed excelParse(InputStream inputStream) throws Exception {
        StringBuilder sb = new StringBuilder();
        List<StructuredTable> tables = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            int sheetCount = workbook.getNumberOfSheets();
            for (int i = 0; i < sheetCount; i++) {
                Sheet sheet = workbook.getSheetAt(i);
                if (sheet == null) {
                    continue;
                }
                if (sheetCount > 1) {
                    sb.append("第").append(i + 1).append("章 ").append(sheet.getSheetName()).append('\n');
                }
                List<List<String>> tableRows = new ArrayList<>();
                // 行数上限：30MB 的 xlsx 可以展开出上百万行，全部读进内存再整表序列化成
                // 单个 jsonb INSERT，一次上传就能 OOM / 拖垮数据库。2 万行远大于任何
                // 真实校园表格（最多的招生计划也不过几千行），到了就截断并提示。
                int rowsInSheet = 0;
                boolean truncated = false;
                for (Row row : sheet) {
                    if (++rowsInSheet > EXCEL_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    int last = lastNonBlankCell(row, formatter, evaluator);
                    if (last < 0) {
                        continue;
                    }
                    if (last == 0) {
                        String single = cellText(row, 0, formatter, evaluator);
                        if (!single.isBlank()) {
                            sb.append(single).append('\n');
                        }
                        continue;
                    }
                    List<String> cells = new ArrayList<>();
                    for (int c = 0; c <= last; c++) {
                        cells.add(cellText(row, c, formatter, evaluator));
                    }
                    if (cells.stream().allMatch(String::isBlank)) {
                        continue;
                    }
                    tableRows.add(cells);
                    sb.append('|');
                    for (String cell : cells) {
                        sb.append(cell).append('|');
                    }
                    sb.append('\n');
                }
                if (truncated) {
                    sb.append("\n（表格超过 ").append(EXCEL_MAX_ROWS)
                            .append(" 行，已截断：这份文件更像数据集而不是知识资料）");
                    log.warn("Excel 行数超过 {} 行已截断：{}", EXCEL_MAX_ROWS, sheet.getSheetName());
                }
                StructuredTable table = toStructuredTable(sheet.getSheetName(), tableRows);
                if (table != null) {
                    tables.add(table);
                }
            }
        }
        return new ExcelParsed(sb.toString(), tables);
    }

    private record ExcelParsed(String text, List<StructuredTable> tables) {
    }

    /**
     * 把连续的表格行整理成 {@link StructuredTable}。
     * 表头取「第一行达到最大列宽且至少 2 个非空单元格」的行——跳过跨列合并的大标题行
     * （如补考安排表里 2 列宽的「||咸阳师范学院课程考试安排表|」，它不是列名）。
     */
    private StructuredTable toStructuredTable(String sheetName, List<List<String>> tableRows) {
        if (tableRows == null || tableRows.size() < 2) {
            return null;
        }
        int width = 0;
        for (List<String> row : tableRows) {
            width = Math.max(width, row.size());
        }
        if (width < 2) {
            return null;
        }
        int headerIdx = -1;
        for (int i = 0; i < tableRows.size(); i++) {
            List<String> row = tableRows.get(i);
            if (row.size() == width && countNonEmpty(row) >= 2) {
                headerIdx = i;
                break;
            }
        }
        if (headerIdx < 0) {
            return null;
        }
        List<List<String>> data = new ArrayList<>();
        for (int i = headerIdx + 1; i < tableRows.size(); i++) {
            List<String> row = normalizeRow(tableRows.get(i), width);
            if (row.stream().anyMatch(s -> !s.isBlank())) {
                data.add(row);
            }
        }
        if (data.isEmpty()) {
            return null;
        }
        return new StructuredTable(sheetName, normalizeRow(tableRows.get(headerIdx), width), data);
    }

    private List<String> normalizeRow(List<String> row, int width) {
        List<String> out = new ArrayList<>(width);
        for (int c = 0; c < width; c++) {
            out.add(c < row.size() ? row.get(c) : "");
        }
        return out;
    }

    private int countNonEmpty(List<String> row) {
        int count = 0;
        for (String cell : row) {
            if (cell != null && !cell.isBlank()) {
                count++;
            }
        }
        return count;
    }

    /**
     * 该行最后一个非空 cell 的下标；整行为空返回 -1，只有一个非空 cell 返回 0。
     * 尾部空列要剪掉，否则每行都拖一串「|||||」。
     */
    private int lastNonBlankCell(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (row == null) {
            return -1;
        }
        int lastCellNum = row.getLastCellNum();
        for (int c = lastCellNum - 1; c >= 0; c--) {
            if (!cellText(row, c, formatter, evaluator).isBlank()) {
                return c;
            }
        }
        return -1;
    }

    private String cellText(Row row, int index, DataFormatter formatter, FormulaEvaluator evaluator) {
        try {
            String text = formatter.formatCellValue(row.getCell(index), evaluator);
            // 换行会破坏「一行一条记录」的结构，竖线会破坏 Markdown 表格语法，都替换掉
            return text.replace('\n', ' ').replace('\r', ' ').replace('|', '｜').trim();
        } catch (Exception e) {
            // 单个坏 cell 不能毁掉整张表，跳过
            return "";
        }
    }

    /**
     * PDF → 逐页文本 + tabula 表格。
     * <p>
     * 每页先抽文字层，再用 tabula 抽该页的表格区域输出成 Markdown 表（追加在页文本之后）。
     * 为什么不直接替换掉表格所在的散行：页文本是整体抽的，准确判断「哪些行属于表格」
     * 需要坐标级对齐，容易误删正文；散行多一路召回，误伤成本低。
     */
    private PdfParsed pdfToTextWithTables(byte[] bytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        List<StructuredTable> tables = new ArrayList<>();
        try (PDDocument document = PDDocument.load(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            ObjectExtractor extractor = new ObjectExtractor(document);
            int pages = document.getNumberOfPages();
            if (pages > MAX_PDF_PAGES) {
                throw new IllegalArgumentException(
                        "PDF 页数过多（" + pages + " 页），单份最多 " + MAX_PDF_PAGES + " 页");
            }
            for (int p = 1; p <= pages; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String pageText = stripper.getText(document);
                if (pageText != null && !pageText.isBlank()) {
                    sb.append(pageText.trim()).append('\n');
                }
                List<StructuredTable> pageTables = tablesOfPage(extractor.extract(p), p);
                for (StructuredTable table : pageTables) {
                    tables.add(table);
                    sb.append(markdownOf(table)).append('\n');
                }
            }
            return new PdfParsed(sb.toString(), pages, tables);
        }
    }

    /**
     * OOXML 压缩炸弹检查：解压后总字节数或条目数超限直接拒绝。
     * 只读 zip 目录并累计声明大小，不真正解压，开销很小。
     */
    private void checkZipBomb(byte[] bytes, String filename) {
        if (filename == null) {
            return;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        boolean ooxml = lower.endsWith(".docx") || lower.endsWith(".xlsx")
                || lower.endsWith(".pptx") || lower.endsWith(".docm")
                || lower.endsWith(".xlsm");
        if (!ooxml) {
            return;
        }
        long total = 0;
        int entries = 0;
        try (java.util.zip.ZipInputStream zip =
                     new java.util.zip.ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException("压缩包内文件数过多，已拒绝解析");
                }
                if (entry.getSize() > 0) {
                    total += entry.getSize();
                }
                if (total > MAX_UNCOMPRESSED_BYTES) {
                    throw new IllegalArgumentException("压缩包解压后体积过大，已拒绝解析");
                }
                zip.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            // 不是合法 zip 时交给 Tika 去报错，这里不拦
            log.debug("OOXML 预检跳过：{}", e.getMessage());
        }
    }

    private record PdfParsed(String text, int pages, List<StructuredTable> tables) {
    }

    /**
     * 抽取单页中的所有表格。先试 lattice（按表格线定界，最准），没有再退 stream
     * （按文字对齐猜列，适合无框表）。
     */
    private List<StructuredTable> tablesOfPage(Page page, int pageNo) {
        if (page == null) {
            return List.of();
        }
        List<Table> raw = new SpreadsheetExtractionAlgorithm().extract(page);
        if (raw.isEmpty()) {
            raw = new BasicExtractionAlgorithm().extract(page);
        }
        List<StructuredTable> tables = new ArrayList<>();
        int seq = 0;
        for (Table table : raw) {
            StructuredTable structured = tableFromTabula(table, "第" + pageNo + "页表格" + (++seq));
            if (structured != null) {
                tables.add(structured);
            }
        }
        return tables;
    }

    /**
     * tabula Table → {@link StructuredTable}。带质量门槛：少于一列/一行的直接不要，
     * “至少两行各有两个非空单元格”挡住 tabula 在纯文本页上把整页散文框成一张表的误报。
     */
    private StructuredTable tableFromTabula(Table table, String sheetName) {
        List<List<RectangularTextContainer>> rows = table.getRows();
        if (rows == null || rows.size() < 2 || table.getColCount() < 2) {
            return null;
        }
        int meaningfulRows = 0;
        for (List<RectangularTextContainer> row : rows) {
            int nonEmpty = 0;
            for (RectangularTextContainer cell : row) {
                if (cell != null && !cell.getText().isBlank()) {
                    nonEmpty++;
                }
            }
            if (nonEmpty >= 2) {
                meaningfulRows++;
            }
        }
        if (meaningfulRows < 2) {
            return null;
        }
        List<List<String>> all = new ArrayList<>(rows.size());
        for (List<RectangularTextContainer> row : rows) {
            List<String> cells = new ArrayList<>(row.size());
            for (RectangularTextContainer cell : row) {
                cells.add(cleanCellText(cell == null ? "" : cell.getText()));
            }
            all.add(cells);
        }
        List<List<String>> data = new ArrayList<>();
        for (int i = 1; i < all.size(); i++) {
            if (all.get(i).stream().anyMatch(s -> !s.isBlank())) {
                data.add(all.get(i));
            }
        }
        if (data.isEmpty()) {
            return null;
        }
        return new StructuredTable(sheetName, all.get(0), data);
    }

    /**
     * 结构化表格 → Markdown（切块内容用），与解析时逐行输出的格式保持一致。
     */
    private String markdownOf(StructuredTable table) {
        StringBuilder sb = new StringBuilder();
        sb.append('|');
        for (String column : table.columns()) {
            sb.append(column).append('|');
        }
        sb.append('\n');
        for (List<String> row : table.rows()) {
            sb.append('|');
            for (String cell : row) {
                sb.append(cell).append('|');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /**
     * 单元格文本清洗：换行破坏「一行一条记录」，竖线破坏 Markdown 语法。
     */
    private String cleanCellText(String text) {
        return text.replace('\n', ' ').replace('\r', ' ').replace('|', '｜').trim();
    }

    /**
     * OCR 兜底：识别并只在结果更有内容时才采用。
     */
    private String ocrFallback(byte[] bytes, String filename, String currentText) {
        long from = System.currentTimeMillis();
        String ocrText = ocrClient.recognize(bytes);
        if (ocrText != null && visibleLength(ocrText) > visibleLength(currentText)) {
            log.info("扫描件走 OCR：{} 字 -> {} 字，{}ms，文档：{}",
                    visibleLength(currentText), visibleLength(ocrText),
                    System.currentTimeMillis() - from, filename);
            return ocrText;
        }
        log.warn("OCR 未能补充正文（{} 字），文档：{}。若确认是扫描件，检查 OCR 服务是否正常",
                visibleLength(currentText), filename);
        return currentText;
    }

    /**
     * 判断是否值得走 OCR。
     * <p>
     * 两道判据取并集：总字数过短，或者每页平均字数过短。后者是为了防「带书签的扫描件」——
     * 有些扫描件嵌了一层「第 X 页 共 Y 页」的文字，总字数能过 500，正文却依然一个字都没有。
     */
    private boolean shouldOcr(String filename, String text, int pages) {
        RagProperties.Ocr config = ragProperties.getOcr();
        if (!config.isEnabled() || !isScannable(filename)) {
            return false;
        }
        int chars = visibleLength(text);
        boolean suspect = chars < config.getMinChars()
                || (pages > 0 && chars / pages < config.getMinCharsPerPage());
        if (!suspect) {
            return false;
        }
        if (!ocrClient.isAvailable()) {
            // 这一条必须显式告警：否则文档会以空白正文入库，且上传接口返回成功
            log.warn("检测到疑似扫描件（{} 字 / {} 页），但 OCR 服务不可用，"
                    + "该文档将以空白正文入库：{}", chars, pages, filename);
            return false;
        }
        return true;
    }

    /**
     * 只有 PDF 和图片存在「没有文字层」的问题。
     * doc/docx/txt 抽不出字基本就是文件本身没内容或已损坏，OCR 也救不回来。
     */
    private static boolean isScannable(String filename) {
        if (filename == null) {
            return false;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        return lower.endsWith(".pdf") || lower.endsWith(".png") || lower.endsWith(".jpg")
                || lower.endsWith(".jpeg") || lower.endsWith(".bmp")
                || lower.endsWith(".tif") || lower.endsWith(".tiff");
    }

    /**
     * 从 Tika 元数据里取页数，取不到返回 0（不同解析器写的键不一样）
     */
    private static int pageCountOf(Metadata metadata) {
        for (String key : new String[]{"xmpTPg:NPages", "meta:page-count", "pdf:docinfo:Pages"}) {
            String value = metadata.get(key);
            if (value == null || value.isBlank()) {
                continue;
            }
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException ignored) {
                // 元数据不规范，换下一个键
            }
        }
        return 0;
    }

    /**
     * 不计空白的字数。
     * <p>
     * 扫描件抽出来的往往是几十个换行和空格，按原文长度算会被判成「有内容」，白白跳过 OCR。
     */
    private static int visibleLength(String text) {
        if (text == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 结构化切分，识别不到条文结构时回退到段落切分
     */
    @Override
    public List<String> splitText(String text, String title) {
        List<String> lines = normalizeLines(text);
        List<String> structured = splitByStructure(lines, title);

        // 条文结构识别不出来（比如整段散文、扫描件 OCR 结果）就退回段落切分。
        // 这里不能附加「长于 MAX_CHUNK_SIZE」的条件：短文档（学院名单、历史沿革
        // 这类一两百字的页面）本来就凑不出条文，加了长度门槛会让它们一块都不产出，
        // 结果是「文档导入成功、正文为零」——不报错，也检索不到，极难发现。
        if (structured.isEmpty()) {
            log.info("未识别到条文结构，回退到段落切分");
            return splitByParagraph(lines);
        }
        return structured;
    }

    private List<String> normalizeLines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.replace("\r\n", "\n").replace('\r', '\n').split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    /**
     * Markdown 表格行，如 {@code | 12B公寓楼 | 渭城校区 | 粉刷 |}
     */
    private static final Pattern TABLE_ROW_PATTERN = Pattern.compile("^\\|.*\\|$");

    /**
     * 按「第X章 / 第X条」切分。
     * <p>
     * 章节标题不进正文，而是记录成块的上下文前缀；条款作为切点，相邻短条款合并，
     * 保证每个块的标题与内容始终属于同一章节。
     * <p>
     * 表格行（Markdown 表）先由 {@link #groupTableLines} 合并成原子段：表格一旦被
     * 普通的 400 字预算从中间切开，每一半都只剩半列数据，“哪行是哪栋楼”的对应关系就断了。
     * 表段超长时走 {@link #splitTableRows} 按行分组，并且每段都重复表头。
     */
    private List<String> splitByStructure(List<String> lines, String title) {
        List<String> segments = groupTableLines(lines);
        List<String> chunks = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        String chapter = null;
        boolean sawClause = false;
        int mdEntries = 0;

        for (String segment : segments) {
            String firstLine = firstLineOf(segment);

            if (TABLE_ROW_PATTERN.matcher(firstLine).matches()) {
                sawClause = true;
                emitTable(chunks, segment, prefixOf(chapter, title), buffer);
                continue;
            }

            if (CLAUSE_PATTERN.matcher(firstLine).matches()) {
                sawClause = true;
                // 条款是天然边界，超出上限就先落块
                if (buffer.length() + segment.length() > MAX_CHUNK_SIZE) {
                    flush(chunks, buffer, chapter, title);
                }
                buffer.append(segment).append('\n');
                continue;
            }

            // 自带正文的 markdown 条目（「* ### 王长顺 党委书记 …」）是天然边界：
            // 它是完整的一条信息，与前后的条目语义独立，必须先落块再起新块，
            // 否则长条目会把相邻条目挤进同一块、语义被长条目主导（见 MARKDOWN_ENTRY_PATTERN）
            if (MARKDOWN_ENTRY_PATTERN.matcher(firstLine).matches()
                    && segment.length() >= MARKDOWN_ENTRY_MIN_LEN) {
                sawClause = true;
                mdEntries++;
                flush(chunks, buffer, chapter, title);
                buffer.append(segment).append('\n');
                continue;
            }

            if (CHAPTER_PATTERN.matcher(firstLine).matches()) {
                flush(chunks, buffer, chapter, title);
                chapter = firstLine;
                continue;
            }

            // 普通正文，跟随当前条款/章节
            if (buffer.length() + segment.length() > MAX_CHUNK_SIZE) {
                flush(chunks, buffer, chapter, title);
            }
            buffer.append(segment).append('\n');
        }
        flush(chunks, buffer, chapter, title);

        // 条文和表格一个都没识别到，说明不是结构化文档
        log.info("结构化切分：分段{}，markdown条目{}，条文/表格命中={}，产出块{}",
                segments.size(), mdEntries, sawClause, chunks.size());
        return sawClause ? chunks : List.of();
    }

    private static String firstLineOf(String segment) {
        int newline = segment.indexOf('\n');
        return newline < 0 ? segment : segment.substring(0, newline);
    }

    /**
     * 把连续的表格行合并成一个「表段」（一个元素可能包含多行，用 \n 连接）。
     * 普通行一个元素一行，与原来逐行循环的行为一致。
     */
    private List<String> groupTableLines(List<String> lines) {
        List<String> segments = new ArrayList<>();
        StringBuilder table = new StringBuilder();
        for (String line : lines) {
            if (TABLE_ROW_PATTERN.matcher(line).matches()) {
                if (table.length() > 0) {
                    table.append('\n');
                }
                table.append(line);
            } else {
                if (table.length() > 0) {
                    segments.add(table.toString());
                    table.setLength(0);
                }
                segments.add(line);
            }
        }
        if (table.length() > 0) {
            segments.add(table.toString());
        }
        return segments;
    }

    /**
     * 输出表格块：整表放进一个块；超长时按行分组切开，每段重复表头。
     * 表格不参与 MIN_CHUNK_SIZE 过滤——三行的电话表也是高价值检索目标。
     *
     * @param carry 表格前的待落内容（通常是表格标题行，如“各公寓楼分配表”），
     *              短于最小块长会被 {@link #flush} 丢弃，拼到表格头部正好一起保留
     */
    private void emitTable(List<String> chunks, String table, String prefix, StringBuilder carry) {
        String caption = carry.toString().trim();
        carry.setLength(0);
        String content = caption.isEmpty() ? table : caption + "\n" + table;
        int budget = Math.max(MAX_CHUNK_SIZE - prefix.length(), MIN_CHUNK_SIZE);
        for (String part : splitTableRows(content, budget)) {
            chunks.add(prefix.isEmpty() ? part : prefix + "\n" + part);
        }
    }

    /**
     * 超长表格按行分组：第一行视为表头，切到后续各组时重复表头，
     * 保证每一块单独看都能知道每列是什么。
     */
    private List<String> splitTableRows(String content, int budget) {
        if (content.length() <= budget) {
            return List.of(content);
        }
        String[] rows = content.split("\n", -1);
        boolean hasHeader = rows.length > 1 && TABLE_ROW_PATTERN.matcher(rows[0]).matches();
        String header = hasHeader ? rows[0] : null;
        int headerLen = header == null ? 0 : header.length() + 1;

        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i];
            if (i == 0) {
                current.append(row).append('\n');
                continue;
            }
            if (row.length() > budget) {
                // 单行就超预算（超大单元格）：落块后对这一行硬切兜底
                if (current.length() > headerLen) {
                    parts.add(current.toString().trim());
                    current.setLength(0);
                    if (header != null) {
                        current.append(header).append('\n');
                    }
                }
                parts.addAll(hardCut(row, budget));
                continue;
            }
            if (current.length() + row.length() + 1 > budget && current.length() > headerLen) {
                parts.add(current.toString().trim());
                current.setLength(0);
                if (header != null) {
                    current.append(header).append('\n');
                }
            }
            current.append(row).append('\n');
        }
        if (current.length() > 0) {
            parts.add(current.toString().trim());
        }
        return parts.stream().filter(s -> !s.isBlank()).toList();
    }

    private void flush(List<String> chunks, StringBuilder buffer, String chapter, String title) {
        String content = buffer.toString().trim();
        buffer.setLength(0);
        if (content.isEmpty()) {
            return;
        }
        // 文档大标题、页眉这类零散片段不足最小长度，单独成块只会稀释检索结果
        if (content.length() < MIN_CHUNK_SIZE) {
            log.debug("丢弃过短片段：{}", content);
            return;
        }
        String prefix = prefixOf(chapter, title);
        // 前缀也要算进 400 字预算：先扣掉前缀再切正文。否则「刚好 400 字的块 + 30 字前缀」
        // 会稳定超限——实测库里 4745 个块落在 401~1000 字区间，全是这么来的。
        int budget = Math.max(MAX_CHUNK_SIZE - prefix.length(), MIN_CHUNK_SIZE);
        for (String part : trimToSize(content, budget)) {
            chunks.add(prefix.isEmpty() ? part : prefix + "\n" + part);
        }
    }

    /**
     * 递归切分：按分隔符优先级逐级降级，末级按字符硬切。
     */
    private List<String> splitRecursive(String text, int level, int budget) {
        if (text.length() <= budget) {
            return List.of(text);
        }
        for (int i = level; i < SEPARATORS.length; i++) {
            String separator = SEPARATORS[i];
            if (separator.isEmpty()) {
                return hardCut(text, budget);
            }
            List<String> pieces = splitAfter(text, separator);
            if (pieces.size() <= 1) {
                // 这一级在这个串里根本不出现，直接降级，不做无谓的遍历
                continue;
            }
            List<String> merged = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String piece : pieces) {
                if (piece.length() > budget) {
                    // 单个片段本身就超长（比如一整行表格），先把手上攒的落块，再对这片继续降级
                    if (current.length() > 0) {
                        merged.add(current.toString().trim());
                        current.setLength(0);
                    }
                    merged.addAll(splitRecursive(piece, i + 1, budget));
                    continue;
                }
                if (current.length() + piece.length() > budget) {
                    merged.add(current.toString().trim());
                    current.setLength(0);
                }
                current.append(piece);
            }
            if (current.length() > 0) {
                merged.add(current.toString().trim());
            }
            return merged.stream().filter(s -> !s.isBlank()).toList();
        }
        return hardCut(text, budget);
    }

    /**
     * 按分隔符切开，分隔符留在前一段末尾——句号是上一句的结尾，不该丢。
     */
    private List<String> splitAfter(String text, String separator) {
        List<String> pieces = new ArrayList<>();
        int from = 0;
        int index;
        while ((index = text.indexOf(separator, from)) >= 0) {
            pieces.add(text.substring(from, index + separator.length()));
            from = index + separator.length();
        }
        if (from < text.length()) {
            pieces.add(text.substring(from));
        }
        return pieces;
    }

    /**
     * 兜底：实在没有可用的分隔符，按预算字数硬切。宁可截断也要保证入库的块不超长。
     */
    private List<String> hardCut(String text, int budget) {
        List<String> pieces = new ArrayList<>();
        for (int from = 0; from < text.length(); from += budget) {
            String part = text.substring(from, Math.min(from + budget, text.length())).trim();
            if (!part.isBlank()) {
                pieces.add(part);
            }
        }
        return pieces;
    }

    /**
     * 超长内容再切一次，避免单个块超出嵌入模型的最佳输入长度
     */
    private List<String> trimToSize(String content, int budget) {
        if (content.length() <= budget) {
            return List.of(content);
        }
        return splitRecursive(content, 0, budget);
    }

    /**
     * 块前缀：文档标题 + 章节标题。没有章节的文档不加前缀。
     * <p>
     * 前缀同时参与向量化与关键词检索：既让模型知道这段话出自哪一章，
     * 也让「第二章 校园卡补办」这类标题词能正确指向对应内容，而不是留在目录块里。
     */
    private String prefixOf(String chapter, String title) {
        if (chapter == null || chapter.isBlank()) {
            return "";
        }
        return "【%s · %s】".formatted(title, chapter);
    }

    /**
     * 回退方案：按段落累积，段落过长再按句号切。
     * 表格段同样原子输出（这条路径服务于 OCR 结果和纯散文，OCR 也可能吐出表格行）。
     */
    private List<String> splitByParagraph(List<String> lines) {
        List<String> segments = groupTableLines(lines);
        List<String> chunks = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();

        for (String segment : segments) {
            if (TABLE_ROW_PATTERN.matcher(firstLineOf(segment)).matches()) {
                emitTable(chunks, segment, "", buffer);
                continue;
            }
            if (buffer.length() + segment.length() > MAX_CHUNK_SIZE) {
                if (buffer.length() >= MIN_CHUNK_SIZE) {
                    chunks.addAll(trimToSize(buffer.toString().trim(), MAX_CHUNK_SIZE));
                }
                buffer.setLength(0);
            }
            buffer.append(segment).append('\n');
        }
        if (buffer.length() >= MIN_CHUNK_SIZE) {
            chunks.addAll(trimToSize(buffer.toString().trim(), MAX_CHUNK_SIZE));
        }
        return chunks;
    }

    private String titleOf(String filename) {
        if (filename == null || filename.isBlank()) {
            return "未知文档";
        }
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }
}
