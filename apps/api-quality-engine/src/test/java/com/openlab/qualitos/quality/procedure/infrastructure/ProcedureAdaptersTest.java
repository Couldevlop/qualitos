package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.aigateway.AiCompletionResult;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.derogation.application.DirectoryUnavailableException;
import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.domain.SealSource;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.ims.domain.port.TenantStandardCodesProvider;
import com.openlab.qualitos.quality.procedure.application.DirectoryPort;
import com.openlab.qualitos.quality.procedure.application.GedPublicationPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les adaptateurs du module, chacun contre le service commun qu'il enveloppe. */
class ProcedureAdaptersTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final AiGatewayClient gateway = mock(AiGatewayClient.class);
    private final AiProcedureAdapter ai = new AiProcedureAdapter(gateway, new ObjectMapper());

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private void answers(String text) {
        when(gateway.complete(anyString(), anyString(), anyInt()))
                .thenReturn(new AiCompletionResult(text, "test", 10, 5));
    }

    // ---------- IA ----------

    @Test
    void a_draft_is_read_from_a_fenced_answer() {
        answers("Voici :\n```json\n{\"titre\":\"T\",\"objet\":[\"o\"],\"tortue\":{\"entrees\":[\"e\"]},"
                + "\"declencheur\":\"D\",\"etapes\":[{\"activite\":\"A\",\"responsable\":\"R\",\"type\":\"decision\","
                + "\"non\":\"2\",\"description\":\"d\"},{\"activite\":\"B\",\"non\":1.6},{\"activite\":\"C\","
                + "\"non\":\"x\"},{\"activite\":\"E\",\"non\":true}],\"risques\":[[\"r\",3,2,\"m\"]],"
                + "\"notes\":[\"n\",null],\"documents\":null}\n```");

        ProcedureAiPort.Draft d = ai.draft("sys", "user");

        verify(gateway).complete("sys", "user", AiProcedureAdapter.DRAFT_TOKENS);
        assertThat(d.titre()).isEqualTo("T");
        assertThat(d.objet()).containsExactly("o");
        assertThat(d.domaine()).isEmpty();
        assertThat(d.documents()).isEmpty();
        assertThat(d.tortue().entrees()).containsExactly("e");
        assertThat(d.tortue().sorties()).isEmpty();
        assertThat(d.etapes()).extracting(ProcedureAiPort.Step::non).containsExactly(2, 2, 0, 0);
        assertThat(d.etapes().get(1).responsable()).isEmpty();
        assertThat(d.risques()).containsExactly(List.of("r", "3", "2", "m"));
        assertThat(d.notes()).containsExactly("n", "");
    }

    @Test
    void a_draft_without_turtle_has_none() {
        answers("{\"titre\":\"T\",\"tortue\":null}");
        assertThat(ai.draft("s", "u").tortue()).isNull();
    }

    @Test
    void a_section_is_read_with_the_mockup_field_names() {
        answers("{\"titre\":\"S\",\"type\":\"steps\",\"decl\":\"Quand\",\"steps\":[{\"activite\":\"A\"}],"
                + "\"entrees\":[\"e\"]}");
        ProcedureAiPort.Section s = ai.section("s", "u");
        verify(gateway).complete("s", "u", AiProcedureAdapter.SECTION_TOKENS);
        assertThat(s.declencheur()).isEqualTo("Quand");
        assertThat(s.steps()).hasSize(1);
        assertThat(s.turtle().entrees()).containsExactly("e");

        answers("{\"declencheur\":\"Prioritaire\",\"decl\":\"Non\"}");
        assertThat(ai.section("s", "u").declencheur()).isEqualTo("Prioritaire");
    }

    @Test
    void a_wrongly_shaped_answer_is_refused_whole() {
        for (String bad : List.of("pas de json", "}{", "{oops}", "[1,2]", "{\"objet\":\"texte\"}",
                "{\"objet\":[{\"a\":1}]}", "{\"risques\":[\"ligne\"]}", "{\"etapes\":[\"x\"]}",
                "{\"tortue\":[\"x\"]}", "{\"titre\":{\"a\":1}}")) {
            answers(bad);
            assertThatThrownBy(() -> ai.draft("s", "u")).as(bad).isInstanceOf(ProcedureAiOutputException.class)
                    .hasMessage(AiProcedureAdapter.UNUSABLE);
        }
        assertThatThrownBy(() -> ai.parse(null)).isInstanceOf(ProcedureAiOutputException.class);
    }

    private static DocumentDto.VersionResponse version(UUID id, int number) {
        return new DocumentDto.VersionResponse(id, null, number, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, List.of());
    }

    private static DocumentDto.DocumentResponse document(UUID id, String code,
                                                         List<DocumentDto.VersionResponse> versions) {
        return new DocumentDto.DocumentResponse(id, TENANT, code, "T", null, DocumentType.PROCEDURE, null, USER,
                null, false, null, null, versions, null, null, null, null, null);
    }

    // ---------- GED ----------

    private static final GedPublicationPort.SealProof SEAL = new GedPublicationPort.SealProof(UUID.randomUUID(),
            "1.0", "a".repeat(64), "{}", "enveloppe", "tx-1", List.of(new GedPublicationPort.SignedBy(USER, "Claire",
            "Responsable qualité", Instant.parse("2026-12-10T09:00:00Z"), "a".repeat(64))));

    @Test
    void a_first_publication_creates_the_procedure_document_with_its_pdf() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        UUID doc = UUID.randomUUID();
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        when(documents.createDocument(any())).thenReturn(document(doc, "PR-QUA-001",
                List.of(version(v2, 2), version(v1, 1))));
        UUID process = UUID.randomUUID();
        byte[] pdf = "%PDF".getBytes(StandardCharsets.US_ASCII);

        SealedApprovalService sealed = mock(SealedApprovalService.class);

        GedPublicationPort.Published out = new GedPublicationAdapter(documents, files, sealed).publish(
                new GedPublicationPort.PublishRequest(null, "PR-QUA-001", "Titre", "Desc", USER, process, "texte",
                        "note", pdf, "f.pdf", SEAL));

        ArgumentCaptor<DocumentDto.CreateDocumentRequest> req =
                ArgumentCaptor.forClass(DocumentDto.CreateDocumentRequest.class);
        verify(documents).createDocument(req.capture());
        assertThat(req.getValue().type()).isEqualTo(DocumentType.PROCEDURE);
        assertThat(req.getValue().processId()).isEqualTo(process);
        assertThat(req.getValue().ownerId()).isEqualTo(USER);
        assertThat(req.getValue().initialContent()).isEqualTo("texte");
        // Le sceau est vérifié AVANT le dépôt, puis accepté sur la version déposée.
        InOrder order = inOrder(sealed, documents, files);
        ArgumentCaptor<SealedApproval> approval = ArgumentCaptor.forClass(SealedApproval.class);
        order.verify(sealed).verify(approval.capture());
        order.verify(documents).createDocument(any());
        order.verify(files).upload(doc, v2, GedPublicationAdapter.PDF, "f.pdf", pdf);
        order.verify(sealed).accept(eq(doc), eq(v2), same(approval.getValue()));
        assertThat(approval.getValue().source()).isEqualTo(SealSource.PROCEDURE);
        assertThat(approval.getValue().sourceId()).isEqualTo(SEAL.procedureId());
        assertThat(approval.getValue().sourceVersion()).isEqualTo("1.0");
        assertThat(approval.getValue().sealedHash()).isEqualTo(SEAL.sealedHash());
        assertThat(approval.getValue().sealedContent()).isEqualTo("{}");
        assertThat(approval.getValue().sealSignature()).isEqualTo("enveloppe");
        assertThat(approval.getValue().anchorTxRef()).isEqualTo("tx-1");
        assertThat(approval.getValue().signatories()).singleElement().satisfies(s -> {
            assertThat(s.accountId()).isEqualTo(USER);
            assertThat(s.displayName()).isEqualTo("Claire");
            assertThat(s.function()).isEqualTo("Responsable qualité");
        });
        assertThat(out).isEqualTo(new GedPublicationPort.Published(doc, "PR-QUA-001"));
    }

    @Test
    void an_unverifiable_seal_leaves_nothing_in_the_ged() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        SealedApprovalService sealed = mock(SealedApprovalService.class);
        doThrow(new SealedApprovalRefusedException("refus")).when(sealed).verify(any());
        GedPublicationAdapter adapter = new GedPublicationAdapter(documents, files, sealed);

        assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(null, "C", "T", "D", USER,
                UUID.randomUUID(), "t", "n", new byte[]{1}, "f.pdf", SEAL)))
                .isInstanceOf(SealedApprovalRefusedException.class);
        verifyNoInteractions(documents, files);
        verify(sealed, never()).accept(any(), any(), any());
    }

    @Test
    void a_missing_seal_or_signatory_list_maps_to_nothing_the_ged_can_accept() {
        assertThat(GedPublicationAdapter.approval(null)).isNull();
        assertThat(GedPublicationAdapter.approval(new GedPublicationPort.SealProof(UUID.randomUUID(), "1.0", "h",
                "{}", "s", "a", null)).signatories()).isEmpty();
    }

    @Test
    void a_created_document_without_version_is_an_error() {
        DocumentService documents = mock(DocumentService.class);
        when(documents.createDocument(any())).thenReturn(document(UUID.randomUUID(), "C", List.of()));
        GedPublicationAdapter adapter = new GedPublicationAdapter(documents, mock(DocumentFileService.class),
                mock(SealedApprovalService.class));
        assertThatThrownBy(() -> adapter.publish(new GedPublicationPort.PublishRequest(null, "C", "T", "D", USER,
                UUID.randomUUID(), "t", "n", new byte[0], "f.pdf", SEAL))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_later_publication_adds_a_version_to_the_same_document() {
        DocumentService documents = mock(DocumentService.class);
        DocumentFileService files = mock(DocumentFileService.class);
        UUID doc = UUID.randomUUID();
        UUID v = UUID.randomUUID();
        when(documents.createVersion(eq(doc), any())).thenReturn(version(v, 2));
        when(documents.findById(doc)).thenReturn(document(doc, "PR-QUA-001", List.of()));
        byte[] pdf = {1};

        SealedApprovalService sealed = mock(SealedApprovalService.class);

        GedPublicationPort.Published out = new GedPublicationAdapter(documents, files, sealed).publish(
                new GedPublicationPort.PublishRequest(doc, "PR-QUA-001", "T", "D", USER, UUID.randomUUID(), "texte",
                        "note", pdf, "f.pdf", SEAL));

        ArgumentCaptor<DocumentDto.CreateVersionRequest> req =
                ArgumentCaptor.forClass(DocumentDto.CreateVersionRequest.class);
        verify(documents).createVersion(eq(doc), req.capture());
        assertThat(req.getValue().content()).isEqualTo("texte");
        assertThat(req.getValue().changeNote()).isEqualTo("note");
        verify(files).upload(doc, v, GedPublicationAdapter.PDF, "f.pdf", pdf);
        verify(sealed).accept(eq(doc), eq(v), any(SealedApproval.class));
        assertThat(out.code()).isEqualTo("PR-QUA-001");
    }

    // ---------- contexte ----------

    @Test
    void the_tenant_comes_from_the_token_context() {
        ProcedureContextAdapters.Tenant tenant = new ProcedureContextAdapters.Tenant();
        assertThatThrownBy(tenant::requireTenantId).isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(TENANT.toString());
        assertThat(tenant.requireTenantId()).isEqualTo(TENANT);
    }

    @Test
    void the_actor_comes_from_the_token() {
        ProcedureContextAdapters.Actor actor = new ProcedureContextAdapters.Actor();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(USER.toString()).build(), List.of()));
        assertThat(actor.currentUserId()).isEqualTo(USER);
        assertThat(actor.currentUserName()).isEmpty();

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(USER.toString()).claim("name", "Claire")
                        .build(), List.of()));
        assertThat(actor.currentUserName()).isEqualTo("Claire");
    }

    @Test
    void the_audit_line_is_a_user_or_system_event_on_the_procedure() {
        AuditEventService events = mock(AuditEventService.class);
        ProcedureContextAdapters.Audit audit = new ProcedureContextAdapters.Audit(events);
        UUID id = UUID.randomUUID();

        audit.record(TENANT, USER, "procedure.signed", id, "résumé");
        audit.record(TENANT, null, "procedure.generated", id, "résumé");

        ArgumentCaptor<AuditEventDto.RecordEventRequest> req =
                ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events, org.mockito.Mockito.times(2)).recordForTenant(eq(TENANT), req.capture());
        assertThat(req.getAllValues().get(0).actorType()).isEqualTo(ActorType.USER);
        assertThat(req.getAllValues().get(0).resourceType()).isEqualTo("procedure");
        assertThat(req.getAllValues().get(0).resourceId()).isEqualTo(id);
        assertThat(req.getAllValues().get(1).actorType()).isEqualTo(ActorType.SYSTEM);
    }

    @Test
    void the_seal_signs_then_anchors_the_approved_fingerprint() {
        HybridSignatureService signer = mock(HybridSignatureService.class);
        BlockchainAnchorPort blockchain = mock(BlockchainAnchorPort.class);
        SignatureEnvelope envelope = new SignatureEnvelope(SignatureEnvelope.CURRENT_VERSION, "hybride-test",
                "cle-test", Instant.parse("2026-12-18T09:00:00Z"),
                List.of(new SignatureEnvelope.Part(SignatureAlgorithm.ED25519, new byte[]{1, 2, 3},
                        new byte[]{4, 5, 6})));
        String sha = "ab".repeat(32);
        UUID procedure = UUID.fromString("33333333-3333-3333-3333-333333333333");
        // Le format que la GED revérifie : contexte, client, procédure, version approuvée, empreinte.
        String message = "procedure:" + TENANT + ":" + procedure + ":1.0:" + sha;
        when(signer.sign("procedure", message.getBytes(StandardCharsets.UTF_8))).thenReturn(envelope);
        // La chaîne reçoit l'empreinte du contenu approuvé.
        when(blockchain.submitRoot(TENANT, sha)).thenReturn("tx-9");

        var seal = new ProcedureContextAdapters.Seal(signer, blockchain).seal(TENANT, procedure, "1.0", sha);

        assertThat(seal.signature()).isEqualTo(envelope.encode());
        assertThat(seal.anchorTxRef()).isEqualTo("tx-9");
        assertThat(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "1.0", sha)).isEqualTo(message);
    }

    @Test
    void the_seal_signs_for_real_under_the_procedure_suite() {
        // La vraie suite : un contexte absent du registre ferait lever la signature,
        // et l'approbation échouerait toujours (le double ci-dessus ne le voit pas).
        HybridSignatureService real = new HybridSignatureService(
                new com.openlab.qualitos.crypto.application.CryptoSuiteConfig(),
                List.<com.openlab.qualitos.crypto.domain.port.SignatureProvider>of(
                        new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(
                                SignatureAlgorithm.ED25519),
                        new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(
                                SignatureAlgorithm.ML_DSA_65)),
                new com.openlab.qualitos.crypto.infrastructure.InMemorySigningKeyProvider("platform-v1",
                        algo -> new com.openlab.qualitos.crypto.infrastructure.BouncyCastleSignatureProvider(algo)
                                .generateKeyPair()),
                java.time.Clock.systemUTC());
        BlockchainAnchorPort blockchain = mock(BlockchainAnchorPort.class);
        when(blockchain.submitRoot(eq(TENANT), anyString())).thenReturn("tx-1");
        UUID procedure = UUID.randomUUID();
        String sha = "cd".repeat(32);

        var seal = new ProcedureContextAdapters.Seal(real, blockchain).seal(TENANT, procedure, "2.0", sha);

        SignatureEnvelope envelope = SignatureEnvelope.decode(seal.signature());
        assertThat(envelope.parts()).hasSize(2);
        assertThat(real.verify(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "2.0", sha)
                .getBytes(StandardCharsets.UTF_8), envelope)).isTrue();
        assertThat(real.verify(ProcedureContextAdapters.Seal.signedMessage(TENANT, procedure, "1.0", sha)
                .getBytes(StandardCharsets.UTF_8), envelope)).isFalse();
    }

    @Test
    void the_directory_reads_name_and_email_and_says_when_it_is_down() {
        var core = mock(com.openlab.qualitos.quality.derogation.application.DirectoryPort.class);
        UUID known = UUID.randomUUID();
        UUID noMail = UUID.randomUUID();
        UUID down = UUID.randomUUID();
        when(core.displayNameOf(known)).thenReturn(Optional.of("Paul"));
        when(core.emailOf(known)).thenReturn(Optional.of("paul@acme.test"));
        when(core.displayNameOf(noMail)).thenReturn(Optional.of("Odile"));
        when(core.emailOf(noMail)).thenReturn(Optional.empty());
        when(core.displayNameOf(down)).thenThrow(new DirectoryUnavailableException("annuaire injoignable", null));
        ProcedureContextAdapters.Directory directory = new ProcedureContextAdapters.Directory(core);

        assertThat(directory.find(known)).contains(new DirectoryPort.Person("Paul", "paul@acme.test"));
        assertThat(directory.find(noMail)).contains(new DirectoryPort.Person("Odile", ""));
        assertThat(directory.find(UUID.randomUUID())).isEmpty();
        assertThatThrownBy(() -> directory.find(down)).isInstanceOf(ProcedureDirectoryUnavailableException.class);
    }

    @Test
    void screening_reads_one_verdict_per_fragment_and_refuses_a_malformed_answer() {
        ProcedureContextAdapters.Screening screening = new ProcedureContextAdapters.Screening(gateway);
        when(gateway.screenPrompts(List.of("a", "b"))).thenReturn(java.util.Map.of("results", List.of(
                java.util.Map.of("suspicious", false), java.util.Map.of("suspicious", true))));
        assertThat(screening.suspicious(List.of("a", "b"))).containsExactly(false, true);

        when(gateway.screenPrompts(List.of("c"))).thenReturn(java.util.Map.of("results", List.of()));
        assertThatThrownBy(() -> screening.suspicious(List.of("c"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("d"))).thenReturn(java.util.Map.of("results", "x"));
        assertThatThrownBy(() -> screening.suspicious(List.of("d"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("e"))).thenReturn(java.util.Map.of("results",
                List.of(java.util.Map.of("suspicious", "oui"))));
        assertThatThrownBy(() -> screening.suspicious(List.of("e"))).isInstanceOf(IllegalStateException.class);
        when(gateway.screenPrompts(List.of("f"))).thenReturn(java.util.Map.of("results", List.of("x")));
        assertThatThrownBy(() -> screening.suspicious(List.of("f"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_write_transaction_commits_the_work_or_rolls_it_back() {
        org.springframework.transaction.PlatformTransactionManager manager =
                mock(org.springframework.transaction.PlatformTransactionManager.class);
        org.springframework.transaction.TransactionStatus status =
                mock(org.springframework.transaction.TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        ProcedureContextAdapters.Transactions tx = new ProcedureContextAdapters.Transactions(manager);

        assertThat(tx.write(() -> "écrit")).isEqualTo("écrit");
        verify(manager).commit(status);

        assertThatThrownBy(() -> tx.write(() -> {
            throw new IllegalStateException("refus");
        })).isInstanceOf(IllegalStateException.class);
        verify(manager).rollback(status);
    }

    @Test
    void the_adopted_norms_are_sorted_and_distinct() {
        TenantStandardCodesProvider provider = mock(TenantStandardCodesProvider.class);
        when(provider.findAdoptedStandardCodes()).thenReturn(List.of("ISO_9001", "ISO_14001", "ISO_9001"));
        assertThat(new ProcedureContextAdapters.Norms(provider).adoptedStandardCodes())
                .containsExactly("ISO_14001", "ISO_9001");
    }
}
