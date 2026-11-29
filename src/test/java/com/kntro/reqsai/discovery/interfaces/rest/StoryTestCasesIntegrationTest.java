package com.kntro.reqsai.discovery.interfaces.rest;

import com.kntro.reqsai.testsupport.AbstractIntegrationTest;
import com.kntro.reqsai.testsupport.TestJwtFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
/**
 * End-to-end over HTTP and the database for the test cases derived from acceptance criteria (F6): the cases of
 * one story, and the CSV or Markdown file of the project's stories.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Tag("integration")
@DisplayName("Integration: Test cases")
class StoryTestCasesIntegrationTest extends AbstractIntegrationTest {

    private static final String OWNER_USER_ID = "00000000-0000-0000-0000-000000000001";
    private static final String MEMBER_USER_ID = "00000000-0000-0000-0000-000000000009";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${local.server.port:0}")
    private int serverPort;

    @Test
    @DisplayName("Given a story with criteria, when the team asks for its test cases, then it gets one per criterion with preconditions, steps and expected result")
    void should_return_a_case_per_criterion() {
        Fixture f = newProject();
        UUID story = create(f, "Reservar una mesa", "HIGH");
        criterion(f, story, "Camino feliz", "hay mesas libres; el comensal inició sesión", "el comensal reserva",
                "recibe una confirmación");
        criterion(f, story, "Sin mesas", "no hay mesas libres", "el comensal intenta reservar",
                "ve que no hay disponibilidad");

        ResponseEntity<String> res = get(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/stories/" + story + "/test-cases");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = JSON.readTree(res.getBody());
        assertThat(body.path("storyId").asString()).isEqualTo(story.toString());
        assertThat(body.path("items")).hasSize(2);
        JsonNode first = body.path("items").get(0);
        assertThat(first.path("number").asInt()).isEqualTo(1);
        assertThat(first.path("title").asString()).isEqualTo("Camino feliz");
        assertThat(first.path("preconditions")).hasSize(2);
        assertThat(first.path("preconditions").get(1).asString()).isEqualTo("el comensal inició sesión");
        assertThat(first.path("steps").get(0).asString()).isEqualTo("el comensal reserva");
        assertThat(first.path("expectedResult").asString()).isEqualTo("recibe una confirmación");
        assertThat(body.path("items").get(1).path("title").asString()).isEqualTo("Sin mesas");
    }

    @Test
    @DisplayName("Given a story without criteria, when the team asks for its test cases, then it answers 422 STORY_WITHOUT_CRITERIA")
    void should_refuse_a_story_without_criteria() {
        Fixture f = newProject();
        UUID story = create(f, "Sin criterios", "LOW");

        ResponseEntity<String> res = get(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/stories/" + story + "/test-cases");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(JSON.readTree(res.getBody()).path("code").asString()).isEqualTo("STORY_WITHOUT_CRITERIA");
    }

    @Test
    @DisplayName("Given approved stories, when the team exports to CSV, then the file has one row per case with the story it comes from, and only the approved ones with the status filter")
    void should_export_a_csv_with_a_row_per_case() {
        Fixture f = newProject();
        UUID approved = create(f, "Reservar una mesa", "HIGH");
        criterion(f, approved, "Camino feliz", "hay mesas libres", "reserva", "recibe una confirmación");
        criterion(f, approved, "Sin mesas", "no hay mesas", "intenta reservar", "ve un aviso");
        approve(f, approved);
        UUID draft = create(f, "Pagar con tarjeta", "MEDIUM");
        criterion(f, draft, "Pago ok", "hay saldo", "paga", "recibe recibo");
        create(f, "Sin criterios", "LOW");

        ResponseEntity<byte[]> onlyApproved = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/test-cases?format=csv&status=APPROVED");
        ResponseEntity<byte[]> all = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/test-cases?format=csv");

        assertThat(onlyApproved.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(onlyApproved.getHeaders().getContentType().toString()).startsWith("text/csv");
        assertThat(onlyApproved.getHeaders().getContentDisposition().getFilename())
                .startsWith("casos-de-prueba-test-cases-project-").endsWith(".csv");
        String csv = new String(onlyApproved.getBody(), StandardCharsets.UTF_8);
        String[] rows = csv.split("\r\n");
        assertThat(rows).hasSize(3);
        assertThat(rows[0]).startsWith("story_id,story_title,story_status,test_case,title,");
        assertThat(rows[1]).startsWith(approved + ",Reservar una mesa,APPROVED,1,Camino feliz,hay mesas libres,reserva,");
        assertThat(csv).doesNotContain("Pagar con tarjeta");
        assertThat(new String(all.getBody(), StandardCharsets.UTF_8).split("\r\n")).hasSize(4);
    }

    @Test
    @DisplayName("the Markdown export lists the cases under their story")
    void should_export_markdown() {
        Fixture f = newProject();
        UUID story = create(f, "Reservar una mesa", "HIGH");
        criterion(f, story, "Camino feliz", "hay mesas libres", "reserva", "recibe una confirmación");

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/test-cases?format=md&language=en");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getHeaders().getContentType().toString()).startsWith("text/markdown");
        String md = new String(res.getBody(), StandardCharsets.UTF_8);
        assertThat(md).startsWith("# Test cases - Test Cases Project").contains("## Reservar una mesa")
                .contains("### Case 1: Camino feliz").contains("1. reserva");
    }

    @Test
    @DisplayName("exporting when no story has criteria answers 422; an unsupported format or status is a 400")
    void should_refuse_an_empty_export_and_bad_parameters() {
        Fixture f = newProject();
        create(f, "Sin criterios", "LOW");

        ResponseEntity<byte[]> empty = download(OWNER_USER_ID, f.orgId, "/api/projects/" + f.projectId + "/test-cases");
        ResponseEntity<byte[]> badFormat = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/test-cases?format=xlsx");
        ResponseEntity<byte[]> badStatus = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/test-cases?status=NOPE");

        assertThat(empty.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(new String(empty.getBody())).contains("STORY_WITHOUT_CRITERIA");
        assertThat(badFormat.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badStatus.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("a member without STORY_READ gets 403 on both endpoints, and anonymous callers are refused")
    void should_enforce_access() {
        Fixture f = newProject();
        UUID story = create(f, "Reservar una mesa", "HIGH");
        criterion(f, story, "Camino feliz", "hay mesas libres", "reserva", "recibe una confirmación");
        jdbcTemplate.update("UPDATE public.organizations SET member_base_permission = 'NONE' WHERE id = ?", f.orgId);

        ResponseEntity<String> one = get(MEMBER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/stories/" + story + "/test-cases");
        ResponseEntity<byte[]> many = download(MEMBER_USER_ID, f.orgId, "/api/projects/" + f.projectId + "/test-cases");
        ResponseEntity<byte[]> anonymous = client().get().uri("/api/projects/" + f.projectId + "/test-cases")
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(byte[].class)), false);

        assertThat(one.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(many.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    // ----- helpers -----

    private record Fixture(UUID orgId, UUID projectId) {
    }

    private Fixture newProject() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String slug = "acme-" + suffix;
        UUID orgId = createOrganization(suffix, slug);
        UUID projectId = createProject(orgId, slug);
        createMember(orgId);
        return new Fixture(orgId, projectId);
    }

    private void criterion(Fixture f, UUID storyId, String scenario, String given, String when, String then) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/stories/" + storyId + "/criteria",
                Map.of("scenario", scenario, "given", given, "when", when, "then", then));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private UUID create(Fixture f, String title, String priority) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, f.orgId, "/api/projects/" + f.projectId + "/stories",
                Map.of("title", title, "role", "comensal", "action", "usar la función " + title.toLowerCase(),
                        "benefit", "evitar llamadas por teléfono al restaurante", "priority", priority,
                        "storyPoints", 3));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(JSON.readTree(res.getBody()).path("id").asString());
    }

    private void approve(Fixture f, UUID storyId) {
        RestClient patchClient = RestClient.builder()
                .baseUrl("http://localhost:" + serverPort)
                .requestFactory(new JdkClientHttpRequestFactory())
                .build();
        ResponseEntity<String> res = patchClient.patch()
                .uri("/api/projects/{p}/stories/{s}/status", f.projectId, storyId)
                .header("Authorization", TestJwtFactory.bearer(OWNER_USER_ID, f.orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("status", "APPROVED"))
                .exchange((req, r) -> ResponseEntity.status(r.getStatusCode()).body(r.bodyTo(String.class)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<String> get(String userId, UUID orgId, String uri) {
        return client().get().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(String.class)));
    }

    private ResponseEntity<byte[]> download(String userId, UUID orgId, String uri) {
        return client().get().uri(uri)
                .header("Authorization", TestJwtFactory.bearer(userId, orgId.toString(), "ROLE_USER"))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode())
                        .headers(res.getHeaders()).body(res.bodyTo(byte[].class)), false);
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
                "name", "Test Cases Project",
                "programmingLanguages", List.of("Java"),
                "frameworks", List.of("Spring Boot"),
                "clientPlatforms", List.of("Web"),
                "databases", List.of("PostgreSQL"),
                "architecture", "Hexagonal",
                "domain", "Gastronomía"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM \"tenant_" + slug + "\".projects WHERE organization_id = ?::uuid AND name = ?",
                String.class, orgId.toString(), "Test Cases Project"));
    }
}
