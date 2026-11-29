package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.ExportTestCasesQuery;
import com.kntro.reqsai.discovery.application.query.StoryFilter;
import com.kntro.reqsai.discovery.application.service.TestCase;
import com.kntro.reqsai.discovery.application.service.TestCaseDeriver;
import com.kntro.reqsai.discovery.application.service.TestCaseExporter;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.workspace.api.WorkspaceModuleApi;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Exports the test cases of the project's stories as a CSV or Markdown file (F6): one case per acceptance
 * criterion, with the story each comes from, for every story (or only those in the given status) that has criteria.
 * Stories without criteria are left out. When no story has any, it answers {@code 422 STORY_WITHOUT_CRITERIA}.
 * The stories are read in pages and at most {@link #MAX_STORIES} are exported. No AI, nothing stored.
 */
@Component
@RequiredArgsConstructor
public class ExportTestCasesQueryHandler {

    /** Most stories one export carries, to keep it bounded. */
    static final int MAX_STORIES = 1_000;
    private static final int PAGE_SIZE = 200;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final UserStoryRepository stories;
    private final WorkspaceModuleApi workspace;

    @Transactional(readOnly = true)
    public RenderedTestCases handle(ExportTestCasesQuery query) {
        StoryFilter filter = new StoryFilter(null, query.status(), null, null, null);
        List<UserStory> found = new ArrayList<>();
        for (int page = 0; found.size() < MAX_STORIES; page++) {
            Page<UserStory> result = stories.findAllByProjectId(query.projectId(), filter,
                    PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "createdAt", "id")));
            found.addAll(result.getContent());
            if (!result.hasNext()) {
                break;
            }
        }
        List<TestCase> cases = new ArrayList<>();
        for (UserStory story : found.stream().limit(MAX_STORIES).toList()) {
            cases.addAll(TestCaseDeriver.derive(story));
        }
        if (cases.isEmpty()) {
            throw DiscoveryExceptions.noTestCases();
        }

        Instant now = Instant.now();
        String projectName = workspace.findProjectSnapshot(query.projectId())
                .map(p -> p.name()).orElse("");
        String body = switch (query.format()) {
            case CSV -> TestCaseExporter.csv(cases);
            case MD -> TestCaseExporter.markdown(projectName, cases, query.language(), now);
        };
        return new RenderedTestCases("casos-de-prueba-%s-%s.%s".formatted(slug(projectName), STAMP.format(now),
                query.format().extension()), query.format().mediaType() + ";charset=UTF-8",
                body.getBytes(StandardCharsets.UTF_8));
    }

    /** A file-name friendly form of the project name: ASCII letters and digits joined by dashes. */
    static String slug(String value) {
        String ascii = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        String shortened = slug.substring(0, Math.min(slug.length(), 40)).replaceAll("-+$", "");
        return shortened.isEmpty() ? "proyecto" : shortened;
    }
}
