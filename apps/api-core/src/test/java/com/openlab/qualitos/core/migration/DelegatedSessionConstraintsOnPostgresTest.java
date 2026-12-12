package com.openlab.qualitos.core.migration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Ce que la base refuse d'elle-même sur les sessions déléguées et le genre d'un
 * cabinet (migration V15, ADR 0158) : la règle tient même si un service l'oublie.
 */
@Tag("migration")
class DelegatedSessionConstraintsOnPostgresTest {

    private static Connection connection;

    /** Propres à ce banc : les classes de migration tournent en parallèle. */
    private static final UUID CLIENT = UUID.fromString("0b11c0de-0000-0000-0000-000000015c01");
    private static final UUID CABINET = UUID.fromString("0b11c0de-0000-0000-0000-000000015f01");
    private static final UUID ACCORD = UUID.fromString("0b11c0de-0000-0000-0000-000000015e01");
    private static final Instant OUVERTURE = Instant.parse("2026-12-11T09:00:00Z");

    @BeforeAll
    static void migrateOnASharedServer() throws SQLException {
        assumeTrue(MigrationPostgres.dockerAvailable(),
                "Docker indisponible : ces contraintes restent non verifiees sur cette machine");
        connection = MigrationPostgres.connect();
        exec("INSERT INTO tenants (id, slug, name, plan, active) VALUES (?, 'banc-session-client', "
                + "'banc-session-client', 'STARTER', TRUE)", CLIENT);
        exec("INSERT INTO partner_firms (id, slug, name, active) VALUES (?, 'banc-session-cabinet', "
                + "'banc-session-cabinet', TRUE)", CABINET);
        try (PreparedStatement st = connection.prepareStatement("""
                INSERT INTO partner_engagements (id, tenant_id, firm_id, scope, status, starts_on, ends_on)
                VALUES (?, ?, ?, 'READ', 'GRANTED', ?, ?)
                """)) {
            st.setObject(1, ACCORD);
            st.setObject(2, CLIENT);
            st.setObject(3, CABINET);
            st.setObject(4, LocalDate.of(2026, 12, 1));
            st.setObject(5, LocalDate.of(2027, 3, 1));
            st.executeUpdate();
        }
    }

    @AfterAll
    static void closeConnection() throws SQLException {
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void une_session_conforme_est_acceptee() {
        assertThatCode(() -> insertSession(OUVERTURE.plus(8, ChronoUnit.HOURS), null, null))
                .doesNotThrowAnyException();
    }

    @Test
    void une_session_de_plus_de_huit_heures_est_refusee_PAR_LA_BASE() {
        assertThatThrownBy(() -> insertSession(OUVERTURE.plus(9, ChronoUnit.HOURS), null, null))
                .isInstanceOf(SQLException.class);
    }

    @Test
    void une_echeance_anterieure_a_l_ouverture_est_refusee() {
        assertThatThrownBy(() -> insertSession(OUVERTURE.minusSeconds(1), null, null))
                .isInstanceOf(SQLException.class);
    }

    @Test
    void une_fin_sans_motif_est_refusee_et_reciproquement() {
        assertThatThrownBy(() -> insertSession(OUVERTURE.plusSeconds(3600), OUVERTURE.plusSeconds(60), null))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> insertSession(OUVERTURE.plusSeconds(3600), null, "REVOKED_BY_CUSTOMER"))
                .isInstanceOf(SQLException.class);
    }

    @Test
    void un_motif_inconnu_est_refuse() {
        assertThatThrownBy(() -> insertSession(OUVERTURE.plusSeconds(3600), OUVERTURE.plusSeconds(60),
                "OUBLIEE")).isInstanceOf(SQLException.class);
    }

    @Test
    void un_seul_cabinet_porte_l_equipe_de_l_editeur() throws SQLException {
        exec("INSERT INTO partner_firms (id, slug, name, active, kind) VALUES (?, 'banc-editeur-1', "
                + "'banc-editeur-1', TRUE, 'PUBLISHER')", UUID.randomUUID());
        assertThatThrownBy(() -> exec("INSERT INTO partner_firms (id, slug, name, active, kind) VALUES "
                + "(?, 'banc-editeur-2', 'banc-editeur-2', TRUE, 'PUBLISHER')", UUID.randomUUID()))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> exec("INSERT INTO partner_firms (id, slug, name, active, kind) VALUES "
                + "(?, 'banc-editeur-3', 'banc-editeur-3', TRUE, 'EDITEUR')", UUID.randomUUID()))
                .isInstanceOf(SQLException.class);
    }

    private static void insertSession(Instant expires, Instant ended, String reason) throws SQLException {
        try (PreparedStatement st = connection.prepareStatement("""
                INSERT INTO delegated_sessions (id, tenant_id, engagement_id, firm_id, firm_kind,
                    consultant_id, account_id, scope, opened_at, expires_at, ended_at, end_reason)
                VALUES (?, ?, ?, ?, 'PARTNER', ?, ?, 'READ', ?, ?, ?, ?)
                """)) {
            st.setObject(1, UUID.randomUUID());
            st.setObject(2, CLIENT);
            st.setObject(3, ACCORD);
            st.setObject(4, CABINET);
            st.setObject(5, UUID.randomUUID());
            st.setObject(6, UUID.randomUUID());
            st.setTimestamp(7, Timestamp.from(OUVERTURE));
            st.setTimestamp(8, Timestamp.from(expires));
            st.setTimestamp(9, ended == null ? null : Timestamp.from(ended));
            st.setString(10, reason);
            st.executeUpdate();
        }
    }

    private static void exec(String sql, UUID id) throws SQLException {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setObject(1, id);
            st.executeUpdate();
        }
    }
}
