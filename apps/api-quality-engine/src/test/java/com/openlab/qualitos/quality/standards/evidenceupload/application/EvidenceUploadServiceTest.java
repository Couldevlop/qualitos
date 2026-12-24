package com.openlab.qualitos.quality.standards.evidenceupload.application;

import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.evidenceupload.domain.EvidenceFileRejectedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le dépôt d'une preuve, ports simulés, sans contexte Spring. */
class EvidenceUploadServiceTest {

    static final UUID ACTOR = UUID.randomUUID();
    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID REQUIREMENT = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final UUID VERSION = UUID.randomUUID();
    static final UUID EVIDENCE = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-20T09:15:42Z");
    static final UUID SALT = UUID.fromString("a1b2c3d4-0000-0000-0000-000000000000");

    List<EvidenceUploadPorts.GedDeposit.Request> deposits;
    List<String> links;
    RuntimeException linkRefusal;
    EvidenceUploadService service;

    @BeforeEach
    void setUp() {
        deposits = new ArrayList<>();
        links = new ArrayList<>();
        linkRefusal = null;
        service = new EvidenceUploadService(
                r -> {
                    deposits.add(r);
                    return new EvidenceUploadPorts.GedDeposit.Deposited(DOCUMENT, VERSION, r.code());
                },
                (adoption, requirement, type, document, note, actor) -> {
                    if (linkRefusal != null) {
                        throw linkRefusal;
                    }
                    links.add(adoption + "|" + requirement + "|" + type + "|" + document + "|" + note + "|" + actor);
                    return new EvidenceUploadPorts.EvidenceLink.Linked(EVIDENCE, requirement, "5.2.1", NOW);
                },
                () -> ACTOR, Clock.fixed(NOW, ZoneOffset.UTC), () -> SALT);
    }

    @Test
    void le_fichier_entre_dans_la_ged_puis_devient_une_preuve_document() {
        byte[] bytes = {1, 2, 3};
        EvidenceUploadService.UploadedEvidence up = service.upload(new EvidenceUploadService.UploadCommand(ADOPTION, REQUIREMENT, EvidenceType.AUDIT, "  Revue de direction 2026  ", "PV revue.pdf", "application/pdf", bytes));

        EvidenceUploadPorts.GedDeposit.Request r = deposits.get(0);
        assertThat(r.code()).isEqualTo("PRV-20261220-091542-A1B2C3");
        assertThat(r.title()).isEqualTo("PV revue");
        assertThat(r.fileName()).isEqualTo("PV revue.pdf");
        assertThat(r.contentType()).isEqualTo("application/pdf");
        assertThat(r.content()).isSameAs(bytes);
        assertThat(r.ownerId()).isEqualTo(ACTOR);
        assertThat(links).containsExactly(ADOPTION + "|" + REQUIREMENT + "|AUDIT|" + DOCUMENT
                + "|Revue de direction 2026|" + ACTOR);
        assertThat(up).isEqualTo(new EvidenceUploadService.UploadedEvidence(EVIDENCE, REQUIREMENT, "5.2.1",
                DOCUMENT, "PRV-20261220-091542-A1B2C3", "PV revue", "PV revue.pdf", false));
    }

    @Test
    void une_image_est_signalee_et_une_note_vide_n_est_pas_gardee() {
        EvidenceUploadService.UploadedEvidence up = service.upload(new EvidenceUploadService.UploadCommand(ADOPTION, REQUIREMENT, EvidenceType.AUDIT, "   ", "affichage.png", "image/png", new byte[]{9}));
        assertThat(up.image()).isTrue();
        assertThat(links.get(0)).contains("|null|");

        service.upload(new EvidenceUploadService.UploadCommand(ADOPTION, REQUIREMENT, EvidenceType.AUDIT, null, "a.pdf", null,
                new byte[]{9}));
        assertThat(links.get(1)).contains("|null|");
    }

    @Test
    void un_fichier_vide_n_atteint_ni_la_ged_ni_le_standards_hub() {
        assertThatThrownBy(() -> service.upload(new EvidenceUploadService.UploadCommand(ADOPTION, REQUIREMENT, EvidenceType.AUDIT,
                null, "a.pdf", "application/pdf", new byte[0]))).isInstanceOf(EvidenceFileRejectedException.class);
        assertThat(deposits).isEmpty();
        assertThat(links).isEmpty();
    }

    @Test
    void un_refus_du_standards_hub_remonte_tel_quel() {
        linkRefusal = new IllegalStateException("Adoption retirée");
        assertThatThrownBy(() -> service.upload(new EvidenceUploadService.UploadCommand(ADOPTION, REQUIREMENT, EvidenceType.AUDIT,
                null, "a.pdf", "application/pdf", new byte[]{1}))).isSameAs(linkRefusal);
    }

    @Test
    void la_construction_exige_chaque_port() {
        assertThatThrownBy(() -> new EvidenceUploadService(null, null, null, null, null))
                .isInstanceOf(NullPointerException.class);
    }
}
