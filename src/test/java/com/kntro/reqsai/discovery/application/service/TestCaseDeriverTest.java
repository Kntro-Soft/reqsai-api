package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Application: Test case deriver")
class TestCaseDeriverTest {

    private static UserStory story() {
        return new UserStory(UUID.randomUUID(), "Reservar una mesa", "comensal", "reservar una mesa en línea",
                "no llamar por teléfono", Priority.HIGH, 3);
    }

    @Test
    @DisplayName("derives one test case per criterion, with title, preconditions, steps and expected result")
    void should_derive_one_case_per_criterion() {
        UserStory story = story();
        story.addAcceptanceCriterion("Camino feliz", "hay mesas libres", "el comensal reserva una mesa",
                "recibe una confirmación");
        story.addAcceptanceCriterion("Sin mesas", "no hay mesas libres", "el comensal intenta reservar",
                "ve que no hay disponibilidad");

        List<TestCase> cases = TestCaseDeriver.derive(story);

        assertThat(cases).hasSize(2);
        TestCase first = cases.getFirst();
        assertThat(first.number()).isEqualTo(1);
        assertThat(first.title()).isEqualTo("Camino feliz");
        assertThat(first.preconditions()).containsExactly("hay mesas libres");
        assertThat(first.steps()).containsExactly("el comensal reserva una mesa");
        assertThat(first.expectedResult()).isEqualTo("recibe una confirmación");
        assertThat(first.storyId()).isEqualTo(story.getId());
        assertThat(first.storyTitle()).isEqualTo("Reservar una mesa");
        assertThat(cases.get(1).number()).isEqualTo(2);
        assertThat(cases.get(1).title()).isEqualTo("Sin mesas");
    }

    @Test
    @DisplayName("a criterion without scenario takes the story title and its number as the title")
    void should_title_a_criterion_without_scenario_after_the_story() {
        UserStory story = story();
        story.addAcceptanceCriterion(null, "hay mesas libres", "reserva", "recibe una confirmación");
        story.addAcceptanceCriterion("   ", "hay mesas libres", "reserva otra", "recibe otra confirmación");

        List<TestCase> cases = TestCaseDeriver.derive(story);

        assertThat(cases).extracting(TestCase::title)
                .containsExactly("Reservar una mesa (#1)", "Reservar una mesa (#2)");
    }

    @Test
    @DisplayName("a title that would pass the limit (a long story title and its number) is cut with an ellipsis, while the other texts are kept whole")
    void should_cut_a_long_title_but_keep_long_texts() {
        UserStory story = new UserStory(UUID.randomUUID(), "t".repeat(UserStory.TITLE_MAX), "comensal", "reservar",
                "comer", Priority.HIGH, 3);
        String longThen = "resultado muy largo ".repeat(40).strip();
        story.addAcceptanceCriterion(null, "hay mesas libres", "reserva", longThen);

        TestCase testCase = TestCaseDeriver.derive(story).getFirst();

        assertThat(testCase.title()).hasSize(TestCaseDeriver.TITLE_MAX).endsWith("...");
        assertThat(testCase.expectedResult()).isEqualTo(longThen);
    }

    @Test
    @DisplayName("a Given or When of several lines or semicolons becomes several items, blank space collapsed")
    void should_split_lines_and_semicolons_into_items() {
        UserStory story = story();
        story.addAcceptanceCriterion("Varios", "hay mesas libres;\n  el comensal   inició sesión\n\n",
                "abre la reserva; elige una mesa\nconfirma", "recibe una   confirmación");

        TestCase testCase = TestCaseDeriver.derive(story).getFirst();

        assertThat(testCase.preconditions()).containsExactly("hay mesas libres", "el comensal inició sesión");
        assertThat(testCase.steps()).containsExactly("abre la reserva", "elige una mesa", "confirma");
        assertThat(testCase.expectedResult()).isEqualTo("recibe una confirmación");
    }

    @Test
    @DisplayName("a story without criteria derives no cases")
    void should_derive_nothing_without_criteria() {
        assertThat(TestCaseDeriver.derive(story())).isEmpty();
    }
}
