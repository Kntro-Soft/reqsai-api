package com.kntro.reqsai.discovery.interfaces.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kntro.reqsai.testsupport.AbstractIntegrationTest;
import com.kntro.reqsai.testsupport.StubEmbeddingConfig;
import com.kntro.reqsai.testsupport.StubStoryEstimationConfig;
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
 * End-to-end (F2): asking the AI to suggest the points of a story over HTTP, through tenant routing, with a stub in
 * place of the AI. The suggestion stores nothing; the story keeps its points until the analyst edits them.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({StubEmbeddingConfig.class, StubStoryEstimationConfig.class})
@Tag("integration")
@DisplayName("Integration: Estimate a story with AI")
class StoryEstimationIntegrationTest extends AbstractIntegrationTest {

    private static final String USER_ID = "00000000-0000-0000-0000-000000000001";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private record Tenant(String orgId, String slug, UUID projectId) {
    }

    @BeforeEach
    void resetStub() {
        StubStoryEstimationConfig.reset();
    }

    @Test
    @DisplayName("Given a story without points and a similar estimated story, When the analyst asks for an estimate, Then it returns a value of the scale with the reason and the reference, and the story does not change")
    void estimate_with_references_does_not_change_the_story() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);
        String similarId = createStory(tenant, "Reservar una mesa en línea", 5);
        jdbcTemplate.update("UPDATE \"tenant_" + tenant.slug() + "\".user_stories SET embedding = "
                + "(SELECT embedding FROM \"tenant_" + tenant.slug() + "\".user_stories WHERE id = ?::uuid) "
                + "WHERE id = ?::uuid", storyId, similarId);
        JsonNode before = objectMapper.readTree(getStory(tenant, storyId).getBody());

        ResponseEntity<String> res = estimate(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(res.getBody());
        assertThat(body.get("storyId").asText()).isEqualTo(storyId);
        assertThat(body.get("suggestedPoints").asInt()).isEqualTo(5);
        assertThat(body.get("reason").asText()).isNotBlank();
        assertThat(body.get("confidence").asText()).isEqualTo("MEDIUM");
        assertThat(body.get("splitRecommended").asBoolean()).isFalse();
        assertThat(body.get("similarStories")).hasSize(1);
        JsonNode reference = body.get("similarStories").get(0);
        assertThat(reference.get("id").asText()).isEqualTo(similarId);
        assertThat(reference.get("title").asText()).isEqualTo("Reservar una mesa en línea");
        assertThat(reference.get("points").asInt()).isEqualTo(5);
        assertThat(reference.get("similarity").asDouble()).isGreaterThan(0.9);
        // The model was given the reference and the story as it is stored.
        var request = StubStoryEstimationConfig.LAST_REQUEST.get();
        assertThat(request.story().title()).isEqualTo("Pagar la reserva");
        assertThat(request.references()).extracting(r -> r.points()).containsExactly(5);
        // Nothing was changed.
        JsonNode after = objectMapper.readTree(getStory(tenant, storyId).getBody());
        assertThat(after).isEqualTo(before);
        assertThat(after.get("storyPoints").isNull()).isTrue();
    }

    @Test
    @DisplayName("Given a project without estimated stories, When the analyst asks for an estimate, Then it suggests a value with LOW confidence and no references")
    void estimate_without_references_is_low_confidence() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);

        ResponseEntity<String> res = estimate(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = objectMapper.readTree(res.getBody());
        assertThat(body.get("suggestedPoints").asInt()).isEqualTo(5);
        assertThat(body.get("confidence").asText()).isEqualTo("LOW");
        assertThat(body.get("similarStories")).isEmpty();
    }

    @Test
    @DisplayName("a suggestion of 13 or more recommends splitting the story")
    void a_big_estimate_recommends_splitting() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);
        StubStoryEstimationConfig.REPLIES.add(new com.kntro.reqsai.discovery.application.port.StoryEstimationResult(
                13, "Es muy grande: incluye varios pagos.", null));

        JsonNode body = objectMapper.readTree(estimate(tenant, storyId).getBody());

        assertThat(body.get("suggestedPoints").asInt()).isEqualTo(13);
        assertThat(body.get("splitRecommended").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("a value outside the scale is asked for once more; twice answers 422 REQUIREMENT_GENERATION_FAILED")
    void a_value_outside_the_scale_is_asked_again_and_then_fails() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);
        StubStoryEstimationConfig.REPLIES.add(new com.kntro.reqsai.discovery.application.port.StoryEstimationResult(
                4, "cuatro", null));

        ResponseEntity<String> recovered = estimate(tenant, storyId);

        assertThat(recovered.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(recovered.getBody()).get("suggestedPoints").asInt()).isEqualTo(5);
        assertThat(StubStoryEstimationConfig.CALLS.get()).isEqualTo(2);

        StubStoryEstimationConfig.reset();
        StubStoryEstimationConfig.REPLIES.add(new com.kntro.reqsai.discovery.application.port.StoryEstimationResult(
                4, "cuatro", null));
        StubStoryEstimationConfig.REPLIES.add(new com.kntro.reqsai.discovery.application.port.StoryEstimationResult(
                100, "cien", null));
        ResponseEntity<String> failed = estimate(tenant, storyId);

        assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(objectMapper.readTree(failed.getBody()).get("code").asText()).isEqualTo("REQUIREMENT_GENERATION_FAILED");
        assertThat(StubStoryEstimationConfig.CALLS.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("with the monthly AI allowance spent, estimating answers 402 AI_QUOTA_EXCEEDED without calling the AI")
    void over_the_allowance_is_402() throws Exception {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);
        jdbcTemplate.update("UPDATE public.subscriptions SET token_quota_used = 1000000000 WHERE organization_id = ?::uuid",
                tenant.orgId());

        ResponseEntity<String> res = estimate(tenant, storyId);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(objectMapper.readTree(res.getBody()).get("code").asText()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(StubStoryEstimationConfig.CALLS.get()).isZero();
    }

    @Test
    @DisplayName("a story that is not in the project answers 404, and anonymous callers are refused")
    void unknown_story_and_anonymous() {
        Tenant tenant = newTenant();
        String storyId = createStory(tenant, "Pagar la reserva", null);

        ResponseEntity<String> other = client().post()
                .uri("/api/projects/{p}/stories/{s}/estimate", UUID.randomUUID(), storyId)
                .header("Authorization", bearer(tenant))
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);
        ResponseEntity<String> unknown = estimateById(tenant, UUID.randomUUID().toString());
        ResponseEntity<String> anonymous = client().post()
                .uri("/api/projects/{p}/stories/{s}/estimate", tenant.projectId(), storyId)
                .header("Api-Version", "1")
                .exchange((req, response) -> ResponseEntity.status(response.getStatusCode()).body(response.bodyTo(String.class)), false);

        assertThat(other.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
        assertThat(StubStoryEstimationConfig.CALLS.get()).isZero();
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

    private String createStory(Tenant tenant, String title, Integer points) {
        Map<String, Object> body = new HashMap<>(Map.of("title", title, "role", "comensal",
                "action", "usar la función " + title.toLowerCase(), "benefit", "no llamar por teléfono al restaurante",
                "priority", "MEDIUM"));
        if (points != null) {
            body.put("storyPoints", points);
        }
        try {
            return createStory(tenant, body);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private ResponseEntity<String> estimate(Tenant tenant, String storyId) {
        return estimateById(tenant, storyId);
    }

    private ResponseEntity<String> estimateById(Tenant tenant, String storyId) {
        return client().post().uri("/api/projects/{p}/stories/{s}/estimate", tenant.projectId(), storyId)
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
