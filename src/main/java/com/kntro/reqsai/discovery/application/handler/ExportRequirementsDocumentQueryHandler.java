package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.ExportRequirementsDocumentQuery;
import com.kntro.reqsai.discovery.application.query.StoryFilter;
import com.kntro.reqsai.discovery.application.service.RequirementsDocumentAssembler;
import com.kntro.reqsai.discovery.application.service.StoryQualityReader;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.workspace.api.ProjectSnapshot;
import com.kntro.reqsai.workspace.api.WorkspaceModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Exports the approved stories of a project as a requirements document, in Word or PDF (F1). It reads the project
 * profile (constraints, glossary), the approved stories with their criteria and quality, and, when asked for, the
 * quotes of the meetings each one comes from; {@link RequirementsDocumentAssembler} lays them out and the
 * {@link RequirementsDocumentPort} writes the file. No AI is used and nothing is stored. A project without approved
 * stories answers {@code 422 NO_APPROVED_STORIES} and no file is made; a project that does not exist, {@code 404}.
 * The stories are read in pages and the document carries at most {@link RequirementsDocumentAssembler#MAX_STORIES}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExportRequirementsDocumentQueryHandler {

    private static final int PAGE_SIZE = 200;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final WorkspaceModuleApi workspace;
    private final UserStoryRepository stories;
    private final StoryQualityReader qualityReader;
    private final RequirementsDocumentPort documents;

    @Transactional(readOnly = true)
    public RenderedRequirementsDocument handle(ExportRequirementsDocumentQuery query) {
        ProjectSnapshot project = workspace.findProjectSnapshot(query.projectId())
                .orElseThrow(() -> DiscoveryExceptions.projectNotFound(query.projectId()));

        StoryFilter approvedOnly = new StoryFilter(null, StoryStatus.APPROVED, null, null, null);
        List<UserStory> approved = new ArrayList<>();
        long total = 0;
        for (int page = 0; approved.size() < RequirementsDocumentAssembler.MAX_STORIES; page++) {
            Page<UserStory> result = stories.findAllByProjectId(query.projectId(), approvedOnly,
                    PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "createdAt", "id")));
            total = result.getTotalElements();
            approved.addAll(result.getContent());
            if (!result.hasNext()) {
                break;
            }
        }
        if (approved.isEmpty()) {
            throw DiscoveryExceptions.noApprovedStories(query.projectId());
        }

        Instant now = Instant.now();
        RequirementsDocument document = RequirementsDocumentAssembler.assemble(project, approved, (int) total,
                qualityReader.read(approved), query.includeSources(), query.language(), now, query.template());
        byte[] bytes = documents.render(document, query.format());
        log.info("Requirements document of project {} exported as {}: {} of {} approved stories, sources={}",
                query.projectId(), query.format(), document.storyCount(), total, query.includeSources());
        String kind = query.template() == RequirementsDocument.Template.ISO_29148 ? "-iso29148" : "";
        return new RenderedRequirementsDocument("%s%s-%s.%s".formatted(slug(project.name()), kind, STAMP.format(now),
                query.format().extension()), query.format().mediaType(), bytes);
    }

    /** A file-name friendly form of the project name: ASCII letters and digits joined by dashes. */
    static String slug(String value) {
        String ascii = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        String shortened = slug.substring(0, Math.min(slug.length(), 40)).replaceAll("-+$", "");
        return "requisitos-" + (shortened.isEmpty() ? "proyecto" : shortened);
    }
}
