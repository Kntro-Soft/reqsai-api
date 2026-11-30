package com.kntro.reqsai.discovery.application.port;

import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * Output port that writes a {@link RequirementsDocument} as a file (F1). The library behind it (Apache POI for
 * Word, Apache PDFBox for PDF) can be changed without touching the use case.
 */
public interface RequirementsDocumentPort {

    /** The bytes of the document in the given format. */
    byte[] render(RequirementsDocument document, Format format);

    /** A file format the document can be written in. */
    enum Format {
        DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        PDF("pdf", "application/pdf");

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
            String text = value.strip().toLowerCase(Locale.ROOT);
            for (Format format : values()) {
                if (format.extension.equals(text)) {
                    return format;
                }
            }
            return null;
        }
    }
}
