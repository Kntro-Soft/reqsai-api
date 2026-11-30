package com.kntro.reqsai.discovery.application.query;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;

import java.util.UUID;

/**
 * Ask for the requirements document of a project (F1).
 *
 * @param includeSources whether each story carries the quotes of the meetings it comes from
 * @param template       the layout: the standard one or the ISO/IEC/IEEE 29148 sections
 */
public record ExportRequirementsDocumentQuery(UUID projectId, RequirementsDocumentPort.Format format,
                                              boolean includeSources, RequirementsDocument.Language language,
                                              RequirementsDocument.Template template) {

    /** The standard template. */
    public ExportRequirementsDocumentQuery(UUID projectId, RequirementsDocumentPort.Format format,
                                           boolean includeSources, RequirementsDocument.Language language) {
        this(projectId, format, includeSources, language, RequirementsDocument.Template.STANDARD);
    }
}
