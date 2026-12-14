package com.openlab.qualitos.core.contributor.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MemberSeat — qui occupe une place de contributeur (ADR 0162)")
class MemberSeatTest {

    @ParameterizedTest
    @ValueSource(strings = {"admin_tenant", "quality_director", "quality_manager", "user"})
    @DisplayName("chaque rôle qui écrit fait un contributeur")
    void writingRoles(String role) {
        assertThat(new MemberSeat(Set.of(role), true).takesSeat()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"auditor", "external_auditor"})
    @DisplayName("un rôle de lecture seul fait un lecteur")
    void readingRoles(String role) {
        assertThat(new MemberSeat(Set.of(role), true).takesSeat()).isFalse();
    }

    @Test
    @DisplayName("un lecteur qui porte aussi un rôle d'écriture est un contributeur")
    void mixedRoles() {
        assertThat(new MemberSeat(Set.of("auditor", "user"), true).takesSeat()).isTrue();
    }

    @Test
    @DisplayName("casse et anciens noms sont ramenés à la forme du realm")
    void normalisation() {
        assertThat(MemberSeat.writes(Set.of(" QUALITY_MANAGER "))).isTrue();
        assertThat(MemberSeat.writes(Set.of("ADMIN"))).isTrue();
        assertThat(MemberSeat.writes(Set.of("DIRECTOR_QUALITY"))).isTrue();
        assertThat(MemberSeat.writes(Set.of("AUDITOR", "offline_access"))).isFalse();
    }

    @Test
    @DisplayName("sans rôle, ou avec des rôles absents, on n'écrit pas")
    void noRoles() {
        assertThat(MemberSeat.writes(null)).isFalse();
        assertThat(MemberSeat.writes(Set.of())).isFalse();
        assertThat(MemberSeat.writes(Arrays.asList(null, "consultant"))).isFalse();
        assertThat(new MemberSeat(null, true).roles()).isEmpty();
        assertThat(MemberSeat.NONE.takesSeat()).isFalse();
    }

    @Test
    @DisplayName("un compte désactivé n'occupe rien, quel que soit son rôle")
    void inactive() {
        assertThat(new MemberSeat(Set.of("admin_tenant"), false).takesSeat()).isFalse();
    }

    @Test
    @DisplayName("les rôles sont copiés : modifier l'ensemble d'origine ne change pas la place")
    void defensiveCopy() {
        Set<String> roles = new HashSet<>(Set.of("auditor"));
        MemberSeat seat = new MemberSeat(roles, true);
        roles.add("user");
        assertThat(seat.takesSeat()).isFalse();
    }

    @Test
    @DisplayName("seul un passage qui PREND une place en prend une de plus")
    void takesOneMore() {
        MemberSeat lecteur = new MemberSeat(Set.of("auditor"), true);
        MemberSeat contributeur = new MemberSeat(Set.of("user"), true);
        MemberSeat manager = new MemberSeat(Set.of("quality_manager"), true);
        MemberSeat desactive = new MemberSeat(Set.of("user"), false);

        assertThat(MemberSeat.takesOneMore(MemberSeat.NONE, contributeur)).as("arrivée d'un contributeur").isTrue();
        assertThat(MemberSeat.takesOneMore(lecteur, contributeur)).as("lecteur promu").isTrue();
        assertThat(MemberSeat.takesOneMore(desactive, contributeur)).as("réactivation").isTrue();

        assertThat(MemberSeat.takesOneMore(MemberSeat.NONE, lecteur)).as("arrivée d'un lecteur").isFalse();
        assertThat(MemberSeat.takesOneMore(contributeur, manager)).as("changement entre rôles d'écriture").isFalse();
        assertThat(MemberSeat.takesOneMore(contributeur, lecteur)).as("passage en lecture").isFalse();
        assertThat(MemberSeat.takesOneMore(contributeur, desactive)).as("désactivation").isFalse();
        assertThat(MemberSeat.takesOneMore(lecteur, new MemberSeat(Set.of("auditor"), false)))
                .as("lecteur désactivé").isFalse();
    }
}
