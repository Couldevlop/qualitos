package com.openlab.qualitos.quality.dmaic.resolution.application;

import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionNature;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionStatus;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSheet;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetPhoto;

import java.net.URL;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les ports de la fiche de résolution. Chaque lecture prend le tenant en
 * argument : l'isolation est dans la signature, pas dans la discipline.
 */
public final class ResolutionPorts {

    private ResolutionPorts() {}

    /** Le tenant et l'acteur, lus dans le jeton validé (§18.2), jamais dans le corps. */
    public interface Context {
        UUID requireTenantId();

        UUID requireActorId();
    }

    public interface Sheets {
        Optional<ResolutionSheet> findByProject(UUID tenantId, UUID projectId);

        ResolutionSheet save(ResolutionSheet sheet);
    }

    public interface Settings {
        Optional<ResolutionSettings> find(UUID tenantId);

        void save(UUID tenantId, ResolutionSettings settings, UUID actor, Instant now);

        /** Retire le réglage du client : la plateforme reprend ses valeurs. */
        void reset(UUID tenantId);
    }

    public interface Photos {
        List<SheetPhoto> list(UUID tenantId, UUID projectId);

        Optional<SheetPhoto> find(UUID tenantId, UUID projectId, int slot);

        SheetPhoto save(SheetPhoto photo);

        void delete(SheetPhoto photo);
    }

    /** Le binaire des photos. Indisponible quand le stockage objet est éteint (503). */
    public interface PhotoStorage {
        /** Faux quand le stockage objet est éteint : les photos ne se lisent ni ne s'écrivent. */
        boolean available();

        void put(String key, String contentType, byte[] content);

        URL presignGet(String key);

        void delete(String key);
    }

    /** Le projet DMAIC auquel la fiche se rattache, lu dans SON tenant. */
    public interface Projects {
        Optional<ProjectHeader> find(UUID tenantId, UUID projectId);

        /**
         * Clôt le projet parce que sa fiche ne retient plus rien : questionnaire
         * complet et actions à 100 %.
         *
         * <p>Le JUGEMENT reste à la fiche — elle seule sait ce qui manque — et
         * l'écriture au projet. C'est pourquoi cette méthode ne vérifie rien :
         * elle ne touche qu'un projet ACTIVE, et le laisse tel quel sinon (un
         * projet suspendu, annulé ou déjà clos n'a pas à bouger dans le dos de
         * celui qui l'a mis dans cet état).
         *
         * <p>La phase est portée à {@code CONTROL} : un questionnaire entier
         * rempli signifie que toutes les phases le sont, et un projet clos en
         * phase « Mesurer » se lirait comme un abandon.
         *
         * @return vrai si le projet vient d'être clos
         */
        boolean completeIfSettled(UUID tenantId, UUID projectId, java.time.Instant now);
    }

    /**
     * Ce que la fiche reprend du projet : son titre, son énoncé du problème et
     * le JOUR DE SA CRÉATION.
     *
     * <p>Le jour de création sert de date d'ouverture tant que la fiche n'en
     * porte pas : une date de création se constate, elle ne se saisit pas.
     */
    public record ProjectHeader(UUID id, String title, String problemStatement, LocalDate createdOn) {
    }

    /**
     * L'état des dossiers CAPA des lignes d'action de la fiche.
     *
     * <p>Le dossier décide (ADR 0117) : la ligne de la fiche n'a de statut
     * propre que tant qu'elle n'a pas de dossier. Sans cette lecture, une action
     * close DEPUIS LE MODULE CAPA laissait la fiche — et le rapport client —
     * sur le dernier état enregistré ici, c'est-à-dire « Ouverte ».
     */
    public interface Capas {

        /** L'état de chaque dossier demandé qui existe chez CE client ; les autres manquent à l'appel. */
        Map<UUID, CapaState> states(UUID tenantId, Collection<UUID> capaIds);
    }

    /**
     * Ce que le dossier dit de son action.
     *
     * <p>{@code done} ne se déduit PAS du statut du dossier. Une action
     * d'endiguement est faite alors que son dossier reste « résolu », en
     * attente du règlement de l'écart ; et un dossier REFUSÉ se lit comme clos
     * sans que rien n'ait été fait. C'est l'ACTION qui dit si le travail a eu
     * lieu, le dossier qui dit où en est son traitement.
     *
     * @param done   vrai quand l'action du dossier est faite
     * @param doneOn le jour où elle l'a été, {@code null} tant qu'elle ne l'est pas
     * @param nature la nature de l'action du dossier, {@code null} quand il ne
     *               porte pas une action unique à interroger
     */
    public record CapaState(ActionStatus status, boolean done, LocalDate doneOn, ActionNature nature) {

        /** Un état qui ne dit rien de la nature : la ligne garde la sienne. */
        public CapaState(ActionStatus status, boolean done, LocalDate doneOn) {
            this(status, done, doneOn, null);
        }
    }

    /** Le diagramme d'Ishikawa lié doit exister chez CE client. */
    public interface Ishikawas {
        boolean exists(UUID tenantId, UUID ishikawaId);

        /**
         * Le diagramme lié, pour le SCHÉMA du rapport client : son énoncé ferme
         * l'arête, ses causes en font les branches. Vide quand le diagramme
         * n'existe pas chez ce client.
         */
        default Optional<CauseTree> tree(UUID tenantId, UUID ishikawaId) {
            return Optional.empty();
        }
    }

    /**
     * Un diagramme d'Ishikawa : son énoncé, ses branches, et ses causes dans
     * l'ordre du diagramme.
     *
     * <p>Les BRANCHES viennent du mode du diagramme — 6M, 7M ou 8M — et non des
     * causes relevées. C'est la seule façon de tracer une famille restée vide :
     * déduite des causes, elle disparaîtrait du schéma, et une famille explorée
     * sans résultat se confondrait avec une famille jamais ouverte.
     *
     * @param branches les familles du mode, dans l'ordre de la méthode
     */
    public record CauseTree(String problemStatement, List<String> branches, List<CauseLine> causes) {

        public CauseTree {
            branches = List.copyOf(branches);
            causes = List.copyOf(causes);
        }
    }

    /**
     * Une cause d'Ishikawa : son identité, sa parente, sa catégorie en clair et
     * son libellé.
     *
     * <p>Le lien de PARENTÉ voyage avec la cause, et c'est tout l'objet de ce
     * record. L'arête du rapport le réclame : une sous-cause dessinée au même
     * rang que la cause dont elle découle dit quelque chose de FAUX de
     * l'analyse — elle la présente comme une piste indépendante alors qu'elle
     * en est la réponse. Sans ce lien, le tracé ne pouvait pas faire autrement.
     *
     * @param id       l'identité de la cause, celle que ses enfants citent
     * @param parentId la cause dont celle-ci découle, {@code null} au premier niveau
     */
    public record CauseLine(UUID id, UUID parentId, String category, String label) {
    }

    /**
     * Trace d'audit (OWASP A09) : qui a rempli la fiche, qui a changé le
     * catalogue, qui a versé ou retiré une photo.
     */
    public interface Audit {
        void sheetSaved(ResolutionSheet sheet, UUID actor);

        void settingsReplaced(UUID tenantId, ResolutionSettings settings, UUID actor);

        void settingsReset(UUID tenantId, UUID actor);

        void photoAdded(SheetPhoto photo, UUID actor);

        void photoRemoved(SheetPhoto photo, UUID actor);
    }

    /** Met le rapport d'action corrective client en page. */
    public interface ClaimReportRenderer {
        byte[] render(ClaimReport report);
    }
}
