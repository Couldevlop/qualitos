package com.openlab.qualitos.quality.docs.sealed.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.AUTHOR;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.CONTENT;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.GOOD_SIGNATURE;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.HASH;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.OTHER;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.PROCEDURE;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.T1;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.T2;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.TENANT;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.acceptable;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.approval;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.signatories;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.verifier;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.version;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les règles de l'approbation scellée, en JUnit nu (ADR 0168). */
class SealedGedVersionTest {

    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

    @Test
    void a_verified_seal_on_a_procedure_draft_with_its_file_is_accepted() {
        SealedGedVersion v = acceptable();
        SealedApproval a = approval();

        SealedApprovalRecord r = v.acceptSealedApproval(a, verifier(), AUTHOR, NOW);

        assertThat(r.id()).isNotNull();
        assertThat(r.tenantId()).isEqualTo(TENANT);
        assertThat(r.documentId()).isEqualTo(v.documentId());
        assertThat(r.versionId()).isEqualTo(v.versionId());
        assertThat(r.versionNumber()).isEqualTo(2).isEqualTo(v.versionNumber());
        assertThat(r.approval()).isSameAs(a);
        assertThat(r.acceptedBy()).isEqualTo(AUTHOR);
        assertThat(r.acceptedAt()).isEqualTo(NOW);
        assertThat(v.tenantId()).isEqualTo(TENANT);
    }

    @Test
    void the_author_alone_may_have_signed() {
        SealedApproval alone = approval(HASH, CONTENT, GOOD_SIGNATURE, "tx-42",
                List.of(new SealedSignatory(AUTHOR, "Claire Martin", "", T1, HASH)));

        SealedApprovalRecord r = acceptable().acceptSealedApproval(alone, verifier(), AUTHOR, NOW);

        assertThat(r.approval().lastSignatory().accountId()).isEqualTo(AUTHOR);
    }

    @Test
    void a_bad_signature_is_refused() {
        SealedApproval forged = approval(HASH, CONTENT, "autre-enveloppe", "tx-42", signatories(HASH));
        assertThatThrownBy(() -> acceptable().acceptSealedApproval(forged, verifier(), AUTHOR, NOW))
                .isInstanceOf(SealedApprovalRefusedException.class)
                .hasMessage("La signature hybride du sceau ne se vérifie pas.");
    }

    @Test
    void a_blank_or_missing_signature_is_refused_without_asking_the_verifier() {
        SealVerifier never = (m, s) -> {
            throw new AssertionError("ne doit pas être appelé");
        };
        for (String sig : new String[]{null, " "}) {
            SealedApproval a = approval(HASH, CONTENT, sig, "tx-42", signatories(HASH));
            assertThatThrownBy(() -> a.verify(TENANT, never))
                    .hasMessage("La signature hybride du sceau ne se vérifie pas.");
        }
    }

    @Test
    void a_signature_from_another_tenant_does_not_verify() {
        SealedApproval a = approval();
        assertThatThrownBy(() -> a.verify(java.util.UUID.randomUUID(), verifier()))
                .hasMessage("La signature hybride du sceau ne se vérifie pas.");
    }

    @Test
    void a_hash_that_does_not_match_the_content_is_refused() {
        SealedApproval tampered = approval(HASH, CONTENT + " ", GOOD_SIGNATURE, "tx-42", signatories(HASH));
        assertThatThrownBy(() -> acceptable().acceptSealedApproval(tampered, verifier(), AUTHOR, NOW))
                .hasMessage("L'empreinte scellée ne correspond pas au contenu approuvé.");
        SealedApproval noContent = approval(HASH, null, GOOD_SIGNATURE, "tx-42", signatories(HASH));
        assertThatThrownBy(() -> noContent.verify(TENANT, verifier()))
                .hasMessage("L'empreinte scellée ne correspond pas au contenu approuvé.");
    }

    @Test
    void a_malformed_hash_is_refused() {
        for (String h : new String[]{null, "abc", HASH.toUpperCase()}) {
            SealedApproval a = approval(h, CONTENT, GOOD_SIGNATURE, "tx-42", signatories(HASH));
            assertThatThrownBy(() -> a.verify(TENANT, verifier()))
                    .hasMessage("L'empreinte scellée n'est pas une empreinte SHA-256.");
        }
    }

    @Test
    void a_missing_anchor_is_refused() {
        for (String anchor : new String[]{null, "  ", "x".repeat(SealedApproval.MAX_ANCHOR + 1)}) {
            SealedApproval a = approval(HASH, CONTENT, GOOD_SIGNATURE, anchor, signatories(HASH));
            assertThatThrownBy(() -> acceptable().acceptSealedApproval(a, verifier(), AUTHOR, NOW))
                    .hasMessage("L'approbation n'est pas ancrée : référence d'ancrage absente.");
        }
    }

    @Test
    void signatures_must_all_bear_the_sealed_hash() {
        SealedApproval none = approval(HASH, CONTENT, GOOD_SIGNATURE, "tx-42", List.of());
        assertThatThrownBy(() -> none.verify(TENANT, verifier()))
                .hasMessage("L'approbation scellée n'a aucun signataire.");
        SealedApproval nullList = approval(HASH, CONTENT, GOOD_SIGNATURE, "tx-42", null);
        assertThatThrownBy(() -> nullList.verify(TENANT, verifier()))
                .hasMessage("L'approbation scellée n'a aucun signataire.");
        assertThatThrownBy(nullList::lastSignatory).isInstanceOf(SealedApprovalRefusedException.class);
        SealedApproval stale = approval(HASH, CONTENT, GOOD_SIGNATURE, "tx-42",
                List.of(new SealedSignatory(AUTHOR, "Claire", "", T1, "0".repeat(64))));
        assertThatThrownBy(() -> stale.verify(TENANT, verifier()))
                .hasMessage("Une signature ne porte pas sur l'empreinte scellée.");
    }

    @Test
    void only_a_procedure_document_receives_a_sealed_approval() {
        assertThatThrownBy(() -> version(false, false, true, true, false)
                .acceptSealedApproval(approval(), verifier(), AUTHOR, NOW))
                .hasMessage("Seul un document de type procédure reçoit une approbation scellée.");
    }

    @Test
    void an_archived_document_is_refused() {
        assertThatThrownBy(() -> version(true, true, true, true, false)
                .acceptSealedApproval(approval(), verifier(), AUTHOR, NOW))
                .hasMessage("Un document archivé ne reçoit plus d'approbation.");
    }

    @Test
    void only_a_draft_version_receives_it() {
        assertThatThrownBy(() -> version(true, false, false, true, false)
                .acceptSealedApproval(approval(), verifier(), AUTHOR, NOW))
                .hasMessage("Seule une version en brouillon reçoit une approbation scellée.");
    }

    @Test
    void a_version_without_its_file_is_refused() {
        assertThatThrownBy(() -> version(true, false, true, false, false)
                .acceptSealedApproval(approval(), verifier(), AUTHOR, NOW))
                .hasMessage("Joignez le fichier de la version : on approuve sur pièce.");
    }

    @Test
    void a_version_is_sealed_only_once() {
        assertThatThrownBy(() -> version(true, false, true, true, true)
                .acceptSealedApproval(approval(), verifier(), AUTHOR, NOW))
                .hasMessage("Cette version a déjà reçu une approbation scellée.");
    }

    @Test
    void no_approval_no_acceptance() {
        assertThatThrownBy(() -> acceptable().acceptSealedApproval(null, verifier(), AUTHOR, NOW))
                .hasMessage("Aucune approbation scellée présentée.");
    }

    @Test
    void an_unknown_tenant_is_refused() {
        assertThatThrownBy(() -> approval().verify(null, verifier()))
                .hasMessage("Client inconnu : le sceau ne peut pas être vérifié.");
    }

    @Test
    void the_signed_message_binds_tenant_source_version_and_hash() {
        assertThat(new String(approval().signedMessage(TENANT), StandardCharsets.UTF_8))
                .isEqualTo("procedure:" + TENANT + ":" + PROCEDURE + ":1.0:" + HASH);
    }

    @Test
    void the_last_signature_is_the_approving_one() {
        SealedApproval a = approval();
        assertThat(a.lastSignatory().accountId()).isEqualTo(OTHER);
        assertThat(a.approvedAt()).isEqualTo(T2);
        assertThat(a.source()).isEqualTo(SealSource.PROCEDURE);
        assertThat(a.sourceId()).isEqualTo(PROCEDURE);
        assertThat(a.sourceVersion()).isEqualTo("1.0");
        assertThat(a.sealedHash()).isEqualTo(HASH);
        assertThat(a.sealedContent()).isEqualTo(CONTENT);
        assertThat(a.sealSignature()).isEqualTo(GOOD_SIGNATURE);
        assertThat(a.anchorTxRef()).isEqualTo("tx-42");
        assertThat(a.signatories()).hasSize(2);
    }

    @Test
    void an_approval_must_say_where_it_comes_from() {
        assertThatThrownBy(() -> new SealedApproval(null, PROCEDURE, "1.0", HASH, CONTENT, "s", "a", List.of()))
                .isInstanceOf(SealedApprovalRefusedException.class);
        assertThatThrownBy(() -> new SealedApproval(SealSource.PROCEDURE, null, "1.0", HASH, CONTENT, "s", "a",
                List.of())).isInstanceOf(SealedApprovalRefusedException.class);
        assertThatThrownBy(() -> new SealedApproval(SealSource.PROCEDURE, PROCEDURE, null, HASH, CONTENT, "s", "a",
                List.of())).isInstanceOf(SealedApprovalRefusedException.class);
        assertThatThrownBy(() -> new SealedApproval(SealSource.PROCEDURE, PROCEDURE, " ", HASH, CONTENT, "s", "a",
                List.of())).isInstanceOf(SealedApprovalRefusedException.class);
    }

    @Test
    void a_signatory_has_a_name_and_a_date() {
        assertThatThrownBy(() -> new SealedSignatory(AUTHOR, " ", "", T1, HASH))
                .hasMessage("Un signataire de l'approbation scellée n'a pas de nom.");
        assertThatThrownBy(() -> new SealedSignatory(AUTHOR, null, "", T1, HASH))
                .hasMessage("Un signataire de l'approbation scellée n'a pas de nom.");
        assertThatThrownBy(() -> new SealedSignatory(AUTHOR, "Claire", "", null, HASH))
                .hasMessage("Un signataire de l'approbation scellée n'a pas de date de signature.");
        SealedSignatory s = new SealedSignatory(null, "  Claire ", null, T1, HASH);
        assertThat(s.displayName()).isEqualTo("Claire");
        assertThat(s.function()).isEmpty();
    }

    @Test
    void the_source_prefix_is_the_signing_context() {
        assertThat(SealSource.PROCEDURE.prefix()).isEqualTo("procedure");
        assertThatCode(() -> approval().verify(TENANT, verifier())).doesNotThrowAnyException();
    }
}
