package com.openlab.qualitos.quality.storyboard.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StoryboardMonthTest {

    @Test
    void readsMonthAndYear_andCutsTheMonthInUtc() {
        StoryboardMonth may = StoryboardMonth.parse(" 05/2026 ");

        assertThat(may.month()).isEqualTo(YearMonth.of(2026, 5));
        assertThat(may.label()).isEqualTo("05/2026");
        assertThat(may.start()).isEqualTo(Instant.parse("2026-05-01T00:00:00Z"));
        assertThat(may.end()).isEqualTo(Instant.parse("2026-06-01T00:00:00Z"));
    }

    @Test
    void december_endsOnTheFirstOfJanuary() {
        assertThat(StoryboardMonth.parse("12/2026").end()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void refusesAnythingElse_withoutGuessing() {
        for (String text : new String[] {"Mai 2026", "T1 2026", "13/2026", "00/2026", "5/2026", "05/26", "2026-05", ""}) {
            assertThatThrownBy(() -> StoryboardMonth.parse(text))
                    .isInstanceOf(InvalidStoryboardMonthException.class)
                    .hasMessageContaining("MM/AAAA");
        }
        assertThatThrownBy(() -> StoryboardMonth.parse(null))
                .isInstanceOf(InvalidStoryboardMonthException.class)
                .hasMessageContaining("rien");
        assertThatThrownBy(() -> new StoryboardMonth(null))
                .isInstanceOf(InvalidStoryboardMonthException.class);
    }

    @Test
    void containing_findsTheUtcMonthOfAnInstant() {
        assertThat(StoryboardMonth.containing(Instant.parse("2026-04-30T23:59:59Z")).label()).isEqualTo("04/2026");
        assertThat(StoryboardMonth.containing(Instant.parse("2026-05-01T00:00:00Z")).label()).isEqualTo("05/2026");
    }
}
