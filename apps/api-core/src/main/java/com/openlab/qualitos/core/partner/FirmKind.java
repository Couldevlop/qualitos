package com.openlab.qualitos.core.partner;

/**
 * Le genre d'un cabinet (ADR 0158 §7).
 *
 * <p>{@code PUBLISHER} désigne l'équipe de l'éditeur : paramétrage, reprise de
 * données, assistance. Elle entre chez un client comme un cabinet, sur son
 * accord, et jamais par un compte ordinaire créé chez lui. Un seul cabinet porte
 * ce genre.
 */
public enum FirmKind {
    PARTNER,
    PUBLISHER
}
