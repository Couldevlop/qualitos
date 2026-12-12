package com.openlab.qualitos.core.partnerbranding.application;

import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ActorProvider;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.DelegatedReportResolver;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingRefusedException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingUnavailableException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.TenantProvider;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.BrandView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ConsentView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ReportBrandingView;
import com.openlab.qualitos.core.partnerbranding.domain.BrandColor;
import com.openlab.qualitos.core.partnerbranding.domain.CoBrandingConflictException;
import com.openlab.qualitos.core.partnerbranding.domain.DelegatedReport;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBrandingRepository;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementState;
import com.openlab.qualitos.core.partnerbranding.domain.FirmFacts;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandRepository;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingNotFoundException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingRejectedException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerFirmDirectory;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Les services de la marque des cabinets, avec des ports simulés (ADR 0160). */
@DisplayName("Marque des cabinets — application")
class PartnerBrandingApplicationTest {

    static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    static final UUID AUTRE_CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c002");
    static final UUID CABINET = UUID.fromString("00000000-0000-0000-0000-00000000f001");
    static final UUID ACCORD = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    static final UUID CONSULTANT = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    static final Instant NOW = Instant.parse("2026-12-12T09:00:00Z");
    static final byte[] PNG = png();

    static byte[] png() {
        byte[] out = Arrays.copyOf(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 24);
        Arrays.fill(out, 8, 24, (byte) 3);
        return out;
    }

    PartnerBrandRepository brands;
    PartnerFirmDirectory firms;
    EngagementCoBrandingRepository consents;
    DelegatedReportResolver sessions;
    TenantProvider tenant;
    ActorProvider actor;

    @BeforeEach
    void ports() {
        brands = mock(PartnerBrandRepository.class);
        firms = mock(PartnerFirmDirectory.class);
        consents = mock(EngagementCoBrandingRepository.class);
        sessions = mock(DelegatedReportResolver.class);
        tenant = mock(TenantProvider.class);
        actor = mock(ActorProvider.class);
        given(firms.firm(CABINET)).willReturn(Optional.of(new FirmFacts(CABINET, "Cabinet Alpha", false, true)));
        given(tenant.requireTenantId()).willReturn(CLIENT);
        given(actor.actorId()).willReturn(Optional.of(ADMIN));
    }

    @Nested
    @DisplayName("la console de l'éditeur")
    class Console {

        PartnerBrandingService service;

        @BeforeEach
        void service() {
            service = new PartnerBrandingService(brands, firms);
        }

        @Test
        @DisplayName("un cabinet sans marque se lit vide, sans rien écrire")
        void vide() {
            BrandView vue = service.view(CABINET);
            assertThat(vue).isEqualTo(new BrandView(CABINET, null, false, null));
            verify(brands, never()).save(any());
        }

        @Test
        @DisplayName("la couleur s'enregistre normalisée, et se retire par une saisie vide")
        void couleur() {
            assertThat(service.recolor(CABINET, "#1a3d7c").brandColor()).isEqualTo("#1A3D7C");
            ArgumentCaptor<PartnerBrand> saved = ArgumentCaptor.forClass(PartnerBrand.class);
            verify(brands).save(saved.capture());
            assertThat(saved.getValue().color()).contains(new BrandColor("#1A3D7C"));

            given(brands.findByFirm(CABINET)).willReturn(Optional.of(saved.getValue()));
            assertThat(service.recolor(CABINET, "").brandColor()).isNull();
        }

        @Test
        @DisplayName("une couleur illisible est refusée et rien n'est écrit")
        void illisible() {
            assertThatThrownBy(() -> service.recolor(CABINET, "#FAFAFA"))
                    .isInstanceOf(PartnerBrandingRejectedException.class);
            verify(brands, never()).save(any());
        }

        @Test
        @DisplayName("le logo se pose, se sert, se retire ; la couleur reste")
        void logo() {
            PartnerBrand existante = new PartnerBrand(CABINET, new BrandColor("#1A3D7C"), null);
            given(brands.findByFirm(CABINET)).willReturn(Optional.of(existante));

            BrandView posee = service.replaceLogo(CABINET, "image/png", PNG);
            assertThat(posee.logoAvailable()).isTrue();
            assertThat(posee.logoSha256()).matches("^[0-9a-f]{64}$");
            assertThat(service.logo(CABINET)).get().extracting(PartnerLogo::contentType).isEqualTo("image/png");

            BrandView retiree = service.removeLogo(CABINET);
            assertThat(retiree.logoAvailable()).isFalse();
            assertThat(retiree.brandColor()).isEqualTo("#1A3D7C");
        }

        @Test
        @DisplayName("un cabinet inconnu répond « introuvable » avant toute écriture")
        void inconnu() {
            UUID inconnu = UUID.randomUUID();
            assertThatThrownBy(() -> service.recolor(inconnu, "#1A3D7C"))
                    .isInstanceOf(PartnerBrandingNotFoundException.class);
            assertThatThrownBy(() -> service.view(null)).isInstanceOf(PartnerBrandingNotFoundException.class);
            verify(brands, never()).save(any());
        }
    }

    @Nested
    @DisplayName("le client et le moteur")
    class Rapports {

        ReportCoBrandingService service;

        @BeforeEach
        void service() {
            service = new ReportCoBrandingService(consents, firms, brands, sessions, tenant, actor,
                    Clock.fixed(NOW, ZoneOffset.UTC));
        }

        EngagementCoBranding accord(boolean allowed) {
            return new EngagementCoBranding(ACCORD, CLIENT, CABINET, EngagementState.GRANTED, allowed,
                    allowed ? ADMIN : null, allowed ? NOW : null);
        }

        @Test
        @DisplayName("le client lit ses accords, chacun avec sa décision — ceux du jeton seulement")
        void liste() {
            given(consents.ofTenant(CLIENT)).willReturn(List.of(accord(true)));
            assertThat(service.consents()).containsExactly(new ConsentView(ACCORD, CABINET, true, ADMIN, NOW));
        }

        @Test
        @DisplayName("le client accepte : décision datée par l'horloge, signée par l'acteur du jeton")
        void accepte() {
            given(consents.find(ACCORD)).willReturn(Optional.of(accord(false)));
            ConsentView vue = service.decide(ACCORD, true);
            assertThat(vue).isEqualTo(new ConsentView(ACCORD, CABINET, true, ADMIN, NOW));
            verify(consents).save(any());
        }

        @Test
        @DisplayName("l'accord d'un autre client, ou un accord inconnu : « introuvable », rien n'est écrit")
        void cloisonne() {
            given(tenant.requireTenantId()).willReturn(AUTRE_CLIENT);
            given(consents.find(ACCORD)).willReturn(Optional.of(accord(false)));
            assertThatThrownBy(() -> service.decide(ACCORD, true)).isInstanceOf(PartnerBrandingNotFoundException.class);
            assertThatThrownBy(() -> service.decide(UUID.randomUUID(), true))
                    .isInstanceOf(PartnerBrandingNotFoundException.class);
            assertThatThrownBy(() -> service.decide(null, true)).isInstanceOf(PartnerBrandingNotFoundException.class);
            verify(consents, never()).save(any());
        }

        @Test
        @DisplayName("un accord repris ne reçoit pas de consentement")
        void repris() {
            given(consents.find(ACCORD)).willReturn(Optional.of(new EngagementCoBranding(ACCORD, CLIENT, CABINET,
                    EngagementState.REVOKED, false, null, null)));
            assertThatThrownBy(() -> service.decide(ACCORD, true)).isInstanceOf(CoBrandingConflictException.class);
            verify(consents, never()).save(any());
        }

        @Test
        @DisplayName("sans acteur connu, la décision se prend quand même, non signée")
        void sansActeur() {
            given(actor.actorId()).willReturn(Optional.empty());
            given(consents.find(ACCORD)).willReturn(Optional.of(accord(false)));
            assertThat(service.decide(ACCORD, true).decidedBy()).isNull();
        }

        @Test
        @DisplayName("en session déléguée acceptée : la marque du cabinet de la session, logo en Base64")
        void marqueDue() {
            given(sessions.resolve(CONSULTANT, "jeton")).willReturn(new DelegatedReport(CLIENT, ACCORD, CABINET));
            given(consents.find(ACCORD)).willReturn(Optional.of(accord(true)));
            given(brands.findByFirm(CABINET)).willReturn(Optional.of(new PartnerBrand(CABINET,
                    new BrandColor("#1A3D7C"), PartnerLogo.upload("image/png", PNG))));

            ReportBrandingView vue = service.forDelegatedReport(CONSULTANT, "jeton");
            assertThat(vue.coBranding().firmName()).isEqualTo("Cabinet Alpha");
            assertThat(vue.coBranding().brandColor()).isEqualTo("#1A3D7C");
            assertThat(vue.coBranding().logoContentType()).isEqualTo("image/png");
            assertThat(Base64.getDecoder().decode(vue.coBranding().logoBase64())).isEqualTo(PNG);
        }

        @Test
        @DisplayName("sans consentement, ou sans marque fournie : rien, ou le nom seul")
        void pasDue() {
            given(sessions.resolve(CONSULTANT, "jeton")).willReturn(new DelegatedReport(CLIENT, ACCORD, CABINET));
            given(consents.find(ACCORD)).willReturn(Optional.of(accord(false)));
            assertThat(service.forDelegatedReport(CONSULTANT, "jeton").coBranding()).isNull();

            given(consents.find(ACCORD)).willReturn(Optional.of(accord(true)));
            var nomSeul = service.forDelegatedReport(CONSULTANT, "jeton").coBranding();
            assertThat(nomSeul.firmName()).isEqualTo("Cabinet Alpha");
            assertThat(nomSeul.brandColor()).isNull();
            assertThat(nomSeul.logoBase64()).isNull();
            assertThat(nomSeul.logoContentType()).isNull();
        }

        @Test
        @DisplayName("une session qui ne vaut plus : le refus de la délégation remonte tel quel")
        void sessionRefusee() {
            given(sessions.resolve(CONSULTANT, "jeton")).willThrow(new ReportBrandingRefusedException("repris"));
            assertThatThrownBy(() -> service.forDelegatedReport(CONSULTANT, "jeton"))
                    .isInstanceOf(ReportBrandingRefusedException.class).hasMessage("repris");
            given(sessions.resolve(CONSULTANT, "x")).willThrow(new ReportBrandingUnavailableException("clé"));
            assertThatThrownBy(() -> service.forDelegatedReport(CONSULTANT, "x"))
                    .isInstanceOf(ReportBrandingUnavailableException.class);
        }
    }
}
