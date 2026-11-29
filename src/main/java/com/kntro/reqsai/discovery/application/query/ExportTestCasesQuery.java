package com.kntro.reqsai.discovery.application.query;

import com.kntro.reqsai.discovery.application.service.TestCaseExporter;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Ask for the test cases of a project's stories as a file (F6).
 *
 * @param status only the stories in this status; null = every story
 */
public record ExportTestCasesQuery(UUID projectId, Format format, @Nullable StoryStatus status,
                                   TestCaseExporter.Language language) {

    /** A file format the test cases can be exported in. */
    public enum Format {
        CSV("csv", "text/csv"),
        MD("md", "text/markdown");

        private final String extension;
        private final String mediaType;

        Format(String extension, String mediaType) {
            this.extension = extension;
            this.mediaType = mediaType;
        }

        public String extension() {
            return extension;
        }

        public String mediaType() {
            return mediaType;
        }

        /** The format named by {@code value} (case-insensitive), or null when it is not supported. */
        public static @Nullable Format parse(@Nullable String value) {
            if (value == null) {
                return null;
            }
            String text = value.strip().toLowerCase(java.util.Locale.ROOT);
            for (Format format : values()) {
                if (format.extension.equals(text)) {
                    return format;
                }
            }
            return null;
        }
    }
}
