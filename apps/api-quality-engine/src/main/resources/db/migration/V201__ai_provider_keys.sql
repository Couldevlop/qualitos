-- Clés des fournisseurs d'IA saisies dans les consoles (ADR 0169).
--
-- Deux portées, dites EXPLICITEMENT par la colonne `scope` :
--   * PLATFORM — saisie par le super-administrateur, une par fournisseur externe ;
--     sert les clients qui n'ont pas la leur. `tenant_id` est NUL.
--   * TENANT   — saisie par l'administrateur d'un client (« bring your own key ») ;
--     prime pour ce client. `tenant_id` est celui du jeton (§18.2 n° 2).
--
-- La portée n'est pas déduite d'un tenant_id nul : pour l'isolation par la base
-- (ADR 0086, RlsSchema), une ligne sans client est une ligne PARTAGÉE, lisible —
-- et inscriptible — depuis toute session de client. La contrainte
-- ck_ai_provider_keys_scope_tenant fait vérifier par la base que la portée et le
-- client concordent, et les deux index uniques partiels qu'il n'y a qu'une clé
-- par fournisseur pour la plateforme, et qu'une par fournisseur pour un client.
--
-- La clé n'est JAMAIS en clair : `key_cipher` porte le chiffré AES-256-GCM
-- (SecretCipher, clé maître QUALITOS_AI_KEYS_SECRET_KEY, hors base), et
-- `key_last4` ses quatre derniers caractères, seule partie jamais réaffichée.
-- Le modèle local (ollama) n'a pas de clé : il est exclu par la base.

CREATE TABLE ai_provider_keys (
    id          UUID          NOT NULL,
    scope       VARCHAR(10)   NOT NULL,
    tenant_id   UUID,
    provider    VARCHAR(20)   NOT NULL,
    key_cipher  VARCHAR(2048) NOT NULL,
    key_last4   VARCHAR(4)    NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    updated_by  UUID          NOT NULL,

    CONSTRAINT pk_ai_provider_keys PRIMARY KEY (id),
    CONSTRAINT ck_ai_provider_keys_scope CHECK (scope IN ('PLATFORM', 'TENANT')),
    CONSTRAINT ck_ai_provider_keys_scope_tenant CHECK (
        (scope = 'PLATFORM' AND tenant_id IS NULL)
        OR (scope = 'TENANT' AND tenant_id IS NOT NULL)),
    CONSTRAINT ck_ai_provider_keys_provider CHECK (provider IN ('anthropic', 'mistral')),
    CONSTRAINT ck_ai_provider_keys_last4 CHECK (char_length(key_last4) = 4)
);

CREATE UNIQUE INDEX ux_ai_provider_keys_platform
    ON ai_provider_keys (provider) WHERE scope = 'PLATFORM';

CREATE UNIQUE INDEX ux_ai_provider_keys_tenant
    ON ai_provider_keys (tenant_id, provider) WHERE scope = 'TENANT';

COMMENT ON TABLE ai_provider_keys IS
    'Clés des fournisseurs d''IA externes, chiffrées (ADR 0169). PLATFORM : tenant_id nul ; TENANT : clé propre du client.';
COMMENT ON COLUMN ai_provider_keys.key_cipher IS
    'Chiffré AES-256-GCM base64 (SecretCipher, clé maître QUALITOS_AI_KEYS_SECRET_KEY). Jamais la clé en clair.';

-- Le compte en lecture seule du NLQ reçoit SELECT sur toute table du schéma
-- (privilèges par défaut, infra/k8s/deps/10-postgres.yaml). Il n'a rien à lire
-- ici, même chiffré : on le lui retire explicitement.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'qualitos_nlq_ro') THEN
        REVOKE ALL ON ai_provider_keys FROM qualitos_nlq_ro;
    END IF;
END
$$;
