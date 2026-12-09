package com.knowpoint.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowpoint.common.config.KnowpointProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class AiConfig {

    private final KnowpointProperties props;
    private final ObjectMapper objectMapper;

    @Bean
    public AiService aiService() {
        KnowpointProperties.Ai ai = props.getAi();
        boolean hasKey = ai.getApiKey() != null && !ai.getApiKey().isBlank();
        boolean wantMock = "mock".equalsIgnoreCase(ai.getProvider());
        if (wantMock || (!hasKey && !"deepseek".equalsIgnoreCase(ai.getProvider()))) {
            log.info("AI 使用本地规则引擎（未配置 DEEPSEEK_API_KEY 或显式指定 mock）");
            return new MockAiService();
        }
        if (!hasKey) {
            log.warn("AI provider=deepseek 但未配置 DEEPSEEK_API_KEY，自动降级为本地规则引擎");
            return new MockAiService();
        }
        log.info("AI 使用 DeepSeek：{}", ai.getModel());
        return new DeepSeekAiService(props, objectMapper);
    }
}
