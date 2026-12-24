package com.openlab.qualitos.quality.procedure.domain;

import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Category;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.DetailLevel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.ProcessType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Les critères choisis dans la fenêtre. Tout, sauf l'organisation, le rédacteur et
 * le contexte, vient d'une liste fermée et se vérifie ici, par son code.
 *
 * @param redacteurAccountId le rédacteur, choisi dans l'annuaire (facultatif, comme
 *                           dans la maquette) ; son nom et son courriel sont figés à
 *                           la création (le courriel sert à « Demander une modification »)
 * @param language           la langue de rédaction ; absente, le français
 */
public record ProcedureCriteria(String organisation, UUID redacteurAccountId, String redacteurName,
                                String redacteurEmail,
                                Option pilotFunction, Category category, Option subcategory,
                                ProcessType type, DetailLevel detail, Option sector,
                                List<Option> referentials, String context, ProcedureLanguage language) {

    public ProcedureCriteria {
        organisation = ProcedureText.clean(organisation, ProcedureText.TITLE, "organisation");
        redacteurName = ProcedureText.clean(redacteurName, ProcedureText.TITLE, "rédacteur");
        redacteurEmail = ProcedureText.clean(redacteurEmail, ProcedureText.TITLE, "courriel du rédacteur");
        context = ProcedureText.clean(context, ProcedureText.CONTEXT, "contexte");
        referentials = referentials == null ? List.of() : List.copyOf(referentials);
        language = language == null ? ProcedureLanguage.FR : language;
        if (pilotFunction == null || category == null || subcategory == null || type == null
                || detail == null || sector == null) {
            throw new ProcedureValidationException("Catégorie et sous-catégorie sont obligatoires.");
        }
    }

    /**
     * Construit les critères à partir des seuls codes reçus.
     *
     * @throws ProcedureValidationException si un code n'appartient pas à sa liste
     */
    public static ProcedureCriteria fromCodes(String organisation, UUID redacteurAccountId, String redacteurName,
                                              String redacteurEmail,
                                              String pilotFunctionCode, String categoryCode,
                                              String subcategoryCode, String typeCode, String detailCode,
                                              String sectorCode, List<String> referentialCodes, String context,
                                              String languageCode) {
        Category category = ProcedureCatalog.category(categoryCode)
                .orElseThrow(() -> new ProcedureValidationException("Catégorie et sous-catégorie sont obligatoires."));
        Option sub = ProcedureCatalog.subcategory(category, subcategoryCode)
                .orElseThrow(() -> new ProcedureValidationException("Catégorie et sous-catégorie sont obligatoires."));
        Option pilot = ProcedureCatalog.pilotFunction(pilotFunctionCode)
                .orElseThrow(() -> new ProcedureValidationException("Fonction du pilote inconnue."));
        ProcessType type = ProcedureCatalog.type(typeCode)
                .orElseThrow(() -> new ProcedureValidationException("Type inconnu."));
        DetailLevel detail = ProcedureCatalog.detail(detailCode)
                .orElseThrow(() -> new ProcedureValidationException("Niveau de détail inconnu."));
        Option sector = ProcedureCatalog.sector(sectorCode)
                .orElseThrow(() -> new ProcedureValidationException("Secteur inconnu."));
        Set<String> codes = new LinkedHashSet<>(referentialCodes == null ? List.of() : referentialCodes);
        List<Option> refs = new ArrayList<>();
        for (String code : codes) {
            refs.add(ProcedureCatalog.referential(code)
                    .orElseThrow(() -> new ProcedureValidationException("Référentiel inconnu.")));
        }
        return new ProcedureCriteria(organisation, redacteurAccountId, redacteurName, redacteurEmail, pilot,
                category, sub,
                type, detail, sector, refs, context, ProcedureLanguage.fromCode(languageCode));
    }

    /** « ISO 9001, ISO 14001 », ou « aucun imposé » — la formule de la maquette. */
    public String referentialsText() {
        return referentials.isEmpty() ? "aucun imposé"
                : referentials.stream().map(Option::label).collect(Collectors.joining(", "));
    }

    /**
     * Les seules références qu'un brouillon rédigé par l'IA peut porter : les libellés
     * des référentiels cochés, ou ISO 9001 s'il n'y en a aucun — la règle de l'invite
     * (« références normatives uniquement pour les référentiels demandés (sinon ISO 9001) »).
     */
    public List<String> allowedReferences() {
        if (referentials.isEmpty()) {
            return List.of(ProcedureCatalog.referential(DEFAULT_REFERENTIAL).orElseThrow().label());
        }
        return referentials.stream().map(Option::label).toList();
    }

    /** Le référentiel retenu quand aucun n'est coché. */
    static final String DEFAULT_REFERENTIAL = "ISO_9001";

    /** Le contexte saisi, ou « aucun ». */
    public String contextText() {
        return context.isEmpty() ? "aucun" : context;
    }

    /** La fonction du pilote dans la langue du document. */
    public String pilotFunctionText() {
        return ProcedureLabel.function(pilotFunction, language);
    }

    /** Le nom du rédacteur, ou « — ». */
    public String redacteurText() {
        return redacteurName.isEmpty() ? "—" : redacteurName;
    }
}
