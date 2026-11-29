package com.kntro.reqsai.discovery.infrastructure.document;

/** Cleans text before it goes into an XML or PDF document: control characters it cannot hold are dropped. */
final class XmlSafe {

    private XmlSafe() {
    }

    /** The text with carriage returns folded into newlines and every other control character removed. */
    static String clean(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        value.codePoints().forEach(cp -> {
            if (cp == '\r') {
                out.append('\n');
            } else if (cp == '\n' || cp == '\t') {
                out.appendCodePoint(cp);
            } else if (cp >= 0x20 && !(cp >= 0x7F && cp < 0xA0) && cp != 0xFFFE && cp != 0xFFFF
                    && !(cp >= 0xD800 && cp <= 0xDFFF)) {
                out.appendCodePoint(cp);
            }
        });
        return out.toString().replace("\n\n\n", "\n\n");
    }
}
