package com.openlab.qualitos.quality.nonconformity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class NcDto {

    /**
     * Borne haute d'une équipe 8D.
     *
     * <p>Au-delà d'une dizaine de personnes, ce n'est plus une équipe de
     * résolution mais une liste de diffusion — et le D1 du rapport devient
     * illisible. La borne protège aussi l'écriture : une requête ne verse pas
     * mille lignes filles d'un coup.
     */
    public static final int MAX_TEAM_MEMBERS = 12;

    private NcDto() {}

    /**
     * Une personne de l'équipe qui prend l'écart en charge (D1 du 8D).
     *
     * <p>Une PERSONNE, choisie dans l'annuaire : l'identifiant de compte (le
     * {@code sub} du jeton) et le nom tel qu'il s'affichait. Jamais un
     * identifiant technique saisi à la main, jamais un nom libre — un 8D qui
     * nomme « JD » ou un UUID ne nomme personne.
     *
     * <p>Le nom est figé à la saisie : un rapport relu trois ans plus tard porte
     * les noms de l'époque, pas ceux d'un annuaire qui a bougé.
     */
    public record TeamMemberRef(
            @NotBlank @Size(max = 255) String accountId,
            @NotBlank @Size(max = 255) String displayName
    ) {}

    public record CreateRequest(
            @NotBlank @Size(max = 255) String title,
            /**
             * Obligatoire. Un titre seul (« Défaut peinture ») ne dit ni ce qui a
             * été constaté, ni où, ni ce que ça a produit : six mois plus tard,
             * personne ne peut plus instruire l'écart, et l'analyse de cause
             * racine part de rien.
             *
             * <p>Exigée ICI et pas seulement dans le formulaire : l'API est
             * publique (§13.1) et l'application mobile rejoue sa file hors-ligne
             * par le même chemin. Une règle qui ne vit que dans un écran n'est
             * pas une règle.
             */
            @NotBlank String description,
            @NotNull NcCategory category,
            /**
             * La nature fine de l'écart, sous sa catégorie : le code d'une entrée
             * du catalogue du client. Facultative — un écart se saisit d'abord et
             * se classe finement ensuite. Un code inconnu, ou rattaché à une autre
             * catégorie, est refusé (400).
             */
            @Size(max = 30) String subcategoryCode,
            @NotNull NcSeverity severity,
            @NotNull Instant detectedAt,
            @Size(max = 255) String zone,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double geoLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double geoLng,
            String photoUrls,
            UUID reporterId,
            /** Interne par défaut : voir {@link NcOrigin#orDefault}. */
            NcOrigin origin,
            UUID productId,
            /**
             * Le client qui réclame, par le nom qu'il s'est donné. Facultatif :
             * un constat interne n'a pas de client.
             */
            @Size(max = 255) String customerName,
            /** Le lot incriminé, tel qu'il est marqué sur la pièce. Facultatif. */
            @Size(max = 100) String batchNumber,
            /**
             * La personne DÉSIGNÉE pour le second regard sur la clôture.
             *
             * <p>Facultative, et choisie dans l'annuaire — jamais un texte
             * libre. Sans elle, clore revient aux rôles de pilotage, ce qui
             * suffit à une organisation qui en compte plusieurs. La désigner
             * confie ce regard à quelqu'un qui n'a pas le rôle : un chef
             * d'atelier, un pilote de processus, un confrère d'un autre service.
             */
            UUID validatorId,
            /** Son nom, copié pour que la fiche reste lisible dans dix ans. */
            @Size(max = 255) String validatorName,
            UUID fmeaItemId,
            /**
             * L'équipe qui prend l'écart en charge. <b>Obligatoire</b> : c'est la
             * première discipline du 8D (D1), et elle se retapait à la main dans
             * le rapport alors que la fiche sait depuis le premier jour qui s'en
             * occupe. Une discipline qu'on ressaisit est une discipline qu'on
             * oublie.
             *
             * <p>Exigée ICI et pas seulement dans le formulaire : l'API est
             * publique (§13.1) et la file hors-ligne du mobile rejoue par le même
             * chemin. L'ordre de saisie est conservé — le premier nommé pilote.
             */
            @NotEmpty(message = "teamMembers must not be empty")
            @Size(max = MAX_TEAM_MEMBERS)
            List<@Valid TeamMemberRef> teamMembers,
            /**
             * Les écarts antérieurs que celui qui saisit RECONNAÎT comme le même
             * problème, parmi ceux de même catégorie, même nature et même produit
             * que l'écran lui a présentés.
             *
             * <p>Une déclaration, pas une déduction : deux écarts peuvent
             * partager leur classement sans être le même défaut. Elle décide
             * ensuite de la mesure d'efficacité des actions prises, d'où le
             * garde-fou qui l'accompagne.
             */
            List<UUID> recurrenceOfNcIds,
            /**
             * Le jour de fabrication du produit mis en cause.
             *
             * <p><b>Exigé dès qu'un écart antérieur est reconnu</b> : c'est lui
             * qui dit si la récidive est née AVANT ou APRÈS la clôture de la CAPA
             * censée l'avoir traitée — et de ce partage dépend le verdict
             * d'efficacité. Sans lui, une récidive déclarée ne mesure rien.
             */
            LocalDate manufacturedOn
    ) {}

    public record UpdateRequest(
            @Size(max = 255) String title,
            /**
             * « Non blanche SI fournie » : la mise à jour est PARTIELLE — un champ
             * absent vaut « inchangé » (voir {@code NcService.update}). Un
             * {@code @NotBlank} rejetterait donc toute modification qui ne
             * renvoie pas la description, c'est-à-dire presque toutes.
             *
             * <p>{@code @Pattern} laisse passer {@code null} par contrat Jakarta,
             * et refuse la chaîne vide ou blanche : on ne peut pas EFFACER une
             * description déjà écrite, ce qui reviendrait à contourner
             * l'obligation posée à la création. {@code (?s)} pour que le point
             * couvre les sauts de ligne d'un constat sur plusieurs lignes.
             */
            @Pattern(regexp = "(?s).*\\S.*",
                     message = "description must not be blank when provided")
            String description,
            NcCategory category,
            /**
             * Absent = inchangé, comme tout le reste de cette requête partielle.
             * La chaîne vide EFFACE le classement fin : reclasser un écart dont on
             * a compris qu'il relevait d'autre chose doit être possible.
             */
            @Size(max = 30) String subcategoryCode,
            NcSeverity severity,
            /**
             * Quand le fait a eu lieu : détecté en interne, reçu du client
             * dehors. Il se saisit à la déclaration, et il se CORRIGE ici.
             *
             * <p>Une réclamation reçue lundi et enregistrée jeudi portait jeudi,
             * sans recours : c'est pourtant cette date qui fait courir le délai
             * de réponse qu'on doit au client, et qui range l'écart dans le bon
             * mois des indicateurs.
             *
             * <p>{@code @PastOrPresent} : on ne constate pas un fait à venir.
             * Absent = inchangé, comme tout le reste de cette requête partielle
             * -- et la date, elle, ne s'efface pas : l'entité la veut toujours.
             */
            @PastOrPresent(message = "detectedAt must not be in the future")
            Instant detectedAt,
            @Size(max = 255) String zone,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double geoLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double geoLng,
            String photoUrls,
            NcOrigin origin,
            UUID productId,
            /**
             * Absent = inchangé, comme tout le reste de cette requête partielle.
             * La chaîne VIDE efface le nom : une réclamation réattribuée, ou
             * saisie au mauvais client, doit pouvoir perdre celui qu'on lui avait
             * mis.
             */
            @Size(max = 255) String customerName,
            /** Même règle que {@link #customerName} : vide efface, absent n'y touche pas. */
            @Size(max = 100) String batchNumber,
            /**
             * Le valideur désigné, modifiable tant que l'écart n'est pas clos.
             * Absent = inchangé ; l'identifiant nul le retire.
             */
            UUID validatorId,
            @Size(max = 255) String validatorName,
            UUID fmeaItemId,
            /**
             * L'équipe, remplacée en entier quand elle est fournie. Absente =
             * inchangée, comme tout le reste de cette requête partielle ; une
             * liste VIDE est refusée, sans quoi on contournerait l'obligation
             * posée à la création en vidant l'équipe juste après.
             */
            // `@Size(min = 1)` et non `@NotEmpty` : l'absence de la donnée veut
            // dire « équipe inchangée », et `@NotEmpty` refuserait toute mise à
            // jour qui ne parle pas de l'équipe. Une liste FOURNIE, en revanche,
            // ne peut pas être vide — on ne retire pas la dernière personne.
            @Size(min = 1, max = MAX_TEAM_MEMBERS,
                  message = "teamMembers must not be empty when provided")
            List<@Valid TeamMemberRef> teamMembers,
            /**
             * Le commentaire libre de l'analyse des causes (D4).
             *
             * <p>Même règle que {@link #customerName} : absent n'y touche pas, la
             * chaîne VIDE efface — on doit pouvoir retirer une note écrite par
             * erreur sans avoir à la remplacer par un espace.
             *
             * <p>Borné à 4 000 caractères : c'est une note d'analyse, pas une
             * pièce jointe. La colonne est en TEXT pour ne rien tronquer de ce
             * qui est déjà écrit.
             */
            @Size(max = 4000) String causeAnalysisComment,
            /**
             * Le jour de fabrication du lot incriminé.
             *
             * <p>UNE DATE DE CALENDRIER, et non un instant : une pièce est
             * fabriquée un jour, et ce jour ne doit pas dépendre du fuseau de qui
             * le lit.
             *
             * <p>EN FIN DE RECORD parce qu'elle y est arrivée en dernier : une
             * composante glissée au milieu décale toute construction positionnelle,
             * et déplace les champs déjà publiés dans le JSON que lisent les
             * consommateurs de l'API.
             *
             * <p>Elle n'entre PAS dans le rapport 8D : voir
             * {@code EightDSnapshotAssembler#probleme}, où le D2 est tenu à sept
             * faits. Elle se lit sur la fiche de l'écart, qui n'est pas le rapport.
             *
             * <p>ABSENTE = INCHANGÉE, comme tout le reste de cette requête
             * partielle. Pour l'EFFACER, voir {@link #clearManufacturedOn} :
             * une date n'a pas de forme vide à laquelle se ramener, et `null`
             * ne se distingue pas d'une composante omise dans un record.
             */
            LocalDate manufacturedOn,
            /**
             * EFFACE le jour de fabrication.
             *
             * <p>Une date posée par erreur — un mois de travers, le lot d'à
             * côté — ne pouvait que se remplacer par une autre date, jamais se
             * retirer : la fiche portait alors une date de fabrication fausse,
             * et c'est sur elle qu'on borne un tri ou un rappel. Mieux vaut une
             * case vide qu'un jour inventé.
             *
             * <p>Un drapeau séparé, et non `manufacturedOn: null` : dans un
             * record, une composante absente et une composante nulle arrivent
             * toutes deux à `null`, et « je n'y touche pas » se confondrait
             * avec « retire-la ». Vrai, il l'emporte sur la date fournie.
             */
            Boolean clearManufacturedOn
    ) {

        /**
         * Sans demande d'effacement : la forme qu'avait la requête avant que le
         * jour de fabrication puisse se retirer. Elle laisse la date telle
         * qu'elle est quand aucune n'est fournie.
         */
        public UpdateRequest(
                String title, String description, NcCategory category, String subcategoryCode,
                NcSeverity severity, Instant detectedAt, String zone, Double geoLat, Double geoLng,
                String photoUrls, NcOrigin origin, UUID productId, String customerName,
                String batchNumber, UUID validatorId, String validatorName, UUID fmeaItemId,
                List<TeamMemberRef> teamMembers, String causeAnalysisComment,
                LocalDate manufacturedOn) {
            this(title, description, category, subcategoryCode, severity, detectedAt, zone, geoLat,
                    geoLng, photoUrls, origin, productId, customerName, batchNumber, validatorId,
                    validatorName, fmeaItemId, teamMembers, causeAnalysisComment, manufacturedOn,
                    null);
        }
    }

    /** Démarrage de l'analyse : la cause racine est optionnelle à ce stade. */
    public record StartAnalysisRequest(
            String rootCause
    ) {}

    /**
     * Clôture de la résolution.
     *
     * <p>La note est FACULTATIVE, et le corps de la requête peut manquer tout
     * entier. Elle était exigée, et l'écran ouvrait donc une fenêtre pour la
     * réclamer avant chaque résolution — alors que ce qui a résolu l'écart est
     * déjà écrit, et mieux : les actions menées figurent au D5 et au D7 du
     * traitement 8D, et les preuves de leur efficacité au D6. La note ne faisait
     * que redire tout cela en texte libre, en travers du geste.
     *
     * <p>Elle reste au modèle et paraît au D2 du rapport quand elle existe :
     * les écarts résolus avant ce jour gardent la leur.
     */
    public record ResolveRequest(
            String resolutionNote
    ) {}

    /**
     * LA CLÔTURE DÉFINITIVE, ET CE QU'ELLE TRANCHE DE L'ANALYSE DE RISQUE.
     *
     * <p>Deux questions, et il faut y répondre : l'écart a-t-il impacté le
     * PFMEA du produit, et son plan de surveillance ? Un écart traité enseigne
     * quelque chose sur l'analyse des risques — un mode de défaillance qu'elle
     * n'avait pas prévu, un contrôle qu'elle ne portait pas — et l'IATF 16949
     * en fait une exigence : toute non-conformité se répercute sur la PFMEA et
     * le plan de surveillance.
     *
     * <p>{@code @NotNull} et non un booléen primitif : un {@code boolean}
     * absent du corps vaudrait {@code false} en silence, et l'écart se
     * refermerait sur une décision que personne n'a prise. La réponse est
     * exigée ; une fois donnée, elle est datée et imputable — c'est elle que
     * l'auditeur vient lire, y compris quand elle est « non ».
     *
     * <p>À chaque « oui » répond une SECONDE question — le document a-t-il été
     * mis à jour ? — et c'est elle qui retient la clôture. Déclarer l'impact
     * n'engageait rien : l'écart se refermait sur un PFMEA qui n'avait pas
     * bougé. Elle n'est pas exigée quand l'impact est « non » : une question
     * qu'on ne pose pas n'a pas de réponse à donner, et {@code null} se lit
     * « non posée ».
     */
    public record CloseRequest(
            @NotNull(message = "pfmeaImpacted is required") Boolean pfmeaImpacted,
            @NotNull(message = "controlPlanImpacted is required") Boolean controlPlanImpacted,
            Boolean pfmeaUpdated,
            Boolean controlPlanUpdated
    ) {}

    /**
     * Escalade vers une CAPA. La NC ne porte pas toujours de responsable ;
     * la CAPA exige un owner (cf. CapaCase.ownerId NOT NULL) → fourni ici.
     */
    /**
     * Le rejet d'une réclamation externe.
     *
     * <p>Le motif est obligatoire : écarter une réclamation sans dire pourquoi est
     * indéfendable devant le client comme devant l'auditeur.
     */
    public record RejectRequest(
            @NotBlank @Size(max = 2000) String reason) {}

    /**
     * La reprise d'un écart refermé, et pourquoi — si on veut le dire.
     *
     * <p>Le motif est FACULTATIF. Il a son prix : sans lui, la fiche montre un
     * retour en arrière que personne ne sait expliquer six mois plus tard. Mais
     * l'exiger bloquerait le geste même, et un écart qui revient doit pouvoir
     * être repris tout de suite -- on écrira pourquoi ensuite. L'écran invite à
     * le renseigner, il ne le réclame pas.
     */
    public record ReopenRequest(
            @Size(max = 2000) String reason) {}

    /**
     * Le RENVOI EN MODIFICATION, par le second regard.
     *
     * <p>Message facultatif : exiger une justification découragerait le renvoi
     * lui-même, et un renvoi sans phrase vaut mieux qu'une clôture de
     * complaisance. Même borne que les autres motifs de la fiche.
     */
    public record SendBackRequest(
            @Size(max = 2000) String message) {}

    /**
     * Ouvrir, depuis cet écart, le cycle ou le projet qui le traitera (§3.6).
     *
     * <p>{@code method} peut rester nulle : la gravité donne alors la méthode
     * ({@link NcMethod#fromSeverity}), ce qui est le cas courant. La renseigner
     * est un choix explicite de la personne qui tient le dossier — un écart
     * mineur sur un procédé déjà sous carte de contrôle peut mériter un DMAIC.
     *
     * <p>{@code pilotId} n'est pas facultatif, et c'est le point dur : un cycle
     * ou un projet sans personne qui en répond ne se revoit jamais. L'écran le
     * choisit dans l'annuaire, jamais en texte libre.
     *
     * @param method   la méthode voulue, ou {@code null} pour celle de la gravité
     * @param pilotId  le compte qui mène le cycle (propriétaire) ou le projet (black belt)
     * @param dueDate  l'échéance visée ; ignorée pour un cycle PDCA, qui n'en porte pas
     */
    public record ConvertRequest(
            NcMethod method,
            @NotNull(message = "Pilot is required") UUID pilotId,
            LocalDate dueDate
    ) {}

    public record Response(
            UUID id,
            UUID tenantId,
            String reference,
            String title,
            String description,
            NcCategory category,
            /** Le code de la nature fine ; l'écran le traduit par le catalogue. */
            String subcategoryCode,
            NcSeverity severity,
            NcStatus status,
            NcOrigin origin,
            Instant detectedAt,
            String zone,
            Double geoLat,
            Double geoLng,
            String photoUrls,
            UUID reporterId,
            /** Nom du signalant, figé à la création (dérivé du JWT, jamais du body). */
            String reporterName,
            UUID productId,
            /** Le client qui réclame ; nul sur un constat interne. */
            String customerName,
            /** Le lot incriminé ; nul quand l'écart ne porte pas sur un lot. */
            String batchNumber,
            UUID fmeaItemId,
            UUID capaCaseId,
            /** Le cycle PDCA ouvert depuis cet écart, s'il l'a été (§3.6). */
            UUID pdcaCycleId,
            /** Le projet DMAIC ouvert depuis cet écart, s'il l'a été (§3.6). */
            UUID dmaicProjectId,
            String rootCause,
            String resolutionNote,
            Instant resolvedAt,
            Instant closedAt,
            /** Pourquoi la réclamation a été écartée — ce que le client vient lire. */
            String rejectionReason,
            Instant rejectedAt,
            /**
             * Quand l'écart a été REPRIS après avoir été refermé, s'il l'a été.
             *
             * <p>Ce qui l'avait refermé reste renseigné à côté : le bandeau de la
             * fiche montre le fait le plus récent, et l'historique ne perd rien.
             */
            Instant reopenedAt,
            /** Pourquoi il a été repris : récidive, relance du client, refus à tort. */
            String reopenReason,
            /**
             * Quand le SECOND REGARD a renvoyé le traitement au pilote, s'il
             * l'a fait — et par qui.
             *
             * <p>Ce n'est pas une reprise : l'écart n'avait pas été clos, son
             * analyse reste valable, et seul le traitement revient en chantier.
             * Le fait reste inscrit après la clôture qui a fini par venir :
             * c'est la trace de ce que le second regard a attrapé.
             */
            Instant sentBackAt,
            String sentBackReason,
            UUID sentBackById,
            String sentBackByName,
            /**
             * Le SECOND REGARD, en trois temps : qui a résolu, qui valide, qui
             * a clos.
             *
             * <p>C'est ce que l'auditeur vient lire — la preuve que la
             * résolution et sa validation n'ont pas la même signature (ISO 9001
             * §10.2). Les écarts d'avant la règle n'ont pas ces noms, et la
             * fiche n'en invente pas.
             */
            UUID resolvedById,
            String resolvedByName,
            UUID closedById,
            String closedByName,
            UUID validatorId,
            String validatorName,
            /**
             * CE QUI A ÉTÉ TRANCHÉ DE L'ANALYSE DE RISQUE, à la clôture.
             *
             * <p>{@code null} veut dire que la question n'a pas encore été
             * posée ; {@code false} qu'elle l'a été, et qu'on a jugé que non.
             * La première ne prouve rien, la seconde est une décision — et la
             * fiche n'en invente pas sur les écarts d'avant la règle.
             */
            Boolean pfmeaImpacted,
            Boolean controlPlanImpacted,
            /**
             * La mise à jour déclarée du document impacté, ou {@code null} quand
             * la question n'a pas été posée — impact non déclaré, ou écart
             * antérieur à la règle. C'est elle qui retient la clôture, et c'est
             * elle que le rapport 8D oppose à l'impact déclaré.
             */
            Boolean pfmeaUpdated,
            Boolean controlPlanUpdated,
            Instant createdAt,
            Instant updatedAt,
            /** L'équipe en charge, dans son ordre de saisie. */
            List<TeamMemberRef> teamMembers,
            /**
             * Ce qui s'oppose à l'avancement de cet écart, pour que l'écran le dise
             * AVANT le clic. Vide sur les lignes d'une liste : le motif se lit sur
             * la fiche, et le calculer par ligne coûterait des requêtes pour une
             * information qu'on n'y affiche pas.
             */
            List<Blocker> blockers,
            /**
             * TOUS les dossiers CAPA qui traitent cet écart, du plus ancien au
             * plus récent — {@link #capaCaseId} n'en désigne que le premier.
             *
             * <p>Un second dossier ouvert depuis la liste en citant la référence
             * de l'écart ne remplace pas ce lien (ADR 0121) : ses actions
             * retenaient donc la clôture de l'écart sans apparaître nulle part
             * sur sa fiche. Vide sur les lignes d'une liste, comme les motifs.
             */
            List<CapaCaseRef> capaCases,
            /** Le commentaire libre de l'analyse des causes (D4) ; nul tant qu'on n'en a pas écrit. */
            String causeAnalysisComment,
            /**
             * Le jour de fabrication du lot incriminé.
             *
             * <p>UNE DATE DE CALENDRIER, et non un instant : une pièce est
             * fabriquée un jour, et ce jour ne doit pas dépendre du fuseau de qui
             * le lit.
             *
             * <p>EN FIN DE RECORD parce qu'elle y est arrivée en dernier : une
             * composante glissée au milieu décale toute construction positionnelle,
             * et déplace les champs déjà publiés dans le JSON que lisent les
             * consommateurs de l'API.
             *
             * <p>Elle n'entre PAS dans le rapport 8D : voir
             * {@code EightDSnapshotAssembler#probleme}, où le D2 est tenu à sept
             * faits. Elle se lit sur la fiche de l'écart, qui n'est pas le rapport.
             */
            LocalDate manufacturedOn
    ) {}

    /**
     * Un dossier CAPA de l'écart, réduit à ce que la fiche en montre.
     *
     * <p>Le titre et le statut VOYAGENT avec l'identifiant : sans eux, l'écran
     * devrait interroger chaque dossier pour écrire l'en-tête de son tableau
     * d'actions, et afficherait un identifiant en attendant.
     */
    /**
     * Un dossier CAPA de l'écart, réduit à ce que la fiche en montre.
     *
     * <p>Le commentaire d'efficacité en fait partie depuis que les preuves se
     * déposent au D6 : il s'écrit juste sous elles, et aller le chercher par un
     * second appel ferait clignoter un champ déjà affiché.
     */
    /**
     * @param containmentOnly le dossier ne porte QUE de l'endiguement. Le D6
     *        du rapport 8D l'écarte : il atteste les actions CORRECTIVES, et
     *        une mesure d'endiguement arrête l'effet sans toucher à la cause.
     * @param preventiveOnly le dossier ne porte QUE du préventif. Le D6
     *        l'écarte pour la même raison : une disposition préventive évite
     *        que le problème survienne ailleurs, elle ne démontre pas qu'il a
     *        cessé ici. Sa preuve se dépose sur sa ligne, au D7.
     */
    public record CapaCaseRef(UUID id, String title, String status,
                              String effectivenessComment,
                              List<BlockingAction> blockingActions,
                              boolean containmentOnly, boolean preventiveOnly) {}

    /**
     * Une action de ce dossier qui retient la cloture de l'ecart.
     *
     * <p>Le motif de blocage nommait le dossier, et le dossier porte autant
     * d'actions qu'on veut : la fiche disait qu'il restait quelque chose a
     * faire sans dire quoi. L'action voyage donc avec son dossier, et le motif
     * se lit sans ouvrir un second ecran.
     *
     * <p>Le motif ({@code TO_DO} / {@code TO_VERIFY}) est un CODE et non une
     * phrase, pour les memes raisons que les motifs de blocage : il se traduit,
     * il se teste.
     */
    public record BlockingAction(UUID id, String title, String reason) {}

    /**
     * Un motif de blocage et son décompte.
     *
     * <p>Le décompte est ce qui permet à l'écran d'écrire « 2 dossiers » plutôt
     * que « des dossiers » : une phrase au singulier pour un seul obstacle se
     * lit mieux, et c'est le genre de détail qui fait croire ou non que le
     * logiciel a compris la situation.
     */
    public record Blocker(NcBlockerCode code, long count, List<String> names) {

        /**
         * Un motif qui ne nomme rien : le décompte seul.
         *
         * <p>Tous les motifs n'ont pas de quoi nommer — une révision de PFMEA
         * qui manque n'est pas une liste — et celui qui le peut ne nomme que
         * ce que le lecteur a le droit de voir : la liste arrive alors vide,
         * sans que le décompte bouge (ADR 0081).
         */
        public Blocker(NcBlockerCode code, long count) {
            this(code, count, List.of());
        }

        public Blocker {
            names = names == null ? List.of() : List.copyOf(names);
        }
    }

    /**
     * Dénombrements affichés en tuiles au-dessus d'une liste de NC.
     *
     * <p>{@code origin} rappelle SUR QUOI portent ces nombres : la même liste
     * existe en interne, en externe et toutes origines confondues, et un total
     * sans son périmètre se lit de travers. {@code null} = les deux origines.
     *
     * <p>{@code cancelled} n'a de sens que sur les écarts signalés du dehors —
     * on n'annule pas un constat qu'on a fait soi-même, on le résout ou on le
     * clôt. L'écran interne ne l'affiche pas ; le champ reste rendu pour que
     * l'API ne dépende pas de qui la consomme.
     */
    public record NcStatistics(
            UUID tenantId,
            NcOrigin origin,
            long total,
            long open,
            long underAnalysis,
            long actionDefined,
            long resolved,
            long closed,
            long cancelled,
            /** Rejetées — toujours 0 sur l'écran interne, qui ne rejette pas. */
            long rejected) {}
}
