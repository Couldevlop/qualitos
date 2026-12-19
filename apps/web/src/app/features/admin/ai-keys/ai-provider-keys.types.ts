/** Les fournisseurs externes, seuls à prendre une clé : le modèle local n'en a pas. */
export type AiKeyedProvider = 'anthropic' | 'mistral';

/** La console d'où la clé se règle : celle de l'éditeur, ou celle d'un client. */
export type AiKeyScope = 'platform' | 'tenant';

/**
 * Ce que le serveur dit d'une clé (ADR 0169). Jamais la clé elle-même : ni en
 * clair, ni chiffrée. Ses quatre derniers caractères suffisent à reconnaître
 * celle qu'on a saisie.
 */
export interface AiProviderKeyView {
  provider: AiKeyedProvider;
  configured: boolean;
  lastFour: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

export interface AiProviderKeyListing {
  scope: 'PLATFORM' | 'TENANT';
  /** Faux quand l'installation n'a pas de clé maître : rien ne peut s'enregistrer. */
  vaultAvailable: boolean;
  keys: AiProviderKeyView[];
}
