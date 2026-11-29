package com.kntro.reqsai.discovery.interfaces.rest;

import com.kntro.reqsai.discovery.application.port.TranscriptionPort;
import com.kntro.reqsai.discovery.application.port.TranscriptionResult;
import com.kntro.reqsai.testsupport.AbstractIntegrationTest;
import com.kntro.reqsai.testsupport.StubSessionFollowUpConfig;
import com.kntro.reqsai.testsupport.TestJwtFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end (F5): the follow-up of a meeting over HTTP, through tenant routing, with a stub in place of the AI. A
 * recording is uploaded (so the session has its transcript and speaker segments) and the follow-up is asked for.
 * Nothing is stored; the AI allowance is checked before the model; a session without a transcript is refused.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({SessionFollowUpIntegrationTest.DiarizedTranscription.class, StubSessionFollowUpConfig.class})
@Tag("integration")
@DisplayName("Integration: Session follow-up")
class SessionFollowUpIntegrationTest extends AbstractIntegrationTest {

    private static final String OWNER_USER_ID = "00000000-0000-0000-0000-000000000001";
    private static final String MEMBER_USER_ID = "00000000-0000-0000-0000-000000000009";
    private static final ObjectMapper JSON = new ObjectMapper();

    /** A recording of two speakers: the client ("0") asks for online booking, the team ("1") asks about payment. */
    @TestConfiguration
    static class DiarizedTranscription {
        @Bean
        @Primary
        TranscriptionPort diarizedTranscriptionPort() {
            return (_, _, _) -> new TranscriptionResult(
                    "Necesito que el comensal reserve una mesa en línea. ¿La reserva se paga por adelantado? "
                            + "Sí, con tarjeta.",
                    "es", 8_000L, 0.95, List.of(
                    new TranscriptionResult.SpeakerSegment("0",
                            "Necesito que el comensal reserve una mesa en línea.", 0, 4_000, 0.95),
                    new TranscriptionResult.SpeakerSegment("1",
                            "¿La reserva se paga por adelantado?", 4_000, 6_000, 0.9),
                    new TranscriptionResult.SpeakerSegment("0", "Sí, con tarjeta.", 6_100, 8_000, 0.95)));
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetStub() {
        StubSessionFollowUpConfig.reset();
    }

    @Test
    @DisplayName("Given a session with a transcript, when the analyst asks for the follow-up, then it returns the summary, the decisions and the questions with their evidence, and the model got the conversation with its speakers")
    void should_write_the_follow_up() {
        Fixture f = meeting();

        ResponseEntity<String> res = followUp(OWNER_USER_ID, f, f.sessionId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = JSON.readTree(res.getBody());
        assertThat(body.path("summary").asString()).isEqualTo("Hablamos de cómo el comensal reserva una mesa en línea.");
        assertThat(body.path("language").asString()).isEqualTo("es-PE");
        assertThat(body.path("decisions")).hasSize(1);
        assertThat(body.path("decisions").get(0).path("text").asString())
                .isEqualTo("El comensal podrá reservar una mesa desde la web.");
        // The quote really is in the conversation: kept. The invented one is dropped.
        assertThat(body.path("decisions").get(0).path("evidence").asString())
                .isEqualTo("necesito que el comensal reserve una mesa en línea");
        assertThat(body.path("openQuestions")).hasSize(1);
        assertThat(body.path("openQuestions").get(0).path("evidence").isNull()).isTrue();
        var request = StubSessionFollowUpConfig.LAST_REQUEST.get();
        assertThat(request.language()).isEqualTo("es-PE");
        assertThat(request.transcript()).contains("Necesito que el comensal reserve una mesa en línea.")
                .contains("¿La reserva se paga por adelantado?").contains("Hablante");
        assertThat(StubSessionFollowUpConfig.CALLS.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Given a session without a transcript, when the analyst asks for the follow-up, then it answers 422 SESSION_WITHOUT_CONTENT and does not call the AI")
    void should_refuse_a_session_without_content() {
        Fixture f = meeting();
        UUID empty = createSession(f.orgId, f.projectId);

        ResponseEntity<String> res = followUp(OWNER_USER_ID, f, empty);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(JSON.readTree(res.getBody()).path("code").asString()).isEqualTo("SESSION_WITHOUT_CONTENT");
        assertThat(StubSessionFollowUpConfig.CALLS.get()).isZero();
    }

    @Test
    @DisplayName("Given the monthly AI allowance is spent, when the analyst asks for the follow-up, then it answers 402 AI_QUOTA_EXCEEDED without calling the AI")
    void should_refuse_when_the_allowance_is_spent() {
        Fixture f = meeting();
        jdbcTemplate.update("UPDATE public.subscriptions SET token_quota_used = 1000000000 WHERE organization_id = ?",
                f.orgId);

        ResponseEntity<String> res = followUp(OWNER_USER_ID, f, f.sessionId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(JSON.readTree(res.getBody()).path("code").asString()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(StubSessionFollowUpConfig.CALLS.get()).isZero();
    }

    @Test
    @DisplayName("an unusable reply is asked for once more and then answers 422 REQUIREMENT_GENERATION_FAILED")
    void should_fail_after_an_unusable_reply() {
        Fixture f = meeting();
        StubSessionFollowUpConfig.REPLY.set(null);

        ResponseEntity<String> res = followUp(OWNER_USER_ID, f, f.sessionId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(JSON.readTree(res.getBody()).path("code").asString()).isEqualTo("REQUIREMENT_GENERATION_FAILED");
    }

    @Test
    @DisplayName("an unknown session is a 404, a member without SESSION_READ gets 403 and anonymous callers are refused; nothing reaches the AI")
    void should_enforce_access() {
        Fixture f = meeting();
        jdbcTemplate.update("UPDATE public.organizations SET member_base_permission = 'NONE' WHERE id = ?", f.orgId);

        ResponseEntity<String> unknown = followUp(OWNER_USER_ID, f, UUID.randomUUID());
        ResponseEntity<String> noPermission = followUp(MEMBER_USER_ID, f, f.sessionId);
        ResponseEntity<String> anonymous = client().post()
                .uri("/api/projects/{p}/sessions/{s}/follow-up", f.projectId, f.sessionId)
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)), false);

        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(noPermission.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
        assertThat(StubSessionFollowUpConfig.CALLS.get()).isZero();
    }

    // ----- helpers -----

    private record Fixture(UUID orgId, UUID projectId, UUID sessionId) {
    }

    /** An organization with a project and a member, and an uploaded, diarized meeting (not processed). */
    private Fixture meeting() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String slug = "acme-" + suffix;
        UUID orgId = createOrganization(suffix, slug);
        UUID projectId = createProject(orgId, slug);
        createMember(orgId);
        UUID sessionId = createSession(orgId, projectId);
        upload(orgId, sessionId);
        return new Fixture(orgId, projectId, sessionId);
    }

    private ResponseEntity<String> followUp(String userId, Fixture f, UUID sessionId) {
        return post(userId, f.orgId, "/api/projects/" + f.projectId + "/sessions/" + sessionId + "/follow-up");
    }

    private ResponseEntity<String> post(String userId, UUID orgId, String uri) {
        return client().post().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
    }

    private ResponseEntity<String> postJson(String userId, UUID orgId, String uri, Map<String, Object> body) {
        return client().post().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
    }

    private UUID createOrganization(String suffix, String slug) {
        ResponseEntity<String> res = client().post().uri("/api/organizations")
                .header("Authorization", TestJwtFactory.bearer(OWNER_USER_ID, UUID.randomUUID().toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Acme " + suffix))
                .exchange((req, r) -> ResponseEntity.status(r.getStatusCode()).body(r.bodyTo(String.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM public.organizations WHERE slug = ?", String.class, slug));
    }

    private void createMember(UUID orgId) {
        assertThat(postJson(OWNER_USER_ID, orgId, "/api/organizations/" + orgId + "/members", new HashMap<>(Map.of(
                "userId", MEMBER_USER_ID, "email", "member@example.com", "displayName", "Member", "role", "MEMBER")))
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private UUID createProject(UUID orgId, String slug) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, orgId, "/api/organizations/" + orgId + "/projects", Map.of(
                "name", "Follow-up Project",
                "programmingLanguages", List.of("Java"),
                "frameworks", List.of("Spring Boot"),
                "clientPlatforms", List.of("Web"),
                "databases", List.of("PostgreSQL"),
                "architecture", "Hexagonal",
                "domain", "Gastronomía"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM \"tenant_" + slug + "\".projects WHERE organization_id = ?::uuid AND name = ?",
                String.class, orgId.toString(), "Follow-up Project"));
    }

    private UUID createSession(UUID orgId, UUID projectId) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, orgId, "/api/projects/" + projectId + "/sessions",
                Map.of("title", "Kickoff con el restaurante", "language", "es-PE"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(JSON.readTree(res.getBody()).path("id").asString());
    }

    private void upload(UUID orgId, UUID sessionId) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource("fake-audio".getBytes()) {
            @Override
            public String getFilename() {
                return "kickoff.wav";
            }
        });
        ResponseEntity<String> res = client().post().uri("/api/sessions/{id}/upload", sessionId)
                .header("Authorization", TestJwtFactory.bearer(OWNER_USER_ID, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .exchange((req, r) -> ResponseEntity.status(r.getStatusCode()).body(r.bodyTo(String.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
