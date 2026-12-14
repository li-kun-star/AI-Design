package com.aidesign.workspace.agent;

import io.agentscope.core.model.Model;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentScopeConfig {

    @Bean
    public Model creativeChatModel(
            @Value("${app.ai.text.base-url:https://api.deepseek.com/v1}") String baseUrl,
            @Value("${app.ai.text.api-key:}") String apiKey,
            @Value("${app.ai.text.model:deepseek-chat}") String modelName) {
        String normalizedBaseUrl = baseUrl == null ? "https://api.deepseek.com/v1" : baseUrl.trim().replaceAll("/+$", "");
        String effectiveKey = (apiKey == null || apiKey.isBlank()) ? "unconfigured-api-key" : apiKey.trim();
        String effectiveModel = (modelName == null || modelName.isBlank()) ? "deepseek-chat" : modelName.trim();

        return OpenAIChatModel.builder()
                .apiKey(effectiveKey)
                .baseUrl(normalizedBaseUrl)
                .modelName(effectiveModel)
                .stream(true)
                .build();
    }
}
