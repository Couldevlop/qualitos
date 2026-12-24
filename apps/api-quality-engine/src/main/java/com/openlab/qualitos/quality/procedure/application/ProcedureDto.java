package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Les commandes reçues et les vues rendues par le service, sans rien emprunter au cadre web. */
public final class ProcedureDto {

    private ProcedureDto() {
    }

    // ---------- listes fermées de la fenêtre ----------

    public record Options(List<CategoryOption> categories, List<Option> pilotFunctions,
                          List<Option> signatoryFunctions, List<Option> sectors, List<Option> referentials,
                          List<Option> types, List<DetailOption> details, List<Option> additionalSections) {
    }

    /** Une catégorie : son type de processus, son préfixe de code et ses sous-catégories. */
    public record CategoryOption(String code, String label, String type, String prefix, List<Option> subcategories) {
    }

    /** Un niveau de détail et le nombre d'étapes qu'il demande (« 8 à 10 étapes »). */
    public record DetailOption(String code, String label, String steps) {
    }

    /** Une ligne de la liste des procédures du client. */
    public record Summary(UUID id, String code, String titre, String version, ProcedureStatus status,
                          Instant updatedAt) {
    }

    // ---------- commandes ----------

    /** « Générer la procédure avec l'IA », ou le modèle local. */
    public record GenerateCommand(String organisation, UUID redacteurAccountId, String pilotFunction,
                                  String category, String subcategory, String type, String detail,
                                  String sector, List<String> referentials, String context,
                                  GenerationMode mode, String language) {
    }

    /**
     * L'en-tête et les sections tels que l'écran les a modifiés, avec la version
     * (verrou optimiste) de la procédure sur laquelle il a travaillé.
     */
    public record ContentCommand(String titre, String organisation, String code, String dateApplication,
                                 List<ProcedureSection> sections, String motif, long lockVersion) {
    }

    /** « + Ajouter une section » : une section proposée par la liste, ou décrite. */
    public record AddSectionCommand(String optionCode, String name, String description, boolean useAi) {
    }

    /** Une ligne de signataire ; la première est celle du pilote. */
    public record SignatoryCommand(UUID id, UUID accountId, String functionCode, boolean required) {
    }

    /** « Apposer ma signature » : le nom recopié, la certification, l'empreinte lue. */
    public record SignCommand(String typedName, boolean certified, String contentHash) {
    }

    /** Un export : ses octets, son nom de fichier et son type. */
    public record ExportFile(byte[] content, String filename, String contentType) {
    }
}
