package com.kntro.reqsai.discovery.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Domain: Story relation")
class StoryRelationTest {

    @Test
    @DisplayName("only a duplicate or a contradiction is a conflict")
    void should_flag_only_duplicates_and_contradictions() {
        assertThat(StoryRelation.DUPLICADA.isConflict()).isTrue();
        assertThat(StoryRelation.CONTRADICTORIA.isConflict()).isTrue();
        assertThat(StoryRelation.COMPLEMENTARIA.isConflict()).isFalse();
        assertThat(StoryRelation.SIN_RELACION.isConflict()).isFalse();
    }

    @Test
    @DisplayName("reads the relation whatever the case, accents or spaces, and the English names; anything else is unrelated")
    void should_parse_leniently_and_default_to_unrelated() {
        assertThat(StoryRelation.parse("contradictoria")).isEqualTo(StoryRelation.CONTRADICTORIA);
        assertThat(StoryRelation.parse(" Contradictoria ")).isEqualTo(StoryRelation.CONTRADICTORIA);
        assertThat(StoryRelation.parse("DUPLICADA")).isEqualTo(StoryRelation.DUPLICADA);
        assertThat(StoryRelation.parse("sin relación")).isEqualTo(StoryRelation.SIN_RELACION);
        assertThat(StoryRelation.parse("CONTRADICTORY")).isEqualTo(StoryRelation.CONTRADICTORIA);
        assertThat(StoryRelation.parse("complementary")).isEqualTo(StoryRelation.COMPLEMENTARIA);
        assertThat(StoryRelation.parse("algo raro")).isEqualTo(StoryRelation.SIN_RELACION);
        assertThat(StoryRelation.parse(null)).isEqualTo(StoryRelation.SIN_RELACION);
    }
}
