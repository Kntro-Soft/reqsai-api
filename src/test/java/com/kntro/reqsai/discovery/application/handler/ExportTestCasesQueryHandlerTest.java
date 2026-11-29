package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.ExportTestCasesQuery;
import com.kntro.reqsai.discovery.application.query.StoryFilter;
import com.kntro.reqsai.discovery.application.service.TestCaseExporter;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.workspace.api.ProjectSnapshot;
import com.kntro.reqsai.workspace.api.WorkspaceModuleApi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Application: Export test cases")
@ExtendWith(MockitoExtension.class)
class ExportTestCasesQueryHandlerTest {

    @Mock
    private UserStoryRepository stories;
    @Mock
    private WorkspaceModuleApi workspace;
    @InjectMocks
    private ExportTestCasesQueryHandler handler;

    private static UserStory story(UUID projectId, String title, boolean withCriteria) {
        UserStory story = new UserStory(projectId, title, "comensal", "reservar", "comer", Priority.HIGH, 3);
        if (withCriteria) {
            story.addAcceptanceCriterion("Camino feliz", "hay mesas", "reserva", "confirma");
            story.addAcceptanceCriterion("Sin mesas", "no hay mesas", "reserva", "avisa");
        }
        return story;
    }

    private static ProjectSnapshot project(UUID id) {
        return new ProjectSnapshot(id, "Reservas Ñandú", null, List.of(), List.of(), List.of(), List.of(), null, null,
                List.of(), List.of());
    }

    @Test
    @DisplayName("Given approved stories with criteria, when the team exports to CSV, then there is a row per case, stories without criteria are left out and the filter asks for approved ones")
    void should_export_a_row_per_case() {
        UUID projectId = UUID.randomUUID();
        UserStory withCriteria = story(projectId, "Reservar", true);
        when(stories.findAllByProjectId(eq(projectId), any(StoryFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(withCriteria, story(projectId, "Sin criterios", false))));
        when(workspace.findProjectSnapshot(projectId)).thenReturn(Optional.of(project(projectId)));

        RenderedTestCases file = handler.handle(new ExportTestCasesQuery(projectId, ExportTestCasesQuery.Format.CSV,
                StoryStatus.APPROVED, TestCaseExporter.Language.ES));

        String csv = new String(file.content(), StandardCharsets.UTF_8);
        assertThat(csv.split("\r\n")).hasSize(3);
        assertThat(csv).contains(withCriteria.getId().toString()).doesNotContain("Sin criterios");
        assertThat(file.filename()).startsWith("casos-de-prueba-reservas-nandu-").endsWith(".csv");
        assertThat(file.mediaType()).isEqualTo("text/csv;charset=UTF-8");
        ArgumentCaptor<StoryFilter> filter = ArgumentCaptor.forClass(StoryFilter.class);
        verify(stories).findAllByProjectId(eq(projectId), filter.capture(), any(Pageable.class));
        assertThat(filter.getValue().status()).isEqualTo(StoryStatus.APPROVED);
    }

    @Test
    @DisplayName("Markdown carries the project name")
    void should_export_markdown() {
        UUID projectId = UUID.randomUUID();
        when(stories.findAllByProjectId(eq(projectId), any(StoryFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(story(projectId, "Reservar", true))));
        when(workspace.findProjectSnapshot(projectId)).thenReturn(Optional.of(project(projectId)));

        RenderedTestCases file = handler.handle(new ExportTestCasesQuery(projectId, ExportTestCasesQuery.Format.MD,
                null, TestCaseExporter.Language.ES));

        assertThat(new String(file.content(), StandardCharsets.UTF_8)).startsWith("# Casos de prueba - Reservas Ñandú");
        assertThat(file.filename()).endsWith(".md");
    }

    @Test
    @DisplayName("When no story has criteria, it answers STORY_WITHOUT_CRITERIA and writes no file")
    void should_refuse_when_no_story_has_criteria() {
        UUID projectId = UUID.randomUUID();
        when(stories.findAllByProjectId(eq(projectId), any(StoryFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(story(projectId, "Sin criterios", false))));

        assertThatThrownBy(() -> handler.handle(new ExportTestCasesQuery(projectId, ExportTestCasesQuery.Format.CSV,
                null, TestCaseExporter.Language.ES)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.STORY_WITHOUT_CRITERIA));
    }

    @Test
    @DisplayName("The file name keeps only ASCII letters and digits and falls back when nothing is left")
    void should_build_a_safe_file_name() {
        assertThat(ExportTestCasesQueryHandler.slug("Ñandú: Reservas / 2026!")).isEqualTo("nandu-reservas-2026");
        assertThat(ExportTestCasesQueryHandler.slug("中文")).isEqualTo("proyecto");
        assertThat(ExportTestCasesQueryHandler.slug("")).isEqualTo("proyecto");
    }
}
