package com.openlab.qualitos.quality.standards.normimport.application;

import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.Attestation;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.Registered;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import com.openlab.qualitos.quality.standards.normimport.domain.RawCell;
import com.openlab.qualitos.quality.standards.normimport.domain.RawRow;
import com.openlab.qualitos.quality.standards.normimport.domain.RawWorkbook;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.Column;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormImportServiceTest {

    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-29T09:00:00Z");
    static final Registered REGISTERED = new Registered(UUID.randomUUID(), UUID.randomUUID());
    static final byte[] FILE = {1};

    static RawRow row(int line, String... values) {
        return new RawRow(line, Arrays.stream(values).map(v -> new RawCell(v, RawCell.Kind.TEXT)).toList());
    }

    List<RawRow> requirements = new ArrayList<>(List.of(
            row(1, Arrays.stream(Column.values()).map(Column::label).toArray(String[]::new)),
            row(2, "4", "Atelier", "4.1", "Accueil", "4.1.1", "Présenter", "Obligatoire"),
            row(3, "4", "", "4.1", "", "4.1.2", "Rappeler", "Recommandé")));
    boolean codeInUse;
    final List<Attestation> registered = new ArrayList<>();
    final List<ImportedNorm> recorded = new ArrayList<>();

    final NormImportService service = new NormImportService(
            new NormImportPorts.Workbook() {
                @Override
                public byte[] template() {
                    return FILE;
                }

                @Override
                public RawWorkbook read(byte[] content) {
                    return new RawWorkbook(List.of(row(1, "Code", "ATELIER-1"), row(2, "Nom", "Atelier"),
                            row(3, "Version", "1")), requirements);
                }
            },
            new NormImportPorts.NormRegistry() {
                @Override
                public boolean codeInUse(String code) {
                    return codeInUse && code.equals("ATELIER-1");
                }

                @Override
                public Registered register(ImportedNorm norm, Attestation attestation) {
                    registered.add(attestation);
                    return REGISTERED;
                }
            },
            (norm, attestation, done) -> recorded.add(norm), () -> ACTOR, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void l_apercu_compte_ce_qui_serait_importe_et_n_enregistre_rien() {
        NormImportService.Preview preview = service.preview(FILE);

        assertThat(preview.importable()).isTrue();
        assertThat(preview.norm().code()).isEqualTo("ATELIER-1");
        assertThat(preview.clauses()).isEqualTo(1);
        assertThat(preview.requirements()).isEqualTo(2);
        assertThat(preview.mandatory()).isEqualTo(1);
        assertThat(preview.issueCount()).isZero();
        assertThat(registered).isEmpty();
        assertThat(recorded).isEmpty();
        assertThat(service.template()).isEqualTo(FILE);
    }

    @Test
    void l_import_enregistre_la_norme_avec_l_attestation_de_la_personne() {
        assertThat(service.importNorm(FILE, true, false)).isEqualTo(new NormImportService.Imported(
                REGISTERED.standardId(), REGISTERED.adoptionId(), "ATELIER-1"));
        service.importNorm(FILE, true, true);

        assertThat(registered).containsExactly(new Attestation(ACTOR, NOW, false), new Attestation(ACTOR, NOW, true));
        assertThat(recorded).hasSize(2);
    }

    @Test
    void sans_droit_confirme_rien_ne_s_importe() {
        assertThatThrownBy(() -> service.importNorm(FILE, false, true))
                .isInstanceOf(RightsNotConfirmedException.class);
        assertThat(registered).isEmpty();
    }

    @Test
    void un_code_deja_present_au_catalogue_se_signale_et_bloque() {
        codeInUse = true;

        assertThat(service.preview(FILE).importable()).isFalse();
        assertThatThrownBy(() -> service.importNorm(FILE, true, false))
                .isInstanceOfSatisfying(InvalidNormException.class, e -> assertThat(e.issues()).singleElement()
                        .extracting(ImportIssue::code).isEqualTo(ImportIssue.Code.CODE_ALREADY_USED));
        assertThat(registered).isEmpty();
    }

    @Test
    void les_defauts_sont_bornes_mais_tous_comptes() {
        for (int i = 0; i < 100; i++) {
            requirements.add(row(i + 4, "4"));
        }
        NormImportService.Preview preview = service.preview(FILE);

        assertThat(preview.issues()).hasSize(NormImportService.MAX_ISSUES);
        assertThat(preview.issueCount()).isEqualTo(400);
    }
}
