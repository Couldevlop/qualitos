package com.openlab.qualitos.core.migration;

import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingService;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.CoBrandingView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ConsentView;
import com.openlab.qualitos.core.partnerbranding.application.ReportCoBrandingService;
import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;
import com.openlab.qualitos.core.partnerbranding.infrastructure.EngagementCoBrandingJpaRepository;
import com.openlab.qualitos.core.partnerbranding.infrastructure.EngagementCoBrandingRepositoryAdapter;
import com.openlab.qualitos.core.partnerbranding.infrastructure.PartnerBrandRepositoryAdapter;
import com.openlab.qualitos.core.partnerbranding.infrastructure.PartnerBrandingAdapters;
import com.openlab.qualitos.core.partnerbranding.infrastructure.PartnerFirmBrandJpaRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * La marque des cabinets sur un VRAI PostgreSQL, schéma des migrations (V17,
 * ADR 0160) : les octets du logo font l'aller-retour en {@code BYTEA}, la base
 * refuse d'elle-même ce que l'application refuse, et la marque d'un cabinet ne
 * sort que chez le client qui l'a acceptée.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
class PartnerBrandingOnPostgresTest {

    private static final Instant NOW = Instant.parse("2026-12-12T09:00:00Z");
    private static final byte[] PNG = png();

    private static Connection connection;

    @Autowired PartnerFirmBrandJpaRepository brandRows;
    @Autowired EngagementCoBrandingJpaRepository consentRows;
    @Autowired PartnerEngagementRepository engagements;
    @Autowired PartnerFirmRepository firms;
    @Autowired PartnerBrandingService brandingService;
    @Autowired TransactionTemplate tx;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean IdentityProvider identity;

    UUID client;
    UUID autreClient;
    UUID cabinet;
    UUID autreCabinet;
    UUID accord;
    UUID accordAutreClient;
    UUID accordAutreCabinet;

    static byte[] png() {
        byte[] out = Arrays.copyOf(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 300);
        for (int i = 8; i < out.length; i++) {
            out[i] = (byte) (i * 31);
        }
        return out;
    }

    @BeforeAll
    static void docker() throws SQLException {
        assumeTrue(MigrationPostgres.dockerAvailable(),
                "Docker indisponible : la marque des cabinets reste non verifiee sur PostgreSQL ici");
        connection = MigrationPostgres.connect();
    }

    @AfterAll
    static void close() throws SQLException {
        if (connection != null) connection.close();
    }

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MigrationPostgres::jdbcUrl);
        r.add("spring.datasource.username", MigrationPostgres::username);
        r.add("spring.datasource.password", MigrationPostgres::password);
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        r.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        r.add("spring.flyway.enabled", () -> "false");
    }

    @BeforeEach
    void donnees() throws SQLException {
        client = tenant();
        autreClient = tenant();
        cabinet = firm();
        autreCabinet = firm();
        accord = engagement(client, cabinet);
        accordAutreClient = engagement(autreClient, cabinet);
        accordAutreCabinet = engagement(client, autreCabinet);
    }

    /** Le service tel que câblé en production, sauf la session et le contexte, posés à la main. */
    ReportCoBrandingService service(UUID tenantDuJeton, DelegatedReport session) {
        PartnerBrandingPorts.DelegatedReportResolver resolver = (bearer, token) -> session;
        return new ReportCoBrandingService(
                new EngagementCoBrandingRepositoryAdapter(engagements, consentRows),
                new PartnerBrandingAdapters.FirmDirectory(firms),
                new PartnerBrandRepositoryAdapter(brandRows),
                resolver, () -> tenantDuJeton, Optional::empty, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void le_logo_fait_l_aller_retour_en_bytea_et_se_retire_entierement() {
        tx.executeWithoutResult(s -> {
            brandingService.recolor(cabinet, "#1a3d7c");
            brandingService.replaceLogo(cabinet, "image/png", PNG);
        });
        tx.executeWithoutResult(s -> {
            assertThat(brandingService.logo(cabinet)).get()
                    .satisfies(l -> assertThat(l.content()).isEqualTo(PNG));
            assertThat(brandingService.view(cabinet).brandColor()).isEqualTo("#1A3D7C");
        });
        tx.executeWithoutResult(s -> brandingService.removeLogo(cabinet));
        tx.executeWithoutResult(s -> {
            assertThat(brandingService.view(cabinet).logoAvailable()).isFalse();
            assertThat(brandingService.view(cabinet).brandColor()).isEqualTo("#1A3D7C");
        });
    }

    @Test
    void la_marque_ne_sort_que_chez_le_client_qui_l_a_acceptee_et_pour_le_cabinet_de_la_session() {
        tx.executeWithoutResult(s -> {
            brandingService.recolor(cabinet, "#1A3D7C");
            brandingService.replaceLogo(cabinet, "image/png", PNG);
            brandingService.recolor(autreCabinet, "#7A1C1C");
        });

        DelegatedReport session = new DelegatedReport(client, accord, cabinet);
        // Pas encore accepté : rien.
        CoBrandingView avant = tx.execute(s -> service(client, session).forDelegatedReport(null, "t").coBranding());
        assertThat(avant).isNull();

        tx.executeWithoutResult(s -> service(client, session).decide(accord, true));
        CoBrandingView vue = tx.execute(s -> service(client, session).forDelegatedReport(null, "t").coBranding());
        assertThat(vue.brandColor()).isEqualTo("#1A3D7C");
        assertThat(Base64.getDecoder().decode(vue.logoBase64())).isEqualTo(PNG);

        // Le même cabinet chez un autre client qui n'a rien accepté : rien.
        DelegatedReport ailleurs = new DelegatedReport(autreClient, accordAutreClient, cabinet);
        CoBrandingView chezAutre = tx.execute(s ->
                service(autreClient, ailleurs).forDelegatedReport(null, "t").coBranding());
        assertThat(chezAutre).isNull();

        // Un autre cabinet chez le même client, sur l'accord accepté pour le premier : rien.
        DelegatedReport autre = new DelegatedReport(client, accord, autreCabinet);
        CoBrandingView autreMarque = tx.execute(s -> service(client, autre).forDelegatedReport(null, "t").coBranding());
        assertThat(autreMarque).isNull();
    }

    @Test
    void un_client_ne_lit_ni_ne_decide_sur_les_accords_d_un_autre() {
        tx.executeWithoutResult(s -> service(client, null).decide(accord, true));
        List<ConsentView> chezAutre = tx.execute(s -> service(autreClient, null).consents());
        assertThat(chezAutre).extracting(ConsentView::engagementId).containsExactly(accordAutreClient);
        List<ConsentView> chezLui = tx.execute(s -> service(client, null).consents());
        assertThat(chezLui).extracting(ConsentView::engagementId)
                .containsExactlyInAnyOrder(accord, accordAutreCabinet);
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> service(autreClient, null).decide(accord, false)))
                .hasMessageContaining("introuvable");
        assertThat(consentRows.findById(accord)).get().satisfies(r -> assertThat(r.isAllowed()).isTrue());
    }

    @Test
    void la_base_refuse_d_elle_meme_un_webp_une_couleur_en_minuscules_et_un_logo_incomplet() throws SQLException {
        UUID f = firm();
        assertThatThrownBy(() -> brandRow(f, null, "image/webp", 10, "a".repeat(64), new byte[10]))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> brandRow(f, "#1a3d7c", null, null, null, null))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> brandRow(f, null, "image/png", null, null, new byte[10]))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> brandRow(f, null, "image/png", 600_000, "a".repeat(64), new byte[10]))
                .isInstanceOf(SQLException.class);
        brandRow(f, "#1A3D7C", "image/jpeg", 10, "a".repeat(64), new byte[10]);
    }

    // ---------- données ----------

    private static UUID tenant() throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement st = connection.prepareStatement(
                "INSERT INTO tenants (id, slug, name) VALUES (?, ?, 'Client de test')")) {
            st.setObject(1, id);
            st.setString(2, "marque-" + id.toString().substring(0, 8));
            st.executeUpdate();
        }
        return id;
    }

    private static UUID firm() throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement st = connection.prepareStatement(
                "INSERT INTO partner_firms (id, slug, name, active) VALUES (?, ?, 'Cabinet de test', TRUE)")) {
            st.setObject(1, id);
            st.setString(2, "cab-" + id.toString().substring(0, 8));
            st.executeUpdate();
        }
        return id;
    }

    private static UUID engagement(UUID tenant, UUID firm) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement st = connection.prepareStatement("""
                INSERT INTO partner_engagements (id, tenant_id, firm_id, scope, status, starts_on, ends_on, proposed_at)
                VALUES (?, ?, ?, 'INTERVENE', 'GRANTED', ?, ?, NOW())
                """)) {
            st.setObject(1, id);
            st.setObject(2, tenant);
            st.setObject(3, firm);
            st.setObject(4, LocalDate.of(2026, 12, 1));
            st.setObject(5, LocalDate.of(2027, 3, 1));
            st.executeUpdate();
        }
        return id;
    }

    private static void brandRow(UUID firm, String color, String type, Integer size, String sha, byte[] content)
            throws SQLException {
        try (PreparedStatement st = connection.prepareStatement("""
                INSERT INTO partner_firm_brands (firm_id, brand_color, logo_content_type, logo_size_bytes,
                    logo_sha256, logo_content) VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            st.setObject(1, firm);
            st.setString(2, color);
            st.setString(3, type);
            st.setObject(4, size);
            st.setString(5, sha);
            st.setBytes(6, content);
            st.executeUpdate();
        }
    }
}
