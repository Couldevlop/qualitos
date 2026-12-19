package com.openlab.qualitos.quality.procedure.domain;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Les listes fermées de la fenêtre « Nouvelle procédure », reprises telles quelles
 * de la maquette : catégories et sous-catégories (avec leur préfixe de code),
 * fonctions du pilote et des signataires, secteurs, référentiels, types, niveaux de
 * détail, sections complémentaires.
 *
 * <p>Chaque valeur a un CODE : le serveur n'accepte que des codes. C'est ce qui
 * garantit que la recherche web (ADR 0167) ne se construit qu'à partir de ces
 * listes — une sous-catégorie forgée serait sinon du texte libre envoyé à un
 * moteur de recherche.
 */
public final class ProcedureCatalog {

    /** Une valeur de liste : son code et son libellé. */
    public record Option(String code, String label) {
    }

    /** Une catégorie : son code est aussi le préfixe du code de procédure (PR-QUA-001). */
    public record Category(String code, String label, ProcessType type, List<Option> subcategories) {
        public String prefix() {
            return code;
        }
    }

    /** Pilotage, réalisation, support. */
    public enum ProcessType {
        PILOTAGE("Pilotage"), REALISATION("Réalisation"), SUPPORT("Support");

        private final String label;

        ProcessType(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Synthétique, standard, détaillé : le nombre d'étapes demandé à l'IA. */
    public enum DetailLevel {
        SYNTHETIQUE("Synthétique", 5, 7),
        STANDARD("Standard", 8, 10),
        DETAILLE("Détaillé", 11, 14);

        private final String label;
        private final int minSteps;
        private final int maxSteps;

        DetailLevel(String label, int minSteps, int maxSteps) {
            this.label = label;
            this.minSteps = minSteps;
            this.maxSteps = maxSteps;
        }

        public String label() {
            return label;
        }

        /** Le nombre d'étapes tel que l'invite le demande (« 8 à 10 étapes »). */
        public String steps() {
            return minSteps + " à " + maxSteps + " étapes";
        }

        /** Le moins d'étapes demandé à ce niveau. */
        public int minSteps() {
            return minSteps;
        }
    }

    /** Suffixe de la sous-catégorie « Autre », qui ne nomme rien de précis. */
    public static final String OTHER_SUFFIX = "-AUTRE";
    public static final String OTHER_LABEL = "Autre (à préciser dans le contexte)";

    public static final List<Category> CATEGORIES = List.of(
            category("PRO", "Production", ProcessType.REALISATION,
                    "Planification et ordonnancement", "Fabrication et assemblage",
                    "Contrôle en cours de production", "Conditionnement et expédition",
                    "Lancement de série (APQP/PPAP)"),
            category("QUA", "Qualité", ProcessType.SUPPORT,
                    "Maîtrise des non-conformités", "Actions correctives et préventives",
                    "Audits internes", "Maîtrise documentaire", "Étalonnage et métrologie",
                    "Traitement des réclamations clients", "Contrôle à réception"),
            category("ACH", "Achats et fournisseurs", ProcessType.SUPPORT,
                    "Sélection et qualification des fournisseurs",
                    "Évaluation périodique des fournisseurs", "Gestion des écarts fournisseurs"),
            category("MAI", "Maintenance", ProcessType.SUPPORT,
                    "Maintenance préventive", "Maintenance corrective", "Gestion du parc d’équipements"),
            category("LOG", "Logistique", ProcessType.REALISATION,
                    "Réception et stockage", "Gestion des stocks", "Expédition et transport",
                    "Traçabilité des lots"),
            category("RHU", "Ressources humaines", ProcessType.SUPPORT,
                    "Recrutement et intégration", "Compétences et formation", "Habilitations"),
            category("SSE", "Santé, sécurité, environnement", ProcessType.SUPPORT,
                    "Évaluation des risques", "Gestion des déchets", "Incidents et accidents",
                    "Conformité réglementaire"),
            category("RED", "Recherche et développement", ProcessType.REALISATION,
                    "Conception et développement", "Gestion des changements", "Validation et essais"),
            category("COM", "Commercial et relation client", ProcessType.REALISATION,
                    "Revue de contrat", "Mesure de la satisfaction client", "Gestion des offres"),
            category("DIR", "Direction et pilotage", ProcessType.PILOTAGE,
                    "Revue de direction", "Risques et opportunités", "Objectifs et indicateurs"));

    public static final List<Option> PILOT_FUNCTIONS = List.of(
            new Option("RESP_QUALITE", "Responsable qualité"),
            new Option("DIR_PRODUCTION", "Directeur de production"),
            new Option("RESP_PRODUCTION", "Responsable de production"),
            new Option("RESP_ACHATS", "Responsable achats"),
            new Option("RESP_MAINTENANCE", "Responsable maintenance"),
            new Option("RESP_LOGISTIQUE", "Responsable logistique"),
            new Option("RESP_RH", "Responsable RH"),
            new Option("RESP_QHSE", "Responsable QHSE"),
            new Option("RESP_RD", "Responsable R&D"),
            new Option("DIR_GENERAL", "Directeur général"));

    /** Les fonctions d'un signataire : celles du pilote, puis quatre autres (maquette FN). */
    public static final List<Option> SIGNATORY_FUNCTIONS = Stream.concat(PILOT_FUNCTIONS.stream(), Stream.of(
            new Option("REP_DIRECTION", "Représentant de la direction"),
            new Option("AUDITEUR_INTERNE", "Auditeur interne"),
            new Option("CLIENT_DONNEUR_ORDRE", "Client ou donneur d’ordre"),
            new Option("AUTRE", "Autre"))).toList();

    public static final List<Option> SECTORS = List.of(
            new Option("TOUS", "Tous secteurs"),
            new Option("AERO_DEFENSE", "Aéronautique et défense"),
            new Option("AUTOMOBILE", "Automobile"),
            new Option("SANTE_DM", "Santé et dispositifs médicaux"),
            new Option("AGRO", "Agroalimentaire"),
            new Option("INDUSTRIE", "Industrie manufacturière"),
            new Option("SERVICES_PUBLIC", "Services, formation et secteur public"));

    public static final List<Option> REFERENTIALS = List.of(
            new Option("ISO_9001", "ISO 9001"),
            new Option("ISO_14001", "ISO 14001"),
            new Option("ISO_45001", "ISO 45001"),
            new Option("IATF_16949", "IATF 16949"),
            new Option("AS9100", "AS9100 / EN 9100"),
            new Option("ISO_13485", "ISO 13485"),
            new Option("ISO_22000", "ISO 22000 / FSSC 22000"),
            new Option("IFS_FOOD", "IFS Food"),
            new Option("QUALIOPI", "Qualiopi"),
            new Option("ISO_27001", "ISO 27001"));

    /** Les sections que « + Ajouter une section » propose (maquette OPTS). */
    public static final List<Option> ADDITIONAL_SECTIONS = List.of(
            new Option("GLOSSAIRE", "Glossaire complémentaire"),
            new Option("INTERFACES", "Interfaces avec les autres processus"),
            new Option("RESSOURCES", "Ressources et compétences nécessaires"),
            new Option("REGLEMENTATION", "Réglementation applicable"),
            new Option("SURVEILLANCE", "Plan de surveillance et de mesure"),
            new Option("CONTROLES", "Points de contrôle et critères d’acceptation"),
            new Option("CONTINUITE", "Plan de continuité d’activité"));

    private ProcedureCatalog() {
    }

    private static Category category(String code, String label, ProcessType type, String... subs) {
        List<Option> options = new java.util.ArrayList<>();
        for (int i = 0; i < subs.length; i++) {
            options.add(new Option(code + "-" + (i + 1), subs[i]));
        }
        options.add(new Option(code + OTHER_SUFFIX, OTHER_LABEL));
        return new Category(code, label, type, List.copyOf(options));
    }

    public static Optional<Category> category(String code) {
        return CATEGORIES.stream().filter(c -> c.code().equals(code)).findFirst();
    }

    public static Optional<Option> subcategory(Category category, String code) {
        return category.subcategories().stream().filter(s -> s.code().equals(code)).findFirst();
    }

    public static boolean isOther(Option subcategory) {
        return subcategory.code().endsWith(OTHER_SUFFIX);
    }

    public static Optional<Option> pilotFunction(String code) {
        return find(PILOT_FUNCTIONS, code);
    }

    public static Optional<Option> signatoryFunction(String code) {
        return find(SIGNATORY_FUNCTIONS, code);
    }

    public static Optional<Option> sector(String code) {
        return find(SECTORS, code);
    }

    public static Optional<Option> referential(String code) {
        return find(REFERENTIALS, code);
    }

    public static Optional<Option> additionalSection(String code) {
        return find(ADDITIONAL_SECTIONS, code);
    }

    public static Optional<ProcessType> type(String code) {
        return Stream.of(ProcessType.values()).filter(t -> t.name().equals(code)).findFirst();
    }

    public static Optional<DetailLevel> detail(String code) {
        return Stream.of(DetailLevel.values()).filter(d -> d.name().equals(code)).findFirst();
    }

    private static Optional<Option> find(List<Option> options, String code) {
        return options.stream().filter(o -> o.code().equals(code)).findFirst();
    }
}
