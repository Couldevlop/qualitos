package com.openlab.qualitos.quality.nonconformity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Tag("web")
@WebMvcTest(controllers = NcController.class)
class NcControllerTest {

    /** « Ni le PFMEA, ni le plan de surveillance » : le corps exige par la cloture. */
    private static final String SANS_IMPACT_JSON =
            "{\"pfmeaImpacted\":false,\"controlPlanImpacted\":false}";

    @Autowired MockMvc mockMvc;
    @MockitoBean NcService service;
    /**
     * La creation enregistre du meme coup la recidive declaree : le controleur
     * depend donc du service de recidive, et ce banc doit le lui fournir.
     */
    @MockitoBean com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceService recurrence;
    ObjectMapper om;

    static final UUID NC = UUID.randomUUID();
    static final UUID TENANT = UUID.randomUUID();
    static final UUID REPORTER = UUID.randomUUID();
    static final UUID OWNER = UUID.randomUUID();

    @BeforeEach
    void setup() {
        om = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void list_returns200() throws Exception {
        when(service.findAll(any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp(NcStatus.OPEN))));
        mockMvc.perform(get("/api/v1/nc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(NC.toString()));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void list_withFilters() throws Exception {
        when(service.findAll(eq(List.of(NcStatus.OPEN)), eq(NcSeverity.MAJOR), eq(NcCategory.PRODUCT), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp(NcStatus.OPEN))));
        mockMvc.perform(get("/api/v1/nc")
                        .param("status", "OPEN").param("severity", "MAJOR").param("category", "PRODUCT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("OPEN"));
    }

    /**
     * « OUVERTES » N'EST PAS UN STATUT MAIS UN ENSEMBLE.
     *
     * <p>Un ecart qu'on instruit passe par UNDER_ANALYSIS, ACTION_DEFINED puis
     * RESOLVED sans avoir quitte le travail en cours. Le parametre se REPETE
     * pour les demander ensemble : un seul statut ne rendait que le premier des
     * quatre, et l'ecart sur lequel on venait de definir une action quittait la
     * liste des ouvertes au moment ou il commence a meriter un suivi.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void list_acceptsSeveralStatuses() throws Exception {
        List<NcStatus> ouverts = List.of(NcStatus.OPEN, NcStatus.UNDER_ANALYSIS,
                NcStatus.ACTION_DEFINED, NcStatus.RESOLVED);
        when(service.findAll(eq(ouverts), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp(NcStatus.ACTION_DEFINED))));

        mockMvc.perform(get("/api/v1/nc")
                        .param("status", "OPEN")
                        .param("status", "UNDER_ANALYSIS")
                        .param("status", "ACTION_DEFINED")
                        .param("status", "RESOLVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("ACTION_DEFINED"));
    }

    /**
     * LA RECHERCHE VA JUSQU'AU SERVEUR. L'ecran tamisait la page deja recue :
     * chercher une reference absente de la page affichee ne rendait rien, alors
     * que l'ecart existait. Une recherche qui depend de la page ou l'on se
     * trouve n'est pas une recherche.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void list_searchesOnTheServer() throws Exception {
        when(service.findAll(any(), any(), any(), any(), any(), any(), eq("NC-2026-004"),
                any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp(NcStatus.OPEN))));

        mockMvc.perform(get("/api/v1/nc").param("q", "NC-2026-004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(NC.toString()));
    }

    /** L'equipe nommee a l'ouverture : D1 du 8D, obligatoire a la creation. */
    static final java.util.List<NcDto.TeamMemberRef> EQUIPE =
            java.util.List.of(new NcDto.TeamMemberRef("kc-marie", "Marie Durand"));

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_returns201() throws Exception {
        when(service.create(any())).thenReturn(resp(NcStatus.OPEN));
        NcDto.CreateRequest req = new NcDto.CreateRequest(
                "t", "Bavure constatee au poste 20", NcCategory.PRODUCT, null, NcSeverity.MAJOR,
                Instant.now(), null, null, null, null, REPORTER, null, null, null, null, null, null, null, EQUIPE, null, null, null);
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("NC-2026-0001"));
    }

    // L'equipe est le D1 du 8D : un ecart dont personne ne repond ne se revoit
    // pas, et la discipline se retapait jusqu'ici dans le rapport.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_sansEquipe_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"description\":\"Bavure au poste 20\","
                                + "\"category\":\"PRODUCT\",\"severity\":\"MAJOR\"}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).create(any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_equipeVide_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"description\":\"Bavure au poste 20\","
                                + "\"category\":\"PRODUCT\",\"severity\":\"MAJOR\",\"teamMembers\":[]}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).create(any());
    }

    // Une personne nommee par un identifiant technique ou un nom vide ne nomme
    // personne : le rapport porterait une ligne muette.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_membreSansNom_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"description\":\"Bavure au poste 20\","
                                + "\"category\":\"PRODUCT\",\"severity\":\"MAJOR\","
                                + "\"teamMembers\":[{\"accountId\":\"kc-marie\",\"displayName\":\"  \"}]}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).create(any());
    }

    // Au-dela d'une dizaine, ce n'est plus une equipe de resolution mais une
    // liste de diffusion -- et une requete ne verse pas mille lignes filles.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_equipeTropNombreuse_returns400() throws Exception {
        StringBuilder membres = new StringBuilder();
        for (int i = 0; i <= NcDto.MAX_TEAM_MEMBERS; i++) {
            if (i > 0) {
                membres.append(',');
            }
            membres.append("{\"accountId\":\"kc-").append(i).append("\",\"displayName\":\"P")
                   .append(i).append("\"}");
        }
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"description\":\"Bavure au poste 20\","
                                + "\"category\":\"PRODUCT\",\"severity\":\"MAJOR\","
                                + "\"teamMembers\":[" + membres + "]}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).create(any());
    }

    // A la mise a jour, l'absence de la donnee veut dire « equipe inchangee » --
    // mais une liste FOURNIE ne peut pas etre vide.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_equipeVide_returns400() throws Exception {
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamMembers\":[]}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).update(any(), any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_equipeRemaniee_returns200() throws Exception {
        when(service.update(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamMembers\":[{\"accountId\":\"kc-ali\",\"displayName\":\"Ali Benali\"}]}"))
                .andExpect(status().isOk());
    }

    // La fiche rend l'equipe : sans cela, l'ecran ne saurait pas qui s'en occupe.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void get_renditLEquipe() throws Exception {
        when(service.findById(NC)).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(get("/api/v1/nc/{id}", NC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamMembers[0].displayName").value("Marie Durand"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_missingTitle_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"PRODUCT\",\"severity\":\"MAJOR\",\"detectedAt\":\"2026-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_missingDescription_returns400() throws Exception {
        // La regle vit dans l'API et pas seulement dans le formulaire : l'API
        // est publique (§13.1) et l'application mobile rejoue sa file hors-ligne
        // par ce meme chemin. Un titre seul ne rend pas l'ecart instruisible.
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"category\":\"PRODUCT\",\"severity\":\"MAJOR\","
                                + "\"detectedAt\":\"2026-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_blankDescription_returns400() throws Exception {
        // Une chaine d'espaces contournerait la regle en la respectant a la
        // lettre : elle est refusee comme une description absente.
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"description\":\"   \",\"category\":\"PRODUCT\","
                                + "\"severity\":\"MAJOR\",\"detectedAt\":\"2026-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_missingCategory_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"severity\":\"MAJOR\",\"detectedAt\":\"2026-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_missingDetectedAt_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"category\":\"PRODUCT\",\"severity\":\"MAJOR\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_latOutOfBounds_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"category\":\"PRODUCT\",\"severity\":\"MAJOR\","
                                + "\"detectedAt\":\"2026-01-01T00:00:00Z\",\"geoLat\":95.0}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_lngOutOfBounds_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"category\":\"PRODUCT\",\"severity\":\"MAJOR\","
                                + "\"detectedAt\":\"2026-01-01T00:00:00Z\",\"geoLng\":-200.0}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void get_found() throws Exception {
        when(service.findById(NC)).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(get("/api/v1/nc/{id}", NC)).andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void get_notFound_returns404() throws Exception {
        when(service.findById(NC)).thenThrow(new NcNotFoundException(NC));
        mockMvc.perform(get("/api/v1/nc/{id}", NC)).andExpect(status().isNotFound());
    }

    // On ne constate pas un fait a venir : la date du constat est bornee a
    // aujourd'hui. Sans cette borne, un ecart « detecte » l'an prochain
    // disparaissait de tous les comptages du mois en cours.
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_dateDeConstatDansLeFutur_returns400() throws Exception {
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"detectedAt\":\"2099-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).update(any(), any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_dateDeConstatCorrigee_returns200() throws Exception {
        when(service.update(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"detectedAt\":\"2026-11-16T09:00:00Z\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_success() throws Exception {
        when(service.update(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_blankDescription_returns400() throws Exception {
        // On ne peut pas EFFACER une description deja ecrite : ce serait
        // contourner apres coup l'obligation posee a la creation.
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_multilineDescription_accepted() throws Exception {
        // Un constat tient souvent sur plusieurs lignes : le motif doit couvrir
        // les sauts de ligne, sinon toute description redigee serait refusee.
        when(service.update(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Constat au poste 20.\\nImpact : lot bloque.\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_closed_returns409() throws Exception {
        when(service.update(eq(NC), any())).thenThrow(new NcStateException("closed"));
        mockMvc.perform(put("/api/v1/nc/{id}", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\"}"))
                .andExpect(status().isConflict());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void startAnalysis_success() throws Exception {
        when(service.startAnalysis(eq(NC), any())).thenReturn(resp(NcStatus.UNDER_ANALYSIS));
        mockMvc.perform(post("/api/v1/nc/{id}/start-analysis", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rootCause\":\"c\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_ANALYSIS"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void startAnalysis_noBody_ok() throws Exception {
        when(service.startAnalysis(eq(NC), any())).thenReturn(resp(NcStatus.UNDER_ANALYSIS));
        mockMvc.perform(post("/api/v1/nc/{id}/start-analysis", NC).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void startAnalysis_invalid_returns409() throws Exception {
        when(service.startAnalysis(eq(NC), any())).thenThrow(new NcStateException("nope"));
        mockMvc.perform(post("/api/v1/nc/{id}/start-analysis", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void defineAction_success() throws Exception {
        when(service.defineAction(NC)).thenReturn(resp(NcStatus.ACTION_DEFINED));
        mockMvc.perform(post("/api/v1/nc/{id}/define-action", NC).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTION_DEFINED"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void resolve_success() throws Exception {
        when(service.resolve(eq(NC), any())).thenReturn(resp(NcStatus.RESOLVED));
        mockMvc.perform(post("/api/v1/nc/{id}/resolve", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionNote\":\"corrigé\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    /**
     * SANS NOTE, et meme SANS CORPS : la resolution passe. Elle exigeait la
     * note, et l'ecran ouvrait donc une fenetre pour la reclamer avant chaque
     * passage -- alors que ce qui a resolu l'ecart est deja ecrit, et mieux :
     * les actions menees au D5 et au D7 du traitement 8D, les preuves de leur
     * efficacite au D6.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void resolve_sansNote_passe() throws Exception {
        when(service.resolve(eq(NC), any())).thenReturn(resp(NcStatus.RESOLVED));
        mockMvc.perform(post("/api/v1/nc/{id}/resolve", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void resolve_sansCorps_passe() throws Exception {
        when(service.resolve(eq(NC), any())).thenReturn(resp(NcStatus.RESOLVED));
        mockMvc.perform(post("/api/v1/nc/{id}/resolve", NC).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void close_success() throws Exception {
        when(service.close(NC, new NcDto.CloseRequest(false, false, null, null))).thenReturn(resp(NcStatus.CLOSED));
        mockMvc.perform(post("/api/v1/nc/{id}/close", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SANS_IMPACT_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    /**
     * La clôture n'est plus gardée par le point d'entrée : le droit se décide
     * dans le service, qui seul sait si l'appelant est le valideur DÉSIGNÉ sur
     * cet écart. Un appelant sans aucun droit atteint donc la méthode — et
     * repart avec le 403 que le service lève.
     *
     * <p>C'est l'invariant à surveiller : si ce banc se mettait à rendre 200,
     * le contrôle aurait disparu des deux côtés à la fois.
     */
    @Test @WithMockUser(roles = "USER")
    void close_sansDroit_rendLeRefusDuService() throws Exception {
        when(service.close(NC, new NcDto.CloseRequest(false, false, null, null))).thenThrow(
                new org.springframework.security.access.AccessDeniedException("Access denied"));
        mockMvc.perform(post("/api/v1/nc/{id}/close", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SANS_IMPACT_JSON))
                .andExpect(status().isForbidden());
    }

    /** Le second regard refusé : un 409 qui dit quoi faire, pas un 403 muet. */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void close_parLAuteurDeLaResolution_rend409() throws Exception {
        when(service.close(NC, new NcDto.CloseRequest(false, false, null, null))).thenThrow(new NcStateException(
                "A second pair of eyes is required: the person who resolved this"
                + " non-conformity cannot close it."));
        mockMvc.perform(post("/api/v1/nc/{id}/close", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SANS_IMPACT_JSON))
                .andExpect(status().isConflict());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void cancel_success() throws Exception {
        when(service.cancel(NC)).thenReturn(resp(NcStatus.CANCELLED));
        mockMvc.perform(post("/api/v1/nc/{id}/cancel", NC).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void escalate_success() throws Exception {
        when(service.escalateToCapa(eq(NC), any())).thenReturn(resp(NcStatus.UNDER_ANALYSIS));
        mockMvc.perform(post("/api/v1/nc/{id}/escalate-capa", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Reprendre le réglage\",\"type\":\"CORRECTIVE\",\"criticity\":\"HIGH\","
                                + "\"ownerId\":\"" + OWNER + "\",\"dueDate\":\"" + java.time.LocalDate.now().plusDays(5) + "\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void escalate_missingOwner_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/nc/{id}/escalate-capa", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"type\":\"CORRECTIVE\",\"criticity\":\"HIGH\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void escalate_alreadyDone_returns409() throws Exception {
        when(service.escalateToCapa(eq(NC), any())).thenThrow(new NcStateException("already escalated"));
        mockMvc.perform(post("/api/v1/nc/{id}/escalate-capa", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Reprendre le réglage\",\"type\":\"CORRECTIVE\",\"criticity\":\"HIGH\","
                                + "\"ownerId\":\"" + OWNER + "\",\"dueDate\":\"" + java.time.LocalDate.now().plusDays(5) + "\"}"))
                .andExpect(status().isConflict());
    }

    // --- conversion : le cycle ou le projet qui traitera l'ecart (3.6) ---

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void convertir_sansMethode_laisseLaGraviteDecider() throws Exception {
        when(service.convert(eq(NC), any())).thenReturn(resp(NcStatus.UNDER_ANALYSIS));

        mockMvc.perform(post("/api/v1/nc/{id}/convert", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pilotId\":\"" + OWNER + "\"}"))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<NcDto.ConvertRequest> cap =
                org.mockito.ArgumentCaptor.forClass(NcDto.ConvertRequest.class);
        verify(service).convert(eq(NC), cap.capture());
        assertThat(cap.getValue().method()).isNull();
        assertThat(cap.getValue().pilotId()).isEqualTo(OWNER);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void convertir_sansPilote_refuse() throws Exception {
        // Un cycle ou un projet dont personne ne repond ne se revoit jamais.
        mockMvc.perform(post("/api/v1/nc/{id}/convert", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"PDCA\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void convertir_deuxFois_renvoie409() throws Exception {
        when(service.convert(eq(NC), any()))
                .thenThrow(new NcStateException("already converted to PDCA cycle"));

        mockMvc.perform(post("/api/v1/nc/{id}/convert", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pilotId\":\"" + OWNER + "\"}"))
                // 409 comme les autres transitions refusees : c'est l'ETAT de la
                // ressource qui s'oppose, pas la forme de la requete.
                .andExpect(status().isConflict());
    }

    @Test @WithMockUser(roles = "USER")
    void convertir_parUnSimpleUtilisateur_refuse() throws Exception {
        // Meme porte que l'escalade : le geste engage des personnes et du temps.
        mockMvc.perform(post("/api/v1/nc/{id}/convert", NC).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pilotId\":\"" + OWNER + "\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_missingTenant_returns403() throws Exception {
        when(service.create(any())).thenThrow(new MissingTenantContextException());
        NcDto.CreateRequest req = new NcDto.CreateRequest(
                "t", "Bavure constatee au poste 20", NcCategory.PRODUCT, null, NcSeverity.MAJOR,
                Instant.now(), null, null, null, null, REPORTER, null, null, null, null, null, null, null, EQUIPE, null, null, null);
        mockMvc.perform(post("/api/v1/nc").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    // --- rejet d'une réclamation externe ---

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reject_passesTheReasonToTheService() throws Exception {
        when(service.reject(eq(NC), any())).thenReturn(resp(NcStatus.REJECTED));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/reject")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Hors périmètre contractuel.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reject_withoutReason_isRefusedAtTheBoundary() throws Exception {
        // Écarter une réclamation sans dire pourquoi est indéfendable devant le
        // client : la frontière refuse avant que le service ne soit touché.
        mockMvc.perform(post("/api/v1/nc/" + NC + "/reject")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).reject(any(), any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reject_onAnInternalFinding_rendersTheServiceRefusal() throws Exception {
        when(service.reject(eq(NC), any())).thenThrow(new NcStateException(
                "Only an EXTERNAL non-conformity can be rejected"));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/reject")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"non fondée\"}"))
                // 409 comme les autres transitions refusees du module : c'est l'ETAT
                // de la ressource qui s'oppose, pas la forme de la requete.
                .andExpect(status().isConflict());
    }

    // --- le renvoi en modification, par le second regard ---

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void sendBack_passesTheMessageToTheService() throws Exception {
        when(service.sendBack(eq(NC), any())).thenReturn(resp(NcStatus.ACTION_DEFINED));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/send-back")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"L action ne repond pas a la cause.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTION_DEFINED"));
    }

    /** Sans corps : le renvoi se fait sans phrase, et l ecran n en reclame pas. */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void sendBack_withoutABody_isAccepted() throws Exception {
        when(service.sendBack(eq(NC), any())).thenReturn(resp(NcStatus.ACTION_DEFINED));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/send-back").with(csrf()))
                .andExpect(status().isOk());

        verify(service).sendBack(eq(NC), any());
    }

    /**
     * LA PORTE EST CELLE DU SERVICE, pas celle de l intercepteur : le point d
     * entree n est pas annote, parce que la personne DESIGNEE sur cet ecart
     * porte le second regard sans detenir le role -- et l intercepteur tranche
     * avant de savoir quel ecart est vise. Un simple utilisateur n obtient rien
     * de plus pour autant : le service refuse.
     */
    @Test @WithMockUser(roles = "USER")
    void sendBack_laissePasserLIntercepteur_etLeServiceTranche() throws Exception {
        when(service.sendBack(eq(NC), any()))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("Access denied"));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/send-back").with(csrf()))
                .andExpect(status().isForbidden());
    }

    /** Un message plus long que la colonne est refuse AVANT d atteindre le service. */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void sendBack_withAnOverlongMessage_isRejected() throws Exception {
        mockMvc.perform(post("/api/v1/nc/" + NC + "/send-back")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "x".repeat(2001) + "\"}"))
                .andExpect(status().isBadRequest());

        verify(service, org.mockito.Mockito.never()).sendBack(eq(NC), any());
    }

    // --- la reprise d un ecart refermé ---

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reopen_passesTheReasonToTheService() throws Exception {
        when(service.reopen(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/reopen")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Le defaut est reapparu.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    /**
     * SANS motif, la reprise passe : rien n est obligatoire dans l ecran de
     * traitement. C est la difference avec le rejet, dont le motif est la phrase
     * que le client vient lire.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reopen_withoutReason_isAccepted() throws Exception {
        when(service.reopen(eq(NC), any())).thenReturn(resp(NcStatus.OPEN));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/reopen")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        verify(service).reopen(eq(NC), any());
    }

    /**
     * Rouvrir demande l autorite de CLORE, pas celle d instruire.
     *
     * <p>Defaire un acte demande au moins ce qui permettait de le poser : sans
     * cela, un utilisateur qui ne peut pas clore un ecart pourrait annuler la
     * cloture d un autre.
     */
    @Test @WithMockUser(roles = "USER")
    void reopen_withoutTheAuthorityToClose_isForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/nc/" + NC + "/reopen")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"recidive\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).reopen(any(), any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void reopen_onAnOngoingFinding_rendersTheServiceRefusal() throws Exception {
        when(service.reopen(eq(NC), any())).thenThrow(new NcStateException(
                "Only a RESOLVED, CLOSED, CANCELLED or REJECTED non-conformity can be reopened"));

        mockMvc.perform(post("/api/v1/nc/" + NC + "/reopen")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"recidive\"}"))
                .andExpect(status().isConflict());
    }

    // helper
    private NcDto.Response resp(NcStatus s) {
        return new NcDto.Response(
                NC, TENANT, "NC-2026-0001", "t", null,
                NcCategory.PRODUCT, null, NcSeverity.MAJOR, s, NcOrigin.INTERNAL, Instant.now(),
                null, null, null, null, REPORTER, "Ada Lovelace", null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, Instant.now(), Instant.now(), EQUIPE,
                java.util.List.of(), java.util.List.of(), null);
    }

    /**
     * Les tuiles surmontent une liste DÉJÀ filtrée : elles doivent compter le
     * même périmètre qu'elle. Un total toutes origines confondues au-dessus des
     * seules NC internes serait un chiffre juste au mauvais endroit — donc un
     * chiffre faux pour qui le lit.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void statistics_passesTheOriginOfTheScreen() throws Exception {
        UUID tenant = UUID.randomUUID();
        when(service.statistics(NcOrigin.INTERNAL)).thenReturn(
                new NcDto.NcStatistics(tenant, NcOrigin.INTERNAL, 12, 5, 2, 1, 3, 1, 0, 0));

        mockMvc.perform(get("/api/v1/nc/statistics").param("origin", "INTERNAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("INTERNAL"))
                .andExpect(jsonPath("$.total").value(12))
                .andExpect(jsonPath("$.open").value(5));

        verify(service).statistics(NcOrigin.INTERNAL);
    }

    /** Sans origine : l'entrée historique `/nc`, qui montre les deux. */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void statistics_withoutOrigin_countsBoth() throws Exception {
        when(service.statistics(null)).thenReturn(
                new NcDto.NcStatistics(UUID.randomUUID(), null, 20, 8, 3, 2, 4, 2, 1, 0));

        mockMvc.perform(get("/api/v1/nc/statistics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").doesNotExist())
                .andExpect(jsonPath("$.total").value(20))
                .andExpect(jsonPath("$.cancelled").value(1));

        verify(service).statistics(null);
    }

    /**
     * `/statistics` ne doit pas être pris pour un identifiant : le chemin
     * littéral l'emporte sur `/{id}`. Sans cela, l'appel partirait chercher une
     * non-conformité nommée « statistics » et rendrait 400.
     */
    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void statistics_isNotMistakenForAnId() throws Exception {
        when(service.statistics(null)).thenReturn(
                new NcDto.NcStatistics(UUID.randomUUID(), null, 0, 0, 0, 0, 0, 0, 0, 0));

        mockMvc.perform(get("/api/v1/nc/statistics")).andExpect(status().isOk());

        verify(service, never()).findById(any());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_recidiveCocheeSansDateDeFabrication_refuseEtNeCreeRien() throws Exception {
        String corps = """
                {"title":"Rayures sur capot","description":"Constat client sur la face avant",
                 "category":"PRODUCT","severity":"MINOR","detectedAt":"2026-12-02T09:00:00Z",
                 "teamMembers":[{"accountId":"%s","displayName":"Ahmed"}],
                 "previousNcIds":["%s"]}
                """.formatted(OWNER, UUID.randomUUID());

        mockMvc.perform(post("/api/v1/nc").contentType(MediaType.APPLICATION_JSON).content(corps)
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                // Le canal declare, le seul que l'ecran affiche : le refus nomme
                // le geste qui le leve (ADR 0148).
                .andExpect(jsonPath("$.userMessage").value("Date de fabrication manquante."))
                // La raison NOMME LE GESTE qui leve le refus (ADR 0148) : sans
                // cela, le declarant lit qu'on refuse sans lire quoi faire.
                .andExpect(jsonPath("$.reasons[0]").value(
                        org.hamcrest.Matchers.containsString("Indiquez quand le produit")));

        // RIEN N'EST CREE : la declaration se construit avant l'ecart, donc le
        // refus ne laisse pas de fiche derriere lui.
        verify(service, org.mockito.Mockito.never()).create(org.mockito.ArgumentMatchers.any());
        verify(recurrence, org.mockito.Mockito.never())
                .declare(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
