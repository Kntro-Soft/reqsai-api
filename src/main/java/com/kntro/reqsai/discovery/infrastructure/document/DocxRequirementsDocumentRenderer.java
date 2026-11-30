package com.kntro.reqsai.discovery.infrastructure.document;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Block;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Criterion;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Labels;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Section;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;
import org.apache.poi.xwpf.usermodel.BreakType;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;

/** Writes a {@link RequirementsDocument} as a Word {@code .docx} with Apache POI. */
final class DocxRequirementsDocumentRenderer {

    private static final String FONT = "Calibri";

    private DocxRequirementsDocumentRenderer() {
    }

    static byte[] render(RequirementsDocument document) throws IOException {
        Labels labels = Labels.of(document.language());
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            cover(doc, document, labels);
            if (document.template() == RequirementsDocument.Template.ISO_29148) {
                outline(doc, document, labels);
            } else {
                contents(doc, document, labels);
                context(doc, document, labels);
                stories(doc, document, labels);
            }
            doc.write(out);
            return out.toByteArray();
        }
    }

    private static void cover(XWPFDocument doc, RequirementsDocument document, Labels labels) {
        XWPFParagraph spacer = doc.createParagraph();
        spacer.setSpacingAfter(3_000);
        text(doc, labels.documentTitle(), 30, true, false, ParagraphAlignment.LEFT, 200);
        if (document.template() == RequirementsDocument.Template.ISO_29148) {
            text(doc, "ISO/IEC/IEEE 29148", 14, false, true, ParagraphAlignment.LEFT, 120);
        }
        text(doc, document.projectName(), 22, true, false, ParagraphAlignment.LEFT, 600);
        text(doc, labels.version() + ": " + document.version(), 12, false, false, ParagraphAlignment.LEFT, 80);
        text(doc, labels.generated() + ": " + DocumentText.generatedOn(document), 12, false, false,
                ParagraphAlignment.LEFT, 80);
        if (document.domain() != null) {
            text(doc, labels.domain() + ": " + document.domain(), 12, false, false, ParagraphAlignment.LEFT, 80);
        }
        text(doc, labels.storiesIncluded() + ": " + document.storyCount(), 12, false, false,
                ParagraphAlignment.LEFT, 80);
        if (document.truncated()) {
            text(doc, labels.truncatedNote().formatted(document.storyCount()), 11, false, true,
                    ParagraphAlignment.LEFT, 80);
        }
        if (document.description() != null) {
            text(doc, document.description(), 12, false, false, ParagraphAlignment.LEFT, 240);
        }
        pageBreak(doc);
    }

    private static void contents(XWPFDocument doc, RequirementsDocument document, Labels labels) {
        heading(doc, labels.contents(), 18);
        if (!document.constraints().isEmpty() || !document.glossary().isEmpty()) {
            line(doc, labels.projectContext(), 12, true, false, 0);
        }
        for (Section section : document.sections()) {
            line(doc, "%s: %s (%d)".formatted(labels.stories(), labels.priorityName(section.priority(),
                    document.language()), section.stories().size()), 12, true, false, 120);
            for (Story story : section.stories()) {
                line(doc, story.code() + "  " + story.title(), 11, false, false, 360);
            }
        }
        pageBreak(doc);
    }

    private static void context(XWPFDocument doc, RequirementsDocument document, Labels labels) {
        if (document.constraints().isEmpty() && document.glossary().isEmpty()) {
            return;
        }
        heading(doc, labels.projectContext(), 18);
        if (!document.constraints().isEmpty()) {
            heading(doc, labels.constraints(), 14);
            document.constraints().forEach(c -> line(doc, "• " + c, 11, false, false, 120));
        }
        if (!document.glossary().isEmpty()) {
            heading(doc, labels.glossary(), 14);
            document.glossary().forEach(t -> {
                XWPFParagraph p = doc.createParagraph();
                p.setSpacingAfter(100);
                run(p, t.term(), 11, true, false);
                run(p, ": " + t.definition(), 11, false, false);
            });
        }
        pageBreak(doc);
    }

    private static void stories(XWPFDocument doc, RequirementsDocument document, Labels labels) {
        heading(doc, labels.stories(), 18);
        for (Section section : document.sections()) {
            heading(doc, "%s (%d)".formatted(labels.priorityName(section.priority(), document.language()),
                    section.stories().size()), 15);
            for (Story story : section.stories()) {
                story(doc, document, labels, story);
            }
        }
    }

    /** The body of the ISO template: the blocks of the outline one after another, headings with outline levels. */
    private static void outline(XWPFDocument doc, RequirementsDocument document, Labels labels) {
        for (Block block : document.outline()) {
            switch (block) {
                case Block.Heading h -> heading(doc, (h.number().isEmpty() ? "" : h.number() + "  ") + h.text(),
                        h.level() == 1 ? 18 : 14, h.level());
                case Block.Paragraph p -> line(doc, p.text(), 11, false, p.italic(), 120);
                case Block.Bullet b -> line(doc, "• " + b.text(), 11, false, false, 80);
                case Block.Term t -> {
                    XWPFParagraph p = doc.createParagraph();
                    p.setSpacingAfter(80);
                    run(p, t.term(), 11, true, false);
                    run(p, ": " + t.definition(), 11, false, false);
                }
                case Block.Entry e -> {
                    XWPFParagraph p = doc.createParagraph();
                    p.setIndentationLeft(360 * e.level());
                    p.setSpacingAfter(40);
                    run(p, e.text(), 11, false, false);
                }
                case Block.Requirement r -> story(doc, document, labels, r.story(), r.number() + "  ");
                case Block.PageBreak ignored -> pageBreak(doc);
            }
        }
    }

    private static void story(XWPFDocument doc, RequirementsDocument document, Labels labels, Story story) {
        story(doc, document, labels, story, "");
    }

    private static void story(XWPFDocument doc, RequirementsDocument document, Labels labels, Story story,
                              String numberPrefix) {
        XWPFParagraph title = doc.createParagraph();
        title.setSpacingBefore(240);
        title.setSpacingAfter(60);
        title.setKeepNext(true);
        run(title, numberPrefix + story.code() + "  " + story.title(), 13, true, false);
        line(doc, DocumentText.statement(story, labels), 11, false, true, 60);
        line(doc, DocumentText.facts(story, labels, document.language()), 10, false, false, 100);

        line(doc, labels.criteria(), 11, true, false, 40);
        if (story.criteria().isEmpty()) {
            line(doc, labels.noCriteria(), 10, false, true, 60);
        }
        int index = 1;
        for (Criterion criterion : story.criteria()) {
            line(doc, DocumentText.criterionTitle(criterion, index++, labels), 10, true, false, 20);
            criterionLine(doc, labels.given(), criterion.given());
            criterionLine(doc, labels.when(), criterion.when());
            criterionLine(doc, labels.then(), criterion.then());
        }
        if (!story.sources().isEmpty()) {
            line(doc, labels.sources(), 11, true, false, 40);
            story.sources().forEach(q -> line(doc, "“" + q + "”", 10, false, true, 40));
        }
    }

    private static void criterionLine(XWPFDocument doc, String label, String value) {
        XWPFParagraph p = doc.createParagraph();
        p.setIndentationLeft(360);
        p.setSpacingAfter(20);
        run(p, label + ": ", 10, true, false);
        run(p, value, 10, false, false);
    }

    private static void heading(XWPFDocument doc, String value, int size) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(240);
        p.setSpacingAfter(120);
        p.setKeepNext(true);
        run(p, value, size, true, false);
    }

    /** A heading that Word lists in its navigation pane: the paragraph carries an outline level (1 is the top). */
    private static void heading(XWPFDocument doc, String value, int size, int level) {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(240);
        p.setSpacingAfter(120);
        p.setKeepNext(true);
        CTPPr properties = p.getCTP().isSetPPr() ? p.getCTP().getPPr() : p.getCTP().addNewPPr();
        properties.addNewOutlineLvl().setVal(BigInteger.valueOf(level - 1L));
        run(p, value, size, true, false);
    }

    private static void text(XWPFDocument doc, String value, int size, boolean bold, boolean italic,
                             ParagraphAlignment alignment, int after) {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(alignment);
        p.setSpacingAfter(after);
        run(p, value, size, bold, italic);
    }

    private static void line(XWPFDocument doc, String value, int size, boolean bold, boolean italic, int after) {
        text(doc, value, size, bold, italic, ParagraphAlignment.LEFT, after);
    }

    private static void run(XWPFParagraph paragraph, String value, int size, boolean bold, boolean italic) {
        XWPFRun run = paragraph.createRun();
        run.setFontFamily(FONT);
        run.setFontSize(size);
        run.setBold(bold);
        run.setItalic(italic);
        String[] lines = XmlSafe.clean(value).split("\n", -1);
        run.setText(lines[0]);
        for (int i = 1; i < lines.length; i++) {
            run.addBreak();
            run.setText(lines[i], run.getCTR().sizeOfTArray());
        }
    }

    private static void pageBreak(XWPFDocument doc) {
        doc.createParagraph().createRun().addBreak(BreakType.PAGE);
    }
}
