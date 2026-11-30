package com.kntro.reqsai.discovery.infrastructure.document;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Block;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Criterion;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Labels;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Section;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes a {@link RequirementsDocument} as a PDF with Apache PDFBox: A4, Helvetica, word-wrapped text that flows
 * onto new pages, with a page number in the footer. Characters the font cannot draw (outside Latin-1) are shown as
 * {@code ?} instead of failing the export.
 */
final class PdfRequirementsDocumentRenderer {

    private static final float MARGIN = 56f;
    private static final float BOTTOM = 64f;

    private PdfRequirementsDocumentRenderer() {
    }

    static byte[] render(RequirementsDocument document) throws IOException {
        Labels labels = Labels.of(document.language());
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Writer w = new Writer(pdf);
            cover(w, document, labels);
            if (document.template() == RequirementsDocument.Template.ISO_29148) {
                outline(w, document, labels);
            } else {
                contents(w, document, labels);
                context(w, document, labels);
                stories(w, document, labels);
            }
            w.finish(labels.page());
            pdf.save(out);
            return out.toByteArray();
        }
    }

    private static void cover(Writer w, RequirementsDocument document, Labels labels) throws IOException {
        w.space(150);
        w.paragraph(labels.documentTitle(), Writer.BOLD, 28, 0, 10);
        if (document.template() == RequirementsDocument.Template.ISO_29148) {
            w.paragraph("ISO/IEC/IEEE 29148", Writer.ITALIC, 14, 0, 8);
        }
        w.paragraph(document.projectName(), Writer.BOLD, 20, 0, 24);
        w.paragraph(labels.version() + ": " + document.version(), Writer.REGULAR, 12, 0, 4);
        w.paragraph(labels.generated() + ": " + DocumentText.generatedOn(document), Writer.REGULAR, 12, 0, 4);
        if (document.domain() != null) {
            w.paragraph(labels.domain() + ": " + document.domain(), Writer.REGULAR, 12, 0, 4);
        }
        w.paragraph(labels.storiesIncluded() + ": " + document.storyCount(), Writer.REGULAR, 12, 0, 4);
        if (document.truncated()) {
            w.paragraph(labels.truncatedNote().formatted(document.storyCount()), Writer.ITALIC, 11, 0, 4);
        }
        if (document.description() != null) {
            w.space(10);
            w.paragraph(document.description(), Writer.REGULAR, 12, 0, 8);
        }
        w.newPage();
    }

    private static void contents(Writer w, RequirementsDocument document, Labels labels) throws IOException {
        w.paragraph(labels.contents(), Writer.BOLD, 18, 0, 10);
        if (!document.constraints().isEmpty() || !document.glossary().isEmpty()) {
            w.paragraph(labels.projectContext(), Writer.BOLD, 12, 0, 6);
        }
        for (Section section : document.sections()) {
            w.paragraph("%s: %s (%d)".formatted(labels.stories(),
                    labels.priorityName(section.priority(), document.language()), section.stories().size()),
                    Writer.BOLD, 12, 0, 4);
            for (Story story : section.stories()) {
                w.paragraph(story.code() + "  " + story.title(), Writer.REGULAR, 11, 18, 2);
            }
            w.space(4);
        }
        w.newPage();
    }

    private static void context(Writer w, RequirementsDocument document, Labels labels) throws IOException {
        if (document.constraints().isEmpty() && document.glossary().isEmpty()) {
            return;
        }
        w.paragraph(labels.projectContext(), Writer.BOLD, 18, 0, 10);
        if (!document.constraints().isEmpty()) {
            w.paragraph(labels.constraints(), Writer.BOLD, 14, 0, 6);
            for (String constraint : document.constraints()) {
                w.paragraph("- " + constraint, Writer.REGULAR, 11, 10, 3);
            }
        }
        if (!document.glossary().isEmpty()) {
            w.space(6);
            w.paragraph(labels.glossary(), Writer.BOLD, 14, 0, 6);
            for (var term : document.glossary()) {
                w.paragraph(term.term() + ": " + term.definition(), Writer.REGULAR, 11, 10, 3);
            }
        }
        w.newPage();
    }

    private static void stories(Writer w, RequirementsDocument document, Labels labels) throws IOException {
        w.paragraph(labels.stories(), Writer.BOLD, 18, 0, 8);
        for (Section section : document.sections()) {
            w.paragraph("%s (%d)".formatted(labels.priorityName(section.priority(), document.language()),
                    section.stories().size()), Writer.BOLD, 15, 0, 6);
            for (Story story : section.stories()) {
                story(w, document, labels, story);
            }
        }
    }

    /** The body of the ISO template: the blocks of the outline one after another. */
    private static void outline(Writer w, RequirementsDocument document, Labels labels) throws IOException {
        for (Block block : document.outline()) {
            switch (block) {
                case Block.Heading h -> {
                    w.keepTogether(60);
                    w.space(h.level() == 1 ? 10 : 6);
                    w.paragraph((h.number().isEmpty() ? "" : h.number() + "  ") + h.text(), Writer.BOLD,
                            h.level() == 1 ? 18 : 14, 0, 6);
                }
                case Block.Paragraph p -> w.paragraph(p.text(), p.italic() ? Writer.ITALIC : Writer.REGULAR, 11, 0, 6);
                case Block.Bullet b -> w.paragraph("- " + b.text(), Writer.REGULAR, 11, 10, 3);
                case Block.Term t -> w.paragraph(t.term() + ": " + t.definition(), Writer.REGULAR, 11, 10, 3);
                case Block.Entry e -> w.paragraph(e.text(), Writer.REGULAR, 11, 18f * e.level(), 2);
                case Block.Requirement r -> story(w, document, labels, r.story(), r.number() + "  ");
                case Block.PageBreak ignored -> w.newPage();
            }
        }
    }

    private static void story(Writer w, RequirementsDocument document, Labels labels, Story story)
            throws IOException {
        story(w, document, labels, story, "");
    }

    private static void story(Writer w, RequirementsDocument document, Labels labels, Story story,
                              String numberPrefix) throws IOException {
        w.keepTogether(90);
        w.space(8);
        w.paragraph(numberPrefix + story.code() + "  " + story.title(), Writer.BOLD, 13, 0, 3);
        w.paragraph(DocumentText.statement(story, labels), Writer.ITALIC, 11, 0, 3);
        w.paragraph(DocumentText.facts(story, labels, document.language()), Writer.REGULAR, 10, 0, 6);

        w.paragraph(labels.criteria(), Writer.BOLD, 11, 0, 2);
        if (story.criteria().isEmpty()) {
            w.paragraph(labels.noCriteria(), Writer.ITALIC, 10, 0, 4);
        }
        int index = 1;
        for (Criterion criterion : story.criteria()) {
            w.paragraph(DocumentText.criterionTitle(criterion, index++, labels), Writer.BOLD, 10, 0, 1);
            w.paragraph(labels.given() + ": " + criterion.given(), Writer.REGULAR, 10, 16, 1);
            w.paragraph(labels.when() + ": " + criterion.when(), Writer.REGULAR, 10, 16, 1);
            w.paragraph(labels.then() + ": " + criterion.then(), Writer.REGULAR, 10, 16, 4);
        }
        if (!story.sources().isEmpty()) {
            w.paragraph(labels.sources(), Writer.BOLD, 11, 0, 2);
            for (String quote : story.sources()) {
                w.paragraph("\"" + quote + "\"", Writer.ITALIC, 10, 10, 2);
            }
        }
    }

    /** A cursor that writes wrapped paragraphs top to bottom and opens a new page when one fills up. */
    private static final class Writer {

        static final int REGULAR = 0;
        static final int BOLD = 1;
        static final int ITALIC = 2;

        private final PDDocument pdf;
        private final PDFont[] fonts = {
                new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),
                new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE)};
        private final float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
        private PDPageContentStream stream;
        private float y;
        private boolean pageHasContent;

        Writer(PDDocument pdf) throws IOException {
            this.pdf = pdf;
            openPage();
        }

        private void openPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            pdf.addPage(page);
            stream = new PDPageContentStream(pdf, page);
            y = PDRectangle.A4.getHeight() - MARGIN;
            pageHasContent = false;
        }

        void newPage() throws IOException {
            if (pageHasContent) {
                openPage();
            }
        }

        void space(float points) throws IOException {
            y -= points;
            if (y < BOTTOM) {
                openPage();
            }
        }

        /** Starts a new page unless at least {@code points} remain on this one. */
        void keepTogether(float points) throws IOException {
            if (y - points < BOTTOM && pageHasContent) {
                openPage();
            }
        }

        void paragraph(String text, int style, float size, float indent, float after) throws IOException {
            PDFont font = fonts[style];
            float leading = size * 1.3f;
            for (String line : wrap(XmlSafe.clean(text), font, size, width - indent)) {
                if (y - leading < BOTTOM) {
                    openPage();
                }
                y -= leading;
                stream.beginText();
                stream.setFont(font, size);
                stream.newLineAtOffset(MARGIN + indent, y);
                stream.showText(line);
                stream.endText();
                pageHasContent = true;
            }
            y -= after;
        }

        /** Adds the page numbers and closes the last page. */
        void finish(String pageLabel) throws IOException {
            stream.close();
            int total = pdf.getNumberOfPages();
            PDFont font = fonts[REGULAR];
            for (int i = 0; i < total; i++) {
                try (PDPageContentStream footer = new PDPageContentStream(pdf, pdf.getPage(i),
                        PDPageContentStream.AppendMode.APPEND, true)) {
                    String label = encodable("%s %d / %d".formatted(pageLabel, i + 1, total), font);
                    float labelWidth = font.getStringWidth(label) / 1000f * 9;
                    footer.beginText();
                    footer.setFont(font, 9);
                    footer.newLineAtOffset(PDRectangle.A4.getWidth() / 2 - labelWidth / 2, 30);
                    footer.showText(label);
                    footer.endText();
                }
            }
        }

        private List<String> wrap(String text, PDFont font, float size, float max) throws IOException {
            List<String> lines = new ArrayList<>();
            for (String paragraph : text.split("\n", -1)) {
                StringBuilder line = new StringBuilder();
                for (String word : paragraph.split(" ")) {
                    String safe = encodable(word.replace("\t", "    "), font);
                    for (String piece : breakLong(safe, font, size, max)) {
                        String candidate = line.isEmpty() ? piece : line + " " + piece;
                        if (!line.isEmpty() && font.getStringWidth(candidate) / 1000f * size > max) {
                            lines.add(line.toString());
                            line = new StringBuilder(piece);
                        } else {
                            line = new StringBuilder(candidate);
                        }
                    }
                }
                lines.add(line.toString());
            }
            return lines;
        }

        /** Splits a word wider than the line (an unbroken URL, say) into pieces that fit. */
        private List<String> breakLong(String word, PDFont font, float size, float max) throws IOException {
            if (font.getStringWidth(word) / 1000f * size <= max) {
                return List.of(word);
            }
            List<String> pieces = new ArrayList<>();
            StringBuilder piece = new StringBuilder();
            for (char c : word.toCharArray()) {
                if (font.getStringWidth(piece.toString() + c) / 1000f * size > max && !piece.isEmpty()) {
                    pieces.add(piece.toString());
                    piece = new StringBuilder();
                }
                piece.append(c);
            }
            pieces.add(piece.toString());
            return pieces;
        }

        /** The text with every character the font cannot draw replaced by {@code ?}. */
        private static String encodable(String text, PDFont font) {
            StringBuilder out = new StringBuilder(text.length());
            text.codePoints().forEach(cp -> {
                String single = new String(Character.toChars(cp));
                try {
                    font.encode(single);
                    out.append(single);
                } catch (IOException | IllegalArgumentException e) {
                    out.append('?');
                }
            });
            return out.toString();
        }
    }
}
