package com.openlab.qualitos.quality.docs.sealed.application;

import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRecord;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRepository;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedGedVersion;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.AUTHOR;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.CONTENT;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.HASH;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.OTHER;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.T2;
import static com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples.TENANT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le service avec des ports simulés : rien n'est écrit tant que le sceau ne se vérifie pas. */
class SealedApprovalServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

    private final FakeRepository repository = new FakeRepository();
    private final List<String> lifecycle = new ArrayList<>();
    private final List<String> audit = new ArrayList<>();
    private UUID tenant = TENANT;

    private final SealedApprovalService service = new SealedApprovalService(repository, SealedSamples.verifier(),
            (doc, version, by, at) -> lifecycle.add(doc + "/" + version + "/" + by + "/" + at),
            (t, actor, action, doc, summary, payload) -> audit.add(t + "|" + actor + "|" + action + "|" + doc
                    + "|" + summary + "|" + payload),
            () -> tenant, () -> AUTHOR, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void accept_keeps_the_proof_then_approves_and_publishes_and_audits() {
        SealedGedVersion v = SealedSamples.acceptable();
        repository.version = v;

        SealedApprovalView view = service.accept(v.documentId(), v.versionId(), SealedSamples.approval());

        assertThat(repository.saved).singleElement().satisfies(r -> {
            assertThat(r.acceptedBy()).isEqualTo(AUTHOR);
            assertThat(r.acceptedAt()).isEqualTo(NOW);
        });
        assertThat(lifecycle).containsExactly(v.documentId() + "/" + v.versionId() + "/" + OTHER + "/" + T2);
        assertThat(audit).singleElement().satisfies(line -> {
            assertThat(line).startsWith(TENANT + "|" + AUTHOR + "|" + SealedApprovalService.ACTION + "|"
                    + v.documentId());
            assertThat(line).contains("v2 approuvée et scellée dans Nouveau processus (procedure 1.0)");
            assertThat(line).contains("\"sealedHash\":\"" + HASH + "\"").contains("\"signatories\":2");
        });
        assertThat(view.versionId()).isEqualTo(v.versionId());
        assertThat(view.versionNumber()).isEqualTo(2);
        assertThat(view.source()).isEqualTo("procedure");
        assertThat(view.sourceId()).isEqualTo(SealedSamples.PROCEDURE);
        assertThat(view.sourceVersion()).isEqualTo("1.0");
        assertThat(view.sealedHash()).isEqualTo(HASH);
        assertThat(view.anchorTxRef()).isEqualTo("tx-42");
        assertThat(view.acceptedAt()).isEqualTo(NOW);
        assertThat(view.signatories()).extracting(SealedApprovalView.Signatory::displayName)
                .containsExactly("Claire Martin", "Paul Pilote");
    }

    @Test
    void a_refused_seal_writes_nothing() {
        repository.version = SealedSamples.acceptable();
        SealedApproval bad = SealedSamples.approval(HASH, CONTENT, "faux", "tx-42", SealedSamples.signatories(HASH));

        assertThatThrownBy(() -> service.accept(repository.version.documentId(), repository.version.versionId(), bad))
                .isInstanceOf(SealedApprovalRefusedException.class);
        assertThat(repository.saved).isEmpty();
        assertThat(lifecycle).isEmpty();
        assertThat(audit).isEmpty();
    }

    @Test
    void an_unknown_version_is_not_found() {
        assertThatThrownBy(() -> service.accept(UUID.randomUUID(), UUID.randomUUID(), SealedSamples.approval()))
                .isInstanceOf(SealedDocumentNotFoundException.class);
        assertThat(lifecycle).isEmpty();
    }

    @Test
    void verify_checks_the_seal_against_the_token_tenant_without_writing() {
        service.verify(SealedSamples.approval());
        assertThat(repository.saved).isEmpty();

        tenant = UUID.randomUUID();
        assertThatThrownBy(() -> service.verify(SealedSamples.approval()))
                .isInstanceOf(SealedApprovalRefusedException.class);
        assertThatThrownBy(() -> service.verify(null))
                .hasMessage("Aucune approbation scellée présentée.");
    }

    @Test
    void list_returns_the_proofs_of_a_tenant_document_and_404s_otherwise() {
        SealedGedVersion v = SealedSamples.acceptable();
        repository.version = v;
        repository.documentExists = true;
        service.accept(v.documentId(), v.versionId(), SealedSamples.approval());

        assertThat(service.list(v.documentId())).singleElement()
                .satisfies(view -> assertThat(view.sealedHash()).isEqualTo(HASH));

        repository.documentExists = false;
        assertThatThrownBy(() -> service.list(v.documentId())).isInstanceOf(SealedDocumentNotFoundException.class);
    }

    private static final class FakeRepository implements SealedApprovalRepository {
        SealedGedVersion version;
        boolean documentExists;
        final List<SealedApprovalRecord> saved = new ArrayList<>();

        @Override
        public Optional<SealedGedVersion> findVersion(UUID tenantId, UUID documentId, UUID versionId) {
            return version != null && version.documentId().equals(documentId)
                    && version.versionId().equals(versionId) && version.tenantId().equals(tenantId)
                    ? Optional.of(version) : Optional.empty();
        }

        @Override
        public boolean documentExists(UUID tenantId, UUID documentId) {
            return documentExists;
        }

        @Override
        public void save(SealedApprovalRecord record) {
            saved.add(record);
        }

        @Override
        public List<SealedApprovalRecord> findByDocument(UUID tenantId, UUID documentId) {
            return saved.stream().filter(r -> r.documentId().equals(documentId)).toList();
        }
    }
}
