package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarityCriteria;

import java.util.List;
import java.util.UUID;

/**
 * Port -- la recherche des ecarts passes a soumettre a relecture.
 *
 * <p><b>Le perimetre est celui que fixe la specification : les ecarts
 * EXTERNES</b> (« cherchees dans le backlog des NC Ext »). C'est coherent avec
 * ce que la mecanique sert a juger : une reclamation client qui revient sur le
 * meme produit avec le meme constat. L'adaptateur porte ce filtre, parce que
 * c'est lui qui connait la facon dont l'origine d'un ecart est rangee.
 *
 * <p>L'ecart en cours de declaration est exclu quand il existe deja : a la
 * creation il n'a pas encore d'identite, a la modification il en a une, et il
 * ne doit pas se proposer a lui-meme.
 */
public interface SimilarNcPort {

    /**
     * @param excludeNcId l'ecart a ne pas se proposer a lui-meme, ou
     *                    {@code null} a la creation
     * @param limit       plafond de lecture. Ce n'est pas un choix de confort :
     *                    cette requete part a chaque changement de produit dans
     *                    la fenetre de creation, donc sur un chemin chaud
     *                    (CLAUDE.md §22 #8). Les ecarts les plus RECENTS sont
     *                    rendus d'abord -- ce sont eux qu'un declarant reconnait.
     */
    List<SimilarNc> findSimilar(UUID tenantId, SimilarityCriteria criteria,
                                UUID excludeNcId, int limit);

    /**
     * Un ecart passe, tel que la liste doit le montrer.
     *
     * <p>La specification impose le TITRE a cote de la reference, « en petit en
     * bas de la reference », et elle en donne la raison : « pour forcer les gens
     * a les relire avant de finaliser la creation ». Une reference seule ne se
     * relit pas -- elle se coche sans etre lue. Le titre est donc une donnee
     * fonctionnelle de cette liste, pas un ornement.
     */
    record SimilarNc(UUID id, String reference, String title, String severity,
                     String productLabel) {
    }
}
