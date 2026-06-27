package com.xync.service.impl;

import com.xync.config.AIGCConfig;
import com.xync.pojo.AIGCConversation;
import com.xync.pojo.Waybill;
import com.xync.service.AIGCService;
import com.xync.service.WaybillService;
import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AIGCServiceImpl implements AIGCService {

    private static final Logger logger = LoggerFactory.getLogger(AIGCServiceImpl.class);

    @Resource
    private AIGCConfig aigcConfig;

    @Autowired
    private WaybillService waybillService;

    private final OkHttpClient httpClient;

    public AIGCServiceImpl() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build();
    }

    @Override
    public String chatWithAI(String question, Integer userId, Integer waybillId) {
        logger.error("【调试】进入 chatWithAI 方法，问题：{}", question);
        logger.error("【调试】问题包含'收费'：{}", question.contains("收费"));
        logger.error("【调试】问题包含'价格'：{}", question.contains("价格"));
        logger.error("【调试】问题包含'运单'：{}", question.contains("运单"));
        logger.error("【调试】问题包含'延迟'：{}", question.contains("延迟"));
        logger.error("【调试】问题包含'取消'：{}", question.contains("取消"));

        try {
            logger.info("=== 开始处理 AI 聊天请求 ===");
            logger.info("用户 ID: {}, 运单 ID: {}, 问题：{}", userId, waybillId, question);

            // 智能预设回复（按优先级匹配）
            // 1. 问候语
            if (question.contains("你好") || question.contains("您好")) {
                logger.info("匹配到问候语，使用预设回复");
                return "您好！我是无人机配送系统的 AI 客服，很高兴为您服务！请问有什么可以帮您？";
            }
            // 2. 价格收费
            else if (question.contains("价格") || question.contains("收费") || question.contains("多少钱") || question.contains("费用")) {
                logger.info("匹配到价格相关问题，使用预设回复");
                logger.info("问题内容：{}", question);
                String reply = "我们的收费标准如下：\n1. 轻型无人机（<2kg）：起步价 10 元\n2. 中型无人机（2-5kg）：起步价 20 元\n3. 重型无人机（>5kg）：起步价 30 元\n具体价格会根据距离和重量计算。";
                logger.info("返回预设回复：{}", reply);
                return reply;
            }
            // 3. 运单延迟
            else if (question.contains("延迟") || question.contains("延误") || question.contains("迟到")) {
                logger.info("匹配到延迟相关问题，使用预设回复");
                return "非常抱歉您的运单延迟了。请您提供运单号，我立即为您查询具体情况并协调处理。如果是天气等不可抗力因素导致的延迟，我们会及时通知您并重新安排配送时间。";
            }
            // 4. 取消运单
            else if (question.contains("取消") || question.contains("退货") || question.contains("撤销")) {
                logger.info("匹配到取消运单问题，使用预设回复");
                return "取消运单很简单，请按以下步骤操作：\n\n" +
                        "1️⃣ 进入'我的运单'页面\n" +
                        "2️⃣ 找到需要取消的运单\n" +
                        "3️⃣ 点击'取消运单'按钮\n" +
                        "4️⃣ 确认取消即可\n\n" +
                        "⚠️ 注意：只有状态为'待审核'或'已调度'的运单可以取消，'运送中'的运单无法取消。如有其他问题，欢迎随时咨询！";
            }
            // 5. 查询运单状态（包含"运单"和"查询"）
            else if (question.contains("运单") && question.contains("查询")) {
                logger.info("匹配到运单查询问题，引导用户提供运单号");
                return "您好！查询运单状态很简单，请告诉我您的运单号（如：WB20231201001），我立即为您查询！";
            }
            // 6. 包含"运单"但没有运单号（最后匹配）
            else if (question.contains("运单")) {
                // 尝试从问题中提取运单号
                java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("[A-Z0-9]{10,}", java.util.regex.Pattern.CASE_INSENSITIVE);
                java.util.regex.Matcher matcher = pattern.matcher(question);
                if (matcher.find()) {
                    String waybillCode = matcher.group();
                    logger.info("从问题中识别到运单号：{}", waybillCode);

                    // 查询该运单
                    java.util.List<com.xync.pojo.Waybill> waybills = searchWaybillByCode(waybillCode, userId);
                    if (waybills != null && !waybills.isEmpty()) {
                        com.xync.pojo.Waybill waybill = waybills.get(0);
                        logger.info("找到运单：{}, 状态：{}", waybill.getWaybillCode(), waybill.getStatus());

                        String[] statusNames = {"待审核", "已调度", "运送中", "已送达", "已取消"};
                        String statusName = (waybill.getStatus() >= 0 && waybill.getStatus() < statusNames.length)
                                ? statusNames[waybill.getStatus()] : "未知";

                        return String.format("已为您找到运单 %s：\n📦 货物：%s\n🚁 状态：%s\n📍 起点：%s\n📍 终点：%s\n\n请问还有其他可以帮您吗？",
                                waybill.getWaybillCode(),
                                waybill.getGoodsName(),
                                statusName,
                                waybill.getStartAddress(),
                                waybill.getEndAddress());
                    }
                }
                logger.info("未找到匹配的运单");
                return "抱歉，未找到您提供的运单信息。请检查运单号是否正确，或联系人工客服寻求帮助。";
            }

            // 7. 其他问题，调用阿里云 API
            // 构建系统提示词
            String systemPrompt = buildSystemPrompt(waybillId);
            logger.info("系统提示词：{}", systemPrompt);

            // 调用阿里云通义千问 API
            logger.info("正在调用阿里云 API...");
            String response = callTongyiAPI(systemPrompt, question);
            logger.info("API 调用成功，回复：{}", response);

            // 保存对话记录
            if (userId != null) {
                AIGCConversation conversation = new AIGCConversation();
                conversation.setUserId(userId);
                conversation.setQuestion(question);
                conversation.setAnswer(response);
                conversation.setConversationType("CUSTOMER_SERVICE");
                conversation.setWaybillId(waybillId);
                conversation.setCreateTime(LocalDateTime.now());
                saveConversation(conversation);
            }

            return response;
        } catch (Exception e) {
            logger.error("AI 聊天失败，异常信息：", e);
            logger.error("异常类型：{}", e.getClass().getName());
            logger.error("异常消息：{}", e.getMessage());
            return "抱歉，系统暂时无法响应。您可以拨打客服电话：400-XXX-XXXX 寻求帮助。";
        }
    }

    @Override
    public java.util.List<com.xync.pojo.Waybill> searchWaybillByCode(String waybillCode, Integer userId) {
        try {
            // 查询该用户下匹配运单号的运单
            java.util.List<com.xync.pojo.Waybill> waybills = waybillService.listByCondition(waybillCode, null, null, userId);
            logger.info("查询运单号：{}, 用户 ID: {}, 结果数：{}", waybillCode, userId, waybills.size());
            return waybills;
        } catch (Exception e) {
            logger.error("查询运单失败", e);
            return new java.util.ArrayList<>();
        }
    }

    @Override
    public Double analyzeSentiment(String text) {
        try {
            String prompt = "请分析以下文本的情感倾向，返回一个 0-1 之间的分数，1 表示非常积极，0 表示非常消极：" + text;
            String response = callTongyiAPI(prompt, "");
            // 解析返回的分数
            return parseSentimentScore(response);
        } catch (Exception e) {
            logger.error("情感分析失败", e);
            return 0.5;
        }
    }

    @Override
    public String recommendDroneType(BigDecimal weight, String startAddress, String endAddress) {
        try {
            String prompt = String.format(
                    "作为无人机配送系统的智能推荐助手，请根据以下信息推荐合适的无人机类型：\n" +
                            "货物重量：%.2f kg\n" +
                            "起点：%s\n" +
                            "终点：%s\n\n" +
                            "请从以下四种类型中选择最合适的：\n" +
                            "1. 轻型配送无人机：载重0-30kg，配送距离0-400km，适用于外卖、药品、小件快递、文件\n" +
                            "2. 中型配送无人机：载重30-60kg，配送距离0-600km，适用于生活用品、生鲜、医疗物资\n" +
                            "3. 重型配送无人机：载重60-100kg，配送距离0-800km，适用于批量物资、商超补给、工程材料\n" +
                            "4. 应急型配送无人机：载重1-100kg，配送距离0-1000km，适用于救灾物资、大型设备、紧急补给，具有最高级别安全防护\n\n" +
                            "请说明推荐理由，包括：载重匹配度、距离适应性、特殊需求考虑等。",
                    weight, startAddress, endAddress
            );

            return callTongyiAPI(prompt, "");
        } catch (Exception e) {
            logger.error("推荐失败", e);
            return "根据您的货物信息，建议选择中型无人机进行配送。";
        }
    }

    @Override
    public String generateReport(Integer userId, String reportType, String dateRange) {
        try {
            String prompt = String.format(
                    "请为无人机配送系统生成%s报告，时间范围：%s。\n" +
                            "报告应包含：运单统计、异常分析、用户满意度、优化建议等。",
                    reportType, dateRange
            );

            return callTongyiAPI(prompt, "");
        } catch (Exception e) {
            logger.error("报告生成失败", e);
            return "报告生成失败，请稍后重试。";
        }
    }

    @Override
    public List<AIGCConversation> getUserConversations(Integer userId, Integer limit) {
        // TODO: 从数据库查询
        return new ArrayList<>();
    }

    @Override
    public void saveConversation(AIGCConversation conversation) {
        // TODO: 保存到数据库
        logger.info("保存对话记录：{}", conversation.getQuestion());
    }

    // ========== 核心方法：调用阿里云通义千问 API ==========

    private String callTongyiAPI(String systemPrompt, String userQuestion) throws IOException {
        logger.info("开始构建 API 请求...");
        logger.info("API URL: {}", aigcConfig.getApiUrl());
        logger.info("API Key: {}", aigcConfig.getApiKey() != null ? "已配置" : "未配置");
        logger.info("模型：{}", aigcConfig.getModel());

        JSONObject requestBody = new JSONObject();

        // 阿里云百炼平台请求格式
        requestBody.put("model", aigcConfig.getModel());

        // 构建消息
        JSONArray messages = new JSONArray();

        // 系统提示词
        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", systemPrompt));
        }

        // 用户问题
        messages.put(new JSONObject()
                .put("role", "user")
                .put("content", userQuestion));

        requestBody.put("input", new JSONObject().put("messages", messages));

        // 参数设置
        JSONObject parameters = new JSONObject();
        parameters.put("temperature", 0.7);
        parameters.put("max_tokens", 1024);
        requestBody.put("parameters", parameters);

        logger.info("请求体：{}", requestBody.toString());

        RequestBody body = RequestBody.create(
                requestBody.toString(),
                MediaType.parse("application/json")
        );

        Request request = new Request.Builder()
                .url(aigcConfig.getApiUrl())
                .addHeader("Authorization", "Bearer " + aigcConfig.getApiKey())
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        logger.info("发送 HTTP 请求...");
        try (Response response = httpClient.newCall(request).execute()) {
            logger.info("收到响应，状态码：{}", response.code());

            if (!response.isSuccessful()) {
                String errorMsg = response.body() != null ? response.body().string() : "未知错误";
                logger.error("HTTP 请求失败：{}, 错误信息：{}", response.code(), errorMsg);
                throw new IOException("API 调用失败 (" + response.code() + "): " + errorMsg);
            }

            String responseBody = response.body().string();
            logger.info("响应体：{}", responseBody);

            JSONObject jsonResponse = new JSONObject(responseBody);

            // 解析阿里云通义千问返回结果（正确格式）
            if (jsonResponse.has("output")) {
                JSONObject output = jsonResponse.getJSONObject("output");

                // 通义千问的回复在 text 字段
                if (output.has("text")) {
                    String content = output.getString("text");
                    logger.info("解析成功，AI 回复：{}", content);
                    return content;
                }
            }

            logger.error("API 返回格式异常，完整响应：{}", jsonResponse.toString());
            throw new IOException("API 返回格式异常");
        }
    }

    // ========== 辅助方法 ==========

    private String buildSystemPrompt(Integer waybillId) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是无人机货物运送系统的智能客服助手。\n");
        sb.append("你的职责：\n");
        sb.append("1. 回答用户关于运单状态的咨询\n");
        sb.append("2. 处理售后问题和投诉\n");
        sb.append("3. 提供专业、友好、准确的回复\n");
        sb.append("4. 遇到无法处理的问题时，建议用户联系人工客服\n\n");

        if (waybillId != null) {
            Waybill waybill = waybillService.getWaybillDetail(waybillId);
            if (waybill != null) {
                sb.append("当前运单信息：\n");
                sb.append("运单号：").append(waybill.getWaybillCode()).append("\n");
                sb.append("状态：").append(waybill.getStatus()).append("\n");
                sb.append("起点：").append(waybill.getStartAddress()).append("\n");
                sb.append("终点：").append(waybill.getEndAddress()).append("\n");
            }
        }

        return sb.toString();
    }

    private String buildAnalysisPrompt(Waybill waybill) {
        StringBuilder sb = new StringBuilder();
        sb.append("请作为无人机配送系统的风控专家，分析以下运单的潜在风险：\n\n");
        sb.append("运单号：").append(waybill.getWaybillCode()).append("\n");
        sb.append("货物：").append(waybill.getGoodsName()).append("\n");
        sb.append("重量：").append(waybill.getGoodsWeight()).append("kg\n");
        sb.append("起点：").append(waybill.getStartAddress()).append("\n");
        sb.append("终点：").append(waybill.getEndAddress()).append("\n");
        sb.append("当前状态：").append(waybill.getStatus()).append("\n\n");
        sb.append("请从以下维度分析：\n");
        sb.append("1. 配送时效风险\n");
        sb.append("2. 货物安全风险\n");
        sb.append("3. 天气影响评估\n");
        sb.append("4. 无人机适配性\n");
        sb.append("5. 优化建议");

        return sb.toString();
    }

    private String calculateRiskLevel(Waybill waybill, Double sentimentScore) {
        // 简单风险评估逻辑
        if (waybill.getStatus() == 3 || sentimentScore < 0.3) {
            return "HIGH";
        } else if (waybill.getStatus() == 1 || sentimentScore < 0.5) {
            return "MEDIUM";
        } else {
            return "LOW";
        }
    }

    private Double parseSentimentScore(String response) {
        try {
            // 从 AI 回复中提取 0-1 的分数
            String numberStr = response.replaceAll("[^0-9.]", "");
            return Double.parseDouble(numberStr);
        } catch (Exception e) {
            return 0.5;
        }
    }
}
