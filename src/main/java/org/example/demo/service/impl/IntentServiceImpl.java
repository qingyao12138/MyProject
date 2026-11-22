package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.entity.Navigation;
import org.example.demo.enums.IntentType;
import org.example.demo.mapper.NavigationMapper;
import org.example.demo.service.IntentService;
import org.example.demo.util.ChineseTokenizer;
import org.example.demo.vo.IntentRoute;
import org.example.demo.vo.NavigationVO;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 基于规则的意图识别。
 * <p>
 * 没有引入额外的分类模型，原因有三：本地 7B 模型做分类的延迟（300ms 上下）和收益不成正比；
 * 规则判定的依据可以直接写进日志，出问题能查；校园场景的意图词表有限且稳定。
 * <p>
 * 判定顺序为「寒暄 → 导航 → 知识问答」，前两类都不进入向量检索。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntentServiceImpl implements IntentService {

    private static final Pattern PUNCTUATION = Pattern.compile("[\\s，。！？、；：,.!?;:~～\\-]");

    /**
     * 能力问句。只收「整句在问系统自己」的说法，并且都带「你」字——
     * 原来的「怎么用」「使用说明」「能做什么」「能干什么」是纯业务高频词：
     * 「图书馆自助借还机怎么用」「校园卡能做什么」「教务系统使用说明」
     * 全部会被判成寒暄，直接回一段自我介绍，根本不进检索。
     */
    private static final List<String> CAPABILITY = List.of(
            "你是谁", "你叫什么", "你能做什么", "你会什么", "你能干什么", "自我介绍");

    private static final List<String> GREETINGS = List.of(
            "你好", "您好", "你们好", "hi", "hello", "嗨", "哈喽", "早上好", "上午好", "下午好", "晚上好", "在吗", "在么", "有人吗");

    private static final List<String> THANKS = List.of(
            "谢谢", "感谢", "多谢", "辛苦了", "thanks", "thankyou");

    private static final List<String> FAREWELLS = List.of(
            "再见", "拜拜", "bye", "下次聊", "先这样");

    /**
     * 细节追问词。出现这些词，说明用户要的是文档里的具体条款（金额、时限、条件），
     * 办事导航里的步骤满足不了，应该走知识问答。
     */
    private static final List<String> DETAIL_WORDS = List.of(
            "多少", "几点", "多久", "几天", "几个工作日", "什么时候", "条件", "要求", "规定", "标准",
            "比例", "费用", "收费", "能不能", "可以吗", "可不可以", "是否", "为什么", "区别",
            "期限", "上限", "材料", "电话", "哪个", "哪些", "怎么算", "如何计算");

    /**
     * 导航匹配的最低得分：命中标题词数 / 标题词总数。
     * <p>
     * 取 0.6 而不是 0.5：两个词的标题命中一个只得 0.5，会让「校园卡丢了怎么挂失」
     * 命中「补办校园卡」这条导航——两者是不同的事，应当交给知识库回答。
     */
    private static final double NAVIGATION_THRESHOLD = 0.6;

    private static final String REPLY_CAPABILITY = """
            我是校园智能助手，可以帮你做三件事：
            1. 查制度和通知，比如「国家奖学金一年多少钱」「图书馆最多能借几本书」；
            2. 查办事流程，比如「补办校园卡」「宿舍报修」，会直接给出步骤和办理地点；
            3. 翻之前的问答，左侧按会话列了历史记录。

            直接说想问什么或者想办什么就行。
            """;

    private static final String REPLY_GREETING = """
            你好，我是校园智能助手。可以查制度规定、办事流程和校园通知，
            比如「补办校园卡需要多少钱」「图书馆能借几本书」。
            """;

    private static final String REPLY_THANKS = "不客气。还有想问的随时说。";

    private static final String REPLY_FAREWELL = "好，需要的时候再来。";

    private final NavigationMapper navigationMapper;
    private final ChineseTokenizer tokenizer;

    @Override
    public IntentRoute route(String question) {
        if (question == null || question.isBlank()) {
            return IntentRoute.of(IntentType.CHITCHAT, "空问题");
        }
        String text = PUNCTUATION.matcher(question.toLowerCase()).replaceAll("");

        IntentRoute chitchat = matchChitchat(text);
        if (chitchat != null) {
            return chitchat;
        }

        Match match = bestNavigation(text);
        if (match != null && match.score >= NAVIGATION_THRESHOLD) {
            // 命中导航条目但同时问了具体条款，说明用户要的是文档内容而不是办理步骤
            String detail = firstContains(text, DETAIL_WORDS);
            if (detail != null) {
                return IntentRoute.of(IntentType.KNOWLEDGE,
                        "命中导航「" + match.navigation.getTitle() + "」但含细节追问词「" + detail + "」");
            }
            return IntentRoute.navigation(match.navigation, match.score,
                    "命中导航「" + match.navigation.getTitle() + "」，覆盖率 " + String.format("%.2f", match.score));
        }

        return IntentRoute.of(IntentType.KNOWLEDGE, "未命中寒暄与导航规则");
    }

    // ------------------------------------------------------------------
    // 寒暄识别
    // ------------------------------------------------------------------

    /**
     * 寒暄判定要求整句话基本就是寒暄语：去掉命中词后剩余不超过 2 个字。
     * 只按关键词包含判断会把「你好，补办校园卡要多少钱」误判成打招呼。
     */
    private IntentRoute matchChitchat(String text) {
        // 与问候/致谢/告别同一套守卫：能力问句基本是整句，去掉命中词后只允许少量语气词。
        // 这条守卫原来只对后三支生效，独独漏了能力问句——结果「XX 怎么用」全被吃掉。
        String capability = firstContains(text, CAPABILITY);
        if (capability != null && residualLength(text, capability) <= 6) {
            return IntentRoute.chitchat("询问系统能力「" + capability + "」", REPLY_CAPABILITY);
        }

        String greeting = firstContains(text, GREETINGS);
        if (greeting != null && residualLength(text, greeting) <= 2) {
            return IntentRoute.chitchat("问候语「" + greeting + "」", REPLY_GREETING);
        }

        String thanks = firstContains(text, THANKS);
        if (thanks != null && residualLength(text, thanks) <= 3) {
            return IntentRoute.chitchat("致谢「" + thanks + "」", REPLY_THANKS);
        }

        String farewell = firstContains(text, FAREWELLS);
        if (farewell != null && residualLength(text, farewell) <= 3) {
            return IntentRoute.chitchat("告别「" + farewell + "」", REPLY_FAREWELL);
        }
        return null;
    }

    private int residualLength(String text, String hit) {
        return text.replace(hit, "").length();
    }

    // ------------------------------------------------------------------
    // 导航匹配
    // ------------------------------------------------------------------

    private Match bestNavigation(String text) {
        List<String> questionTerms = tokenizer.terms(text);
        if (questionTerms.isEmpty()) {
            return null;
        }

        List<Navigation> items = navigationMapper.selectList(
                new LambdaQueryWrapper<Navigation>().orderByAsc(Navigation::getId));

        Match best = null;
        for (Navigation item : items) {
            List<String> titleTerms = tokenizer.terms(item.getTitle());
            if (titleTerms.isEmpty()) {
                continue;
            }
            long hit = titleTerms.stream().filter(questionTerms::contains).count();
            if (hit == 0) {
                continue;
            }
            double score = (double) hit / titleTerms.size();
            if (best == null || score > best.score) {
                best = new Match(toVO(item), score);
            }
        }
        return best;
    }

    private String firstContains(String text, List<String> words) {
        for (String word : words) {
            if (text.contains(word)) {
                return word;
            }
        }
        return null;
    }

    private NavigationVO toVO(Navigation navigation) {
        NavigationVO vo = new NavigationVO();
        vo.setId(navigation.getId());
        vo.setTitle(navigation.getTitle());
        vo.setSteps(navigation.getSteps());
        vo.setMaterials(navigation.getMaterials());
        vo.setDepartment(navigation.getDepartment());
        vo.setContact(navigation.getContact());
        vo.setSource(navigation.getSource());
        vo.setCreateTime(navigation.getCreateTime());
        return vo;
    }

    /**
     * 问题词与某个导航条目标题的匹配结果
     */
    private record Match(NavigationVO navigation, double score) {
    }
}
