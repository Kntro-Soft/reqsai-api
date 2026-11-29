package com.kntro.reqsai.discovery.application.query;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;

import java.util.UUID;

/**
 * Ask for the requirements document of a project (F1).
 *
 * @param includeSources whether each story carries the quotes of the meetings it comes from
 */
public record ExportRequirementsDocumentQuery(UUID projectId, RequirementsDocumentPort.Format format,
                                              boolean includeSources, RequirementsDocument.Language language) {
}
