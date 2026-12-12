package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.core.partner.EngagementScope;
import com.openlab.qualitos.core.partner.EngagementStatus;
import com.openlab.qualitos.core.partner.FirmKind;
import com.openlab.qualitos.core.partner.PartnerEngagement;
import com.openlab.qualitos.core.partner.PartnerEngagementRepository;
import com.openlab.qualitos.core.partner.PartnerFirm;
import com.openlab.qualitos.core.partner.PartnerFirmRepository;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingRefusedException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingUnavailableException;
import com.openlab.qualitos.core.partnerbranding.domain.BrandColor;
import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementState;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;
import com.openlab.qualitos.core.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Les adaptateurs de la marque des cabinets, sur des dépôts simulés (ADR 0160). */
@DisplayName("Marque des cabinets — adaptateurs")
class PartnerBrandingAdaptersTest {

    static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    static final UUID CABINET = UUID.fromString("00000000-0000-0000-0000-00000000f001");
    static final UUID ACCORD = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    static final Instant NOW = Instant.parse("2026-12-12T09:00:00Z");
    static final byte[] PNG = Arrays.copyOf(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 20);

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    static PartnerEngagement accord(EngagementStatus status) {
        return PartnerEngagement.builder().id(ACCORD).tenantId(CLIENT).firmId(CABINET)
                .scope(EngagementScope.READ).status(status).build();
    }

    @Nested
    @DisplayName("la marque d'un cabinet")
    class Marque {

        final PartnerFirmBrandJpaRepository jpa = mock(PartnerFirmBrandJpaRepository.class);
        final PartnerBrandRepositoryAdapter adapter = new PartnerBrandRepositoryAdapter(jpa);

        @Test
        @DisplayName("une marque neuve crée sa ligne, logo et couleur compris")
        void creation() {
            given(jpa.findById(CABINET)).willReturn(Optional.empty());
            adapter.save(new PartnerBrand(CABINET, new BrandColor("#1A3D7C"), PartnerLogo.upload("image/png", PNG)));
            ArgumentCaptor<PartnerFirmBrandJpaEntity> row = ArgumentCaptor.forClass(PartnerFirmBrandJpaEntity.class);
            verify(jpa).save(row.capture());
            assertThat(row.getValue().getFirmId()).isEqualTo(CABINET);
            assertThat(row.getValue().getBrandColor()).isEqualTo("#1A3D7C");
            assertThat(row.getValue().getLogoContentType()).isEqualTo("image/png");
            assertThat(row.getValue().getLogoSizeBytes()).isEqualTo(PNG.length);
            assertThat(row.getValue().getLogoContent()).isEqualTo(PNG);
            assertThat(row.getValue().getLogoSha256()).hasSize(64);
        }

        @Test
        @DisplayName("retirer le logo vide ses quatre colonnes ensemble")
        void retrait() {
            PartnerFirmBrandJpaEntity existante = new PartnerFirmBrandJpaEntity();
            existante.setFirmId(CABINET);
            existante.setLogo(PartnerLogo.upload("image/png", PNG));
            given(jpa.findById(CABINET)).willReturn(Optional.of(existante));
            adapter.save(PartnerBrand.empty(CABINET));
            assertThat(existante.getLogoContent()).isNull();
            assertThat(existante.getLogoContentType()).isNull();
            assertThat(existante.getLogoSizeBytes()).isNull();
            assertThat(existante.getLogoSha256()).isNull();
            assertThat(existante.getBrandColor()).isNull();
        }

        @Test
        @DisplayName("la relecture rend la marque ; une couleur devenue illisible est tue, pas fatale")
        void relecture() {
            PartnerFirmBrandJpaEntity row = new PartnerFirmBrandJpaEntity();
            row.setFirmId(CABINET);
            row.setBrandColor("#1A3D7C");
            row.setLogo(PartnerLogo.upload("image/png", PNG));
            given(jpa.findById(CABINET)).willReturn(Optional.of(row));
            PartnerBrand relue = adapter.findByFirm(CABINET).orElseThrow();
            assertThat(relue.color()).contains(new BrandColor("#1A3D7C"));
            assertThat(relue.logo()).get().extracting(PartnerLogo::content).isEqualTo(PNG);

            row.setBrandColor("#FFFFFF");
            row.setLogo(null);
            PartnerBrand palie = adapter.findByFirm(CABINET).orElseThrow();
            assertThat(palie.color()).isEmpty();
            assertThat(palie.logo()).isEmpty();
        }
    }

    @Nested
    @DisplayName("le consentement")
    class Consentement {

        final PartnerEngagementRepository engagements = mock(PartnerEngagementRepository.class);
        final EngagementCoBrandingJpaRepository decisions = mock(EngagementCoBrandingJpaRepository.class);
        final EngagementCoBrandingRepositoryAdapter adapter =
                new EngagementCoBrandingRepositoryAdapter(engagements, decisions);

        @Test
        @DisplayName("un accord sans décision se lit indécis ; un accord inconnu, absent")
        void indecis() {
            given(engagements.findById(ACCORD)).willReturn(Optional.of(accord(EngagementStatus.GRANTED)));
            given(decisions.findById(ACCORD)).willReturn(Optional.empty());
            EngagementCoBranding lu = adapter.find(ACCORD).orElseThrow();
            assertThat(lu.allowed()).isFalse();
            assertThat(lu.state()).isEqualTo(EngagementState.GRANTED);
            assertThat(adapter.find(UUID.randomUUID())).isEmpty();
        }

        @Test
        @DisplayName("les accords d'un client portent chacun leur décision")
        void liste() {
            PartnerEngagement autre = accord(EngagementStatus.PROPOSED);
            UUID autreId = UUID.randomUUID();
            autre.setId(autreId);
            given(engagements.findByTenantIdOrderByProposedAtDesc(CLIENT))
                    .willReturn(List.of(accord(EngagementStatus.GRANTED), autre));
            EngagementCoBrandingJpaEntity oui = new EngagementCoBrandingJpaEntity();
            oui.setEngagementId(ACCORD);
            oui.setTenantId(CLIENT);
            oui.setAllowed(true);
            oui.setDecidedBy(ADMIN);
            oui.setDecidedAt(NOW);
            given(decisions.findByTenantId(CLIENT)).willReturn(List.of(oui));

            List<EngagementCoBranding> lus = adapter.ofTenant(CLIENT);
            assertThat(lus).extracting(EngagementCoBranding::engagementId).containsExactly(ACCORD, autreId);
            assertThat(lus).extracting(EngagementCoBranding::allowed).containsExactly(true, false);
            assertThat(lus.get(0).decidedBy()).isEqualTo(ADMIN);
        }

        @Test
        @DisplayName("la décision crée sa ligne une fois, puis la met à jour")
        void ecriture() {
            given(decisions.findById(ACCORD)).willReturn(Optional.empty());
            adapter.save(new EngagementCoBranding(ACCORD, CLIENT, CABINET, EngagementState.GRANTED, true, ADMIN, NOW));
            ArgumentCaptor<EngagementCoBrandingJpaEntity> row = ArgumentCaptor.forClass(EngagementCoBrandingJpaEntity.class);
            verify(decisions).save(row.capture());
            assertThat(row.getValue().getTenantId()).isEqualTo(CLIENT);
            assertThat(row.getValue().isAllowed()).isTrue();
            assertThat(row.getValue().getDecidedAt()).isEqualTo(NOW);

            EngagementCoBrandingJpaEntity existante = row.getValue();
            given(decisions.findById(ACCORD)).willReturn(Optional.of(existante));
            adapter.save(new EngagementCoBranding(ACCORD, CLIENT, CABINET, EngagementState.GRANTED, false, ADMIN, NOW));
            assertThat(existante.isAllowed()).isFalse();
        }
    }

    @Nested
    @DisplayName("le contexte")
    class Contexte {

        @Test
        @DisplayName("un cabinet se lit avec son genre et son état")
        void cabinet() {
            PartnerFirmRepository firms = mock(PartnerFirmRepository.class);
            given(firms.findById(CABINET)).willReturn(Optional.of(PartnerFirm.builder().id(CABINET)
                    .slug("alpha").name("Cabinet Alpha").kind(FirmKind.PUBLISHER).active(false).build()));
            var faits = new PartnerBrandingAdapters.FirmDirectory(firms).firm(CABINET).orElseThrow();
            assertThat(faits.name()).isEqualTo("Cabinet Alpha");
            assertThat(faits.publisher()).isTrue();
            assertThat(faits.active()).isFalse();
        }

        @Test
        @DisplayName("la session est rejouée en lecture ; ses refus deviennent ceux de la marque")
        void session() {
            DelegationService delegation = mock(DelegationService.class);
            UUID compte = UUID.randomUUID();
            given(delegation.resolve(compte, "ok", false)).willReturn(new ResolvedDelegation(UUID.randomUUID(),
                    CLIENT, compte, "Jeanne", CABINET, "Cabinet Alpha", DelegateKind.PARTNER, ACCORD,
                    DelegationScope.INTERVENE, NOW));
            given(delegation.resolve(compte, "repris", false)).willThrow(new DelegationRefusedException("repris"));
            given(delegation.resolve(compte, "cle", false)).willThrow(new DelegationUnavailableException("cle"));

            var resolver = new PartnerBrandingAdapters.SessionResolver(delegation);
            assertThat(resolver.resolve(compte, "ok")).isEqualTo(new DelegatedReport(CLIENT, ACCORD, CABINET));
            assertThatThrownBy(() -> resolver.resolve(compte, "repris"))
                    .isInstanceOf(ReportBrandingRefusedException.class).hasMessage("repris");
            assertThatThrownBy(() -> resolver.resolve(compte, "cle"))
                    .isInstanceOf(ReportBrandingUnavailableException.class);
        }

        @Test
        @DisplayName("le client vient du jeton ; sans client, refus")
        void client() {
            var provider = new PartnerBrandingAdapters.JwtTenantProvider();
            assertThatThrownBy(provider::requireTenantId).isInstanceOf(MissingTenantContextException.class);
            TenantContext.setTenantId(" ");
            assertThatThrownBy(provider::requireTenantId).isInstanceOf(MissingTenantContextException.class);
            TenantContext.setTenantId(CLIENT.toString());
            assertThat(provider.requireTenantId()).isEqualTo(CLIENT);
        }

        @Test
        @DisplayName("l'acteur vient du jeton")
        void acteur() {
            var provider = new PartnerBrandingAdapters.JwtActorProvider();
            assertThat(provider.actorId()).isEmpty();
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(ADMIN.toString(), "n/a", List.of()));
            assertThat(provider.actorId()).contains(ADMIN);
        }
    }
}
