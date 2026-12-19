package com.openlab.qualitos.quality.airouting.application;

/**
 * Port : chiffre et déchiffre une clé de fournisseur d'IA au repos (ADR 0169).
 *
 * <p>La clé maître ne vit pas en base : sans elle, une copie volée de la table ne
 * livre que des chiffrés. Quand elle manque sur une installation, le coffre
 * REFUSE — il n'écrit rien en clair, et ne fait pas semblant de relire.
 */
public interface AiKeyCipher {

    /** La clé maître est configurée : on peut enregistrer et relire des clés. */
    boolean available();

    /** @throws AiKeyVaultUnavailableException sans clé maître */
    String encrypt(String clear);

    /**
     * @throws AiKeyVaultUnavailableException sans clé maître
     * @throws IllegalStateException          si le chiffré a été altéré ou vient d'une autre clé maître
     */
    String decrypt(String cipherText);
}
