package com.kntro.reqsai.testsupport;

import com.kntro.reqsai.discovery.application.port.StoryEstimationPort;
import com.kntro.reqsai.discovery.application.port.StoryEstimationRequest;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministic stand-in for the AI that estimates a story (F2), so integration tests exercise the endpoint without
 * an AI key. It answers the results queued in {@link #REPLIES} one per call, then {@link #DEFAULT}; it counts its
 * calls and remembers the last request so tests can assert what reached the model.
 * <p>
 * Usage: {@code @Import(StubStoryEstimationConfig.class)}; call {@link #reset()} before each test.
 */
@TestConfiguration
public class StubStoryEstimationConfig {

    public static final StoryEstimationResult DEFAULT = new StoryEstimationResult(5,
            "Es parecida a la historia de referencia, con un poco más de alcance.",
            StoryEstimationResult.Confidence.MEDIUM);

    public static final Queue<StoryEstimationResult> REPLIES = new ConcurrentLinkedQueue<>();
    public static final AtomicReference<StoryEstimationRequest> LAST_REQUEST = new AtomicReference<>();
    public static final AtomicInteger CALLS = new AtomicInteger();

    public static void reset() {
        REPLIES.clear();
        LAST_REQUEST.set(null);
        CALLS.set(0);
    }

    @Bean
    @Primary
    public StoryEstimationPort stubStoryEstimationPort() {
        return new StoryEstimationPort() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public StoryEstimationResult estimate(StoryEstimationRequest request) {
                CALLS.incrementAndGet();
                LAST_REQUEST.set(request);
                StoryEstimationResult next = REPLIES.poll();
                return next != null ? next : DEFAULT;
            }
        };
    }
}
