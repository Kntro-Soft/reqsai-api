package com.kntro.reqsai.discovery.infrastructure.document;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Criterion;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.GlossaryTerm;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Language;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Section;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort.Format;
import com.kntro.reqsai.discovery.domain.model.Priority;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Infrastructure: Requirements document writer (Word and PDF)")
class OfficeRequirementsDocumentAdapterTest {

    private final OfficeRequirementsDocumentAdapter adapter = new OfficeRequirementsDocumentAdapter();

    private static Story story(String code, String title, List<String> sources) {
        return new Story(code, title, "comensal", "reservar una mesa en línea", "no llamar por teléfono",
                Priority.HIGH, 3, 92,
                List.of(new Criterion("Camino feliz", "hay mesas libres", "el comensal reserva",
                        "recibe una confirmación")), sources);
    }

    private static RequirementsDocument document(List<Story> stories) {
        return new RequirementsDocument("Reservas de mesas", "Plataforma de reservas", "Gastronomía",
                Instant.parse("2026-11-29T15:00:00Z"), "2026.11.29", Language.ES, true, stories.size(),
                List.of("Debe funcionar sin conexión"), List.of(new GlossaryTerm("Comensal", "Persona que reserva")),
                List.of(new Section(Priority.HIGH, stories)));
    }

    private static String wordText(byte[] bytes) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return extractor.getText();
        }
    }

    private static String pdfText(byte[] bytes) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(pdf);
        }
    }

    @Test
    @DisplayName("the Word document opens and holds the cover, contents, context, stories, criteria, quality and sources")
    void should_write_a_word_document_that_opens() throws IOException {
        byte[] bytes = adapter.render(document(List.of(
                story("HU-001", "Reservar una mesa", List.of("quiero reservar una mesa en línea")))), Format.DOCX);

        String text = wordText(bytes);
        assertThat(text).contains("Documento de requisitos", "Reservas de mesas", "Versión: 2026.11.29")
                .contains("Contenido", "Restricciones", "Debe funcionar sin conexión", "Glosario", "Comensal")
                .contains("HU-001", "Reservar una mesa")
                .contains("Como comensal, quiero reservar una mesa en línea, para no llamar por teléfono")
                .contains("Prioridad: Alta", "Puntos: 3", "Calidad: 92/100")
                .contains("Escenario 1: Camino feliz", "Dado: hay mesas libres", "Cuando: el comensal reserva",
                        "Entonces: recibe una confirmación")
                .contains("Origen en la reunión", "quiero reservar una mesa en línea");
    }

    @Test
    @DisplayName("the PDF opens and holds the same sections, in English when asked")
    void should_write_a_pdf_that_opens() throws IOException {
        RequirementsDocument english = new RequirementsDocument("Table booking", null, null,
                Instant.parse("2026-11-29T15:00:00Z"), "2026.11.29", Language.EN, false, 1, List.of(), List.of(),
                List.of(new Section(Priority.HIGH, List.of(story("US-001", "Book a table", List.of())))));

        byte[] bytes = adapter.render(english, Format.PDF);

        assertThat(new String(bytes, 0, 5)).isEqualTo("%PDF-");
        String text = pdfText(bytes);
        assertThat(text).contains("Requirements document", "Table booking", "Version: 2026.11.29", "US-001",
                "Book a table", "Quality: 92/100", "Acceptance criteria", "Given: hay mesas libres", "As a comensal, I want reservar una mesa en línea, so that no llamar por teléfono")
                .doesNotContain("Meeting origin");
    }

    @Test
    @DisplayName("accents, quotes, ampersands, angle brackets, emoji and control characters do not break either file")
    void should_survive_special_characters() throws IOException {
        String nasty = "Reservar <mesa> & \"pagar\" ñandú 😀 \u0007 中文 'ok'";
        RequirementsDocument document = document(List.of(story("HU-001", nasty, List.of(nasty))));

        String word = wordText(adapter.render(document, Format.DOCX));
        String pdf = pdfText(adapter.render(document, Format.PDF));

        assertThat(word).contains("Reservar <mesa> & \"pagar\" ñandú").doesNotContain("\u0007");
        assertThat(pdf).contains("Reservar <mesa> & \"pagar\" ñandú");
    }

    @Test
    @DisplayName("long texts, an unbroken word wider than the page and many stories flow onto several PDF pages")
    void should_paginate_a_large_document() throws IOException {
        List<Story> stories = new ArrayList<>();
        for (int i = 1; i <= 80; i++) {
            stories.add(story("HU-%03d".formatted(i), "Historia " + i + " " + "larga ".repeat(40),
                    List.of("x".repeat(400))));
        }

        byte[] pdfBytes = adapter.render(document(stories), Format.PDF);
        byte[] wordBytes = adapter.render(document(stories), Format.DOCX);

        try (PDDocument pdf = Loader.loadPDF(pdfBytes)) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(5);
        }
        assertThat(pdfText(pdfBytes)).contains("HU-080");
        assertThat(wordText(wordBytes)).contains("HU-080");
    }

    @Test
    @DisplayName("a story without criteria says so, and a document without context has no context section")
    void should_handle_empty_parts() throws IOException {
        Story bare = new Story("HU-001", "Reservar", "comensal", "reservar", "comer", Priority.LOW, null, null,
                List.of(), List.of());
        RequirementsDocument document = new RequirementsDocument("P", null, null,
                Instant.parse("2026-11-29T15:00:00Z"), "2026.11.29", Language.ES, false, 1, List.of(), List.of(),
                List.of(new Section(Priority.LOW, List.of(bare))));

        String word = wordText(adapter.render(document, Format.DOCX));

        assertThat(word).contains("Aún sin criterios de aceptación.").doesNotContain("Restricciones", "Calidad:");
    }

    private static RequirementsDocument isoDocument(Language language) {
        RequirementsDocument base = new RequirementsDocument("Reservas de mesas", "Plataforma de reservas",
                "Gastronomía", Instant.parse("2026-11-29T15:00:00Z"), "2026.11.29", language, true, 1,
                List.of("Debe funcionar sin conexión"), List.of(new GlossaryTerm("Comensal", "Persona que reserva")),
                List.of(new Section(Priority.HIGH,
                        List.of(story("HU-001", "Reservar una mesa", List.of("quiero reservar una mesa"))))));
        return new RequirementsDocument(base.projectName(), base.description(), base.domain(), base.generatedAt(),
                base.version(), base.language(), base.includesSources(), base.totalApproved(), base.constraints(),
                base.glossary(), base.sections(), RequirementsDocument.Template.ISO_29148,
                com.kntro.reqsai.discovery.application.service.IsoRequirementsOutline.build(base));
    }

    @Test
    @DisplayName("the ISO Word document holds the numbered sections of the standard and the requirement with its criteria")
    void should_write_the_iso_word_document() throws IOException {
        byte[] bytes = adapter.render(isoDocument(Language.ES), Format.DOCX);

        String text = wordText(bytes);
        assertThat(text).contains("ISO/IEC/IEEE 29148", "1  Introducción", "1.1  Propósito", "1.3  Definiciones",
                        "2.2  Restricciones", "3  Requisitos específicos", "3.1  Requisitos funcionales",
                        "3.2  Requisitos no funcionales", "4  Verificación y trazabilidad")
                .contains("Comensal: Persona que reserva", "Debe funcionar sin conexión")
                .contains("3.1.1  HU-001  Reservar una mesa", "Dado: hay mesas libres", "Calidad: 92/100")
                .contains("3.1.1  HU-001  |  Alta  |  1 criterios  |  Calidad 92/100  |  1 citas");
    }

    @Test
    @DisplayName("the ISO Word headings carry outline levels so Word lists them in its navigation pane")
    void should_mark_the_iso_headings_with_outline_levels() throws IOException {
        byte[] bytes = adapter.render(isoDocument(Language.ES), Format.DOCX);

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            var levelled = doc.getParagraphs().stream()
                    .filter(p -> p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetOutlineLvl()).toList();
            assertThat(levelled).extracting(p -> p.getText().strip())
                    .contains("1  Introducción", "1.1  Propósito", "3.1  Requisitos funcionales");
            assertThat(levelled.stream().filter(p -> p.getText().strip().equals("1  Introducción")).findFirst()
                    .orElseThrow().getCTP().getPPr().getOutlineLvl().getVal()).isEqualTo(java.math.BigInteger.ZERO);
            assertThat(levelled.stream().filter(p -> p.getText().strip().equals("1.1  Propósito")).findFirst()
                    .orElseThrow().getCTP().getPPr().getOutlineLvl().getVal()).isEqualTo(java.math.BigInteger.ONE);
        }
    }

    @Test
    @DisplayName("the ISO PDF opens and holds the same sections, in English when asked")
    void should_write_the_iso_pdf() throws IOException {
        String english = pdfText(adapter.render(isoDocument(Language.EN), Format.PDF));
        String spanish = pdfText(adapter.render(isoDocument(Language.ES), Format.PDF));

        assertThat(english).contains("ISO/IEC/IEEE 29148", "1  Introduction", "2  Overall description",
                "3.1  Functional requirements", "4  Verification and traceability", "3.1.1  US-001".replace("US", "HU"));
        assertThat(spanish).contains("1  Introducción", "3.1.1  HU-001  Reservar una mesa", "Dado: hay mesas libres");
    }
}
