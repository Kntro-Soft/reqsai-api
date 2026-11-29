package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocumentPort;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.ExportRequirementsDocumentQuery;
import com.kntro.reqsai.discovery.application.query.StoryFilter;
import com.kntro.reqsai.discovery.application.service.StoryQualityReader;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Application: Export the requirements document")
@ExtendWith(MockitoExtension.class)
class ExportRequirementsDocumentQueryHandlerTest {

    @Mock
    private WorkspaceModuleApi workspace;
    @Mock
    private UserStoryRepository stories;
    @Mock
    private StoryQualityReader qualityReader;
    @Mock
    private RequirementsDocumentPort documents;
    @InjectMocks
    private ExportRequirementsDocumentQueryHandler handler;

    private static ProjectSnapshot project(UUID id) {
        return new ProjectSnapshot(id, "Reservas de Mesas Ñandú", null, List.of(), List.of(), List.of(), List.of(),
                null, null, List.of(), List.of());
    }

    private static ExportRequirementsDocumentQuery query(UUID projectId, RequirementsDocumentPort.Format format) {
        return new ExportRequirementsDocumentQuery(projectId, format, false, RequirementsDocument.Language.ES);
    }

    @Test
    @DisplayName("Given a project with approved stories, when the analyst exports to Word, then it renders the document and names the file after the project")
    void should_render_the_approved_stories() {
        UUID projectId = UUID.randomUUID();
        UserStory approved = new UserStory(projectId, "Reservar", "comensal", "reservar", "comer", Priority.HIGH, 3);
        when(workspace.findProjectSnapshot(projectId)).thenReturn(Optional.of(project(projectId)));
        when(stories.findAllByProjectId(eq(projectId), any(StoryFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(approved)));
        when(qualityReader.read(any())).thenReturn(Map.of());
        when(documents.render(any(), eq(RequirementsDocumentPort.Format.DOCX))).thenReturn(new byte[]{1, 2, 3});

        RenderedRequirementsDocument file = handler.handle(query(projectId, RequirementsDocumentPort.Format.DOCX));

        assertThat(file.content()).containsExactly(1, 2, 3);
        assertThat(file.mediaType()).isEqualTo(RequirementsDocumentPort.Format.DOCX.mediaType());
        assertThat(file.filename()).startsWith("requisitos-reservas-de-mesas-nandu-").endsWith(".docx");
        ArgumentCaptor<StoryFilter> filter = ArgumentCaptor.forClass(StoryFilter.class);
        verify(stories).findAllByProjectId(eq(projectId), filter.capture(), any(Pageable.class));
        assertThat(filter.getValue().status()).isEqualTo(StoryStatus.APPROVED);
    }

    @Test
    @DisplayName("Given a project without approved stories, when the analyst exports, then it answers NO_APPROVED_STORIES and writes no file")
    void should_refuse_a_project_without_approved_stories() {
        UUID projectId = UUID.randomUUID();
        when(workspace.findProjectSnapshot(projectId)).thenReturn(Optional.of(project(projectId)));
        when(stories.findAllByProjectId(eq(projectId), any(StoryFilter.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertThatThrownBy(() -> handler.handle(query(projectId, RequirementsDocumentPort.Format.PDF)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.NO_APPROVED_STORIES));
        verify(documents, never()).render(any(), any());
    }

    @Test
    @DisplayName("An unknown project is a 404 and nothing else is read")
    void should_not_find_an_unknown_project() {
        UUID projectId = UUID.randomUUID();
        when(workspace.findProjectSnapshot(projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.handle(query(projectId, RequirementsDocumentPort.Format.DOCX)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.PROJECT_NOT_FOUND));
        verifyNoInteractions(stories, documents);
    }

    @Test
    @DisplayName("The file name keeps only ASCII letters and digits and falls back when nothing is left")
    void should_build_a_safe_file_name() {
        assertThat(ExportRequirementsDocumentQueryHandler.slug("Ñandú: Reservas / 2026!"))
                .isEqualTo("requisitos-nandu-reservas-2026");
        assertThat(ExportRequirementsDocumentQueryHandler.slug("中文")).isEqualTo("requisitos-proyecto");
        assertThat(ExportRequirementsDocumentQueryHandler.slug("a".repeat(100)).length()).isEqualTo("requisitos-".length() + 40);
    }
}
