package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/**
 * Ce qu'un declarant affirme en cochant, dans la fenetre de creation, les
 * ecarts passes que celui-ci repete : <b>les liens, et la date de fabrication
 * du produit en cause</b>.
 *
 * <p><b>L'invariant que porte cet objet</b>, et la raison d'etre du lot :
 * cocher une case sans dire QUAND le produit a ete fabrique rend la recidive
 * inexploitable. C'est la date -- et elle seule -- qui situera la recidive
 * avant ou apres la cloture de l'action corrective, donc qui dira si cette
 * action a tenu. La specification l'ecrit comme une question obligatoire, et
 * elle l'est ici, dans le domaine : un second appelant, une reprise de donnees,
 * une API tierce buteront sur la meme regle que l'ecran.
 *
 * <p><b>Pourquoi la date reste permise SANS lien :</b> savoir quand une piece a
 * ete fabriquee est une donnee de l'ecart, utile a toute enquete. Elle n'est
 * simplement pas EXIGEE, puisque sans recidive declaree il n'y a aucune cloture
 * de part et d'autre de laquelle la situer. La fenetre ne la demande donc pas,
 * mais rien ne justifie de la refuser a qui la connait.
 *
 * <p>Objet de valeur immuable : il se construit valide ou pas du tout.
 */
public final class RecurrenceDeclaration {

    /**
     * Le nombre maximal d'ecarts qu'une declaration peut citer.
     *
     * <p>L'ecran n'en propose jamais plus : la liste soumise a relecture est
     * elle-meme plafonnee. La borne est donc sans effet sur l'usage, et elle
     * ferme un chemin d'ECRITURE non borne -- une requete forgee pouvait
     * demander des milliers de liens d'un coup.
     */
    public static final int MAX_LINKS = 50;

    private final List<UUID> previousNcIds;
    private final LocalDate manufacturedOn;
    private final ProductionReference productionReference;

    private RecurrenceDeclaration(List<UUID> previousNcIds, LocalDate manufacturedOn,
                                  ProductionReference productionReference) {
        this.previousNcIds = previousNcIds;
        this.manufacturedOn = manufacturedOn;
        this.productionReference = productionReference;
    }

    /** La declaration vide : aucun lien, aucune date. Le cas ordinaire. */
    public static RecurrenceDeclaration none() {
        return new RecurrenceDeclaration(List.of(), null, null);
    }

    /**
     * @param previousNcIds       les ecarts coches ; les doublons sont reduits,
     *                            l'ordre de saisie est conserve
     * @param manufacturedOn      la date de fabrication ; exigee des qu'un lien
     *                            est coche
     * @param productionReference le lot ou l'OF, facultatif
     */
    public static RecurrenceDeclaration of(List<UUID> previousNcIds, LocalDate manufacturedOn,
                                           ProductionReference productionReference) {
        List<UUID> liens = distincts(previousNcIds);
        if (liens.size() > MAX_LINKS) {
            throw new RecurrenceDeclarationException(
                    "Trop d'ecarts cites.",
                    List.of("Un ecart ne peut pas en repeter plus de " + MAX_LINKS
                            + " a la fois : ne cochez que ceux qui sont le meme probleme."));
        }

        if (!liens.isEmpty() && manufacturedOn == null) {
            // Le refus NOMME LE GESTE qui le leve (ADR 0148), et il sort par le
            // canal que l'ecran affiche : c'est un refus adresse au declarant,
            // pas le signalement d'un appelant casse.
            throw new RecurrenceDeclarationException(
                    "Date de fabrication manquante.",
                    List.of("Indiquez quand le produit de cet ecart a ete fabrique : "
                            + "c'est cette date qui situe la recidive avant ou apres la "
                            + "cloture de l'action corrective, donc qui dira si cette "
                            + "action a tenu."));
        }
        return new RecurrenceDeclaration(liens, manufacturedOn, productionReference);
    }

    private static List<UUID> distincts(List<UUID> bruts) {
        if (bruts == null || bruts.isEmpty()) {
            return List.of();
        }
        // LinkedHashSet : on reduit les doublons -- cocher deux fois la meme
        // case ne fait pas deux recidives, et la base le refuserait -- sans
        // melanger l'ordre, qui est celui de la liste lue a l'ecran.
        LinkedHashSet<UUID> uniques = new LinkedHashSet<>();
        for (UUID id : bruts) {
            if (id == null) {
                throw new IllegalArgumentException(
                        "Reference d'ecart anterieur absente dans la liste des recidives");
            }
            uniques.add(id);
        }
        return List.copyOf(new ArrayList<>(uniques));
    }

    /** Vrai quand au moins un ecart anterieur a ete coche. */
    public boolean declaresRecurrence() {
        return !previousNcIds.isEmpty();
    }

    public List<UUID> previousNcIds() {
        return previousNcIds;
    }

    public LocalDate manufacturedOn() {
        return manufacturedOn;
    }

    /** Le lot ou l'OF, ou {@code null} : le bouton est facultatif. */
    public ProductionReference productionReference() {
        return productionReference;
    }
}
