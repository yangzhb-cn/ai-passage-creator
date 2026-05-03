package com.yzb.agent.config;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.studio.StudioManager;
import io.agentscope.core.studio.StudioMessageHook;
import org.springframework.stereotype.Component;

/**
 * @author yangzhibin
 * @date 2026/5/2 23:39
 * @description
 */
@Component
public class StudioHookFactory {

    /**
     * 创建 Studio Hook；未启用 Studio 时返回 null。
     */
    public Hook createHook() {
        if (!StudioManager.isInitialized()) {
            return null;
        }
        return new StudioMessageHook(StudioManager.getClient());
    }
}
