package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService.Outcome;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService.Proposal;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequirementProposalServiceTest {

    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();

    static Requirement requirement(String code) {
        return new Requirement(UUID.randomUUID(), code, "Clause " + code, "Texte " + code);
    }

    final Requirement purchase = requirement("8.4.1");
    final Requirement trace = requirement("8.5.2");
    final Requirement audit = requirement("9.2.1");
    final Requirement review = requirement("9.3.1");
    List<Requirement> requirements = List.of(purchase, trace, audit, review);
    boolean aiTextAllowed = true;
    List<UUID> ranked = List.of(trace.id(), audit.id());
    final List<String> openings = new ArrayList<>();

    final RequirementProposalService service = new RequirementProposalService(
            id -> id.equals(ADOPTION) ? Optional.of(new RequirementProposalPorts.NormRequirements(aiTextAllowed, requirements))
                    : Optional.empty(),
            id -> id.equals(DOCUMENT) ? Optional.of(new SuggestionPorts.DocumentContentReader.DocumentContent(
                    new DocumentRef(DOCUMENT, "Traçabilité (v2)", UUID.randomUUID(), 1, "PUBLISHED", false, "h"),
                    List.of("Objet"), true)) : Optional.empty(),
            (type, content) -> "application/pdf".equals(type) ? Optional.of(List.of("Texte")) : Optional.empty(),
            (opening, all, limit) -> {
                openings.add(opening);
                return ranked;
            });

    @Test
    void un_document_de_la_GED_recoit_les_exigences_les_plus_proches_dans_l_ordre() {
        Proposal proposal = service.forDocument(ADOPTION, DOCUMENT);

        assertThat(proposal.outcome()).isEqualTo(Outcome.PROPOSED);
        assertThat(proposal.documentTitle()).isEqualTo("Traçabilité (v2)");
        assertThat(proposal.requirements()).containsExactly(trace, audit);
        assertThat(openings).containsExactly("Traçabilité. Objet");
    }

    @Test
    void un_fichier_se_lit_sous_son_nom_sans_etre_depose() {
        Proposal proposal = service.forFile(ADOPTION, "Audit interne.pdf", "application/pdf", new byte[]{1});

        assertThat(proposal.documentTitle()).isEqualTo("Audit interne");
        assertThat(openings).containsExactly("Audit interne. Texte");
    }

    @Test
    void une_exigence_inconnue_ou_repetee_est_ecartee_et_trois_au_plus_sont_rendues() {
        ranked = List.of(UUID.randomUUID(), trace.id(), trace.id(), audit.id(), review.id(), purchase.id());

        assertThat(service.forDocument(ADOPTION, DOCUMENT).requirements()).containsExactly(trace, audit, review);
    }

    @Test
    void la_clause_citee_passe_en_premier_puis_les_plus_proches_completent_sans_repetition() {
        Proposal proposal = service.forFile(ADOPTION, "Dossier 9.2.pdf", "application/pdf", new byte[]{1});

        assertThat(proposal.requirements()).containsExactly(audit, trace);
        assertThat(proposal.citedIds()).containsExactly(audit.id());
        assertThat(service.forDocument(ADOPTION, DOCUMENT).citedIds()).isEmpty();
    }

    @Test
    void trois_clauses_citees_suffisent_sans_appeler_l_IA() {
        Proposal proposal = service.forFile(ADOPTION, "9.3 9.2 8.5 8.4.pdf", "application/pdf", new byte[]{1});

        assertThat(proposal.requirements()).containsExactly(review, audit, trace);
        assertThat(proposal.citedIds()).hasSize(3);
        assertThat(openings).isEmpty();
    }

    @Test
    void une_clause_absente_de_la_norme_ne_change_rien() {
        Proposal proposal = service.forFile(ADOPTION, "Dossier 7.2.pdf", "application/pdf", new byte[]{1});

        assertThat(proposal.requirements()).containsExactly(trace, audit);
        assertThat(proposal.citedIds()).isEmpty();
    }

    @Test
    void un_document_sans_texte_se_dit_illisible_et_n_appelle_pas_l_IA() {
        assertThat(service.forDocument(ADOPTION, UUID.randomUUID()).outcome())
                .isEqualTo(Outcome.DOCUMENT_UNREADABLE);
        Proposal image = service.forFile(ADOPTION, "photo.png", "image/png", new byte[]{1});
        assertThat(image.outcome()).isEqualTo(Outcome.DOCUMENT_UNREADABLE);
        assertThat(image.documentTitle()).isEqualTo("photo");
        assertThat(image.requirements()).isEmpty();
        assertThat(openings).isEmpty();
    }

    @Test
    void une_norme_fermee_a_l_IA_le_dit_et_rien_ne_lui_est_envoye() {
        aiTextAllowed = false;

        Proposal document = service.forDocument(ADOPTION, DOCUMENT);
        assertThat(document.outcome()).isEqualTo(Outcome.AI_NOT_ALLOWED);
        assertThat(document.requirements()).isEmpty();
        assertThat(service.forFile(ADOPTION, "a.pdf", "application/pdf", new byte[]{1}).outcome())
                .isEqualTo(Outcome.AI_NOT_ALLOWED);
        assertThat(openings).isEmpty();
    }

    @Test
    void une_norme_sans_exigence_ne_sollicite_pas_l_IA() {
        requirements = List.of();

        assertThat(service.forDocument(ADOPTION, DOCUMENT).requirements()).isEmpty();
        assertThat(openings).isEmpty();
    }

    @Test
    void une_adoption_etrangere_au_client_n_existe_pas() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.forDocument(unknown, DOCUMENT))
                .isInstanceOf(SuggestionNotFoundException.class);
        assertThatThrownBy(() -> service.forFile(unknown, "a.pdf", "application/pdf", new byte[]{1}))
                .isInstanceOf(SuggestionNotFoundException.class);
    }
}
