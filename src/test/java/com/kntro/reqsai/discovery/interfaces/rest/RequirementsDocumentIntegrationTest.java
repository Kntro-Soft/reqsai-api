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

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import java.io.ByteArrayInputStream;
import java.io.IOException;
/**
 * End-to-end over HTTP and the database for {@code GET /api/projects/{projectId}/requirements-document} (F1):
 * the approved stories of a project come back as a Word or PDF file with their criteria and quality score.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Tag("integration")
@DisplayName("Integration: Requirements document")
class RequirementsDocumentIntegrationTest extends AbstractIntegrationTest {

    private static final String OWNER_USER_ID = "00000000-0000-0000-0000-000000000001";
    private static final String MEMBER_USER_ID = "00000000-0000-0000-0000-000000000009";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${local.server.port:0}")
    private int serverPort;

    @Test
    @DisplayName("Given a project with approved stories, when the analyst exports to Word, then it downloads a file with only the approved stories, their criteria and quality score")
    void should_download_the_approved_stories_as_word() throws IOException {
        Fixture f = projectWithStories();

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId, uri(f, "docx", false));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getHeaders().getContentType()).isEqualTo(MediaType.parseMediaType(DOCX));
        assertThat(res.getHeaders().getContentDisposition().isAttachment()).isTrue();
        assertThat(res.getHeaders().getContentDisposition().getFilename())
                .startsWith("requisitos-requirements-project-").endsWith(".docx");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(res.getBody()));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            String text = extractor.getText();
            assertThat(text).contains("Documento de requisitos", "Requirements Project")
                    .contains("Reservar una mesa", "Pagar la reserva")
                    .contains("Dado: hay mesas libres", "Cuando: el comensal reserva", "Entonces: recibe una confirmación")
                    .contains("Calidad:")
                    .doesNotContain("Borrador sin aprobar");
        }
    }

    @Test
    @DisplayName("the PDF opens too, and the English labels are used when asked for")
    void should_download_a_pdf_in_english() throws IOException {
        Fixture f = projectWithStories();

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId, uri(f, "pdf", true) + "&language=en");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        try (PDDocument pdf = Loader.loadPDF(res.getBody())) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("Requirements document", "Reservar una mesa", "Acceptance criteria", "US-001");
        }
    }

    @Test
    @DisplayName("with template=iso29148 the Word document has the sections of ISO/IEC/IEEE 29148 and the file name says so")
    void should_download_the_iso_template() throws IOException {
        Fixture f = projectWithStories();

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId, uri(f, "docx", true) + "&template=iso29148");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getHeaders().getContentDisposition().getFilename()).contains("-iso29148-").endsWith(".docx");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(res.getBody()));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            assertThat(extractor.getText()).contains("ISO/IEC/IEEE 29148", "1  Introducción", "2  Descripción general",
                            "3.1  Requisitos funcionales", "4  Verificación y trazabilidad")
                    .contains("3.1.1  HU-001", "Dado: hay mesas libres")
                    .doesNotContain("Borrador sin aprobar");
        }
    }

    @Test
    @DisplayName("an unknown template falls back to the standard layout")
    void should_fall_back_to_the_standard_template() throws IOException {
        Fixture f = projectWithStories();

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId, uri(f, "docx", false) + "&template=whatever");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getHeaders().getContentDisposition().getFilename()).doesNotContain("iso29148");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(res.getBody()));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            assertThat(extractor.getText()).contains("Historias aprobadas").doesNotContain("Alcance");
        }
    }

    @Test
    @DisplayName("Given a project without approved stories, when the analyst exports, then it answers 422 NO_APPROVED_STORIES")
    void should_refuse_when_there_are_no_approved_stories() {
        Fixture f = newProject();
        create(f, "Borrador sin aprobar", "HIGH");

        ResponseEntity<byte[]> res = download(OWNER_USER_ID, f.orgId, uri(f, "docx", false));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(new String(res.getBody())).contains("NO_APPROVED_STORIES");
    }

    @Test
    @DisplayName("an unsupported format is a 400; an unknown project, 404")
    void should_reject_a_bad_format_and_an_unknown_project() {
        Fixture f = projectWithStories();

        ResponseEntity<byte[]> badFormat = download(OWNER_USER_ID, f.orgId, uri(f, "odt", false));
        ResponseEntity<byte[]> unknown = download(OWNER_USER_ID, f.orgId,
                "/api/projects/" + UUID.randomUUID() + "/requirements-document?format=docx");

        assertThat(badFormat.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("Given a member without STORY_READ, when they export, then it answers 403; anonymous callers are refused")
    void should_enforce_access() {
        Fixture f = projectWithStories();
        jdbcTemplate.update("UPDATE public.organizations SET member_base_permission = 'NONE' WHERE id = ?", f.orgId);

        ResponseEntity<byte[]> member = download(MEMBER_USER_ID, f.orgId, uri(f, "docx", false));
        ResponseEntity<byte[]> anonymous = client().get().uri(uri(f, "docx", false))
                .header("Api-Version", "1")
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(res.bodyTo(byte[].class)), false);

        assertThat(member.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(anonymous.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }

    // ----- helpers -----

    private record Fixture(UUID orgId, UUID projectId) {
    }

    private static String uri(Fixture f, String format, boolean sources) {
        return "/api/projects/" + f.projectId + "/requirements-document?format=" + format
                + "&includeSources=" + sources;
    }

    private Fixture newProject() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String slug = "acme-" + suffix;
        UUID orgId = createOrganization(suffix, slug);
        UUID projectId = createProject(orgId, slug);
        createMember(orgId);
        return new Fixture(orgId, projectId);
    }

    /** Two approved stories with a criterion each, plus a draft that must stay out. */
    private Fixture projectWithStories() {
        Fixture f = newProject();
        approve(f, withCriterion(f, create(f, "Reservar una mesa", "HIGH")));
        approve(f, withCriterion(f, create(f, "Pagar la reserva", "LOW")));
        create(f, "Borrador sin aprobar", "MEDIUM");
        return f;
    }

    private UUID create(Fixture f, String title, String priority) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, f.orgId, "/api/projects/" + f.projectId + "/stories",
                Map.of("title", title, "role", "comensal", "action", "usar la función " + title.toLowerCase(),
                        "benefit", "evitar llamadas por teléfono al restaurante", "priority", priority,
                        "storyPoints", 3));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(JSON.readTree(res.getBody()).path("id").asString());
    }

    private UUID withCriterion(Fixture f, UUID storyId) {
        ResponseEntity<String> res = postJson(OWNER_USER_ID, f.orgId,
                "/api/projects/" + f.projectId + "/stories/" + storyId + "/criteria",
                Map.of("scenario", "Camino feliz", "given", "hay mesas libres", "when", "el comensal reserva",
                        "then", "recibe una confirmación"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return storyId;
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
                "name", "Requirements Project",
                "programmingLanguages", List.of("Java"),
                "frameworks", List.of("Spring Boot"),
                "clientPlatforms", List.of("Web"),
                "databases", List.of("PostgreSQL"),
                "architecture", "Hexagonal",
                "domain", "Gastronomía"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM \"tenant_" + slug + "\".projects WHERE organization_id = ?::uuid AND name = ?",
                String.class, orgId.toString(), "Requirements Project"));
    }
}
