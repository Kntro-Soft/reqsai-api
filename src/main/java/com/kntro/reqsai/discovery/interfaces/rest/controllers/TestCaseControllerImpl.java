package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.handler.ExportTestCasesQueryHandler;
import com.kntro.reqsai.discovery.application.handler.GetStoryTestCasesQueryHandler;
import com.kntro.reqsai.discovery.application.handler.RenderedTestCases;
import com.kntro.reqsai.discovery.application.query.ExportTestCasesQuery;
import com.kntro.reqsai.discovery.application.query.GetStoryTestCasesQuery;
import com.kntro.reqsai.discovery.application.service.TestCaseExporter;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryTestCasesResponse;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.StoryTestCasesResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.TestCaseController;
import com.kntro.reqsai.shared.domain.exception.CommonError;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/** Implementation of the {@link TestCaseController} API contract. */
@RestController
@RequiredArgsConstructor
public class TestCaseControllerImpl implements TestCaseController {

    private final GetStoryTestCasesQueryHandler getTestCases;
    private final ExportTestCasesQueryHandler exportTestCases;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'STORY_READ', authentication)")
    public ResponseEntity<StoryTestCasesResponse> getForStory(UUID projectId, UUID storyId) {
        return ResponseEntity.ok(StoryTestCasesResponseMapper.toResponse(
                getTestCases.handle(new GetStoryTestCasesQuery(projectId, storyId))));
    }

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'STORY_READ', authentication)")
    public ResponseEntity<byte[]> export(UUID projectId, String format, String status, String language) {
        ExportTestCasesQuery.Format parsed = ExportTestCasesQuery.Format.parse(format);
        if (parsed == null) {
            throw new DomainException(CommonError.INVALID_FIELD,
                    "Unsupported format '%s': use csv or md".formatted(format));
        }
        RenderedTestCases file = exportTestCases.handle(new ExportTestCasesQuery(projectId, parsed,
                parseStatus(status), TestCaseExporter.Language.parse(language)));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.content());
    }

    private static @Nullable StoryStatus parseStatus(@Nullable String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return StoryStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException(CommonError.INVALID_FIELD, "Unknown story status '%s'".formatted(status));
        }
    }
}
