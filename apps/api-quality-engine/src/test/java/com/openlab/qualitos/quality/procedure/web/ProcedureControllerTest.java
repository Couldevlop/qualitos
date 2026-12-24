package com.openlab.qualitos.quality.procedure.web;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.common.StepUpGuard;
import com.openlab.qualitos.quality.common.StepUpRequiredException;
import com.openlab.qualitos.quality.procedure.application.GenerationOutcome;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import com.openlab.qualitos.quality.procedure.application.ProcedureDto;
import com.openlab.qualitos.quality.procedure.application.ProcedureGenerationSaturatedException;
import com.openlab.qualitos.quality.procedure.application.ProcedureGenerationTenantBusyException;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationJobNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSamples;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSignatureForbiddenException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStaleContentException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import com.openlab.qualitos.quality.procedure.domain.SectionType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.NOW;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.PILOT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La surface HTTP : le partage des droits, le second facteur de la signature, la
 * forme JSON attendue par l'écran et le statut de chaque refus.
 */
@Tag("web")
@WebMvcTest(controllers = ProcedureController.class)
@Import(MethodSecurityTestConfig.class)
class ProcedureControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ProcedureService service;
    @MockitoBean RecordScope scope;
    @MockitoBean StepUpGuard stepUp;

    private static final UUID ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private static Procedure procedure() {
        return ProcedureSamples.inSignature(false);
    }

    // ---------- la forme rendue ----------

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void the_view_has_the_shape_the_screen_expects() throws Exception {
        when(scope.restrictTo(Permission.DOCUMENT_EDIT)).thenReturn(Optional.empty());
        when(service.get(ID, true)).thenReturn(procedure());

        mockMvc.perform(get("/api/v1/procedures/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PR-QUA-001"))
                .andExpect(jsonPath("$.status").value("SIGNATURE"))
                .andExpect(jsonPath("$.mode").value("AI"))
                .andExpect(jsonPath("$.contentHash").isString())
                .andExpect(jsonPath("$.lockVersion").value(0))
                .andExpect(jsonPath("$.criteria.redacteur.displayName").value("Claire Martin"))
                .andExpect(jsonPath("$.criteria.category.code").value("QUA"))
                .andExpect(jsonPath("$.criteria.type.code").value("SUPPORT"))
                .andExpect(jsonPath("$.criteria.detail.code").value("STANDARD"))
                .andExpect(jsonPath("$.criteria.referentials[0].code").value("ISO_9001"))
                .andExpect(jsonPath("$.sections[0].type").value("text"))
                .andExpect(jsonPath("$.sections[0].paras[0]").value("Décrire la maîtrise des écarts."))
                .andExpect(jsonPath("$.sections[0].items").doesNotExist())
                .andExpect(jsonPath("$.sections[0].steps").doesNotExist())
                .andExpect(jsonPath("$.sections[5].type").value("turtle"))
                .andExpect(jsonPath("$.sections[5].entrees[0]").value("Écart"))
                .andExpect(jsonPath("$.sections[6].type").value("steps"))
                .andExpect(jsonPath("$.sections[6].steps[1].type").value("decision"))
                .andExpect(jsonPath("$.sections[6].declencheur").value("Écart détecté"))
                .andExpect(jsonPath("$.sections[4].type").value("org"))
                .andExpect(jsonPath("$.signatories[0].function.label").value("Responsable qualité"))
                .andExpect(jsonPath("$.signatories[0].pilot").value(true))
                .andExpect(jsonPath("$.signatories[0].status").value("REQUESTED"))
                .andExpect(jsonPath("$.revisions[0].version").value("0.1"))
                .andExpect(jsonPath("$.journal[0].message").isString())
                .andExpect(jsonPath("$.sources[0].kind").value("WEB"))
                .andExpect(jsonPath("$.notes[0]").value("À confirmer"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void without_drafting_rights_the_scope_is_passed_to_the_service() throws Exception {
        when(scope.restrictTo(Permission.DOCUMENT_EDIT)).thenReturn(Optional.of(PILOT));
        when(service.list(false)).thenReturn(List.of(new ProcedureDto.Summary(ID, "PR-QUA-001", "T", "0.1",
                ProcedureStatus.BROUILLON, NOW)));

        mockMvc.perform(get("/api/v1/procedures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("PR-QUA-001"))
                .andExpect(jsonPath("$[0].status").value("BROUILLON"));
        verify(service).list(false);
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void the_options_are_readable_by_every_reader() throws Exception {
        when(service.options()).thenReturn(new ProcedureDto.Options(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(new ProcedureDto.DetailOption("STANDARD", "Standard", "8 à 10 étapes")),
                List.of()));
        mockMvc.perform(get("/api/v1/procedures/options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details[0].steps").value("8 à 10 étapes"));
    }

    // ---------- droits ----------

    @Test
    @WithMockUser(roles = "USER")
    void a_field_user_cannot_draft_edit_or_publish() throws Exception {
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/procedures/{id}/content", ID).with(csrf()).contentType(JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/procedures/{id}/validate", ID).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/procedures/{id}/signature-requests", ID).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/procedures/{id}/signatories", ID).with(csrf()).contentType(JSON)
                .content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/procedures/{id}/sections", ID).with(csrf()).contentType(JSON)
                .content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/procedures/{id}/sections/objet/ai-edit", ID).with(csrf()).contentType(JSON)
                .content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/procedures/{id}/publish", ID).with(csrf()).contentType(JSON)
                .content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/procedures/generations/{id}", ID)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "USER")
    void a_field_user_may_ask_for_a_change_within_scope() throws Exception {
        when(scope.restrictTo(Permission.DOCUMENT_EDIT)).thenReturn(Optional.of(PILOT));
        when(service.requestModification(ID, "Préciser", false)).thenReturn(procedure());
        mockMvc.perform(post("/api/v1/procedures/{id}/modification-request", ID).with(csrf()).contentType(JSON)
                        .content("{\"message\":\"Préciser\"}"))
                .andExpect(status().isOk());
    }

    // ---------- signature ----------

    @Test
    @WithMockUser(roles = "USER")
    void signing_requires_the_second_factor() throws Exception {
        UUID row = UUID.randomUUID();
        when(service.sign(eq(ID), eq(row), any())).thenReturn(procedure());

        mockMvc.perform(post("/api/v1/procedures/{id}/signatories/{s}/sign", ID, row).with(csrf())
                        .contentType(JSON)
                        .content("{\"typedName\":\"Paul Pilote\",\"certified\":true,\"contentHash\":\"abc\"}"))
                .andExpect(status().isOk());
        verify(stepUp).require(ProcedureController.SIGN_ACTION);
        ArgumentCaptor<ProcedureDto.SignCommand> c = ArgumentCaptor.forClass(ProcedureDto.SignCommand.class);
        verify(service).sign(eq(ID), eq(row), c.capture());
        assertThat(c.getValue()).isEqualTo(new ProcedureDto.SignCommand("Paul Pilote", true, "abc"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void without_the_second_factor_nothing_is_signed() throws Exception {
        doThrow(new StepUpRequiredException(ProcedureController.SIGN_ACTION)).when(stepUp).require(anyString());
        mockMvc.perform(post("/api/v1/procedures/{id}/signatories/{s}/sign", ID, UUID.randomUUID()).with(csrf())
                        .contentType(JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    // ---------- écritures du rédacteur ----------

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void a_generation_answers_201_with_the_command_of_the_screen() throws Exception {
        when(service.generate(any())).thenReturn(new GenerationOutcome.Drafted(procedure()));
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON)
                        .content("{\"organisation\":\"ACME\",\"redacteurAccountId\":\"" + PILOT + "\","
                                + "\"pilotFunction\":\"RESP_QUALITE\",\"category\":\"QUA\",\"subcategory\":\"QUA-1\","
                                + "\"type\":\"SUPPORT\",\"detail\":\"STANDARD\",\"sector\":\"TOUS\","
                                + "\"referentials\":[\"ISO_9001\"],\"context\":\"c\",\"mode\":\"LOCAL\",\"language\":\"en\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("PR-QUA-001"));
        ArgumentCaptor<ProcedureDto.GenerateCommand> c = ArgumentCaptor.forClass(ProcedureDto.GenerateCommand.class);
        verify(service).generate(c.capture());
        assertThat(c.getValue()).isEqualTo(new ProcedureDto.GenerateCommand("ACME", PILOT, "RESP_QUALITE", "QUA",
                "QUA-1", "SUPPORT", "STANDARD", "TOUS", List.of("ISO_9001"), "c", GenerationMode.LOCAL,
                "en"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void an_ai_generation_answers_202_with_the_job_to_follow() throws Exception {
        GenerationJob job = GenerationJob.start(ID, ProcedureSamples.TENANT, PILOT, NOW);
        when(service.generate(any())).thenReturn(new GenerationOutcome.Started(job));
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON)
                        .content("{\"category\":\"QUA\",\"subcategory\":\"QUA-1\",\"mode\":\"AI\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/v1/procedures/generations/" + ID))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.status").value("EN_COURS"))
                .andExpect(jsonPath("$.startedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.deadlineAt").value(NOW.plus(GenerationJob.MAX_DURATION).toString()))
                .andExpect(jsonPath("$.procedureId").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void the_state_of_a_job_is_read_by_its_identifier() throws Exception {
        UUID created = UUID.randomUUID();
        GenerationJob done = GenerationJob.start(ID, ProcedureSamples.TENANT, PILOT, NOW);
        done.succeed(created, NOW.plusSeconds(91));
        when(service.generation(ID)).thenReturn(done);
        mockMvc.perform(get("/api/v1/procedures/generations/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINEE"))
                .andExpect(jsonPath("$.procedureId").value(created.toString()))
                .andExpect(jsonPath("$.finishedAt").isString());

        GenerationJob failed = GenerationJob.start(ID, ProcedureSamples.TENANT, PILOT, NOW);
        failed.fail(new GenerationFailure("procedure-ai-output", 502, "Réponse non exploitable."), NOW);
        when(service.generation(ID)).thenReturn(failed);
        mockMvc.perform(get("/api/v1/procedures/generations/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ECHEC"))
                .andExpect(jsonPath("$.procedureId").doesNotExist())
                .andExpect(jsonPath("$.error.type").value("procedure-ai-output"))
                .andExpect(jsonPath("$.error.status").value(502))
                .andExpect(jsonPath("$.error.detail").value("Réponse non exploitable."));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void the_refusals_of_a_generation_have_their_status() throws Exception {
        doThrow(new GenerationAlreadyRunningException()).when(service).generate(any());
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/procedure-generation-running"));
        doThrow(new ProcedureGenerationSaturatedException()).when(service).generate(any());
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON).content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/procedure-generation-saturated"));
        doThrow(new ProcedureGenerationTenantBusyException()).when(service).generate(any());
        mockMvc.perform(post("/api/v1/procedures/generate").with(csrf()).contentType(JSON).content("{}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/procedure-generation-tenant-busy"));
        doThrow(new GenerationJobNotFoundException(ID)).when(service).generation(ID);
        mockMvc.perform(get("/api/v1/procedures/generations/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/procedure-generation-not-found"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void the_content_sent_by_the_screen_becomes_domain_sections() throws Exception {
        when(service.updateContent(eq(ID), any())).thenReturn(procedure());
        mockMvc.perform(put("/api/v1/procedures/{id}/content", ID).with(csrf()).contentType(JSON).content(
                        "{\"titre\":\"T\",\"organisation\":\"O\",\"code\":\"C\",\"dateApplication\":\"D\",\"motif\":\"m\","
                                + "\"lockVersion\":4,"
                                + "\"sections\":[{\"id\":\"objet\",\"titre\":\"Objet\",\"type\":\"text\",\"paras\":[\"p\"]},"
                                + "{\"id\":\"tortue\",\"titre\":\"Tortue\",\"type\":\"turtle\",\"entrees\":[\"e\"],"
                                + "\"sorties\":[],\"ressources\":[],\"methodes\":[],\"competences\":[]},"
                                + "{\"id\":\"etapes\",\"titre\":\"Étapes\",\"type\":\"steps\",\"declencheur\":\"D\","
                                + "\"steps\":[{\"activite\":\"A\",\"responsable\":\"R\",\"type\":\"decision\",\"non\":1,"
                                + "\"description\":\"d\",\"entree\":\"\",\"sortie\":\"\",\"enregistrement\":\"\"}]},"
                                + "{\"id\":\"hist\",\"titre\":\"Historique\",\"type\":\"hist\"}]}"))
                .andExpect(status().isOk());
        ArgumentCaptor<ProcedureDto.ContentCommand> c = ArgumentCaptor.forClass(ProcedureDto.ContentCommand.class);
        verify(service).updateContent(eq(ID), c.capture());
        List<ProcedureSection> s = c.getValue().sections();
        assertThat(s).extracting(ProcedureSection::type).containsExactly(SectionType.TEXT, SectionType.TURTLE,
                SectionType.STEPS, SectionType.HIST);
        assertThat(s.get(1).turtle().entrees()).containsExactly("e");
        assertThat(s.get(2).steps().get(0).non()).isEqualTo(1);
        assertThat(c.getValue().motif()).isEqualTo("m");
        assertThat(c.getValue().lockVersion()).isEqualTo(4L);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void a_content_without_the_version_read_is_refused() throws Exception {
        mockMvc.perform(put("/api/v1/procedures/{id}/content", ID).with(csrf()).contentType(JSON)
                        .content("{\"titre\":\"T\",\"sections\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Version de la procédure manquante : rechargez-la."));
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void a_content_without_sections_is_refused() throws Exception {
        mockMvc.perform(put("/api/v1/procedures/{id}/content", ID).with(csrf()).contentType(JSON)
                        .content("{\"titre\":\"T\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/procedure-invalid"));
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "QUALITY_DIRECTOR")
    void every_drafting_action_reaches_the_service() throws Exception {
        Procedure p = procedure();
        when(service.aiEditSection(ID, "objet", "Simplifie")).thenReturn(p);
        when(service.addSection(eq(ID), any())).thenReturn(p);
        when(service.validate(ID)).thenReturn(p);
        when(service.replaceSignatories(eq(ID), any())).thenReturn(p);
        when(service.requestSignatures(ID)).thenReturn(p);
        UUID process = UUID.randomUUID();
        when(service.publish(ID, process)).thenReturn(p);

        mockMvc.perform(post("/api/v1/procedures/{id}/sections/objet/ai-edit", ID).with(csrf()).contentType(JSON)
                .content("{\"instruction\":\"Simplifie\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/procedures/{id}/sections", ID).with(csrf()).contentType(JSON)
                .content("{\"optionCode\":\"GLOSSAIRE\",\"useAi\":true}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/procedures/{id}/validate", ID).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/procedures/{id}/signatories", ID).with(csrf()).contentType(JSON)
                .content("{\"signatories\":[{\"accountId\":\"" + PILOT + "\",\"required\":true},"
                        + "{\"functionCode\":\"AUTRE\",\"required\":false}]}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/procedures/{id}/signature-requests", ID).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/procedures/{id}/publish", ID).with(csrf()).contentType(JSON)
                .content("{\"processId\":\"" + process + "\"}")).andExpect(status().isOk());

        verify(service).addSection(ID, new ProcedureDto.AddSectionCommand("GLOSSAIRE", null, null, true));
        verify(service).replaceSignatories(ID, List.of(new ProcedureDto.SignatoryCommand(null, PILOT, null, true),
                new ProcedureDto.SignatoryCommand(null, null, "AUTRE", false)));
        verify(service).publish(ID, process);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void an_empty_signatory_list_reaches_the_service_as_empty() throws Exception {
        when(service.replaceSignatories(eq(ID), any())).thenThrow(new ProcedureValidationException("pilote"));
        mockMvc.perform(put("/api/v1/procedures/{id}/signatories", ID).with(csrf()).contentType(JSON)
                .content("{}")).andExpect(status().isBadRequest());
        verify(service).replaceSignatories(ID, List.of());
    }

    // ---------- export ----------

    @Test
    @WithMockUser(roles = "AUDITOR")
    void an_export_is_an_attachment_with_its_name_and_type() throws Exception {
        when(scope.restrictTo(Permission.DOCUMENT_EDIT)).thenReturn(Optional.of(PILOT));
        when(service.export(ID, "pdf", false)).thenReturn(new ProcedureDto.ExportFile(new byte[]{'%', 'P'},
                "pr-qua-001-maîtrise-v0.1-brouillon.pdf", "application/pdf"));
        mockMvc.perform(get("/api/v1/procedures/{id}/export", ID).param("format", "pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(content().bytes(new byte[]{'%', 'P'}));
    }

    // ---------- statuts des refus ----------

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void each_refusal_has_its_status() throws Exception {
        when(scope.restrictTo(Permission.DOCUMENT_EDIT)).thenReturn(Optional.empty());
        expect(new ProcedureNotFoundException(ID), 404, "procedure-not-found");
        expect(new ProcedureValidationException("x"), 400, "procedure-invalid");
        expect(new ProcedureStateException("x"), 409, "procedure-invalid-state");
        expect(new ProcedureStaleContentException("x"), 409, "procedure-stale-content");
        expect(new ProcedureSignatureForbiddenException("x"), 403, "procedure-signature-forbidden");
        expect(new ProcedureAiOutputException("x"), 502, "procedure-ai-output");
        expect(new ProcedureDirectoryUnavailableException("x", null), 503, "procedure-directory-unavailable");
    }

    private void expect(RuntimeException ex, int status, String type) throws Exception {
        when(service.get(eq(ID), anyBoolean())).thenThrow(ex);
        mockMvc.perform(get("/api/v1/procedures/{id}", ID))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/" + type));
    }

    /** Les gestes qui appellent l'IA ne tiennent pas de connexion pendant la réponse du modèle. */
    @Test
    void the_ai_gestures_open_no_transaction_around_the_model() throws Exception {
        for (String name : new String[] {"generate", "generation", "aiEdit", "addSection"}) {
            java.lang.reflect.Method m = java.util.Arrays.stream(ProcedureController.class.getMethods())
                    .filter(x -> x.getName().equals(name)).findFirst().orElseThrow();
            org.assertj.core.api.Assertions.assertThat(
                    m.isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class))
                    .as(name).isFalse();
        }
    }
}
