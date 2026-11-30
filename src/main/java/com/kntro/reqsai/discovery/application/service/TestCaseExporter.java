package com.kntro.reqsai.discovery.application.service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Writes test cases as a file (F6): CSV, importable into test tools, or Markdown, to read and review. Pure.
 *
 * <p>The CSV follows RFC 4180 (comma-separated, fields with commas, quotes or line breaks in quotes, CRLF between
 * rows) with one row per test case and the story it comes from; preconditions and steps are one item per line
 * inside the field. A cell that starts with {@code = + - @} (or a tab) is prefixed with an apostrophe so a
 * spreadsheet never runs it as a formula.
 */
public final class TestCaseExporter {

    /** The language of the fixed texts of the Markdown file. */
    public enum Language {
        ES, EN;

        public static Language parse(String value) {
            return value != null && value.strip().toLowerCase(Locale.ROOT).startsWith("en") ? EN : ES;
        }
    }

    /** Columns of the CSV: machine-friendly and the same in every language. */
    public static final List<String> CSV_HEADER = List.of("story_id", "story_title", "story_status", "test_case",
            "title", "preconditions", "steps", "expected_result");

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private TestCaseExporter() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    public static String csv(List<TestCase> cases) {
        StringBuilder out = new StringBuilder();
        row(out, CSV_HEADER);
        for (TestCase testCase : cases) {
            row(out, List.of(testCase.storyId().toString(), testCase.storyTitle(), testCase.storyStatus().name(),
                    String.valueOf(testCase.number()), testCase.title(), String.join("\n", testCase.preconditions()),
                    String.join("\n", testCase.steps()), testCase.expectedResult()));
        }
        return out.toString();
    }

    public static String markdown(String projectName, List<TestCase> cases, Language language, Instant generatedAt) {
        boolean en = language == Language.EN;
        StringBuilder out = new StringBuilder();
        out.append("# ").append(en ? "Test cases" : "Casos de prueba").append(" - ").append(inline(projectName))
                .append("\n\n");
        out.append(en ? "Generated on " : "Generado el ").append(DAY.format(generatedAt)).append(". ")
                .append(en
                        ? "They are derived from the acceptance criteria: a starting point for the team to review, "
                        + "not a finished test plan."
                        : "Se derivan de los criterios de aceptación: son un punto de partida que el equipo revisa, "
                        + "no un plan de pruebas terminado.")
                .append("\n");
        java.util.UUID current = null;
        for (TestCase testCase : cases) {
            if (!testCase.storyId().equals(current)) {
                current = testCase.storyId();
                out.append("\n## ").append(inline(testCase.storyTitle())).append("\n");
            }
            out.append("\n### ").append(en ? "Case " : "Caso ").append(testCase.number()).append(": ")
                    .append(inline(testCase.title())).append("\n\n");
            out.append("**").append(en ? "Preconditions" : "Precondiciones").append("**\n\n");
            testCase.preconditions().forEach(p -> out.append("- ").append(inline(p)).append("\n"));
            out.append("\n**").append(en ? "Steps" : "Pasos").append("**\n\n");
            int step = 1;
            for (String s : testCase.steps()) {
                out.append(step++).append(". ").append(inline(s)).append("\n");
            }
            out.append("\n**").append(en ? "Expected result" : "Resultado esperado").append("**\n\n")
                    .append(inline(testCase.expectedResult())).append("\n");
        }
        return out.toString();
    }

    /** One CSV record, CRLF-terminated. */
    private static void row(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(cell(cells.get(i)));
        }
        out.append("\r\n");
    }

    /** One CSV field: neutralized when it could run as a formula, quoted when it needs to be. */
    static String cell(String value) {
        String text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        boolean quote = text.indexOf(',') >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        return quote ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }

    /** Text on one Markdown line: line breaks folded into spaces so a heading or list item stays one line. */
    private static String inline(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }
}
