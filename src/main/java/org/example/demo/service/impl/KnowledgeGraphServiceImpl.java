package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.entity.Department;
import org.example.demo.entity.DepartmentAlias;
import org.example.demo.entity.Document;
import org.example.demo.entity.GraphEntity;
import org.example.demo.entity.GraphRelation;
import org.example.demo.entity.Navigation;
import org.example.demo.mapper.DepartmentAliasMapper;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.mapper.GraphEntityMapper;
import org.example.demo.mapper.GraphRelationMapper;
import org.example.demo.mapper.NavigationMapper;
import org.example.demo.service.KnowledgeGraphService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 轻量知识图谱实现。
 *
 * <p>构建策略是「结构化映射」而不是「通用信息抽取」：数据源本身就是表格/关联字段，
 * 直接映射成实体与三元组，既准又不需要模型。代价是覆盖面受限于已有结构化数据，
 * 但这正好符合校园场景——部门、办事事项、课程、教师、教室天然就是实体。
 *
 * <p>查询策略是「问句点名 → 一跳关联」：问句里出现哪个实体，就把它两端的边全取出来。
 * 问「计算机学院负责哪些办事事项」时，问句里只有部门，导航条目是沿边找到的，
 * 这正是纯向量检索做不到的多跳。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeGraphServiceImpl implements KnowledgeGraphService {

    private static final String DEPARTMENT = "DEPARTMENT";
    private static final String NAVIGATION = "NAVIGATION";
    private static final String DOCUMENT = "DOCUMENT";
    private static final String COURSE = "COURSE";
    private static final String TEACHER = "TEACHER";
    private static final String ROOM = "ROOM";

    private static final String OFFERED_BY = "OFFERED_BY";
    private static final String TAUGHT_BY = "TAUGHT_BY";
    private static final String HELD_IN = "HELD_IN";
    private static final String BELONGS_TO = "BELONGS_TO";

    private static final Map<String, String> TYPE_LABELS = Map.of(
            DEPARTMENT, "部门", NAVIGATION, "办事事项", DOCUMENT, "资料",
            COURSE, "课程", TEACHER, "教师", ROOM, "教室");

    private static final Map<String, String> RELATION_LABELS = Map.of(
            OFFERED_BY, "承办", TAUGHT_BY, "授课教师",
            HELD_IN, "上课地点", BELONGS_TO, "归属");

    private final GraphEntityMapper entityMapper;
    private final GraphRelationMapper relationMapper;
    private final DepartmentMapper departmentMapper;
    private final DepartmentAliasMapper aliasMapper;
    private final NavigationMapper navigationMapper;
    private final DocumentMapper documentMapper;
    private final RagProperties properties;

    // ------------------------------------------------------------------
    // 构建
    // ------------------------------------------------------------------

    @Override
    @Transactional
    public Map<String, Object> rebuild() {
        long start = System.currentTimeMillis();
        entityMapper.clearAll();

        // 重建期间用内存索引防止重复插入：唯一索引会拦住重复，但逐条撞索引既慢又会抛异常
        Map<String, Long> entityIndex = new HashMap<>();
        Set<String> tripleIndex = new HashSet<>();
        Map<Long, Long> deptDbToEntity = new HashMap<>();
        Map<String, Long> deptNormToEntity = new HashMap<>();
        // 别名：口头叫法 → 正式部门 DB id。构建时把「后勤管理处」这类对到正式部门
        Map<String, Long> aliasNormToDeptDb = new HashMap<>();
        List<DepartmentAlias> aliases = aliasMapper.selectList(null);
        for (DepartmentAlias alias : aliases) {
            aliasNormToDeptDb.put(normalize(alias.getAlias()), alias.getDepartmentId());
        }
        Set<String> unmatchedDepartments = new LinkedHashSet<>();

        int departments = buildDepartments(entityIndex, deptDbToEntity, deptNormToEntity);
        int navigations = buildNavigations(entityIndex, tripleIndex, deptNormToEntity,
                aliasNormToDeptDb, deptDbToEntity, unmatchedDepartments);
        int documents = buildDocuments(entityIndex, tripleIndex, deptDbToEntity);
        int courses = buildCourses(entityIndex, tripleIndex);

        long cost = System.currentTimeMillis() - start;
        log.info("知识图谱重建完成：部门 {}，办事事项 {}，资料 {}，课程 {}，关系 {}，耗时 {}ms",
                departments, navigations, documents, courses, relationMapper.countAll(), cost);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("departments", departments);
        result.put("navigations", navigations);
        result.put("documents", documents);
        result.put("courses", courses);
        result.put("entities", entityMapper.selectCount(null));
        result.put("relations", relationMapper.countAll());
        result.put("unmatchedDepartments", new ArrayList<>(unmatchedDepartments));
        result.put("costMs", cost);
        return result;
    }

    private int buildDepartments(Map<String, Long> index, Map<Long, Long> deptDbToEntity,
                                 Map<String, Long> deptNormToEntity) {
        List<Department> list = departmentMapper.selectList(new LambdaQueryWrapper<Department>()
                .eq(Department::getDeleted, 0));
        int count = 0;
        for (Department dept : list) {
            Long entityId = upsert(index, DEPARTMENT, dept.getName(), dept.getId(), null);
            if (entityId != null) {
                deptDbToEntity.put(dept.getId(), entityId);
                deptNormToEntity.put(normalize(dept.getName()), entityId);
                count++;
            }
        }
        return count;
    }

    private int buildNavigations(Map<String, Long> index, Set<String> triples,
                                 Map<String, Long> deptNormToEntity,
                                 Map<String, Long> aliasNormToDeptDb,
                                 Map<Long, Long> deptDbToEntity,
                                 Set<String> unmatchedDepartments) {
        List<Navigation> list = navigationMapper.selectList(new LambdaQueryWrapper<Navigation>()
                .eq(Navigation::getDeleted, 0));
        int count = 0;
        for (Navigation nav : list) {
            Long navId = upsert(index, NAVIGATION, nav.getTitle(), null, null);
            if (navId == null) {
                continue;
            }
            count++;
            // 导航条目的 department 是部门名字符串，不是外键：先正式名、再别名、最后包含匹配
            Long deptEntityId = matchDepartmentEntity(nav.getDepartment(), deptNormToEntity,
                    aliasNormToDeptDb, deptDbToEntity);
            if (deptEntityId == null && nav.getDepartment() != null && !nav.getDepartment().isBlank()) {
                // 兜底：给这个叫法建独立部门节点，边不能丢；同时上报，交给管理员确认正式归属。
                // 用 props 标记 canonical=false，统计时能单独捞出来
                String label = nav.getDepartment().trim();
                deptEntityId = upsert(index, DEPARTMENT, label, null,
                        "{\"canonical\":false,\"source\":\"navigation\"}");
                if (deptEntityId != null) {
                    unmatchedDepartments.add(label);
                }
            }
            if (deptEntityId != null) {
                relate(triples, navId, deptEntityId, OFFERED_BY, null);
            }
        }
        return count;
    }

    private int buildDocuments(Map<String, Long> index, Set<String> triples,
                               Map<Long, Long> deptDbToEntity) {
        List<Document> list = documentMapper.selectList(new LambdaQueryWrapper<Document>()
                .eq(Document::getDeleted, 0)
                .isNotNull(Document::getDepartmentId));
        int count = 0;
        for (Document doc : list) {
            String name = doc.getFilename();
            if (name == null || name.isBlank()) {
                continue;
            }
            Long docId = upsert(index, DOCUMENT, name, doc.getDepartmentId(), null);
            if (docId == null) {
                continue;
            }
            count++;
            Long deptEntityId = deptDbToEntity.get(doc.getDepartmentId());
            if (deptEntityId != null) {
                relate(triples, docId, deptEntityId, BELONGS_TO, null);
            }
        }
        return count;
    }

    /**
     * 课表 CSV → 课程 / 教师 / 教室 + 两条边。
     * <p>
     * 目录不存在时静默跳过：图谱的主数据是部门和导航，课程只是锦上添花，
     * 少了它不影响多跳能力的演示。
     */
    private int buildCourses(Map<String, Long> index, Set<String> triples) {
        Path csv = locateCourseCsv();
        if (csv == null) {
            log.info("未找到课表 CSV，跳过课程实体构建（不影响部门/导航图谱）");
            return 0;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("读取课表 CSV 失败，跳过课程实体：{}", e.getMessage());
            return 0;
        }
        int count = 0;
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null || line.isBlank()) {
                continue;
            }
            // 表头可能带 BOM，行内没有引号字段，直接按逗号切
            String[] cells = line.split(",", -1);
            if (cells.length < 8) {
                continue;
            }
            String course = clean(cells[4]);
            String teacher = clean(cells[5]);
            String room = clean(cells[7]);
            if (course.isEmpty()) {
                continue;
            }
            String props = "{\"weekday\":\"" + clean(cells[1]) + "\",\"period\":\"" + clean(cells[2])
                    + "\",\"time\":\"" + clean(cells[3]) + "\",\"weeks\":\"" + clean(cells[6]) + "\"}";
            Long courseId = upsert(index, COURSE, course, null, props);
            if (courseId == null) {
                continue;
            }
            count++;
            if (!teacher.isEmpty()) {
                Long teacherId = upsert(index, TEACHER, teacher, null, null);
                if (teacherId != null) {
                    relate(triples, courseId, teacherId, TAUGHT_BY, props);
                }
            }
            if (!room.isEmpty()) {
                Long roomId = upsert(index, ROOM, room, null, null);
                if (roomId != null) {
                    relate(triples, courseId, roomId, HELD_IN, props);
                }
            }
        }
        return count;
    }

    private Path locateCourseCsv() {
        String[] candidates = {
                properties.getGraph().getDataDir(),
                "student_data",
                "../student_data"
        };
        for (String root : candidates) {
            if (root == null || root.isBlank()) {
                continue;
            }
            Path dir = Paths.get(root, "03_课表");
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (var stream = Files.list(dir)) {
                return stream.filter(p -> p.getFileName().toString().endsWith(".csv"))
                        .filter(p -> p.getFileName().toString().contains("明细"))
                        .findFirst()
                        .orElse(null);
            } catch (IOException ignored) {
                // 目录读不了就试下一个候选
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    @Override
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("entities", entityMapper.countByType());
        result.put("relations", relationMapper.countByRelation());
        result.put("totalEntities", entityMapper.selectCount(null));
        result.put("totalRelations", relationMapper.countAll());
        result.put("unmatchedDepartments", aliasMapper.unmatchedGraphDepartments());
        return result;
    }

    @Override
    public String contextFor(String question) {
        if (!properties.getGraph().isEnabled() || question == null || question.isBlank()) {
            return null;
        }
        String normalized = normalize(question);
        if (normalized.length() < 2) {
            return null;
        }
        List<GraphEntity> matched = entityMapper.matchInQuestion(
                withAliasExpansion(normalized), properties.getGraph().getMaxMatched());
        if (matched.isEmpty()) {
            return null;
        }
        List<Long> ids = matched.stream().map(GraphEntity::getId).toList();
        List<Map<String, Object>> edges = relationMapper.edgesOf(
                ids, properties.getGraph().getMaxEdges());
        if (edges.isEmpty()) {
            return null;
        }

        LinkedHashSet<String> lines = new LinkedHashSet<>();
        for (Map<String, Object> edge : edges) {
            String line = formatEdge(edge);
            if (line != null) {
                lines.add(line);
            }
            if (lines.size() >= properties.getGraph().getMaxContextLines()) {
                break;
            }
        }
        if (lines.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("【知识图谱补充】以下是校园知识图谱里与问题实体直接关联的事实，")
                .append("可用于回答跨实体的问题（如“某学院负责哪些事项”“某课在哪上”）。")
                .append("注意：这些事实来自图谱，不是文档，回答时无需标注 [n] 引用：");
        for (String line : lines) {
            sb.append("\n- ").append(line);
        }
        return sb.toString();
    }

    @Override
    public Map<String, Object> explain(String question) {
        String normalized = question == null ? "" : normalize(question);
        List<GraphEntity> matched = normalized.length() < 2
                ? List.of()
                : entityMapper.matchInQuestion(withAliasExpansion(normalized),
                        properties.getGraph().getMaxMatched());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("normalized", normalized);
        result.put("matched", matched.stream().map(e -> Map.of(
                "type", e.getType(), "name", e.getName())).toList());
        if (!matched.isEmpty()) {
            List<Long> ids = matched.stream().map(GraphEntity::getId).toList();
            result.put("edges", relationMapper.edgesOf(ids, properties.getGraph().getMaxEdges()));
        }
        result.put("context", contextFor(question));
        return result;
    }

    /**
     * 一条边渲染成中文事实。source/target 谁在问句里都行，统一按「主语—关系→ 宾语」写，
     * 模型读得懂，人也读得懂。
     */
    private String formatEdge(Map<String, Object> edge) {
        String relation = String.valueOf(edge.get("relation"));
        String label = RELATION_LABELS.getOrDefault(relation, relation);
        String source = String.valueOf(edge.get("source_name"));
        String target = String.valueOf(edge.get("target_name"));
        String sourceType = TYPE_LABELS.getOrDefault(String.valueOf(edge.get("source_type")), "");
        String targetType = TYPE_LABELS.getOrDefault(String.valueOf(edge.get("target_type")), "");
        if (source.isBlank() || target.isBlank()) {
            return null;
        }
        String props = edge.get("props") == null ? "" : String.valueOf(edge.get("props"));
        String detail = props.isEmpty() ? "" : "（" + props + "）";
        return source + "（" + sourceType + "）—" + label + "→ " + target + "（" + targetType + "）" + detail;
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private Long upsert(Map<String, Long> index, String type, String name, Long departmentId, String props) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String norm = normalize(name);
        if (norm.length() < 2) {
            return null;
        }
        String key = type + "|" + norm;
        Long existing = index.get(key);
        if (existing != null) {
            return existing;
        }
        GraphEntity entity = new GraphEntity();
        entity.setType(type);
        entity.setName(name.trim());
        entity.setNormKey(norm);
        entity.setDepartmentId(departmentId);
        entity.setProps(props);
        entityMapper.insert(entity);
        index.put(key, entity.getId());
        return entity.getId();
    }

    private void relate(Set<String> triples, Long sourceId, Long targetId, String relation, String props) {
        if (sourceId == null || targetId == null || sourceId.equals(targetId)) {
            return;
        }
        String key = sourceId + "|" + targetId + "|" + relation;
        if (!triples.add(key)) {
            return;
        }
        GraphRelation edge = new GraphRelation();
        edge.setSourceId(sourceId);
        edge.setTargetId(targetId);
        edge.setRelation(relation);
        edge.setProps(props);
        edge.setWeight(1.0);
        relationMapper.insert(edge);
    }

    /**
     * 用导航里的部门名字符串找部门实体。先精确命中，再退化为双向包含：
     * 导航写「学生工作处（部）」而部门表是「学生工作处」时要能对上。
     */
    /**
     * 用导航里的部门名字符串找部门实体。三级匹配：正式名 → 别名表 → 双向包含。
     * 包含匹配取名字最长的那个，避免「教务处」被更短的「教务」抢走。
     */
    private Long matchDepartmentEntity(String departmentName, Map<String, Long> deptNormToEntity,
                                       Map<String, Long> aliasNormToDeptDb,
                                       Map<Long, Long> deptDbToEntity) {
        if (departmentName == null || departmentName.isBlank()) {
            return null;
        }
        String norm = normalize(departmentName);
        Long exact = deptNormToEntity.get(norm);
        if (exact != null) {
            return exact;
        }
        // 别名：口头叫法 → 正式部门 DB id → 该部门的图谱实体
        Long aliasDeptDbId = aliasNormToDeptDb.get(norm);
        if (aliasDeptDbId != null) {
            Long entityId = deptDbToEntity.get(aliasDeptDbId);
            if (entityId != null) {
                return entityId;
            }
        }
        // 双向包含：取名字最长的那个部门
        String bestNorm = null;
        Long bestId = null;
        for (Map.Entry<String, Long> entry : deptNormToEntity.entrySet()) {
            String deptNorm = entry.getKey();
            if (norm.contains(deptNorm) || deptNorm.contains(norm)) {
                if (bestNorm == null || deptNorm.length() > bestNorm.length()) {
                    bestNorm = deptNorm;
                    bestId = entry.getValue();
                }
            }
        }
        return bestId;
    }

    /**
     * 问句里的别名补全成正式部门名再匹配。
     * <p>
     * 例：问「后勤管理处负责什么」，图谱节点是「后勤保障与安全保卫处」，
     * 原名子串匹配不到；把正式名追加进匹配串，就能落到同一个节点上。
     * 只在问句真的出现别名时才追加，不会污染普通问题。
     */
    private String withAliasExpansion(String normalized) {
        List<DepartmentAlias> aliases = aliasMapper.selectList(null);
        if (aliases.isEmpty()) {
            return normalized;
        }
        StringBuilder sb = new StringBuilder(normalized);
        boolean expanded = false;
        for (DepartmentAlias alias : aliases) {
            String aliasNorm = normalize(alias.getAlias());
            if (aliasNorm.length() < 2 || !normalized.contains(aliasNorm)) {
                continue;
            }
            Department dept = departmentMapper.selectById(alias.getDepartmentId());
            if (dept == null || dept.getName() == null) {
                continue;
            }
            // 用空格隔开，避免两个归一化串首尾相接产生误匹配
            sb.append(' ').append(normalize(dept.getName()));
            expanded = true;
        }
        return expanded ? sb.toString() : normalized;
    }

    /** 归一化：只保留字母与数字（含中文），小写。标点、空白、括号一律去掉 */
    private String normalize(String text) {        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    /** CSV 单元格清理：去 BOM 与首尾空白 */
    private String clean(String cell) {
        if (cell == null) {
            return "";
        }
        return cell.replace("\uFEFF", "").trim();
    }
}
