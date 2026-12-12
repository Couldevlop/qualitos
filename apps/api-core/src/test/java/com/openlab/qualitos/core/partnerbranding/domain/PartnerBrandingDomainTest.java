package com.openlab.qualitos.core.partnerbranding.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La marque des cabinets sur les rapports d'un client (ADR 0160), en JUnit nu. */
@DisplayName("Marque des cabinets — domaine")
class PartnerBrandingDomainTest {

    static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    static final UUID AUTRE_CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c002");
    static final UUID CABINET = UUID.fromString("00000000-0000-0000-0000-00000000f001");
    static final UUID AUTRE_CABINET = UUID.fromString("00000000-0000-0000-0000-00000000f002");
    static final UUID ACCORD = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    static final UUID AUTRE_ACCORD = UUID.fromString("00000000-0000-0000-0000-00000000e002");
    static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    static final Instant NOW = Instant.parse("2026-12-12T09:00:00Z");

    static final byte[] PNG = withTail(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
    static final byte[] JPEG = withTail(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});
    static final byte[] WEBP = withTail(new byte[]{0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50});

    static byte[] withTail(byte[] head) {
        byte[] out = Arrays.copyOf(head, head.length + 16);
        Arrays.fill(out, head.length, out.length, (byte) 7);
        return out;
    }

    @Nested
    @DisplayName("la couleur")
    class Couleur {

        @Test
        @DisplayName("une couleur lisible sur le papier est gardée, en majuscules")
        void lisible() {
            assertThat(BrandColor.parseOrNull(" #1a3d7c ").hex()).isEqualTo("#1A3D7C");
        }

        @Test
        @DisplayName("une saisie vide veut dire « pas de couleur »")
        void vide() {
            assertThat(BrandColor.parseOrNull(null)).isNull();
            assertThat(BrandColor.parseOrNull("  ")).isNull();
        }

        @Test
        @DisplayName("une couleur trop pâle pour le blanc d'un rapport est refusée (AA 4,5:1)")
        void pale() {
            assertThatThrownBy(() -> BrandColor.parseOrNull("#FFEE88"))
                    .isInstanceOf(PartnerBrandingRejectedException.class)
                    .satisfies(e -> assertThat(((PartnerBrandingRejectedException) e).reason())
                            .isEqualTo(PartnerBrandingRejectedException.Reason.COLOR))
                    .hasMessageContaining("contraste");
        }

        @Test
        @DisplayName("une forme courte ou étrangère est refusée")
        void forme() {
            assertThatThrownBy(() -> BrandColor.parseOrNull("#123"))
                    .isInstanceOf(PartnerBrandingRejectedException.class);
            assertThatThrownBy(() -> new BrandColor("#1a3d7c"))
                    .isInstanceOf(PartnerBrandingRejectedException.class);
            assertThatThrownBy(() -> new BrandColor(null))
                    .isInstanceOf(PartnerBrandingRejectedException.class);
        }
    }

    @Nested
    @DisplayName("le logo")
    class Logo {

        @Test
        @DisplayName("PNG et JPEG passent, avec type normalisé, poids et empreinte")
        void imprimables() {
            PartnerLogo png = PartnerLogo.upload("IMAGE/PNG; charset=binary", PNG);
            assertThat(png.contentType()).isEqualTo("image/png");
            assertThat(png.sizeBytes()).isEqualTo(PNG.length);
            assertThat(png.sha256()).matches("^[0-9a-f]{64}$");
            assertThat(PartnerLogo.upload("image/jpeg", JPEG).contentType()).isEqualTo("image/jpeg");
        }

        @Test
        @DisplayName("le WebP, accepté pour un client, est refusé : un rapport PDF ne sait pas l'imprimer")
        void webp() {
            assertThatThrownBy(() -> PartnerLogo.upload("image/webp", WEBP))
                    .isInstanceOf(PartnerBrandingRejectedException.class)
                    .satisfies(e -> assertThat(((PartnerBrandingRejectedException) e).reason())
                            .isEqualTo(PartnerBrandingRejectedException.Reason.TYPE));
        }

        @Test
        @DisplayName("les règles du logo d'un client s'appliquent : type, poids, contenu")
        void politique() {
            assertThatThrownBy(() -> PartnerLogo.upload("image/svg+xml", PNG))
                    .satisfies(e -> assertThat(((PartnerBrandingRejectedException) e).reason())
                            .isEqualTo(PartnerBrandingRejectedException.Reason.TYPE));
            assertThatThrownBy(() -> PartnerLogo.upload("image/png", new byte[0]))
                    .satisfies(e -> assertThat(((PartnerBrandingRejectedException) e).reason())
                            .isEqualTo(PartnerBrandingRejectedException.Reason.SIZE));
            assertThatThrownBy(() -> PartnerLogo.upload("image/png", JPEG))
                    .satisfies(e -> assertThat(((PartnerBrandingRejectedException) e).reason())
                            .isEqualTo(PartnerBrandingRejectedException.Reason.CONTENT));
        }

        @Test
        @DisplayName("les octets ne se modifient pas de l'extérieur")
        void copie() {
            byte[] source = PNG.clone();
            PartnerLogo logo = PartnerLogo.upload("image/png", source);
            source[10] = 99;
            logo.content()[11] = 99;
            assertThat(logo.content()).isEqualTo(PNG);
        }

        @Test
        @DisplayName("un logo relu égale le logo écrit")
        void restauration() {
            PartnerLogo logo = PartnerLogo.upload("image/png", PNG);
            PartnerLogo relu = PartnerLogo.restore(logo.contentType(), logo.content(), logo.sha256());
            assertThat(relu).isEqualTo(logo).hasSameHashCodeAs(logo);
            assertThat(relu).isNotEqualTo(PartnerLogo.upload("image/jpeg", JPEG)).isNotEqualTo("png");
        }
    }

    @Nested
    @DisplayName("la marque")
    class Marque {

        @Test
        @DisplayName("vide au départ ; couleur et logo se posent et se retirent séparément")
        void cycle() {
            PartnerBrand marque = PartnerBrand.empty(CABINET);
            assertThat(marque.firmId()).isEqualTo(CABINET);
            assertThat(marque.color()).isEmpty();
            assertThat(marque.logo()).isEmpty();

            marque.recolor(new BrandColor("#1A3D7C"));
            marque.replaceLogo(PartnerLogo.upload("image/png", PNG));
            marque.removeLogo();
            assertThat(marque.logo()).isEmpty();
            assertThat(marque.color()).contains(new BrandColor("#1A3D7C"));

            marque.recolor(null);
            assertThat(marque.color()).isEmpty();
        }
    }

    @Nested
    @DisplayName("le consentement du client")
    class Consentement {

        @Test
        @DisplayName("sans décision, c'est non")
        void indecis() {
            EngagementCoBranding accord = EngagementCoBranding.undecided(ACCORD, CLIENT, CABINET,
                    EngagementState.GRANTED);
            assertThat(accord.allowed()).isFalse();
            assertThat(accord.coBrandsReportsOf(CLIENT, CABINET)).isFalse();
        }

        @Test
        @DisplayName("le client accepte : la décision est datée et signée")
        void accepte() {
            EngagementCoBranding accord = EngagementCoBranding.undecided(ACCORD, CLIENT, CABINET,
                    EngagementState.GRANTED);
            accord.decide(CLIENT, true, ADMIN, NOW);
            assertThat(accord.allowed()).isTrue();
            assertThat(accord.decidedBy()).isEqualTo(ADMIN);
            assertThat(accord.decidedAt()).isEqualTo(NOW);
            assertThat(accord.coBrandsReportsOf(CLIENT, CABINET)).isTrue();
            assertThat(accord.coBrandsReportsOf(AUTRE_CLIENT, CABINET)).isFalse();
            assertThat(accord.coBrandsReportsOf(CLIENT, AUTRE_CABINET)).isFalse();
        }

        @Test
        @DisplayName("un autre client ne décide pas sur cet accord : « introuvable », pas « interdit »")
        void autreClient() {
            EngagementCoBranding accord = EngagementCoBranding.undecided(ACCORD, CLIENT, CABINET,
                    EngagementState.GRANTED);
            assertThatThrownBy(() -> accord.decide(AUTRE_CLIENT, true, ADMIN, NOW))
                    .isInstanceOf(PartnerBrandingNotFoundException.class);
            assertThat(accord.allowed()).isFalse();
        }

        @Test
        @DisplayName("on n'accepte pas sur un accord refusé ou repris ; on peut toujours retirer")
        void ferme() {
            for (EngagementState ferme : new EngagementState[]{EngagementState.DECLINED, EngagementState.REVOKED}) {
                EngagementCoBranding accord = new EngagementCoBranding(ACCORD, CLIENT, CABINET, ferme,
                        true, ADMIN, NOW);
                assertThatThrownBy(() -> accord.decide(CLIENT, true, ADMIN, NOW))
                        .isInstanceOf(CoBrandingConflictException.class);
                accord.decide(CLIENT, false, ADMIN, NOW);
                assertThat(accord.allowed()).isFalse();
            }
        }

        @Test
        @DisplayName("accepté sur une proposition, il ne vaut qu'une fois l'accès accordé")
        void proposition() {
            EngagementCoBranding accord = EngagementCoBranding.undecided(ACCORD, CLIENT, CABINET,
                    EngagementState.PROPOSED);
            accord.decide(CLIENT, true, ADMIN, NOW);
            assertThat(accord.coBrandsReportsOf(CLIENT, CABINET)).isFalse();
            assertThat(EngagementState.PROPOSED.closed()).isFalse();
            assertThat(EngagementState.GRANTED.closed()).isFalse();
        }
    }

    @Nested
    @DisplayName("la marque d'un rapport")
    class MarqueDuRapport {

        final DelegatedReport rapport = new DelegatedReport(CLIENT, ACCORD, CABINET);
        final FirmFacts cabinet = new FirmFacts(CABINET, "Cabinet Alpha", false, true);

        EngagementCoBranding accepte() {
            return new EngagementCoBranding(ACCORD, CLIENT, CABINET, EngagementState.GRANTED, true, ADMIN, NOW);
        }

        PartnerBrand marque() {
            return new PartnerBrand(CABINET, new BrandColor("#1A3D7C"), PartnerLogo.upload("image/png", PNG));
        }

        @Test
        @DisplayName("accepté par le client : nom, couleur et logo du cabinet")
        void complete() {
            CoBranding cb = CoBranding.decide(rapport, accepte(), cabinet, marque()).orElseThrow();
            assertThat(cb.firmName()).isEqualTo("Cabinet Alpha");
            assertThat(cb.color().hex()).isEqualTo("#1A3D7C");
            assertThat(cb.logo().contentType()).isEqualTo("image/png");
        }

        @Test
        @DisplayName("un cabinet sans marque fournie est nommé quand même")
        void sansMarque() {
            CoBranding cb = CoBranding.decide(rapport, accepte(), cabinet, null).orElseThrow();
            assertThat(cb.firmName()).isEqualTo("Cabinet Alpha");
            assertThat(cb.color()).isNull();
            assertThat(cb.logo()).isNull();
            assertThat(CoBranding.decide(rapport, accepte(), cabinet, PartnerBrand.empty(CABINET)))
                    .get().extracting(CoBranding::logo).isNull();
        }

        @Test
        @DisplayName("la marque d'un autre cabinet n'est jamais imprimée")
        void autreMarque() {
            PartnerBrand etrangere = new PartnerBrand(AUTRE_CABINET, new BrandColor("#7A1C1C"),
                    PartnerLogo.upload("image/png", PNG));
            CoBranding cb = CoBranding.decide(rapport, accepte(), cabinet, etrangere).orElseThrow();
            assertThat(cb.color()).isNull();
            assertThat(cb.logo()).isNull();
        }

        @Test
        @DisplayName("sans consentement, ou consentement retiré : pas de marque")
        void sansConsentement() {
            assertThat(CoBranding.decide(rapport, EngagementCoBranding.undecided(ACCORD, CLIENT, CABINET,
                    EngagementState.GRANTED), cabinet, marque())).isEmpty();
            assertThat(CoBranding.decide(rapport, null, cabinet, marque())).isEmpty();
            assertThat(CoBranding.decide(rapport, accepte(), null, marque())).isEmpty();
        }

        @Test
        @DisplayName("l'accord doit être celui de la session : même accord, même client, même cabinet")
        void cloisonnement() {
            EngagementCoBranding autreAccord = new EngagementCoBranding(AUTRE_ACCORD, CLIENT, CABINET,
                    EngagementState.GRANTED, true, ADMIN, NOW);
            assertThat(CoBranding.decide(rapport, autreAccord, cabinet, marque())).isEmpty();

            EngagementCoBranding chezUnAutre = new EngagementCoBranding(ACCORD, AUTRE_CLIENT, CABINET,
                    EngagementState.GRANTED, true, ADMIN, NOW);
            assertThat(CoBranding.decide(rapport, chezUnAutre, cabinet, marque())).isEmpty();

            EngagementCoBranding dUnAutreCabinet = new EngagementCoBranding(ACCORD, CLIENT, AUTRE_CABINET,
                    EngagementState.GRANTED, true, ADMIN, NOW);
            assertThat(CoBranding.decide(rapport, dUnAutreCabinet, cabinet, marque())).isEmpty();

            FirmFacts autreCabinet = new FirmFacts(AUTRE_CABINET, "Cabinet Beta", false, true);
            assertThat(CoBranding.decide(rapport, accepte(), autreCabinet, marque())).isEmpty();
        }

        @Test
        @DisplayName("ni l'équipe de l'éditeur, ni un cabinet suspendu ne signent un rapport de leur marque")
        void editeurEtSuspendu() {
            assertThat(CoBranding.decide(rapport, accepte(),
                    new FirmFacts(CABINET, "Support", true, true), marque())).isEmpty();
            assertThat(CoBranding.decide(rapport, accepte(),
                    new FirmFacts(CABINET, "Cabinet Alpha", false, false), marque())).isEmpty();
        }

        @Test
        @DisplayName("les faits requis le sont")
        void requis() {
            assertThatThrownBy(() -> new DelegatedReport(null, ACCORD, CABINET)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> new FirmFacts(CABINET, null, false, true)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> new CoBranding(null, null, null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> CoBranding.decide(null, accepte(), cabinet, marque()))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> PartnerBrand.empty(null)).isInstanceOf(NullPointerException.class);
        }
    }
}
