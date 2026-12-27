package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.pdca.domain.MeasureResult;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository.CycleQuery;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStateException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les cas d'usage : le client vient du port, l'heure de l'horloge, les règles de l'agrégat. */
class PdcaServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:30:00Z");
    private static final Instant BEFORE = Instant.parse("2026-12-01T08:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID OTHER_TENANT = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    private final InMemoryCycles cycles = new InMemoryCycles();
    private final PdcaService service =
            new PdcaService(cycles, () -> TENANT, Clock.fixed(NOW, ZoneOffset.UTC));

    private PdcaCycle stored(UUID tenant, PdcaStatus status, PdcaStep... steps) {
        PdcaCycle c = PdcaCycle.rehydrate(UUID.randomUUID(), tenant, "Cycle", "Description", status, OWNER,
                BEFORE, BEFORE, null, List.of(steps));
        cycles.rows.put(c.getId(), c);
        return c;
    }

    private static PdcaStep step(PdcaPhase phase, StepStatus status) {
        return PdcaStep.rehydrate(UUID.randomUUID(),
                new PdcaStep.Draft(phase, "Étape", null, status, null, null), StepContent.EMPTY, BEFORE, BEFORE);
    }

    @Test
    void cree_un_cycle_en_PLAN_pour_le_client_courant() {
        PdcaDto.CycleResponse r = service.createCycle(
                new PdcaDto.CreateCycleRequest("Réduction des défauts", "Description du cycle", OWNER));

        assertThat(r.id()).isNotNull();
        assertThat(r.tenantId()).isEqualTo(TENANT);
        assertThat(r.status()).isEqualTo(PdcaStatus.PLAN);
        assertThat(r.title()).isEqualTo("Réduction des défauts");
        assertThat(r.description()).isEqualTo("Description du cycle");
        assertThat(r.ownerId()).isEqualTo(OWNER);
        assertThat(r.createdAt()).isEqualTo(NOW);
        assertThat(r.steps()).isEmpty();
    }

    @Test
    void sans_client_rien_ne_s_ecrit() {
        PdcaService sansClient = new PdcaService(cycles, () -> {
            throw new MissingTenantContextException();
        }, Clock.systemUTC());

        assertThatThrownBy(() -> sansClient.createCycle(new PdcaDto.CreateCycleRequest("T", null, OWNER)))
                .isInstanceOf(MissingTenantContextException.class);
        assertThat(cycles.rows).isEmpty();
    }

    @Test
    void liste_les_cycles_du_client_avec_ou_sans_statut() {
        PdcaCycle plan = stored(TENANT, PdcaStatus.PLAN);
        PdcaCycle done = stored(TENANT, PdcaStatus.DO, step(PdcaPhase.DO, StepStatus.PENDING));
        stored(OTHER_TENANT, PdcaStatus.DO);
        CycleQuery query = new CycleQuery(0, 10, List.of());

        assertThat(service.findAll(null, query).content()).extracting(PdcaDto.CycleResponse::id)
                .containsExactly(plan.getId(), done.getId());
        PdcaDto.CyclePage filtered = service.findAll(PdcaStatus.DO, query);
        assertThat(filtered.totalElements()).isEqualTo(1);
        assertThat(filtered.content().get(0).steps()).hasSize(1)
                .allSatisfy(s -> assertThat(s.cycleId()).isEqualTo(done.getId()));
        assertThat(cycles.lastQuery).isSameAs(query);
    }

    @Test
    void lit_un_cycle_du_client_et_ignore_celui_d_un_autre() {
        PdcaCycle mine = stored(TENANT, PdcaStatus.PLAN);
        PdcaCycle other = stored(OTHER_TENANT, PdcaStatus.PLAN);

        assertThat(service.findById(mine.getId()).id()).isEqualTo(mine.getId());
        assertThatThrownBy(() -> service.findById(other.getId())).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.findById(UUID.randomUUID())).isInstanceOf(PdcaCycleNotFoundException.class);
    }

    @Test
    void avance_et_annule_a_l_heure_de_l_horloge() {
        PdcaCycle act = stored(TENANT, PdcaStatus.ACT);
        PdcaDto.CycleResponse completed = service.advanceCycle(act.getId());
        assertThat(completed.status()).isEqualTo(PdcaStatus.COMPLETED);
        assertThat(completed.completedAt()).isEqualTo(NOW);

        PdcaCycle running = stored(TENANT, PdcaStatus.DO);
        PdcaDto.CycleResponse cancelled = service.cancelCycle(running.getId());
        assertThat(cancelled.status()).isEqualTo(PdcaStatus.CANCELLED);
        assertThat(cancelled.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void ajoute_une_etape_et_la_rend_avec_son_identifiant() {
        PdcaCycle c = stored(TENANT, PdcaStatus.PLAN);
        UUID assignee = UUID.randomUUID();

        PdcaDto.StepResponse r = service.addStep(c.getId(), new PdcaDto.StepRequest("Analyser les défauts",
                "Description", PdcaPhase.PLAN, null, assignee, LocalDate.of(2027, 1, 10)));

        assertThat(r.id()).isNotNull();
        assertThat(r.cycleId()).isEqualTo(c.getId());
        assertThat(r.phase()).isEqualTo(PdcaPhase.PLAN);
        assertThat(r.status()).isEqualTo(StepStatus.PENDING);
        assertThat(r.assigneeId()).isEqualTo(assignee);
        assertThat(r.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(service.findById(c.getId()).steps()).containsExactly(r);
    }

    @Test
    void modifie_une_etape_sans_effacer_ce_qui_n_est_pas_fourni() {
        PdcaStep s = step(PdcaPhase.PLAN, StepStatus.PENDING);
        PdcaCycle c = stored(TENANT, PdcaStatus.PLAN, s);
        UUID assignee = UUID.randomUUID();

        service.updateStep(c.getId(), s.getId(), new PdcaDto.StepRequest("Nouveau titre", "Nouvelle description",
                PdcaPhase.PLAN, StepStatus.IN_PROGRESS, assignee, LocalDate.of(2027, 1, 10)));
        PdcaDto.StepResponse r = service.updateStep(c.getId(), s.getId(),
                new PdcaDto.StepRequest(null, null, null, StepStatus.DONE, null, null));

        assertThat(r.title()).isEqualTo("Nouveau titre");
        assertThat(r.description()).isEqualTo("Nouvelle description");
        assertThat(r.status()).isEqualTo(StepStatus.DONE);
        assertThat(r.assigneeId()).isEqualTo(assignee);
        assertThat(r.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(r.phase()).isEqualTo(PdcaPhase.PLAN);
    }

    @Test
    void enregistre_la_saisie_du_panneau_et_rend_le_resultat() {
        PdcaStep s = step(PdcaPhase.CHECK, StepStatus.PENDING);
        PdcaCycle c = stored(TENANT, PdcaStatus.CHECK, s);
        StepContent content = new StepContent(null, "Six semaines", null, null, new BigDecimal("80"),
                new BigDecimal("90"), new BigDecimal("89"), "%", null, null);

        PdcaDto.StepResponse r = service.editStep(c.getId(), s.getId(),
                new PdcaDto.StepEdit(PdcaPhase.CHECK, StepStatus.DONE, OWNER, LocalDate.of(2027, 1, 10), content));

        assertThat(r.status()).isEqualTo(StepStatus.DONE);
        assertThat(r.assigneeId()).isEqualTo(OWNER);
        assertThat(r.comments()).isEqualTo("Six semaines");
        assertThat(r.measuredValue()).isEqualByComparingTo("89");
        assertThat(r.result()).isEqualTo(MeasureResult.NOT_REACHED);
        assertThat(r.updatedAt()).isEqualTo(NOW);
        assertThat(service.findById(c.getId()).steps()).containsExactly(r);
    }

    @Test
    void supprime_une_etape_hors_phase_active_seulement() {
        PdcaStep past = step(PdcaPhase.PLAN, StepStatus.DONE);
        PdcaStep active = step(PdcaPhase.DO, StepStatus.PENDING);
        PdcaCycle c = stored(TENANT, PdcaStatus.DO, past, active);

        service.deleteStep(c.getId(), past.getId());

        assertThat(c.getSteps()).containsExactly(active);
        assertThatThrownBy(() -> service.deleteStep(c.getId(), active.getId()))
                .isInstanceOf(PdcaStateException.class).hasMessageContaining("active phase");
    }

    @Test
    void le_cycle_d_un_autre_client_est_introuvable_pour_toute_ecriture() {
        PdcaStep s = step(PdcaPhase.PLAN, StepStatus.PENDING);
        UUID other = stored(OTHER_TENANT, PdcaStatus.PLAN, s).getId();
        PdcaDto.StepRequest request = new PdcaDto.StepRequest("T", null, PdcaPhase.PLAN, null, null, null);

        assertThatThrownBy(() -> service.addStep(other, request)).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.updateStep(other, s.getId(), request))
                .isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.editStep(other, s.getId(),
                new PdcaDto.StepEdit(null, StepStatus.DONE, null, null, StepContent.EMPTY)))
                .isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.deleteStep(other, s.getId())).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.advanceCycle(other)).isInstanceOf(PdcaCycleNotFoundException.class);
        assertThatThrownBy(() -> service.cancelCycle(other)).isInstanceOf(PdcaCycleNotFoundException.class);
    }

    @Test
    void une_etape_d_un_autre_cycle_est_introuvable() {
        PdcaStep elsewhere = step(PdcaPhase.PLAN, StepStatus.PENDING);
        stored(TENANT, PdcaStatus.PLAN, elsewhere);
        UUID cycle = stored(TENANT, PdcaStatus.PLAN).getId();

        assertThatThrownBy(() -> service.updateStep(cycle, elsewhere.getId(),
                new PdcaDto.StepRequest("T", null, null, null, null, null)))
                .isInstanceOf(PdcaStepNotFoundException.class);
    }
}
