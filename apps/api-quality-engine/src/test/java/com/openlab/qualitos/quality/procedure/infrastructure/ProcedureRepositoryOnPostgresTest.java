package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.DocumentCatalogService;
import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentStateException;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.procedure.application.ProcedureSealPort;
import com.openlab.qualitos.quality.procedure.domain.ContentFingerprint;
import com.openlab.qualitos.quality.procedure.application.GedPublicationPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSamples;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import com.openlab.qualitos.quality.procedure.domain.SignatoryStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.CREATOR;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.NOW;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.PILOT;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La table {@code procedures} (V194) sur un VRAI PostgreSQL : aller-retour complet
 * de l'agrégat par le JSONB, isolement par client, verrou optimiste, code unique,
 * numérotation, et câblage du service dans le contexte.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class ProcedureRepositoryOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void surLeVraiServeur(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registre.add("spring.datasource.username", POSTGRES::getUsername);
        registre.add("spring.datasource.password", POSTGRES::getPassword);
        registre.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registre.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registre.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registre.add("spring.flyway.enabled", () -> "true");
        registre.add("spring.flyway.locations", () -> "classpath:db/migration");
        registre.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registre.add("spring.flyway.user", POSTGRES::getUsername);
        registre.add("spring.flyway.password", POSTGRES::getPassword);
        registre.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired
    private ProcedureJpaRepository jpa;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ProcedureService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocumentService documents;
    @Autowired
    private DocumentCatalogService catalog;
    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired
    private com.openlab.qualitos.crypto.application.HybridSignatureService signer;
    @Autowired
    private com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort blockchain;
    @Autowired
    private SealedApprovalService sealedApprovals;

    private ProcedureRepositoryAdapter repository() {
        return new ProcedureRepositoryAdapter(jpa, new ProcedureMapper(objectMapper));
    }

    private static Procedure draft(UUID tenant, String code) {
        return Procedure.draft(UUID.randomUUID(), tenant, code, "Maîtrise des non-conformités", GenerationMode.AI,
                ProcedureSamples.criteria(), ProcedureSamples.sections(), List.of("Note"),
                ProcedureSamples.draft().sources(), CREATOR, "Claire Martin", NOW, TODAY);
    }

    @Test
    void the_service_is_wired_in_the_context() {
        assertThat(service).isNotNull();
    }

    @Test
    void an_approved_procedure_comes_back_identical() {
        ProcedureRepositoryAdapter repo = repository();
        UUID tenant = UUID.randomUUID();
        Procedure p = draft(tenant, "PR-QUA-001");
        p.validate("Claire", NOW);
        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "paul@acme.test",
                null, true)), NOW);
        p.requestSignatures("Claire", NOW);
        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), NOW, TODAY);
        p.recordSeal("enveloppe", "tx-1");
        p.markPublished(UUID.randomUUID(), "PR-QUA-001", "Claire", NOW);

        Procedure saved = repo.save(p);
        Procedure back = repo.findById(tenant, p.id()).orElseThrow();

        assertThat(saved.lockVersion()).isZero();
        assertThat(back.status()).isEqualTo(ProcedureStatus.APPROUVE);
        assertThat(back.version()).isEqualTo("1.0");
        assertThat(back.sections()).isEqualTo(p.sections());
        assertThat(back.contentHash()).isEqualTo(p.contentHash());
        assertThat(back.criteria()).isEqualTo(p.criteria());
        assertThat(back.notes()).containsExactly("Note");
        assertThat(back.sources()).isEqualTo(p.sources());
        assertThat(back.revisions()).isEqualTo(p.revisions());
        assertThat(back.journal()).isEqualTo(p.journal());
        assertThat(back.signatories()).singleElement().satisfies(s -> {
            assertThat(s.status()).isEqualTo(SignatoryStatus.SIGNED);
            assertThat(s.signedAt()).isEqualTo(NOW);
            assertThat(s.hash()).isEqualTo(p.contentHash());
            assertThat(s.function().code()).isEqualTo("RESP_QUALITE");
        });
        assertThat(back.sealSignature()).isEqualTo("enveloppe");
        assertThat(back.anchorTxRef()).isEqualTo("tx-1");
        assertThat(back.sealedHash()).isEqualTo(p.contentHash());
        assertThat(back.gedDocumentCode()).isEqualTo("PR-QUA-001");
        assertThat(back.gedPublishedVersion()).isEqualTo("1.0");
        assertThat(back.createdBy()).isEqualTo(CREATOR);
        assertThat(back.mode()).isEqualTo(GenerationMode.AI);
    }

    /**
     * L'approbation s'enregistre, puis son sceau, dans la MÊME transaction : la seconde
     * écriture part de ce que la première a rendu et ne doit pas se heurter au verrou.
     */
    @Test
    void the_approval_then_its_seal_save_twice_in_one_transaction() {
        ProcedureRepositoryAdapter repo = repository();
        UUID tenant = UUID.randomUUID();
        Procedure p = draft(tenant, "PR-QUA-001");
        p.validate("Claire", NOW);
        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "paul@acme.test",
                null, true)), NOW);
        p.requestSignatures("Claire", NOW);
        Procedure stored = repo.save(p);
        stored.sign(stored.pilot().id(), PILOT, "Paul Pilote", true, stored.contentHash(), NOW, TODAY);

        Procedure sealed = new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .execute(status -> {
                    Procedure approved = repo.save(stored);
                    approved.recordSeal("enveloppe", "tx-1");
                    return repo.save(approved);
                });

        assertThat(sealed.lockVersion()).isEqualTo(stored.lockVersion() + 2);
        Procedure back = repo.findById(tenant, p.id()).orElseThrow();
        assertThat(back.status()).isEqualTo(ProcedureStatus.APPROUVE);
        assertThat(back.sealSignature()).isEqualTo("enveloppe");
        assertThat(back.lockVersion()).isEqualTo(sealed.lockVersion());
    }

    @Test
    void a_tenant_never_reads_another_tenant() {
        ProcedureRepositoryAdapter repo = repository();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Procedure p = repo.save(draft(a, "PR-QUA-001"));

        assertThat(repo.findById(b, p.id())).isEmpty();
        assertThat(repo.findListing(b)).isEmpty();
        assertThat(repo.findListingVisibleTo(b, CREATOR)).isEmpty();
        assertThat(repo.findListing(a)).singleElement().satisfies(l -> {
            assertThat(l.id()).isEqualTo(p.id());
            assertThat(l.code()).isEqualTo("PR-QUA-001");
            assertThat(l.titre()).isEqualTo("Maîtrise des non-conformités");
            assertThat(l.version()).isEqualTo("0.1");
            assertThat(l.status()).isEqualTo(ProcedureStatus.BROUILLON);
            assertThat(l.updatedAt()).isEqualTo(NOW);
        });
    }

    /**
     * La liste d'un compte sans droit de rédaction se filtre en base : ce qu'il a créé
     * et ce qu'il doit signer (inclusion JSONB), le plus récent d'abord ; rien d'autre.
     */
    @Test
    void the_listing_of_a_reader_is_filtered_in_the_database() {
        ProcedureRepositoryAdapter repo = repository();
        UUID tenant = UUID.randomUUID();
        Procedure mine = repo.save(draft(tenant, "PR-QUA-001"));
        Procedure toSign = draft(tenant, "PR-QUA-002");
        toSign.validate("Claire", NOW.plusSeconds(60));
        toSign.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "paul@acme.test",
                null, true)), NOW.plusSeconds(60));
        repo.save(toSign);
        Procedure other = Procedure.draft(UUID.randomUUID(), tenant, "PR-QUA-003", "Autre", GenerationMode.AI,
                ProcedureSamples.criteria(), ProcedureSamples.sections(), List.of(), List.of(), UUID.randomUUID(),
                "Odile", NOW, TODAY);
        repo.save(other);

        assertThat(repo.findListingVisibleTo(tenant, PILOT)).extracting(l -> l.code())
                .containsExactly("PR-QUA-002");
        assertThat(repo.findListingVisibleTo(tenant, CREATOR)).extracting(l -> l.code())
                .containsExactly("PR-QUA-002", "PR-QUA-001");
        assertThat(repo.findListingVisibleTo(tenant, UUID.randomUUID())).isEmpty();
        assertThat(repo.findListing(tenant)).hasSize(3);
        assertThat(mine.id()).isNotNull();
        assertThat(ProcedureRepositoryAdapter.signatoryProbe(PILOT))
                .isEqualTo("[{\"accountId\":\"" + PILOT + "\"}]");
    }

    @Test
    void a_stale_copy_is_refused() {
        ProcedureRepositoryAdapter repo = repository();
        UUID tenant = UUID.randomUUID();
        Procedure saved = repo.save(draft(tenant, "PR-QUA-001"));
        Procedure first = repo.findById(tenant, saved.id()).orElseThrow();
        Procedure second = repo.findById(tenant, saved.id()).orElseThrow();

        first.validate("x", NOW);
        Procedure updated = repo.save(first);
        assertThat(updated.lockVersion()).isEqualTo(1L);

        second.validate("y", NOW);
        assertThatThrownBy(() -> repo.save(second)).isInstanceOf(ProcedureStateException.class)
                .hasMessage(ProcedureRepositoryAdapter.CONFLICT);
    }

    @Test
    void a_code_is_unique_per_tenant_and_numbered_from_the_highest() {
        ProcedureRepositoryAdapter repo = repository();
        UUID tenant = UUID.randomUUID();
        assertThat(repo.nextSequence(tenant, "PR-QUA-")).isEqualTo(1);
        repo.save(draft(tenant, "PR-QUA-001"));
        repo.save(draft(tenant, "PR-QUA-012"));
        repo.save(draft(tenant, "PR-QUA-X"));
        repo.save(draft(tenant, "PR-ACH-030"));
        repo.save(draft(UUID.randomUUID(), "PR-QUA-099"));

        assertThat(repo.nextSequence(tenant, "PR-QUA-")).isEqualTo(13);
        assertThatThrownBy(() -> repo.save(draft(tenant, "PR-QUA-001")))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Le même code chez un autre client ne gêne personne.
        repo.save(draft(UUID.randomUUID(), "PR-QUA-001"));
    }

    /**
     * Le versement contre les VRAIS services de la GED (le dépôt du fichier, qui exige
     * le stockage objet, est simulé, comme l'entrée de l'approbation scellée, que
     * {@code SealedApprovalOnPostgresTest} exerce sur la base) : document de type
     * procédure sous le processus choisi, première version portant le texte, sceau
     * présenté sur cette version ; un second versement pendant que ce brouillon existe
     * est refusé par la GED.
     */
    @Test
    void the_publication_goes_through_the_real_ged_services() {
        UUID tenant = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        TenantContext.setTenantId(tenant.toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(user.toString()).build(), List.of()));
        try {
            UUID process = catalog.createProcess(new DocumentDto.ProcessRequest("Processus qualité", null)).id();
            DocumentFileService files = org.mockito.Mockito.mock(DocumentFileService.class);
            SealedApprovalService sealed = org.mockito.Mockito.mock(SealedApprovalService.class);
            GedPublicationAdapter adapter = new GedPublicationAdapter(documents, files, sealed);
            GedPublicationPort.SealProof seal = new GedPublicationPort.SealProof(UUID.randomUUID(), "1.0",
                    "a".repeat(64), "{}", "enveloppe", "tx-1", List.of());
            byte[] pdf = "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

            GedPublicationPort.Published out = adapter.publish(new GedPublicationPort.PublishRequest(null,
                    "PR-QUA-001", "t".repeat(255), "Procédure PR-QUA-001", PILOT, process, "Texte du document",
                    "Version 1.0 approuvée", pdf, "pr-qua-001.pdf", seal));

            DocumentDto.DocumentResponse doc = documents.findById(out.documentId());
            assertThat(out.code()).isEqualTo("PR-QUA-001");
            assertThat(doc.type()).isEqualTo(DocumentType.PROCEDURE);
            assertThat(doc.processId()).isEqualTo(process);
            assertThat(doc.ownerId()).isEqualTo(PILOT);
            assertThat(doc.versions()).singleElement().satisfies(v -> {
                assertThat(v.content()).isEqualTo("Texte du document");
                assertThat(v.status()).isEqualTo(VersionStatus.DRAFT);
                assertThat(v.authorId()).isEqualTo(user);
            });
            org.mockito.Mockito.verify(files).upload(out.documentId(), doc.versions().get(0).id(),
                    GedPublicationAdapter.PDF, "pr-qua-001.pdf", pdf);
            org.mockito.Mockito.verify(sealed).accept(org.mockito.ArgumentMatchers.eq(out.documentId()),
                    org.mockito.ArgumentMatchers.eq(doc.versions().get(0).id()), org.mockito.ArgumentMatchers.any());

            assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(out.documentId(),
                    "PR-QUA-001", "T", "D", PILOT, process, "Texte 2", "Version 2.0 approuvée", pdf, "f.pdf", seal)))
                    .isInstanceOf(DocumentStateException.class);
            assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(null, "PR-QUA-002", "T",
                    "D", PILOT, UUID.randomUUID(), "t", "n", pdf, "f.pdf", seal)))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    /**
     * La couture entre les deux modules, avec les VRAIS composants : le sceau produit par
     * l'adaptateur de « Nouveau processus » (signature hybride, ancrage) sur une procédure
     * réellement approuvée est reconnu par l'entrée de la GED. Toute dérive du message
     * signé (séparateur, version, client) ferait échouer ce banc.
     */
    @Test
    void the_seal_of_an_approved_procedure_is_accepted_by_the_ged_entry() {
        UUID tenant = UUID.randomUUID();
        Procedure p = draft(tenant, "PR-QUA-001");
        p.validate("Claire", NOW);
        p.replaceSignatories(List.of(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "paul@acme.test",
                null, true)), NOW);
        p.requestSignatures("Claire", NOW);
        p.sign(p.pilot().id(), PILOT, "Paul Pilote", true, p.contentHash(), NOW, TODAY);
        ProcedureSealPort.Seal seal = new ProcedureContextAdapters.Seal(signer, blockchain)
                .seal(tenant, p.id(), p.version(), p.contentHash());
        p.recordSeal(seal.signature(), seal.anchorTxRef());
        GedPublicationPort.SealProof proof = new GedPublicationPort.SealProof(p.id(), p.version(), p.sealedHash(),
                ContentFingerprint.canonical(p.titre(), p.sections()), p.sealSignature(), p.anchorTxRef(),
                p.signatories().stream().map(s -> new GedPublicationPort.SignedBy(s.accountId(), s.displayName(),
                        s.function().label(), s.signedAt(), s.hash())).toList());

        TenantContext.setTenantId(tenant.toString());
        try {
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sealedApprovals.verify(GedPublicationAdapter.approval(proof))).doesNotThrowAnyException();
            // Le même sceau présenté chez un autre client ne se vérifie pas.
            TenantContext.setTenantId(UUID.randomUUID().toString());
            assertThatThrownBy(() -> sealedApprovals.verify(GedPublicationAdapter.approval(proof)))
                    .isInstanceOf(SealedApprovalRefusedException.class);
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void the_status_and_mode_are_constrained_by_the_table() {
        Procedure p = repository().save(draft(UUID.randomUUID(), "PR-QUA-001"));
        assertThatThrownBy(() -> jdbc.update("update procedures set status = 'PUBLIE' where id = ?", p.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update procedures set mode = 'AUTRE' where id = ?", p.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
