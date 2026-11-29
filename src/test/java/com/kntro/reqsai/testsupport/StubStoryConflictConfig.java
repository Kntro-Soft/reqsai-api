package com.kntro.reqsai.testsupport;

import com.kntro.reqsai.discovery.application.port.StoryConflictPort;
import com.kntro.reqsai.discovery.application.port.StoryConflictRequest;
import com.kntro.reqsai.discovery.application.port.StoryConflictResult;
import com.kntro.reqsai.discovery.domain.model.StoryRelation;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Deterministic stand-in for the AI that compares a story with the stories like it (F3), so integration tests
 * exercise the endpoint without an AI key. By default it marks the first candidate {@code CONTRADICTORIA} and the
 * rest {@code COMPLEMENTARIA}; a test can set another {@link #REPLY}. It counts its calls and remembers the last
 * request so tests can assert what reached the model.
 * <p>
 * Usage: {@code @Import(StubStoryConflictConfig.class)}; call {@link #reset()} before each test.
 */
@TestConfiguration
public class StubStoryConflictConfig {

    public static final String EXPLANATION = "Esta permite cancelar hasta 24 horas antes y la otra hasta 2 horas antes.";

    private static final Function<StoryConflictRequest, StoryConflictResult> DEFAULT = request -> {
        java.util.ArrayList<StoryConflictResult.Verdict> verdicts = new java.util.ArrayList<>();
        for (int i = 1; i <= request.candidates().size(); i++) {
            verdicts.add(i == 1
                    ? new StoryConflictResult.Verdict(i, StoryRelation.CONTRADICTORIA, EXPLANATION)
                    : new StoryConflictResult.Verdict(i, StoryRelation.COMPLEMENTARIA, "Van en el mismo flujo."));
        }
        return new StoryConflictResult(List.copyOf(verdicts));
    };

    public static final AtomicReference<Function<StoryConflictRequest, StoryConflictResult>> REPLY =
            new AtomicReference<>(DEFAULT);
    public static final AtomicReference<StoryConflictRequest> LAST_REQUEST = new AtomicReference<>();
    public static final AtomicInteger CALLS = new AtomicInteger();

    public static void reset() {
        REPLY.set(DEFAULT);
        LAST_REQUEST.set(null);
        CALLS.set(0);
    }

    @Bean
    @Primary
    public StoryConflictPort stubStoryConflictPort() {
        return new StoryConflictPort() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public StoryConflictResult classify(StoryConflictRequest request) {
                CALLS.incrementAndGet();
                LAST_REQUEST.set(request);
                return REPLY.get().apply(request);
            }
        };
    }
}
