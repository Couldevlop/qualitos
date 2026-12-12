package com.openlab.qualitos.core.partner;

/**
 * Ce qu'un cabinet a le droit de faire chez un client.
 *
 * <p>Deux valeurs, pas davantage. Un catalogue de droits fins serait un second
 * systeme d'habilitations a cote de celui du client (§16), avec ses propres
 * trous. Le consultant n'est pas un membre du client (ADR 0106 §7) : en
 * session deleguee, chaque portee lui donne un role metier fixe du client
 * ({@code auditor} pour READ, {@code quality_manager} pour INTERVENE), borne par
 * la matrice des droits de ce client (ADR 0158 §5). L'accord dit seulement s'il
 * peut ecrire, ou seulement regarder.
 */
public enum EngagementScope {

    /** Le cabinet consulte, et n'ecrit rien. */
    READ,

    /** Le cabinet intervient, dans les limites de ses droits metier. */
    INTERVENE
}
