package com.openlab.qualitos.quality.export.web;

/**
 * CE QUE LE DEMANDEUR NOMME, ASSAINI : le nom du fichier et celui de l'onglet.
 *
 * <p>Ces deux noms viennent du navigateur, parce que ce sont les seuls mots du
 * classeur que le serveur ne porte pas. Ils entrent donc dans un en-tête HTTP
 * et dans la structure d'un fichier Excel, et tous deux sont attaquables :
 *
 * <ul>
 *   <li><b>Injection d'en-tête</b> : un retour chariot dans le nom de fichier
 *       coupe {@code Content-Disposition} et laisse écrire les en-têtes
 *       suivants. Le guillemet suffit aussi : il ferme le paramètre
 *       {@code filename}.</li>
 *   <li><b>Traversée de chemin</b> : {@code ../../etc/passwd} proposé comme nom
 *       de téléchargement.</li>
 *   <li><b>Refus d'Excel</b> : un nom d'onglet contenant {@code : \ / ? * [ ]},
 *       ou dépassant 31 caractères, fait échouer l'écriture ENTIÈRE. Un
 *       classeur vide pour un nom d'onglet.</li>
 * </ul>
 *
 * <p>Partagé, et non recopié par module : c'est du code de sécurité, et deux
 * copies dérivent — l'une se corrige, l'autre reste.
 */
public final class ExportHeaders {

    /** Ce qu'Excel refuse dans un nom d'onglet. */
    private static final String INTERDITS_ONGLET = ":\\/?*[]";

    /** La longueur qu'Excel accepte pour un nom d'onglet. */
    private static final int ONGLET_MAX = 31;

    /** Ce qui COUPE un en-tête HTTP, et permet donc d'en injecter d'autres. */
    private static final String COUPE_ENTETE = "\r\n\t\"";

    /** Ce qui ferait sortir du dossier de téléchargement. */
    private static final String CHEMIN = "/\\";

    private ExportHeaders() {
    }

    /**
     * Un nom d'onglet qu'Excel accepte.
     *
     * <p>On corrige plutôt que de refuser : un nom d'onglet est un détail de
     * présentation, et refuser l'extraction entière pour un crochet ferait
     * perdre le travail de celui qui l'a demandée.
     */
    public static String onglet(String propose, String parDefaut) {
        if (propose == null || propose.isBlank()) {
            return parDefaut;
        }
        String propre = sans(propose.strip(), INTERDITS_ONGLET, ' ').strip();
        if (propre.isBlank()) {
            return parDefaut;
        }
        return propre.length() > ONGLET_MAX ? propre.substring(0, ONGLET_MAX).strip() : propre;
    }

    /**
     * Un nom de fichier qui ne peut pas couper l'en-tête.
     *
     * <p>Les coupeurs sont EFFACÉS (rien ne les remplace, pour ne pas inventer
     * de caractère), les séparateurs de chemin remplacés par un tiret — ce qui
     * laisse voir ce qui avait été proposé plutôt que de le faire disparaître.
     */
    public static String nomDeFichier(String propose, String parDefaut, String extension) {
        if (propose == null || propose.isBlank()) {
            return parDefaut;
        }
        String propre = sans(sans(propose.strip(), COUPE_ENTETE, (char) 0), CHEMIN, '-');
        if (propre.isBlank()) {
            return parDefaut;
        }
        return propre.endsWith(extension) ? propre : propre + extension;
    }

    /**
     * Le texte privé de ces caractères.
     *
     * <p>Sans expression régulière : une classe de caractères se relit mal dès
     * qu'elle contient l'antislash et le crochet, et c'est précisément ce qu'il
     * faut écarter ici. Un remplaçant nul efface au lieu de remplacer.
     */
    private static String sans(String texte, String interdits, char remplacant) {
        StringBuilder propre = new StringBuilder(texte.length());
        for (char c : texte.toCharArray()) {
            if (interdits.indexOf(c) < 0) {
                propre.append(c);
            } else if (remplacant != 0) {
                propre.append(remplacant);
            }
        }
        return propre.toString();
    }
}
