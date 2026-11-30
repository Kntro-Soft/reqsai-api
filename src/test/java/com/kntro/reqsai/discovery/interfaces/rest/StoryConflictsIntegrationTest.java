package com.kntro.reqsai.discovery.interfaces.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kntro.reqsai.testsupport.AbstractIntegrationTest;
import com.kntro.reqsai.testsupport.StubEmbeddingConfig;
import com.kntro.reqsai.testsupport.StubStoryConflictConfig;
import com.kntro.reqsai.testsupport.TestJwtFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end (F3): reviewing a story for duplicates and contradictions over HTTP, through tenant routing, with a stub
 * in place of the AI. The review stores nothing; only the 5 most similar stories are compared.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({StubEmbeddingConfig.class, StubStoryConflictConfig.class})
@Tag("integration")
@DisplayName("Integration: Story conflicts")
class StoryConflictsIntegrationTest extends AbstractIntegrationTest {

    private static final String USER_ID = "00000000-0000-0000-0000-000000000001";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private record Tenant(String orgId, String slug, UUID projectId) {
    }

    @BeforeEach
    void resetStub() {
        StubStoryConflictConfig.reset();
    }

    /** Gives {@code storyId} the embedding of {@code likeId}, so the search finds them similar (cosine 1). */
    private void makeSimilar(Tenant tenant, String storyId, String likeId) {
        jdbcTemplate.update("UPDATE \"tenant_" + tenant.slug() + "\".user_stories SET embedding = "
                + "(SELECT embedding FROM \"tenant_" + tenant.slug() + "\".user_stories WHERE id = ?::uuid) "
                + "WHERE id = ?::uuid", likeId, storyId);
    }

    @Test
    @DisplayName("Given two stories with incompatible rules, When the analyst reviews conflicts, Then the other one is CONTRADICTORIA with the sentence that says what clashes, and nothing changes")
    void a_contradiction_is_reported_and_nothing_changes() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");
        String otherId = createStory(tenant, "Cancelar hasta 24 horas antes");
        makeSimilar(tenant, otherId, storyId);
        JsonNode before = objectMapper.readTree(getStory(tenant, storyId).getBody());

        ResponseEntity<String> res = detect(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(res.getBody());
        assertThat(body.get("storyId").asText()).isEqualTo(storyId);
        assertThat(body.get("compared").asInt()).isEqualTo(1);
        JsonNode item = body.get("items").get(0);
        assertThat(item.get("storyId").asText()).isEqualTo(otherId);
        assertThat(item.get("title").asText()).isEqualTo("Cancelar hasta 24 horas antes");
        assertThat(item.get("relation").asText()).isEqualTo("CONTRADICTORIA");
        assertThat(item.get("explanation").asText()).isEqualTo(StubStoryConflictConfig.EXPLANATION);
        assertThat(item.get("similarity").asDouble()).isGreaterThan(0.9);
        var request = StubStoryConflictConfig.LAST_REQUEST.get();
        assertThat(request.story().title()).isEqualTo("Cancelar hasta 2 horas antes");
        assertThat(request.candidates()).extracting(c -> c.story().title()).containsExactly("Cancelar hasta 24 horas antes");
        assertThat(objectMapper.readTree(getStory(tenant, storyId).getBody())).isEqualTo(before);
    }

    @Test
    @DisplayName("Given a story with nothing like it, When the analyst reviews conflicts, Then none were compared and the AI was not called")
    void without_similar_stories_the_model_is_not_called() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");
        createStory(tenant, "Exportar el menú a PDF");

        ResponseEntity<String> res = detect(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(res.getBody());
        assertThat(body.get("compared").asInt()).isZero();
        assertThat(body.get("items")).isEmpty();
        assertThat(StubStoryConflictConfig.CALLS.get()).isZero();
    }

    @Test
    @DisplayName("Given a project with many similar stories, When the analyst reviews conflicts, Then only the 5 most similar are compared")
    void only_five_are_compared() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");
        for (int i = 1; i <= 8; i++) {
            makeSimilar(tenant, createStory(tenant, "Variante número " + i), storyId);
        }

        JsonNode body = objectMapper.readTree(detect(tenant, storyId).getBody());

        assertThat(body.get("compared").asInt()).isEqualTo(5);
        assertThat(body.get("items")).hasSize(5);
        assertThat(StubStoryConflictConfig.LAST_REQUEST.get().candidates()).hasSize(5);
        assertThat(StubStoryConflictConfig.CALLS.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("an unusable reply from the model is asked for once more and then answers 422 REQUIREMENT_GENERATION_FAILED")
    void an_unusable_reply_fails_after_one_retry() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");
        makeSimilar(tenant, createStory(tenant, "Cancelar hasta 24 horas antes"), storyId);
        StubStoryConflictConfig.REPLY.set(request -> {
            throw new com.kntro.reqsai.discovery.application.port.UnparseableGenerationException("no JSON", null);
        });

        ResponseEntity<String> res = detect(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(objectMapper.readTree(res.getBody()).get("code").asText()).isEqualTo("REQUIREMENT_GENERATION_FAILED");
        assertThat(StubStoryConflictConfig.CALLS.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("with the monthly AI allowance spent, reviewing answers 402 AI_QUOTA_EXCEEDED without calling the AI")
    void over_the_allowance_is_402() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");
        makeSimilar(tenant, createStory(tenant, "Cancelar hasta 24 horas antes"), storyId);
        jdbcTemplate.update("UPDATE public.subscriptions SET token_quota_used = 1000000000 WHERE organization_id = ?::uuid",
                tenant.orgId());

        ResponseEntity<String> res = detect(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(objectMapper.readTree(res.getBody()).get("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(StubStoryConflictConfig.CALLS.get()).isZero();
    }

    @Test
    @DisplayName("a story that is not in the project answers 404, and anonymous callers are refused")
    void unknown_story_and_anonymous() {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Cancelar hasta 2 horas antes");

        ResponseEntity<String> other = client().post()
                .uri("/api/projects/{p}/stories/{s}/conflicts", UUID.randomUUID(), storyId)
                .header("Authorization", bearer(tenant))
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);
        ResponseEntity<String> unknown = detect(tenant, UUID.randomUUID().toString());
        ResponseEntity<String> anonymous = client().post()
                .uri("/api/projects/{p}/stories/{s}/conflicts", tenant.projectId(), storyId)
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);

        assertThat(other.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
        assertThat(StubStoryConflictConfig.CALLS.get()).isZero();
    }

    // ----- helpers -----

    private Tenant newTenant() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String slug = "acme-" + suffix;
        ResponseEntity<String> orgRes = client().post().uri("/api/organizations")
                .header("Authorization", TestJwtFactory.bearer(USER_ID, UUID.randomUUID().toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Acme " + suffix))
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
        assertThat(orgRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String orgId = jdbcTemplate.queryForObject("SELECT id FROM public.organizations WHERE slug = ?", String.class, slug);
        return new Tenant(orgId, slug, UUID.randomUUID());
    }

    private static String bearer(Tenant tenant) {
        return TestJwtFactory.bearer(USER_ID, tenant.orgId(), "ROLE_USER");
    }

    private String createStory(Tenant tenant, String title) {
        Map<String, Object> body = new HashMap<>(Map.of("title", title, "role", "comensal",
                "action", "usar la función " + title.toLowerCase(), "benefit", "no llamar por teléfono al restaurante",
                "priority", "MEDIUM"));
        try {
            return createStory(tenant, body);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private ResponseEntity<String> detect(Tenant tenant, String storyId) {
        return client().post().uri("/api/projects/{p}/stories/{s}/conflicts", tenant.projectId(), storyId)
                .header("Authorization", bearer(tenant))
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);
    }

    private String createStory(Tenant tenant, Map<String, Object> body) throws Exception {
        ResponseEntity<String> res = client().post().uri("/api/projects/{p}/stories", tenant.projectId())
                .header("Authorization", bearer(tenant))
                .header("Api-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return objectMapper.readTree(res.getBody()).get("id").asText();
    }

    private ResponseEntity<String> getStory(Tenant tenant, String storyId) {
        return client().get().uri("/api/projects/{p}/stories/{s}", tenant.projectId(), storyId)
                .header("Authorization", bearer(tenant))
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);
    }

}
