package com.kntro.reqsai.discovery.infrastructure.ai.followup;

import com.kntro.reqsai.discovery.application.port.SessionFollowUpPort;
import com.kntro.reqsai.discovery.application.port.TokenUsageRecorderPort;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/** Wires the model-backed session follow-up, unless a test already provided a {@link SessionFollowUpPort}. */
@Configuration
class SessionFollowUpConfiguration {

    @Bean
    @ConditionalOnMissingBean(SessionFollowUpPort.class)
    SessionFollowUpPort sessionFollowUp(ObjectProvider<ChatModel> chatModel,
                                          ObjectProvider<OpenAiChatModel> openAiChatModel,
                                          ObjectMapper objectMapper,
                                          TokenUsageRecorderPort tokenUsageRecorder,
                                          @Value("${reqsai.ai.generation.provider:gemini}") String provider) {
        return new LlmSessionFollowUpAdapter(provider, chatModel, openAiChatModel, objectMapper, tokenUsageRecorder);
    }
}
