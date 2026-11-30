package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.handler.ExportRequirementsDocumentQueryHandler;
import com.kntro.reqsai.discovery.application.handler.RenderedRequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;
import com.kntro.reqsai.discovery.application.query.ExportRequirementsDocumentQuery;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.RequirementsDocumentController;
import com.kntro.reqsai.shared.domain.exception.CommonError;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Implementation of the {@link RequirementsDocumentController} API contract. */
@RestController
@RequiredArgsConstructor
public class RequirementsDocumentControllerImpl implements RequirementsDocumentController {

    private final ExportRequirementsDocumentQueryHandler exportDocument;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'STORY_READ', authentication)")
    public ResponseEntity<byte[]> export(UUID projectId, String format, boolean includeSources, String language,
                                         String template) {
        RequirementsDocumentPort.Format parsed = RequirementsDocumentPort.Format.parse(format);
        if (parsed == null) {
            throw new DomainException(CommonError.INVALID_FIELD,
                    "Unsupported format '%s': use docx or pdf".formatted(format));
        }
        RenderedRequirementsDocument file = exportDocument.handle(new ExportRequirementsDocumentQuery(
                projectId, parsed, includeSources, RequirementsDocument.Language.parse(language),
                RequirementsDocument.Template.parse(template)));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }
}
