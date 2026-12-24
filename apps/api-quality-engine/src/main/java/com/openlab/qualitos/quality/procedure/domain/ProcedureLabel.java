package com.openlab.qualitos.quality.procedure.domain;

import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Les textes fixes du document — titres de sections, en-têtes de tableaux, cartouche,
 * schémas — dans chaque langue de rédaction. Le français est celui de la maquette.
 */
public enum ProcedureLabel {
    // Titres de sections
    OBJET("Objet", "Purpose", "Objeto", "Zweck"),
    DOMAINE("Domaine d’application", "Scope", "Ámbito de aplicación", "Geltungsbereich"),
    REFERENCES("Références", "References", "Referencias", "Referenzen"),
    DEFINITIONS("Définitions et abréviations", "Definitions and abbreviations", "Definiciones y abreviaturas",
            "Begriffe und Abkürzungen"),
    RESPONSABILITES("Rôles et responsabilités", "Roles and responsibilities", "Funciones y responsabilidades",
            "Rollen und Verantwortlichkeiten"),
    ORGANIGRAMME("Organigramme fonctionnel du processus", "Functional organisation chart of the process",
            "Organigrama funcional del proceso", "Funktionales Organigramm des Prozesses"),
    TORTUE("Diagramme tortue du processus", "Process turtle diagram", "Diagrama de tortuga del proceso",
            "Turtle-Diagramm des Prozesses"),
    ETAPES("Description du processus", "Process description", "Descripción del proceso", "Prozessbeschreibung"),
    RISQUES("Risques et opportunités", "Risks and opportunities", "Riesgos y oportunidades", "Risiken und Chancen"),
    INDICATEURS("Indicateurs de performance", "Performance indicators", "Indicadores de desempeño",
            "Leistungskennzahlen"),
    ENREGISTREMENTS("Enregistrements", "Records", "Registros", "Aufzeichnungen"),
    DOCUMENTS("Documents associés", "Related documents", "Documentos asociados", "Zugehörige Dokumente"),
    HISTORIQUE("Historique des révisions", "Revision history", "Historial de revisiones", "Änderungshistorie"),
    APPROBATION("Approbation", "Approval", "Aprobación", "Freigabe"),

    // En-têtes des tableaux rédigés
    TERME("Terme", "Term", "Término", "Begriff"),
    DEFINITION("Définition", "Definition", "Definición", "Definition"),
    FONCTION("Fonction", "Function", "Función", "Funktion"),
    RESPONSABILITES_COL("Responsabilités", "Responsibilities", "Responsabilidades", "Verantwortlichkeiten"),
    RISQUE("Risque", "Risk", "Riesgo", "Risiko"),
    GRAVITE("Gravité (1-5)", "Severity (1-5)", "Gravedad (1-5)", "Schweregrad (1-5)"),
    PROBABILITE("Probabilité (1-5)", "Probability (1-5)", "Probabilidad (1-5)", "Wahrscheinlichkeit (1-5)"),
    CRITICITE("Criticité", "Criticality", "Criticidad", "Kritikalität"),
    MAITRISE("Maîtrise", "Control", "Control", "Maßnahme"),
    INDICATEUR("Indicateur", "Indicator", "Indicador", "Kennzahl"),
    FORMULE("Formule", "Formula", "Fórmula", "Formel"),
    CIBLE("Cible indicative", "Indicative target", "Objetivo indicativo", "Richtwert"),
    FREQUENCE("Fréquence", "Frequency", "Frecuencia", "Häufigkeit"),
    ENREGISTREMENT("Enregistrement", "Record", "Registro", "Aufzeichnung"),
    RESPONSABLE("Responsable", "Responsible", "Responsable", "Verantwortlich"),
    CLASSEMENT("Classement", "Filing", "Archivo", "Ablage"),
    CONSERVATION("Durée de conservation", "Retention period", "Plazo de conservación", "Aufbewahrungsdauer"),
    NUMERO("N°", "No.", "N.º", "Nr."),
    ACTIVITE("Activité", "Activity", "Actividad", "Tätigkeit"),
    ENTREE("Entrée", "Input", "Entrada", "Eingabe"),
    SORTIE("Sortie", "Output", "Salida", "Ergebnis"),

    // Cartouche, historique et approbation
    PROCEDURE("Procédure : ", "Procedure: ", "Procedimiento: ", "Verfahrensanweisung: "),
    ORGANISATION("Organisation", "Organisation", "Organización", "Organisation"),
    CODE("Code", "Code", "Código", "Code"),
    VERSION("Version", "Version", "Versión", "Version"),
    STATUT("Statut", "Status", "Estado", "Status"),
    APPLICATION("Application", "Effective date", "Aplicación", "Gültig ab"),
    PILOTE("Pilote", "Process owner", "Responsable del proceso", "Prozesseigner"),
    REDACTEUR("Rédacteur", "Author", "Redactor", "Verfasser"),
    DATE("Date", "Date", "Fecha", "Datum"),
    NATURE("Nature de la modification", "Nature of the change", "Naturaleza de la modificación",
            "Art der Änderung"),
    AUTEUR("Auteur", "Author", "Autor", "Autor"),
    NOM("Nom", "Name", "Nombre", "Name"),
    ETAT("État", "State", "Estado", "Stand"),
    DATE_EMPREINTE("Date et empreinte", "Date and fingerprint", "Fecha y huella", "Datum und Prüfsumme"),
    OBLIGATOIRE(" (obligatoire)", " (mandatory)", " (obligatorio)", " (verpflichtend)"),
    OPTIONNEL(" (optionnel)", " (optional)", " (opcional)", " (optional)"),
    SIGNE("Signé", "Signed", "Firmado", "Unterzeichnet"),
    EN_ATTENTE("En attente", "Pending", "Pendiente", "Ausstehend"),
    NON_DEMANDE("Non demandé", "Not requested", "No solicitado", "Nicht angefordert"),
    EMPREINTE("Empreinte SHA-256 du contenu : ", "SHA-256 fingerprint of the content: ",
            "Huella SHA-256 del contenido: ", "SHA-256-Prüfsumme des Inhalts: "),
    PAGE("Page", "Page", "Página", "Seite"),
    NON_APPROUVE("BROUILLON NON APPROUVÉ", "UNAPPROVED DRAFT", "BORRADOR NO APROBADO",
            "NICHT FREIGEGEBENER ENTWURF"),

    // Textes posés par le document lui-même
    VOTRE_ORGANISATION("Votre organisation", "Your organisation", "Su organización", "Ihre Organisation"),
    A_DEFINIR("À définir", "To be defined", "Por definir", "Festzulegen"),
    CREATION("Création (brouillon généré par l’IA)", "Creation (draft generated by AI)",
            "Creación (borrador generado por la IA)", "Erstellung (von der KI erzeugter Entwurf)"),
    MODIFICATION("Modification après approbation (brouillon)", "Change after approval (draft)",
            "Modificación tras la aprobación (borrador)", "Änderung nach Freigabe (Entwurf)"),

    // Schémas
    DECLENCHEUR("Déclencheur", "Trigger", "Desencadenante", "Auslöser"),
    DECLENCHEUR_LIGNE("Déclencheur : ", "Trigger: ", "Desencadenante: ", "Auslöser: "),
    FIN("Fin du processus", "End of process", "Fin del proceso", "Prozessende"),
    OUI("Oui", "Yes", "Sí", "Ja"),
    NON("Non", "No", "No", "Nein"),
    PILOTE_PROCESSUS("Pilote du processus", "Process owner", "Responsable del proceso", "Prozesseigner"),
    RESSOURCES("Ressources (avec quoi ?)", "Resources (with what?)", "Recursos (¿con qué?)",
            "Ressourcen (womit?)"),
    METHODES("Méthodes et documents (comment ?)", "Methods and documents (how?)", "Métodos y documentos (¿cómo?)",
            "Methoden und Dokumente (wie?)"),
    COMPETENCES("Compétences (avec qui ?)", "Skills (with whom?)", "Competencias (¿con quién?)",
            "Kompetenzen (mit wem?)"),
    ENTREES("Entrées", "Inputs", "Entradas", "Eingaben"),
    SORTIES("Sorties", "Outputs", "Salidas", "Ergebnisse"),
    PROCESSUS("PROCESSUS", "PROCESS", "PROCESO", "PROZESS"),
    PILOTAGE("Indicateurs de pilotage (quoi mesurer ?)", "Steering indicators (what to measure?)",
            "Indicadores de seguimiento (¿qué medir?)", "Steuerungskennzahlen (was messen?)");

    private static final Map<String, List<String>> FUNCTIONS = Map.ofEntries(
            Map.entry("RESP_QUALITE", List.of("Quality manager", "Responsable de calidad", "Qualitätsmanager")),
            Map.entry("DIR_PRODUCTION", List.of("Production director", "Director de producción",
                    "Produktionsdirektor")),
            Map.entry("RESP_PRODUCTION", List.of("Production manager", "Responsable de producción",
                    "Produktionsleiter")),
            Map.entry("RESP_ACHATS", List.of("Purchasing manager", "Responsable de compras", "Einkaufsleiter")),
            Map.entry("RESP_MAINTENANCE", List.of("Maintenance manager", "Responsable de mantenimiento",
                    "Instandhaltungsleiter")),
            Map.entry("RESP_LOGISTIQUE", List.of("Logistics manager", "Responsable de logística",
                    "Logistikleiter")),
            Map.entry("RESP_RH", List.of("HR manager", "Responsable de RR. HH.", "Personalleiter")),
            Map.entry("RESP_QHSE", List.of("QHSE manager", "Responsable de QHSE", "QHSE-Leiter")),
            Map.entry("RESP_RD", List.of("R&D manager", "Responsable de I+D", "F&E-Leiter")),
            Map.entry("DIR_GENERAL", List.of("Managing director", "Director general", "Geschäftsführer")),
            Map.entry("REP_DIRECTION", List.of("Management representative", "Representante de la dirección",
                    "Beauftragter der obersten Leitung")),
            Map.entry("AUDITEUR_INTERNE", List.of("Internal auditor", "Auditor interno", "Interner Auditor")),
            Map.entry("CLIENT_DONNEUR_ORDRE", List.of("Customer or ordering party", "Cliente u ordenante",
                    "Kunde oder Auftraggeber")),
            Map.entry("AUTRE", List.of("Other", "Otro", "Sonstige")));

    private static final Map<ProcedureStatus, List<String>> STATUSES = Map.of(
            ProcedureStatus.BROUILLON, List.of("Draft", "Borrador", "Entwurf"),
            ProcedureStatus.MODIF, List.of("Change requested", "Modificación solicitada", "Änderung angefordert"),
            ProcedureStatus.VALIDE, List.of("Validated · ready for signature", "Validado · listo para la firma",
                    "Geprüft · bereit zur Unterschrift"),
            ProcedureStatus.SIGNATURE, List.of("Awaiting signatures", "En firma", "In Unterzeichnung"),
            ProcedureStatus.APPROUVE, List.of("Approved", "Aprobado", "Freigegeben"));

    private final List<String> texts;

    ProcedureLabel(String fr, String en, String es, String de) {
        this.texts = List.of(fr, en, es, de);
    }

    public String in(ProcedureLanguage language) {
        return texts.get(language.ordinal());
    }

    /** Plusieurs textes, dans l'ordre demandé : les en-têtes d'un tableau. */
    public static List<String> all(ProcedureLanguage language, ProcedureLabel... labels) {
        return Stream.of(labels).map(l -> l.in(language)).toList();
    }

    /** Une fonction du pilote ou d'un signataire : le libellé du catalogue en français, sinon sa traduction. */
    public static String function(Option function, ProcedureLanguage language) {
        return language == ProcedureLanguage.FR ? function.label()
                : FUNCTIONS.get(function.code()).get(language.ordinal() - 1);
    }

    public static String status(ProcedureStatus status, ProcedureLanguage language) {
        return language == ProcedureLanguage.FR ? status.label() : STATUSES.get(status).get(language.ordinal() - 1);
    }
}
