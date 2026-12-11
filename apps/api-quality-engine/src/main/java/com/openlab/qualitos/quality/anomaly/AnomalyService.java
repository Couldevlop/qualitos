package com.openlab.qualitos.quality.anomaly;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.CapaCriticity;
import com.openlab.qualitos.quality.capa.CapaDto;
import com.openlab.qualitos.quality.capa.CapaService;
import com.openlab.qualitos.quality.capa.CapaSourceType;
import com.openlab.qualitos.quality.capa.CapaStatus;
import com.openlab.qualitos.quality.capa.CapaType;
import com.openlab.qualitos.quality.common.TenantContext;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Service applicatif de détection d'anomalies multivariées (§3.4, §12.1) : relaie la
 * matrice vers la passerelle IA ({@link AiGatewayClient}) et mappe la réponse JSON brute
 * de {@code ai-service} vers un DTO typé. Aucun calcul ici : Isolation Forest et
 * reconstruction par ACP sont exécutés par {@code ai-service} (NumPy). L'engine relaie et
 * présente (clean architecture), comme pour le SPC et le NLQ.
 *
 * <p>Le mapping est <b>tolérant</b> (champs manquants/mal typés → valeurs neutres) pour ne
 * pas casser sur une évolution mineure du contrat de la passerelle.
 */
@Service
public class AnomalyService {

    /** Statuts qui font qu'une CAPA « couvre déjà » le sujet (anti-doublon). */
    private static final List<CapaStatus> ACTIVE_CAPA_STATUSES =
            List.of(CapaStatus.OPEN, CapaStatus.IN_PROGRESS);

    /** Au-delà, ce n'est plus un point aberrant mais un procédé qui a dérivé. */
    private static final double HIGH_RATIO = 0.10;
    private static final double MEDIUM_RATIO = 0.02;

    private final AiGatewayClient ai;
    private final CapaService capaService;
    private final CapaCaseRepository capaCaseRepo;

    public AnomalyService(AiGatewayClient ai, CapaService capaService, CapaCaseRepository capaCaseRepo) {
        this.ai = ai;
        this.capaService = capaService;
        this.capaCaseRepo = capaCaseRepo;
    }

    public AnomalyDto.DetectResponse detect(AnomalyDto.DetectRequest request) {
        Map<String, Object> resp = ai.detectAnomaly(
                request.samples(), request.method(), request.contamination(), request.threshold());
        AnomalyDto.DetectResponse detection = toResponse(resp);

        if (!Boolean.TRUE.equals(request.openCapa()) || request.threshold() == null) {
            return detection;
        }
        double seuil = request.threshold();
        long auDessus = detection.points().stream().filter(p -> p.score() >= seuil).count();
        if (auDessus == 0) {
            return detection;
        }
        return openCapa(detection, request.subject(), (int) auDessus, seuil);
    }

    /**
     * Referme la boucle détection → action corrective (ADR 0022). Jusqu'ici elle
     * s'arrêtait à l'écran : on savait qu'un point était anormal, et rien ne
     * s'ensuivait.
     *
     * <p>Seuls comptent les points dont le score atteint le seuil explicite
     * demandé.
     *
     * @return la détection, avec la CAPA ouverte ; ou avec le dossier actif qui
     *         couvre déjà ce sujet ; ou telle quelle si le sujet manque.
     */
    private AnomalyDto.DetectResponse openCapa(AnomalyDto.DetectResponse detection, String rawSubject,
                                               int auDessus, double seuil) {
        String subject = sanitizeSubject(rawSubject);
        if (subject == null) {
            // Une action corrective qui ne dit pas sur quoi elle porte n'est pas
            // exploitable. On préfère ne rien ouvrir plutôt qu'ouvrir un dossier
            // que personne ne saura rattacher.
            return detection;
        }
        UUID tenantId = UUID.fromString(TenantContext.getTenantId());
        String sourceRef = "anomaly:" + subject;
        Optional<UUID> existant = capaCaseRepo
                .findFirstByTenantIdAndSourceTypeAndSourceRefAndStatusInOrderByCreatedAtDesc(
                        tenantId, CapaSourceType.ANOMALY, sourceRef, ACTIVE_CAPA_STATUSES)
                .map(CapaCase::getId);
        if (existant.isPresent()) {
            // Un dossier actif couvre déjà ce sujet : en ouvrir un second à
            // chaque analyse noierait le vrai dans une pile de doublons. On le
            // dit, pour que l'écran renvoie vers lui au lieu de se taire.
            return withCapa(detection, null, existant.get());
        }

        String title = "Anomalie détectée — " + subject;
        String description = "Détection non supervisée (" + detection.method() + ") : "
                + auDessus + " point(s) au-dessus du seuil " + seuil + " sur " + detection.n()
                + " observations. Sujet : " + subject
                + ". Le modèle signale un comportement inhabituel, il ne nomme pas de cause : "
                + "confirmer le constat, puis remonter à la cause racine (Ishikawa / 5 Pourquoi) "
                + "avant de décider de l'action.";

        CapaDto.CaseResponse capa = capaService.createCase(new CapaDto.CreateCaseRequest(
                title, description, CapaType.CORRECTIVE, criticity(auDessus, detection.n()),
                CapaSourceType.ANOMALY, sourceRef, null, null, null));
        return withCapa(detection, capa.id(), null);
    }

    /**
     * Criticité tirée de la PART d'observations anormales, et non de leur nombre :
     * dix points sur dix mille est un aléa, dix sur cinquante est une dérive. Le
     * score brut ne s'y prêterait pas — il n'a pas la même échelle d'une méthode
     * à l'autre.
     */
    private CapaCriticity criticity(int auDessus, int n) {
        if (n <= 0) {
            return CapaCriticity.LOW;
        }
        double ratio = (double) auDessus / n;
        if (ratio >= HIGH_RATIO) {
            return CapaCriticity.HIGH;
        }
        return ratio >= MEDIUM_RATIO ? CapaCriticity.MEDIUM : CapaCriticity.LOW;
    }

    /**
     * Le sujet finit dans le titre d'un dossier et dans sa référence de source.
     * On le réduit à un jeu de caractères lisible et on écarte les caractères de
     * contrôle : un titre n'a pas à porter de saut de ligne, et une référence
     * doit rester comparable à l'identique d'une analyse à l'autre.
     */
    private static String sanitizeSubject(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replaceAll("[\\p{Cntrl}]", " ").trim().replaceAll("\\s+", " ");
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > 120 ? cleaned.substring(0, 120) : cleaned;
    }

    private static AnomalyDto.DetectResponse withCapa(AnomalyDto.DetectResponse d, UUID capaId,
                                                      UUID existingCapaId) {
        return new AnomalyDto.DetectResponse(d.n(), d.nFeatures(), d.method(), d.contamination(),
                d.threshold(), d.anomalyCount(), d.hasAnomalies(), d.points(), capaId, existingCapaId);
    }

    public AnomalyDto.ExplainResponse explain(AnomalyDto.ExplainRequest request) {
        Map<String, Object> resp = ai.explainAnomaly(request.samples(), request.index());
        return toExplain(resp);
    }

    // ---- mapping réponse ai-service ----

    private AnomalyDto.ExplainResponse toExplain(Map<String, Object> resp) {
        return new AnomalyDto.ExplainResponse(
                intVal(resp.get("index")),
                str(resp.get("method")),
                dbl(resp.get("score")),
                dbl(resp.get("base_value")),
                contributions(resp.get("contributions")));
    }

    private List<AnomalyDto.Contribution> contributions(Object o) {
        if (!(o instanceof List<?> l)) {
            return List.of();
        }
        return l.stream().map(this::asMap).map(c -> new AnomalyDto.Contribution(
                intVal(c.get("feature")),
                dbl(c.get("value")),
                dbl(c.get("contribution")))).toList();
    }

    private AnomalyDto.DetectResponse toResponse(Map<String, Object> resp) {
        return new AnomalyDto.DetectResponse(
                intVal(resp.get("n")),
                intVal(resp.get("n_features")),
                str(resp.get("method")),
                dbl(resp.get("contamination")),
                dbl(resp.get("threshold")),
                intVal(resp.get("anomaly_count")),
                bool(resp.get("has_anomalies")),
                points(resp.get("points")),
                // La CAPA est décidée après le mapping : ici on ne fait que
                // traduire la réponse de la passerelle.
                null, null);
    }

    private List<AnomalyDto.Point> points(Object o) {
        if (!(o instanceof List<?> l)) {
            return List.of();
        }
        return l.stream().map(this::asMap).map(p -> new AnomalyDto.Point(
                intVal(p.get("index")),
                dbl(p.get("score")),
                bool(p.get("is_anomaly")),
                topFeature(p.get("top_feature")))).toList();
    }

    /** {@code top_feature} : Integer si fourni (non négatif), sinon null. */
    private Integer topFeature(Object o) {
        return o instanceof Number n ? n.intValue() : null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private boolean bool(Object o) {
        return o instanceof Boolean b && b;
    }

    private int intVal(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    private double dbl(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }
}
