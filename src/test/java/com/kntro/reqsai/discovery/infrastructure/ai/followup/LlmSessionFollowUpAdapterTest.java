package com.kntro.reqsai.discovery.infrastructure.ai.followup;

import com.kntro.reqsai.discovery.application.port.SessionFollowUpRequest;
import com.kntro.reqsai.discovery.application.port.TokenUsageRecorderPort;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.shared.application.ai.AiFeature;
import com.kntro.reqsai.shared.application.ai.AiUsageScope;
import com.kntro.reqsai.shared.application.ai.TokenUsage;
import com.kntro.reqsai.shared.domain.exception.InfrastructureException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Discovery: session follow-up adapter")
class LlmSessionFollowUpAdapterTest {

    private static final SessionFollowUpRequest REQUEST = new SessionFollowUpRequest(
            "es-PE", "[Ana (Cliente)]: SECRETO del cliente", List.of(), List.of());
    private static final String REPLY = "```json\n{\"summary\": \"Hablamos de reservas.\", \"decisions\": [], "
            + "\"openQuestions\": []}\n```";

    private static ObjectProvider<ChatModel> provider(ChatModel model) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        if (model != null) {
            factory.addBean("chatModel", model);
        }
        return factory.getBeanProvider(ChatModel.class);
    }

    private static ObjectProvider<org.springframework.ai.openai.OpenAiChatModel> noOpenAi() {
        return new StaticListableBeanFactory().getBeanProvider(org.springframework.ai.openai.OpenAiChatModel.class);
    }

    private static ChatModel replying(String text, List<Prompt> seen) {
        return prompt -> {
            seen.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                    ChatResponseMetadata.builder().id("call-1").model("test-model")
                            .usage(new DefaultUsage(120, 80, 200)).build());
        };
    }

    @Test
    @DisplayName("reads the follow-up from the reply and meters the call as SESSION_FOLLOW_UP of the surrounding scope")
    void proposes_and_meters() {
        List<Prompt> seen = new ArrayList<>();
        List<TokenUsage> metered = new ArrayList<>();
        TokenUsageRecorderPort recorder = new TokenUsageRecorderPort() {
            @Override
            public void record(long totalTokens) {
            }

            @Override
            public void record(TokenUsage usage) {
                metered.add(usage);
            }
        };
        var adapter = new LlmSessionFollowUpAdapter("gemini", provider(replying(REPLY, seen)), noOpenAi(),
                new ObjectMapper(), recorder);
        UUID project = UUID.randomUUID();

        var result = AiUsageScope.call(AiFeature.SESSION_FOLLOW_UP, project, () -> adapter.write(REQUEST));

        assertThat(adapter.isAvailable()).isTrue();
        assertThat(result.summary()).isEqualTo("Hablamos de reservas.");
        assertThat(seen).hasSize(1);
        assertThat(seen.getFirst().getContents()).contains("SECRETO del cliente").contains("Spanish (es-PE)");
        assertThat(metered).hasSize(1);
        assertThat(metered.getFirst().feature()).isEqualTo(AiFeature.SESSION_FOLLOW_UP);
        assertThat(metered.getFirst().inputTokens()).isEqualTo(120);
        assertThat(metered.getFirst().outputTokens()).isEqualTo(80);
    }

    @Test
    @DisplayName("without a chat model it is unavailable and a call fails with the generation-unavailable error")
    void unavailable_without_a_model() {
        var adapter = new LlmSessionFollowUpAdapter("gemini", provider(null), noOpenAi(), new ObjectMapper(), t -> { });
        var openAi = new LlmSessionFollowUpAdapter("openai", provider(replying(REPLY, new ArrayList<>())), noOpenAi(),
                new ObjectMapper(), t -> { });

        assertThat(adapter.isAvailable()).isFalse();
        assertThat(openAi.isAvailable()).isFalse();
        assertThatThrownBy(() -> adapter.write(REQUEST)).isInstanceOf(InfrastructureException.class);
    }

    @Test
    @DisplayName("a reply that is not the JSON contract is an UnparseableGenerationException; an empty one too")
    void unparseable_reply() {
        var prose = new LlmSessionFollowUpAdapter("gemini", provider(replying("Claro, aquí tienes.", new ArrayList<>())),
                noOpenAi(), new ObjectMapper(), t -> { });
        var empty = new LlmSessionFollowUpAdapter("gemini", provider(replying(" ", new ArrayList<>())),
                noOpenAi(), new ObjectMapper(), t -> { });

        assertThatThrownBy(() -> prose.write(REQUEST)).isInstanceOf(UnparseableGenerationException.class);
        assertThatThrownBy(() -> empty.write(REQUEST)).isInstanceOf(UnparseableGenerationException.class);
    }

    @Test
    @DisplayName("never writes the conversation or the model's reply to a log, at any level, only sizes")
    void logs_only_counts() {
        ch.qos.logback.classic.Logger logger =
                (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(LlmSessionFollowUpAdapter.class);
        ch.qos.logback.classic.Level previous = logger.getLevel();
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender =
                new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(ch.qos.logback.classic.Level.TRACE);
        try {
            var adapter = new LlmSessionFollowUpAdapter("gemini",
                    provider(replying(REPLY.replace("Hablamos de reservas.", "RESPUESTA SECRETA"), new ArrayList<>())),
                    noOpenAi(), new ObjectMapper(), t -> { });
            adapter.write(REQUEST);
            assertThatThrownBy(() -> new LlmSessionFollowUpAdapter("gemini",
                    provider(replying("SECRETO del cliente sin JSON", new ArrayList<>())), noOpenAi(),
                    new ObjectMapper(), t -> { }).write(REQUEST)).isInstanceOf(UnparseableGenerationException.class);
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(event -> assertThat(event.getFormattedMessage())
                .doesNotContain("SECRETO").doesNotContain("RESPUESTA"));
    }
}
