package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import com.openlab.qualitos.quality.pdca.domain.EvidenceQuota;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStateException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceValidationException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Preuves d'étape (ADR 0061) : les bornes tiennent, un cycle clos ne bouge plus,
 * une étape d'un autre cycle est introuvable, et rien n'est écrit dans le
 * stockage qui ne soit d'abord enregistré en base.
 */
@ExtendWith(MockitoExtension.class)
class PdcaStepEvidenceServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:30:00Z");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID CYCLE = UUID.randomUUID();
    private static final UUID STEP = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();
    private static final byte[] PDF = "%PDF-1.7 contenu".getBytes();

    @Mock PdcaStepEvidenceRepository evidences;
    @Mock EvidenceStoragePort storage;
    @Mock EvidenceAuditPort audit;

    private final InMemoryCycles cycles = new InMemoryCycles();
    private PdcaStepEvidenceService service;

    @BeforeEach
    void setUp() {
        service = service(() -> TENANT);
        cycle(TENANT, PdcaStatus.DO);
        lenient().when(evidences.add(any())).thenAnswer(inv -> withId(inv.getArgument(0)));
    }

    private PdcaStepEvidenceService service(TenantProvider tenants) {
        return new PdcaStepEvidenceService(evidences, cycles, storage, audit, tenants,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void cycle(UUID tenant, PdcaStatus status) {
        PdcaStep step = PdcaStep.rehydrate(STEP, new PdcaStep.Draft(PdcaPhase.DO, "Déployer le détrompeur",
                null, StepStatus.DONE, null, null), StepContent.EMPTY, NOW, NOW);
        cycles.rows.put(CYCLE, PdcaCycle.rehydrate(CYCLE, tenant, "Cycle", null, status, ACTOR,
                NOW, NOW, null, List.of(step)));
    }

    private static PdcaStepEvidence withId(PdcaStepEvidence e) {
        return new PdcaStepEvidence(UUID.randomUUID(), e.tenantId(), e.cycleId(), e.stepId(), e.objectKey(),
                e.contentType(), e.sizeBytes(), e.originalFilename(), e.uploadedBy(), e.createdAt());
    }

    private static PdcaStepEvidence stored(String key) {
        return new PdcaStepEvidence(UUID.randomUUID(), TENANT, CYCLE, STEP, key, "application/pdf", 42L,
                "releve.pdf", ACTOR, NOW);
    }

    private PdcaStepEvidenceDto.Response upload() {
        return service.upload(CYCLE, STEP, "application/pdf", "../../relevé.pdf", PDF, ACTOR);
    }

    @Test
    void depose_une_preuve_la_ligne_d_abord_le_binaire_ensuite() {
        PdcaStepEvidenceDto.Response res = upload();

        assertThat(res.id()).isNotNull();
        assertThat(res.cycleId()).isEqualTo(CYCLE);
        assertThat(res.stepId()).isEqualTo(STEP);
        assertThat(res.contentType()).isEqualTo("application/pdf");
        assertThat(res.sizeBytes()).isEqualTo(PDF.length);
        assertThat(res.originalFilename()).isEqualTo("relev_.pdf");
        assertThat(res.uploadedBy()).isEqualTo(ACTOR);
        assertThat(res.createdAt()).isEqualTo(NOW);
        InOrder order = inOrder(evidences, storage);
        order.verify(evidences).lockStep(TENANT, STEP);
        order.verify(evidences).countOnStep(TENANT, STEP);
        order.verify(evidences).add(any());
        order.verify(storage).put(anyString(), eq("application/pdf"), eq(PDF));
    }

    @Test
    void range_la_piece_sous_une_cle_du_client_sans_le_nom_fourni() {
        upload();

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storage).put(key.capture(), anyString(), any());
        assertThat(key.getValue())
                .startsWith("tenants/" + TENANT + "/pdca/" + CYCLE + "/steps/" + STEP + "/")
                .endsWith(".pdf")
                .doesNotContain("..").doesNotContain("relev");
    }

    @Test
    void consigne_le_depot_au_nom_de_son_auteur() {
        upload();

        ArgumentCaptor<PdcaStepEvidence> traced = ArgumentCaptor.forClass(PdcaStepEvidence.class);
        verify(audit).record(eq(ACTOR), eq("pdca.step-evidence.uploaded"), traced.capture(),
                eq("Preuve versée à l'étape " + STEP + " du cycle PDCA " + CYCLE));
        assertThat(traced.getValue().id()).isNotNull();
    }

    @Test
    void refuse_un_contenu_invalide_sans_rien_ecrire() {
        assertThatThrownBy(() -> service.upload(CYCLE, STEP, "application/pdf", "f.pdf", new byte[]{'M', 'Z'}, ACTOR))
                .isInstanceOf(PdcaStepEvidenceValidationException.class);
        verifyNoInteractions(evidences, audit);
        verify(storage, never()).put(any(), any(), any());
    }

    @Test
    void refuse_au_dela_du_nombre_de_pieces_par_etape() {
        when(evidences.countOnStep(TENANT, STEP)).thenReturn(5L);

        assertThatThrownBy(this::upload).isInstanceOf(PdcaStateException.class);
        verify(evidences, never()).add(any());
    }

    @Test
    void refuse_au_dela_du_poids_cumule_du_cycle() {
        when(evidences.sumSizeBytes(TENANT, CYCLE)).thenReturn(EvidenceQuota.MAX_TOTAL_BYTES);

        assertThatThrownBy(this::upload).isInstanceOf(PdcaStateException.class).hasMessageContaining("25 MB");
        verify(evidences, never()).add(any());
    }

    @Test
    void un_cycle_clos_refuse_depot_et_retrait_mais_se_relit() {
        cycle(TENANT, PdcaStatus.COMPLETED);
        when(evidences.findForCycle(TENANT, CYCLE)).thenReturn(List.of(stored("a")));

        assertThatThrownBy(this::upload).isInstanceOf(PdcaStateException.class).hasMessageContaining("COMPLETED");
        assertThatThrownBy(() -> service.delete(CYCLE, STEP, UUID.randomUUID(), ACTOR))
                .isInstanceOf(PdcaStateException.class).hasMessageContaining("COMPLETED");
        assertThat(service.listForCycle(CYCLE)).hasSize(1);
    }

    @Test
    void le_cycle_d_un_autre_client_est_introuvable() {
        cycle(UUID.randomUUID(), PdcaStatus.DO);

        assertThatThrownBy(this::upload).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.listForCycle(CYCLE)).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.delete(CYCLE, STEP, UUID.randomUUID(), ACTOR))
                .isInstanceOf(PdcaCycleNotFoundException.class);
        verifyNoInteractions(evidences);
    }

    @Test
    void une_etape_etrangere_au_cycle_est_introuvable() {
        UUID elsewhere = UUID.randomUUID();

        assertThatThrownBy(() -> service.upload(CYCLE, elsewhere, "application/pdf", "x.pdf", PDF, ACTOR))
                .isInstanceOf(PdcaStepNotFoundException.class);
        assertThatThrownBy(() -> service.delete(CYCLE, elsewhere, UUID.randomUUID(), ACTOR))
                .isInstanceOf(PdcaStepNotFoundException.class);
        verifyNoInteractions(evidences);
    }

    @Test
    void sans_client_ou_sans_stockage_rien_n_est_lu() {
        PdcaStepEvidenceService sansClient = service(() -> {
            throw new MissingTenantContextException();
        });
        assertThatThrownBy(() -> sansClient.listForCycle(CYCLE)).isInstanceOf(MissingTenantContextException.class);

        doThrow(new StorageDisabledException()).when(storage).requireAvailable();
        assertThatThrownBy(() -> service.listForCycle(CYCLE)).isInstanceOf(StorageDisabledException.class);
        assertThatThrownBy(this::upload).isInstanceOf(StorageDisabledException.class);
        assertThatThrownBy(() -> service.delete(CYCLE, STEP, UUID.randomUUID(), ACTOR))
                .isInstanceOf(StorageDisabledException.class);
        verifyNoInteractions(evidences);
    }

    @Test
    void liste_les_pieces_avec_un_lien_de_courte_duree_ou_sans_lien() {
        PdcaStepEvidence a = stored("cle/a.pdf");
        PdcaStepEvidence b = stored("cle/b.pdf");
        when(evidences.findForCycle(TENANT, CYCLE)).thenReturn(List.of(a, b));
        when(storage.readUrl("cle/a.pdf", PdcaStepEvidenceService.READ_URL_TTL)).thenReturn("https://minio/a?sig=x");

        List<PdcaStepEvidenceDto.ListItem> items = service.listForCycle(CYCLE);

        assertThat(items).extracting(PdcaStepEvidenceDto.ListItem::id).containsExactly(a.id(), b.id());
        assertThat(items).extracting(PdcaStepEvidenceDto.ListItem::url).containsExactly("https://minio/a?sig=x", null);
        assertThat(items.get(0).stepId()).isEqualTo(STEP);
        assertThat(items.get(0).originalFilename()).isEqualTo("releve.pdf");
    }

    @Test
    void retire_la_ligne_avant_l_objet_et_le_consigne() {
        PdcaStepEvidence e = stored("cle/c.pdf");
        when(evidences.findOnStep(e.id(), TENANT, STEP)).thenReturn(Optional.of(e));

        service.delete(CYCLE, STEP, e.id(), ACTOR);

        InOrder order = inOrder(evidences, storage);
        order.verify(evidences).delete(e);
        order.verify(storage).delete("cle/c.pdf");
        verify(audit).record(eq(ACTOR), eq("pdca.step-evidence.removed"), eq(e), contains("retirée"));
    }

    @Test
    void refuse_le_retrait_d_une_piece_qui_n_est_pas_celle_de_l_etape() {
        UUID unknown = UUID.randomUUID();
        when(evidences.findOnStep(unknown, TENANT, STEP)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(CYCLE, STEP, unknown, ACTOR))
                .isInstanceOf(PdcaStepEvidenceNotFoundException.class);
        verify(storage, never()).delete(anyString());
    }
}
