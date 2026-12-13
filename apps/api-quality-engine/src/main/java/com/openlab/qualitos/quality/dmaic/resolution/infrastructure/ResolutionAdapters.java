package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.capa.CapaAction;
import com.openlab.qualitos.quality.capa.CapaActionStatus;
import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.CapaStatus;
import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.dmaic.DmaicPhase;
import com.openlab.qualitos.quality.dmaic.DmaicProjectRepository;
import com.openlab.qualitos.quality.dmaic.DmaicStatus;
import com.openlab.qualitos.quality.dmaic.resolution.application.ResolutionPorts;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionNature;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionStatus;
import com.openlab.qualitos.quality.dmaic.resolution.domain.FailureType;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionContent;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionNotFoundException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSheet;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SeverityLevel;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetPhoto;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetQuestion;
import com.openlab.qualitos.quality.ishikawa.CauseCategory;
import com.openlab.qualitos.quality.ishikawa.IshikawaDiagramRepository;
import com.openlab.qualitos.quality.ishikawa.IshikawaMode;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import org.springframework.beans.factory.ObjectProvider;

import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les adaptateurs des ports de la fiche de résolution. Des classes simples,
 * déclarées comme beans par {@link ResolutionBeanConfiguration} : testables
 * sans Spring.
 */
final class ResolutionAdapters {

    private ResolutionAdapters() {}

    /** Le tenant et l'acteur viennent du JETON validé, jamais du corps (§18.2). */
    static final class JwtContext implements ResolutionPorts.Context {
        @Override
        public UUID requireTenantId() {
            if (!TenantContext.hasTenant()) {
                throw new MissingTenantContextException();
            }
            return UUID.fromString(TenantContext.getTenantId());
        }

        @Override
        public UUID requireActorId() {
            return CurrentUser.requireUserId();
        }
    }

    /** Lecture et écriture des documents JSON de la fiche et du paramétrage. */
    static final class Json {
        private final ObjectMapper mapper;

        Json(ObjectMapper mapper) {
            this.mapper = mapper;
        }

        String write(Object value) {
            try {
                return mapper.writeValueAsString(value);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("DMAIC resolution data could not be serialized", e);
            }
        }

        <T> T read(String text, TypeReference<T> type) {
            try {
                return mapper.readValue(text, type);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("DMAIC resolution data could not be read", e);
            }
        }

        <T> T read(String text, Class<T> type) {
            try {
                return mapper.readValue(text, type);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("DMAIC resolution data could not be read", e);
            }
        }
    }

    static final class Settings implements ResolutionPorts.Settings {
        private static final TypeReference<List<SheetQuestion>> QUESTIONS = new TypeReference<>() {};
        private static final TypeReference<List<FailureType>> FAILURES = new TypeReference<>() {};
        private static final TypeReference<List<SeverityLevel>> SEVERITIES = new TypeReference<>() {};

        private final ResolutionSettingsJpaRepository jpa;
        private final Json json;

        Settings(ResolutionSettingsJpaRepository jpa, Json json) {
            this.jpa = jpa;
            this.json = json;
        }

        @Override
        public Optional<ResolutionSettings> find(UUID tenantId) {
            return jpa.findByTenantId(tenantId).map(e -> new ResolutionSettings(
                    json.read(e.getQuestions(), QUESTIONS), json.read(e.getFailureTypes(), FAILURES),
                    json.read(e.getSeverities(), SEVERITIES), false));
        }

        @Override
        public void save(UUID tenantId, ResolutionSettings settings, UUID actor, Instant now) {
            ResolutionSettingsJpaEntity e = jpa.findByTenantId(tenantId).orElseGet(() -> {
                ResolutionSettingsJpaEntity neuf = new ResolutionSettingsJpaEntity();
                neuf.setTenantId(tenantId);
                return neuf;
            });
            e.setQuestions(json.write(settings.questions()));
            e.setFailureTypes(json.write(settings.failureTypes()));
            e.setSeverities(json.write(settings.severities()));
            e.setUpdatedBy(actor);
            e.setUpdatedAt(now);
            jpa.save(e);
        }

        @Override
        public void reset(UUID tenantId) {
            jpa.deleteByTenantId(tenantId);
        }
    }

    static final class Sheets implements ResolutionPorts.Sheets {
        private final ResolutionSheetJpaRepository jpa;
        private final Json json;

        Sheets(ResolutionSheetJpaRepository jpa, Json json) {
            this.jpa = jpa;
            this.json = json;
        }

        @Override
        public Optional<ResolutionSheet> findByProject(UUID tenantId, UUID projectId) {
            return jpa.findByTenantIdAndProjectId(tenantId, projectId).map(this::toDomain);
        }

        /**
         * Une fiche déjà identifiée est relue dans SON tenant avant d'être
         * écrite : disparue entre-temps, elle rend 404 plutôt que de renaître.
         */
        @Override
        public ResolutionSheet save(ResolutionSheet sheet) {
            ResolutionSheetJpaEntity e;
            if (sheet.getId() == null) {
                e = new ResolutionSheetJpaEntity();
                e.setTenantId(sheet.getTenantId());
                e.setProjectId(sheet.getProjectId());
                e.setCreatedBy(sheet.getCreatedBy());
                e.setCreatedAt(sheet.getCreatedAt());
            } else {
                e = jpa.findById(sheet.getId())
                        .filter(found -> found.getTenantId().equals(sheet.getTenantId()))
                        .orElseThrow(() -> new ResolutionNotFoundException("Resolution sheet not found"));
            }
            e.setContent(json.write(sheet.getContent()));
            e.setUpdatedAt(sheet.getUpdatedAt());
            return toDomain(jpa.save(e));
        }

        ResolutionSheet toDomain(ResolutionSheetJpaEntity e) {
            return new ResolutionSheet(e.getId(), e.getTenantId(), e.getProjectId(),
                    json.read(e.getContent(), ResolutionContent.class), e.getCreatedBy(), e.getCreatedAt(),
                    e.getUpdatedAt());
        }
    }

    static final class Photos implements ResolutionPorts.Photos {
        private final ResolutionPhotoJpaRepository jpa;

        Photos(ResolutionPhotoJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public List<SheetPhoto> list(UUID tenantId, UUID projectId) {
            return jpa.findByTenantIdAndProjectIdOrderBySlotAsc(tenantId, projectId).stream()
                    .map(Photos::toDomain).toList();
        }

        @Override
        public Optional<SheetPhoto> find(UUID tenantId, UUID projectId, int slot) {
            return jpa.findByTenantIdAndProjectIdAndSlot(tenantId, projectId, slot).map(Photos::toDomain);
        }

        @Override
        public SheetPhoto save(SheetPhoto p) {
            ResolutionPhotoJpaEntity e = p.id() == null
                    ? new ResolutionPhotoJpaEntity()
                    : jpa.findById(p.id()).filter(found -> found.getTenantId().equals(p.tenantId()))
                            .orElseThrow(() -> new ResolutionNotFoundException("Photo not found"));
            if (p.id() == null) {
                e.setTenantId(p.tenantId());
                e.setProjectId(p.projectId());
                e.setSlot(p.slot());
                e.setObjectKey(p.objectKey());
                e.setContentType(p.contentType());
                e.setSizeBytes(p.sizeBytes());
                e.setCreatedBy(p.createdBy());
                e.setCreatedAt(p.createdAt());
            }
            e.setRemark(p.remark());
            return toDomain(jpa.saveAndFlush(e));
        }

        /**
         * Écrit tout de suite : remplacer la photo d'un emplacement supprime puis
         * insère sur la même clé d'unicité, et l'ordre des écritures doit suivre.
         */
        @Override
        public void delete(SheetPhoto p) {
            jpa.findById(p.id()).filter(found -> found.getTenantId().equals(p.tenantId()))
                    .ifPresent(e -> {
                        jpa.delete(e);
                        jpa.flush();
                    });
        }

        static SheetPhoto toDomain(ResolutionPhotoJpaEntity e) {
            return new SheetPhoto(e.getId(), e.getTenantId(), e.getProjectId(), e.getSlot(), e.getObjectKey(),
                    e.getContentType(), e.getSizeBytes(), e.getRemark(), e.getCreatedBy(), e.getCreatedAt());
        }
    }

    /** Le stockage objet de la plateforme ; éteint, il répond 503 à l'écriture. */
    static final class Storage implements ResolutionPorts.PhotoStorage {
        /** Durée de vie des adresses de lecture des photos. */
        static final Duration PRESIGN_TTL = Duration.ofMinutes(15);

        private final ObjectProvider<ObjectStorage> provider;

        Storage(ObjectProvider<ObjectStorage> provider) {
            this.provider = provider;
        }

        @Override
        public boolean available() {
            return provider.getIfAvailable() != null;
        }

        @Override
        public void put(String key, String contentType, byte[] content) {
            require().put(key, contentType, content);
        }

        @Override
        public URL presignGet(String key) {
            return require().presignGet(key, PRESIGN_TTL);
        }

        @Override
        public void delete(String key) {
            require().delete(key);
        }

        private ObjectStorage require() {
            ObjectStorage storage = provider.getIfAvailable();
            if (storage == null) {
                throw new StorageDisabledException();
            }
            return storage;
        }
    }

    static final class Projects implements ResolutionPorts.Projects {
        private final DmaicProjectRepository projects;

        Projects(DmaicProjectRepository projects) {
            this.projects = projects;
        }

        @Override
        public Optional<ResolutionPorts.ProjectHeader> find(UUID tenantId, UUID projectId) {
            return projects.findByIdAndTenantId(projectId, tenantId)
                    .map(p -> new ResolutionPorts.ProjectHeader(p.getId(), p.getTitle(),
                            p.getProblemStatement(), jour(p.getCreatedAt())));
        }

        @Override
        public boolean completeIfSettled(UUID tenantId, UUID projectId, java.time.Instant now) {
            return projects.findByIdAndTenantId(projectId, tenantId)
                    .filter(p -> p.getStatus() == DmaicStatus.ACTIVE)
                    .map(p -> {
                        p.setPhase(DmaicPhase.CONTROL);
                        p.setStatus(DmaicStatus.COMPLETED);
                        p.setCompletedAt(now);
                        projects.save(p);
                        return true;
                    })
                    .orElse(false);
        }
    }

    static final class Ishikawas implements ResolutionPorts.Ishikawas {
        private final IshikawaDiagramRepository diagrams;

        Ishikawas(IshikawaDiagramRepository diagrams) {
            this.diagrams = diagrams;
        }

        @Override
        public boolean exists(UUID tenantId, UUID ishikawaId) {
            return diagrams.findByIdAndTenantId(ishikawaId, tenantId).isPresent();
        }

        /**
         * Le diagramme lie, SES CAUSES AVEC LEUR PARENTE.
         *
         * <p>{@code getCauses()} ramene toutes les causes du diagramme, sous-causes
         * COMPRISES et a plat, triees par categorie puis par date de creation. On
         * lit donc le parent de chacune ici, au seul endroit ou l'entite l'a sous
         * la main : la parcourir par {@code getChildren()} couterait une requete
         * par noeud.
         *
         * <p>Le parent se lit sur l'entite deja chargee, pas par un nouvel acces :
         * la cause parente appartient au meme diagramme, donc au meme tenant, et
         * elle est deja dans la collection qu'on parcourt.
         */
        @Override
        public Optional<ResolutionPorts.CauseTree> tree(UUID tenantId, UUID ishikawaId) {
            return diagrams.findByIdAndTenantId(ishikawaId, tenantId)
                    .map(d -> new ResolutionPorts.CauseTree(d.getProblemStatement(),
                            branches(d.getMode()),
                            d.getCauses().stream()
                                    .map(c -> new ResolutionPorts.CauseLine(
                                            c.getId(),
                                            c.getParent() == null ? null : c.getParent().getId(),
                                            CATEGORIES.getOrDefault(c.getCategory(),
                                                    String.valueOf(c.getCategory())),
                                            c.getLabel()))
                                    .toList()));
        }

        /**
         * Les familles du mode, dans l'ordre de la methode.
         *
         * <p>L'ordre vient de l'ENUMERATION, et il n'y a rien a trier : les
         * constantes de {@code CauseCategory} sont declarees dans l'ordre
         * conventionnel des M -- Methodes, Main-d'oeuvre, Machines, Matieres,
         * Mesures, Milieu, puis Management et Moyens financiers -- et un
         * {@code EnumSet} itere dans cet ordre-la. Un qualiticien lit une arete
         * en s'attendant a cette suite ; l'ordre alphabetique ou celui de la
         * base la lui prendrait.
         *
         * <p>Un mode absent ne fait pas disparaitre l'arete : faute de mode, on
         * rend les familles du 6M, le socle commun aux trois modes.
         */
        static List<String> branches(IshikawaMode mode) {
            IshikawaMode retenu = mode == null ? IshikawaMode.SIX_M : mode;
            return retenu.allowedCategories().stream()
                    .map(c -> CATEGORIES.getOrDefault(c, String.valueOf(c)))
                    .toList();
        }

        private static final Map<CauseCategory, String> CATEGORIES = Map.of(
                CauseCategory.METHODS, "Méthodes",
                CauseCategory.MANPOWER, "Main-d'œuvre",
                CauseCategory.MACHINES, "Machines",
                CauseCategory.MATERIALS, "Matières",
                CauseCategory.MEASUREMENTS, "Mesures",
                CauseCategory.ENVIRONMENT, "Milieu",
                CauseCategory.MANAGEMENT, "Management",
                CauseCategory.MONEY, "Moyens financiers");
    }

    /**
     * L'etat des dossiers CAPA des lignes d'action, lu dans LE tenant.
     *
     * <p>Une CAPA = une action (ADR 0135) : quand le dossier n'en porte qu'une,
     * c'est SA date d'achevement qui fait foi, et non la date de cloture du
     * dossier -- un dossier se clot apres verification, parfois des semaines
     * apres que l'action a ete faite.
     */
    static final class Capas implements ResolutionPorts.Capas {
        private final CapaCaseRepository cases;

        Capas(CapaCaseRepository cases) {
            this.cases = cases;
        }

        @Override
        public Map<UUID, ResolutionPorts.CapaState> states(UUID tenantId, Collection<UUID> capaIds) {
            Map<UUID, ResolutionPorts.CapaState> etats = new HashMap<>();
            for (UUID id : capaIds) {
                cases.findByIdAndTenantId(id, tenantId).ifPresent(c ->
                        etats.put(id, new ResolutionPorts.CapaState(statut(c), faite(c), faitLe(c), nature(c))));
            }
            return etats;
        }

        /**
         * L'action du dossier est-elle FAITE ?
         *
         * <p>Pas la meme question que « le dossier est-il clos ». Une mesure
         * d'endiguement est faite alors que son dossier reste « resolu », et un
         * dossier REFUSE est clos sans que rien n'ait ete fait.
         */
        static boolean faite(CapaCase c) {
            CapaAction seule = action(c);
            if (seule != null) {
                return seule.getStatus() == CapaActionStatus.DONE;
            }
            // Sans action unique a interroger, le dossier CLOS fait foi ; un
            // dossier refuse, lui, n'a rien produit.
            return c.getStatus() == CapaStatus.CLOSED;
        }

        /** L'action unique du dossier, s'il n'en porte qu'une (ADR 0135). */
        static CapaAction action(CapaCase c) {
            return c.getActions() != null && c.getActions().size() == 1 ? c.getActions().get(0) : null;
        }

        /**
         * Le statut du dossier, dans les codes de la fiche.
         *
         * <p>Un dossier REFUSE ne produira rien : la ligne se lit comme close,
         * et c'est le dossier qu'on ouvre pour en savoir la raison. C'est la
         * meme lecture qu'a l'ecran.
         */
        static ActionStatus statut(CapaCase c) {
            if (c.getStatus() == null) {
                return ActionStatus.OPEN;
            }
            return switch (c.getStatus()) {
                case IN_PROGRESS -> ActionStatus.IN_PROGRESS;
                case RESOLVED -> ActionStatus.IN_REVIEW;
                case CLOSED, REJECTED -> ActionStatus.CLOSED;
                case OPEN -> ActionStatus.OPEN;
            };
        }

        /** La nature de l'action unique du dossier ; {@code null} s'il n'en porte pas une seule. */
        static ActionNature nature(CapaCase c) {
            CapaAction seule = action(c);
            if (seule == null || seule.getActionType() == null) {
                return null;
            }
            return switch (seule.getActionType()) {
                case CONTAINMENT -> ActionNature.CONTAINMENT;
                case CORRECTIVE -> ActionNature.CORRECTIVE;
                case PREVENTIVE -> ActionNature.PREVENTIVE;
            };
        }

        /** Le jour ou l'action a ete faite ; a defaut, celui ou son dossier s'est ferme. */
        static LocalDate faitLe(CapaCase c) {
            CapaAction seule = action(c);
            if (seule != null && seule.getCompletedAt() != null) {
                return jour(seule.getCompletedAt());
            }
            return c.getStatus() == CapaStatus.CLOSED ? jour(c.getClosedAt()) : null;
        }
    }

    /** Un instant ramene a son jour, dans le fuseau que le module CAPA emploie deja. */
    static LocalDate jour(Instant instant) {
        return instant == null ? null : instant.atZone(ZoneOffset.UTC).toLocalDate();
    }
}
