package com.kntro.reqsai.testsupport;

import com.kntro.reqsai.discovery.application.port.SessionFollowUpPort;
import com.kntro.reqsai.discovery.application.port.SessionFollowUpRequest;
import com.kntro.reqsai.discovery.application.port.SessionFollowUpResult;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministic stand-in for the AI that writes the follow-up of a meeting (F5), so integration tests exercise the
 * endpoint without an AI key. It answers {@link #DEFAULT} unless a test sets another {@link #REPLY} (null: an unusable
 * reply), counts its
 * calls and remembers the last request so tests can assert what reached the model.
 * <p>
 * Usage: {@code @Import(StubSessionFollowUpConfig.class)}; call {@link #reset()} before each test.
 */
@TestConfiguration
public class StubSessionFollowUpConfig {

    public static final SessionFollowUpResult DEFAULT = new SessionFollowUpResult(
            "Hablamos de cómo el comensal reserva una mesa en línea.",
            List.of(new SessionFollowUpResult.Point("El comensal podrá reservar una mesa desde la web.",
                    "necesito que el comensal reserve una mesa en línea")),
            List.of(new SessionFollowUpResult.Point("¿Con cuántas horas de anticipación se puede cancelar?",
                    "esto no estaba en la reunión")));

    public static final AtomicReference<SessionFollowUpResult> REPLY = new AtomicReference<>(DEFAULT);
    public static final AtomicReference<SessionFollowUpRequest> LAST_REQUEST = new AtomicReference<>();
    public static final AtomicInteger CALLS = new AtomicInteger();

    public static void reset() {
        REPLY.set(DEFAULT);
        LAST_REQUEST.set(null);
        CALLS.set(0);
    }

    @Bean
    @Primary
    public SessionFollowUpPort stubSessionFollowUpPort() {
        return new SessionFollowUpPort() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public SessionFollowUpResult write(SessionFollowUpRequest request) {
                CALLS.incrementAndGet();
                LAST_REQUEST.set(request);
                SessionFollowUpResult reply = REPLY.get();
                if (reply == null) {
                    throw new UnparseableGenerationException("no JSON", null);
                }
                return reply;
            }
        };
    }
}
