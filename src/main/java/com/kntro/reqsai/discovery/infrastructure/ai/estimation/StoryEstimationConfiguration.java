package com.kntro.reqsai.discovery.infrastructure.ai.estimation;

import com.kntro.reqsai.discovery.application.port.StoryEstimationPort;
import com.kntro.reqsai.discovery.application.port.TokenUsageRecorderPort;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/** Wires the model-backed story estimation, unless a test already provided a {@link StoryEstimationPort}. */
@Configuration
class StoryEstimationConfiguration {

    @Bean
    @ConditionalOnMissingBean(StoryEstimationPort.class)
    StoryEstimationPort storyEstimation(ObjectProvider<ChatModel> chatModel,
                                          ObjectProvider<OpenAiChatModel> openAiChatModel,
                                          ObjectMapper objectMapper,
                                          TokenUsageRecorderPort tokenUsageRecorder,
                                          @Value("${reqsai.ai.generation.provider:gemini}") String provider) {
        return new LlmStoryEstimationAdapter(provider, chatModel, openAiChatModel, objectMapper, tokenUsageRecorder);
    }
}
