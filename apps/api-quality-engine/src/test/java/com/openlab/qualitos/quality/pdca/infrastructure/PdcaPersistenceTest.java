package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.ActDecision;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository.CycleQuery;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository.CycleSort;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceRepository;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** L'agrégat s'écrit et se relit sans rien perdre, et chaque lecture reste bornée au client. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PdcaPersistenceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:30:00Z");
    private static final Instant LATER = NOW.plusSeconds(3600);

    @Autowired PdcaCycleRepository cycles;
    @Autowired PdcaStepEvidenceRepository evidences;
    @Autowired PdcaStepEvidenceObjectOwner owner;
    @Autowired EntityManager em;

    private final UUID tenant = UUID.randomUUID();
    private final UUID person = UUID.randomUUID();

    private PdcaCycle open(String title) {
        return cycles.save(PdcaCycle.open(tenant, title, "Ligne B", person, NOW));
    }

    private PdcaCycle reload(UUID id) {
        em.flush();
        em.clear();
        return cycles.findByIdAndTenantId(id, tenant).orElseThrow();
    }

    @Test
    void un_cycle_et_ses_etapes_se_relisent_apres_ajout_modification_et_retrait() {
        UUID id = open("Rebuts").getId();
        assertThat(id).isNotNull();

        PdcaCycle c = reload(id);
        PdcaStep plan = c.addStep(new PdcaStep.Draft(PdcaPhase.PLAN, "Pareto", "Trois mois", StepStatus.DONE,
                person, LocalDate.of(2027, 1, 10)), NOW);
        PdcaStep act = c.addStep(new PdcaStep.Draft(PdcaPhase.DO, "Détrompeur", null, null, null, null), LATER);
        cycles.save(c);
        assertThat(plan.getId()).isNotNull();
        assertThat(act.getId()).isNotNull().isNotEqualTo(plan.getId());

        c = reload(id);
        assertThat(c.getSteps()).extracting(PdcaStep::getId).containsExactly(plan.getId(), act.getId());
        PdcaStep read = c.requireStep(plan.getId());
        assertThat(read.getPhase()).isEqualTo(PdcaPhase.PLAN);
        assertThat(read.getTitle()).isEqualTo("Pareto");
        assertThat(read.getDescription()).isEqualTo("Trois mois");
        assertThat(read.getStatus()).isEqualTo(StepStatus.DONE);
        assertThat(read.getAssigneeId()).isEqualTo(person);
        assertThat(read.getDueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(read.getCreatedAt()).isEqualTo(NOW);
        c.requireStep(act.getId()).patch(new PdcaStep.Patch("Détrompeur posé", null, null, null, null), LATER);
        c.advance(LATER);
        c.removeStep(plan.getId());
        cycles.save(c);

        c = reload(id);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.DO);
        assertThat(c.getTitle()).isEqualTo("Rebuts");
        assertThat(c.getDescription()).isEqualTo("Ligne B");
        assertThat(c.getOwnerId()).isEqualTo(person);
        assertThat(c.getCreatedAt()).isEqualTo(NOW);
        assertThat(c.getUpdatedAt()).isEqualTo(LATER);
        assertThat(c.getCompletedAt()).isNull();
        assertThat(c.getSteps()).singleElement().satisfies(s -> {
            assertThat(s.getTitle()).isEqualTo("Détrompeur posé");
            assertThat(s.getUpdatedAt()).isEqualTo(LATER);
        });
    }

    @Test
    void la_saisie_de_chaque_phase_se_relit() {
        LocalDate day = LocalDate.of(2027, 1, 15);
        Map<PdcaPhase, StepContent> contents = Map.of(
                PdcaPhase.PLAN, new StepContent("Pièce bridée", "À confirmer", null, null, null, null, null, null, null, null),
                PdcaPhase.DO, new StepContent(null, null, "Détrompeur posé", day, null, null, null, null, null, null),
                PdcaPhase.CHECK, new StepContent(null, "Six semaines", null, null, new BigDecimal("1.4000"),
                        new BigDecimal("1.0000"), new BigDecimal("1.1000"), "%", null, null),
                PdcaPhase.ACT, new StepContent(null, null, null, null, null, null, null, null,
                        ActDecision.ADJUST, "Former les régleurs"));
        PdcaCycle c = open("Rebuts");
        contents.keySet().forEach(p -> c.addStep(new PdcaStep.Draft(p, "Étape", null, null, null, null), NOW));
        cycles.save(c);
        c.getSteps().forEach(s -> c.editStep(s.getId(),
                new PdcaStep.Edit(null, StepStatus.DONE, person, day, contents.get(s.getPhase())), LATER));
        cycles.save(c);

        assertThat(reload(c.getId()).getSteps()).hasSize(4)
                .allSatisfy(s -> assertThat(s.getContent()).isEqualTo(contents.get(s.getPhase())));
    }

    @Test
    void un_autre_client_ne_voit_ni_n_ecrit_le_cycle() {
        UUID id = open("Rebuts").getId();
        UUID other = UUID.randomUUID();

        assertThat(cycles.existsByIdAndTenantId(id, tenant)).isTrue();
        assertThat(cycles.existsByIdAndTenantId(id, other)).isFalse();
        assertThat(cycles.findByIdAndTenantId(id, other)).isEmpty();
        assertThat(cycles.findForUpdate(id, other)).isEmpty();
        assertThat(cycles.findForUpdate(id, tenant)).isPresent();
        assertThat(cycles.list(other, null, new CycleQuery(0, 10, List.of())).totalElements()).isZero();
        PdcaCycle stolen = PdcaCycle.rehydrate(id, other, "Volé", null, PdcaStatus.PLAN, person, NOW, NOW, null,
                List.of());
        assertThatThrownBy(() -> cycles.save(stolen)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void la_liste_pagine_trie_et_filtre() {
        open("beta");
        open("Alpha");
        PdcaCycle gamma = open("gamma");
        gamma.cancel(LATER);
        cycles.save(gamma);
        em.flush();

        CycleQuery byTitle = new CycleQuery(0, 2, List.of(new CycleSort("title", true, true)));
        PdcaCycleRepository.CyclePage page = cycles.list(tenant, null, byTitle);
        assertThat(page.content()).extracting(PdcaCycle::getTitle).containsExactly("Alpha", "beta");
        assertThat(page.totalElements()).isEqualTo(3);

        assertThat(cycles.list(tenant, null, new CycleQuery(0, 10, List.of(new CycleSort("title", false, false))))
                .content()).extracting(PdcaCycle::getTitle).containsExactly("gamma", "beta", "Alpha");
        assertThat(cycles.list(tenant, PdcaStatus.CANCELLED, byTitle).content())
                .extracting(PdcaCycle::getTitle).containsExactly("gamma");
    }

    @Test
    void une_piece_s_enregistre_se_compte_et_se_retire() {
        PdcaCycle c = open("Rebuts");
        PdcaStep step = c.addStep(new PdcaStep.Draft(PdcaPhase.DO, "Détrompeur", null, null, null, null), NOW);
        cycles.save(c);
        String key = "tenants/" + tenant + "/" + UUID.randomUUID() + ".pdf";
        PdcaStepEvidence saved = evidences.add(new PdcaStepEvidence(null, tenant, c.getId(), step.getId(), key,
                "application/pdf", 42, "constat.pdf", person, NOW));
        em.flush();
        em.clear();

        assertThat(saved.id()).isNotNull();
        assertThat(evidences.findForCycle(tenant, c.getId())).containsExactly(saved);
        assertThat(evidences.findOnStep(saved.id(), tenant, step.getId())).contains(saved);
        assertThat(evidences.findOnStep(saved.id(), UUID.randomUUID(), step.getId())).isEmpty();
        assertThat(evidences.countOnStep(tenant, step.getId())).isEqualTo(1);
        assertThat(evidences.sumSizeBytes(tenant, c.getId())).isEqualTo(42);
        assertThat(owner.isReferenced(key)).isTrue();

        evidences.delete(saved);
        em.flush();
        assertThat(evidences.countOnStep(tenant, step.getId())).isZero();
        assertThat(evidences.sumSizeBytes(tenant, c.getId())).isZero();
        assertThat(owner.isReferenced(key)).isFalse();
    }
}
