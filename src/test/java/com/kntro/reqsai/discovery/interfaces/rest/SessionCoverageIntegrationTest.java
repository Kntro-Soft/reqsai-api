package com.kntro.reqsai.discovery.interfaces.rest;

import com.kntro.reqsai.discovery.application.port.GenerationResult;
import com.kntro.reqsai.discovery.application.port.RequirementGenerationPort;
import com.kntro.reqsai.discovery.application.port.StoryInsight;
import com.kntro.reqsai.discovery.application.port.TranscriptionPort;
import com.kntro.reqsai.discovery.application.port.TranscriptionResult;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.testsupport.AbstractIntegrationTest;
import com.kntro.reqsai.testsupport.TestJwtFactory;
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
 * End-to-end over HTTP and the database for
 * {@code GET /api/projects/{projectId}/sessions/{sessionId}/coverage} (F4): a
 * recording of three segments is processed; one story quotes the first, the
 * second is a requirement no story covers and the third is a trivial answer.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({SessionCoverageIntegrationTest.DiarizedTranscription.class,
        SessionCoverageIntegrationTest.QuotingGeneration.class})
@Tag("integration")
@DisplayName("Integration: Session coverage")
class SessionCoverageIntegrationTest extends AbstractIntegrationTest {
    private static final String OWNER_USER_ID = "00000000-0000-0000-0000-000000000001";
    private static final String MEMBER_USER_ID = "00000000-0000-0000-0000-000000000009";
    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * A recording of two speakers: the client ("0") asks for online booking, the
     * team ("1") asks about payment.
     */
    @TestConfiguration
    static class DiarizedTranscription {
        @Bean
        @Primary
        TranscriptionPort diarizedTranscriptionPort() {
            return (_, _, _) -> new TranscriptionResult(
                    "Necesito que el comensal reserve una mesa en línea. La reserva se paga por adelantado con tarjeta. "
                            + "Sí, con tarjeta.",
                    "es", 8_000L, 0.95,
                    List.of(new TranscriptionResult.SpeakerSegment("0",
                            "Necesito que el comensal reserve una mesa en línea.", 0, 4_000, 0.95),
                            new TranscriptionResult.SpeakerSegment("1", "La reserva se paga por adelantado con tarjeta.", 4_000,
                                    6_000, 0.9),
                            new TranscriptionResult.SpeakerSegment("0", "Sí, con tarjeta.", 6_100, 8_000, 0.95)));
        }
    }

    /**
     * Two stories: one with the verbatim quote it was taken from, one the model
     * gave without evidence.
     */
    @TestConfiguration
    static class QuotingGeneration {
        @Bean
        @Primary
        RequirementGenerationPort quotingGenerationPort() {
            return new RequirementGenerationPort() {
                @Override
                public boolean isAvailable() {
                    return true;
                }

                @Override
                public GenerationResult generate(String transcript, String language) {
                    return new GenerationResult(List.of(
                            new GenerationResult.GeneratedStory("Reservar una mesa en línea", "comensal",
                                    "reservar una mesa desde la web", "no llamar por teléfono", Priority.HIGH, 3,
                                    List.of())
                                    .withInsight(StoryInsight.evidence("que el comensal reserve una mesa en línea")),
                            new GenerationResult.GeneratedStory("Pagar la reserva con tarjeta", "comensal",
                                    "pagar la reserva con tarjeta", "confirmarla al instante", Priority.MEDIUM, 2,
                                    List.of())));
                }
            };
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Given a finished session whose story quotes one segment, when the analyst opens the coverage, then it shows 50 % and the uncovered segment with its minute")
    void should_show_the_percentage_and_the_uncovered_segments() {
        Fixture f = processedMeeting();
        assertThat(
                put(OWNER_USER_ID, f.orgId, "/api/projects/" + f.projectId + "/sessions/" + f.sessionId + "/speakers/1",
                        Map.of("displayName", "Luis Mesa", "side", "TEAM")).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        ResponseEntity<String> res = get(OWNER_USER_ID, f.orgId, coverage(f));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = JSON.readTree(res.getBody());
        assertThat(body.path("coveragePercent").asInt()).isEqualTo(50);
        assertThat(body.path("relevantSegments").asInt()).isEqualTo(2);
        assertThat(body.path("coveredSegments").asInt()).isEqualTo(1);
        assertThat(body.path("uncovered")).hasSize(1);
        JsonNode gap = body.path("uncovered").get(0);
        assertThat(gap.path("sequence").asInt()).isEqualTo(2);
        assertThat(gap.path("startMs").asLong()).isEqualTo(4_000L);
        assertThat(gap.path("endMs").asLong()).isEqualTo(6_000L);
        assertThat(gap.path("speaker").asString()).isEqualTo("Luis Mesa");
        assertThat(gap.path("text").asString()).isEqualTo("La reserva se paga por adelantado con tarjeta.");
    }

    @Test
    @DisplayName("Given a session without stories, when the analyst opens the coverage, then it shows 0 % and every relevant segment as uncovered")
    void should_show_zero_percent_when_no_story_covers_the_meeting() {
        Fixture f = processedMeeting();
        ResponseEntity<String> deleted = client().delete()
                .uri("/api/projects/{p}/stories/{s}", f.projectId, f.storyId("Reservar una mesa en línea"))
                .header("Authorization", TestJwtFactory.bearer(OWNER_USER_ID, f.orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        JsonNode body = JSON.readTree(get(OWNER_USER_ID, f.orgId, coverage(f)).getBody());

        assertThat(body.path("coveragePercent").asInt()).isZero();
        assertThat(body.path("uncovered")).hasSize(2);
    }

    @Test
    @DisplayName("Given a session that has not finished, when the coverage is requested, then it answers 422 SESSION_NOT_FINISHED")
    void should_refuse_a_session_that_has_not_finished() {
        Fixture f = processedMeeting();
        UUID draft = createSession(f.orgId, f.projectId);

        ResponseEntity<String> res = get(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/sessions/" + draft + "/coverage");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(JSON.readTree(res.getBody()).path("code").asString()).isEqualTo("SESSION_NOT_FINISHED");
    }

    @Test
    @DisplayName("should 404 for an unknown session, 403 for a member without SESSION_READ and refuse anonymous callers")
    void should_enforce_access() {
        Fixture f = processedMeeting();
        jdbcTemplate.update("UPDATE public.organizations SET member_base_permission = 'NONE' WHERE id = ?", f.orgId);

        ResponseEntity<String> unknown = get(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/sessions/" + UUID.randomUUID() + "/coverage");
        ResponseEntity<String> noPermission = get(MEMBER_USER_ID, f.orgId, coverage(f));
        ResponseEntity<String> anonymous = client().get().uri(coverage(f)).header("Api-Version", "1").exchange(
                (req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)), false);

        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(noPermission.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("Given an uncovered segment, when the analyst generates a story from it, then the call succeeds; an unknown segment is a 404")
    void should_generate_from_a_segment_and_refuse_an_unknown_one() {
        Fixture f = processedMeeting();

        ResponseEntity<String> generated = post(OWNER_USER_ID, f.orgId, coverage(f) + "/segments/2/story");
        ResponseEntity<String> unknown = post(OWNER_USER_ID, f.orgId, coverage(f) + "/segments/99/story");

        assertThat(generated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(JSON.readTree(generated.getBody()).isArray()).isTrue();
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(JSON.readTree(unknown.getBody()).path("code").asString()).isEqualTo("TRANSCRIPT_SEGMENT_NOT_FOUND");
    }

    // ----- helpers -----

    private record Fixture(String slug, UUID orgId, UUID projectId, UUID sessionId, JdbcTemplate jdbc) {
        UUID storyId(String title) {
            return UUID.fromString(jdbc.queryForObject(
                    "SELECT id::text FROM \"tenant_" + slug
                            + "\".user_stories WHERE project_id = ?::uuid AND title = ?",
                    String.class, projectId.toString(), title));
        }
    }

    private static String coverage(Fixture f) {
        return "/api/projects/" + f.projectId + "/sessions/" + f.sessionId + "/coverage";
    }

    /**
     * An organization with a project and a member, and an uploaded, diarized and
     * processed meeting.
     */
    private Fixture processedMeeting() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String slug = "acme-" + suffix;
        UUID orgId = createOrganization(suffix, slug);
        UUID projectId = createProject(orgId, slug);
        createMember(orgId);
        UUID sessionId = createSession(orgId, projectId);
        upload(orgId, sessionId);
        ResponseEntity<String> processed = post(OWNER_USER_ID, orgId, "/api/sessions/" + sessionId + "/process");
        assertThat(processed.getStatusCode()).isEqualTo(HttpStatus.OK);
        return new Fixture(slug, orgId, projectId, sessionId, jdbcTemplate);
    }

    private ResponseEntity<String> get(String userId, UUID orgId, String uri) {
        return client().get().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
    }

    private ResponseEntity<String> put(String userId, UUID orgId, String uri, Map<String, Object> body) {
        return client().put().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1").contentType(MediaType.APPLICATION_JSON).body(body)
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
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
                .header("Api-Version", "1").contentType(MediaType.APPLICATION_JSON).body(body)
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
    }

    private UUID createOrganization(String suffix, String slug) {
        ResponseEntity<String> res = client().post().uri("/api/organizations")
                .header("Authorization",
                        TestJwtFactory.bearer(OWNER_USER_ID, UUID.randomUUID().toString(), "ROLE_USER"))
                .header("Api-Version", "1").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Acme " + suffix))
                .exchange((req, r) -> ResponseEntity.status(r.getStatusCode()).body(r.bodyTo(String.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject("SELECT id::text FROM public.organizations WHERE slug = ?",
                String.class, slug));
    }

    private void createMember(UUID orgId) {
        assertThat(postJson(OWNER_USER_ID, orgId, "/api/organizations/" + orgId + "/members",
                new HashMap<>(Map.of("userId", MEMBER_USER_ID, "email", "member@example.com", "displayName", "Member",
                        "role", "MEMBER")))
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private UUID createProject(UUID orgId, String slug) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, orgId, "/api/organizations/" + orgId + "/projects",
                Map.of("name", "Sources Project", "programmingLanguages", List.of("Java"), "frameworks",
                        List.of("Spring Boot"), "clientPlatforms", List.of("Web"), "databases", List.of("PostgreSQL"),
                        "architecture", "Hexagonal", "domain", "Gastronomía"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM \"tenant_" + slug + "\".projects WHERE organization_id = ?::uuid AND name = ?",
                String.class, orgId.toString(), "Sources Project"));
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
                .header("Api-Version", "1").contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .exchange((req, r) -> ResponseEntity.status(r.getStatusCode()).body(r.bodyTo(String.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
