package org.example.demo.service;

import org.example.demo.dto.IntegrationRunRequest;
import org.example.demo.vo.IntegrationStatusVO;

/**
 * 数据库接入：把业务库的数据搬进知识库，供检索使用。
 *
 * <p>两件事要分开看：</p>
 * <ul>
 *   <li><b>启用</b>：管理员的一次性决定，落库保存。没启用时任何接入请求都不执行；</li>
 *   <li><b>接入</b>：一次具体的搬运，异步跑，进度可轮询。</li>
 * </ul>
 */
public interface DbIntegrationService {

    /** 当前状态（开关 + 本次进度 + 导出器连通性） */
    IntegrationStatusVO status();

    /** 管理员启用 / 停用；返回最新状态 */
    IntegrationStatusVO setEnabled(boolean enabled, long userId);

    /** 提交一次接入（异步），立刻返回"已开始" */
    IntegrationStatusVO start(IntegrationRunRequest request, long userId);
}
