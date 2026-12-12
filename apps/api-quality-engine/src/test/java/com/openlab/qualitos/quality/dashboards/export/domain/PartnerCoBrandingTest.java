package com.openlab.qualitos.quality.dashboards.export.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La marque d'un cabinet telle que le rapport la reçoit (ADR 0160). */
class PartnerCoBrandingTest {

    @Test
    void la_couleur_se_lit_en_composantes_et_une_couleur_mal_formee_est_ignoree() {
        PartnerCoBranding p = new PartnerCoBranding("Cabinet Alpha", "#FF0080", null, null);
        assertThat(p.rgb()).containsExactly(1f, 0f, 128 / 255f);
        assertThat(new PartnerCoBranding("A", "rouge", null, null).brandColor()).isNull();
        assertThat(new PartnerCoBranding("A", null, null, null).rgb()).isNull();
    }

    @Test
    void un_logo_sans_type_ou_sans_octets_n_est_pas_un_logo() {
        assertThat(new PartnerCoBranding("A", null, "image/png", new byte[0]).hasLogo()).isFalse();
        assertThat(new PartnerCoBranding("A", null, null, new byte[]{1}).hasLogo()).isFalse();
        PartnerCoBranding sans = new PartnerCoBranding("A", null, "image/png", null);
        assertThat(sans.logo()).isNull();
        assertThat(sans.logoContentType()).isNull();
    }

    @Test
    void les_octets_ne_se_modifient_pas_de_l_exterieur() {
        byte[] source = {1, 2, 3};
        PartnerCoBranding p = new PartnerCoBranding("A", null, "image/png", source);
        source[0] = 9;
        p.logo()[1] = 9;
        assertThat(p.logo()).containsExactly(1, 2, 3);
        assertThat(p.hasLogo()).isTrue();
    }

    @Test
    void egalite_par_valeur_et_lecture_sans_octets() {
        PartnerCoBranding a = new PartnerCoBranding("A", "#1A3D7C", "image/png", new byte[]{1});
        assertThat(a).isEqualTo(new PartnerCoBranding("A", "#1A3D7C", "image/png", new byte[]{1}))
                .hasSameHashCodeAs(new PartnerCoBranding("A", "#1A3D7C", "image/png", new byte[]{1}))
                .isNotEqualTo(new PartnerCoBranding("A", "#1A3D7C", "image/png", new byte[]{2}))
                .isNotEqualTo("A");
        assertThat(a.toString()).contains("image/png 1 B").doesNotContain("[B@");
        assertThat(new PartnerCoBranding("A", null, null, null).toString()).contains("logo=none");
        assertThatThrownBy(() -> new PartnerCoBranding(null, null, null, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_modele_sans_cabinet_reste_celui_d_avant() {
        DashboardExportModel m = new DashboardExportModel("D", "t", "d", Instant.EPOCH, List.of(), "c");
        assertThat(m.coBranding()).isNull();
    }
}
