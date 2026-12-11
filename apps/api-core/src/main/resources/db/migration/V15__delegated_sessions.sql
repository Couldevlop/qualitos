-- =============================================================================
-- V15 : La session déléguée d'un consultant chez un client (ADR 0158),
--       et le genre d'un cabinet (partenaire, ou équipe de l'éditeur)
-- =============================================================================
--
-- L'accord (V11) dit qu'un cabinet PEUT entrer chez un client. La session dit
-- qu'une personne de ce cabinet y EST entrée, quand, jusqu'à quand, et qui y a
-- mis fin. C'est la ligne que le jeton de délégation désigne, et c'est elle qui
-- fait foi à chaque requête : la terminer ferme l'accès pour la requête
-- suivante, sans attendre l'échéance du jeton.

-- -----------------------------------------------------------------------------
-- partner_firms.kind — l'équipe de l'éditeur passe par le même chemin
-- -----------------------------------------------------------------------------
--
-- PUBLISHER désigne l'équipe de l'éditeur (paramétrage, reprise de données,
-- assistance) : elle entre chez un client comme un cabinet, sur son accord, et
-- jamais par un compte ordinaire créé chez lui. Un seul cabinet peut le porter :
-- deux « supports de l'éditeur » rendraient ambigu ce que le client accorde.

ALTER TABLE partner_firms
    ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'PARTNER';

ALTER TABLE partner_firms
    ADD CONSTRAINT chk_partner_firms_kind CHECK (kind IN ('PARTNER', 'PUBLISHER'));

CREATE UNIQUE INDEX uq_partner_firms_publisher
    ON partner_firms (kind)
    WHERE kind = 'PUBLISHER';

-- -----------------------------------------------------------------------------
-- delegated_sessions
-- -----------------------------------------------------------------------------
--
-- Les noms (client, cabinet, consultant) sont FIGÉS à l'ouverture : la piste
-- d'audit doit dire qui a agi ce jour-là, et l'annuaire du client ne connaît
-- pas le consultant.

CREATE TABLE delegated_sessions (
    id               UUID         NOT NULL,
    tenant_id        UUID         NOT NULL,
    tenant_name      VARCHAR(255),
    engagement_id    UUID         NOT NULL,
    firm_id          UUID         NOT NULL,
    firm_name        VARCHAR(255),
    firm_kind        VARCHAR(16)  NOT NULL,
    consultant_id    UUID         NOT NULL,
    account_id       UUID         NOT NULL,
    consultant_name  VARCHAR(255),
    scope            VARCHAR(16)  NOT NULL,
    opened_at        TIMESTAMPTZ  NOT NULL,
    expires_at       TIMESTAMPTZ  NOT NULL,
    ended_at         TIMESTAMPTZ,
    ended_by         UUID,
    end_reason       VARCHAR(32),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_delegated_sessions PRIMARY KEY (id),
    CONSTRAINT fk_delegated_sessions_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE,
    CONSTRAINT fk_delegated_sessions_engagement
        FOREIGN KEY (engagement_id) REFERENCES partner_engagements (id) ON DELETE CASCADE,
    CONSTRAINT chk_delegated_sessions_scope
        CHECK (scope IN ('READ', 'INTERVENE')),
    CONSTRAINT chk_delegated_sessions_kind
        CHECK (firm_kind IN ('PARTNER', 'PUBLISHER')),
    CONSTRAINT chk_delegated_sessions_reason
        CHECK (end_reason IS NULL OR end_reason IN ('CLOSED_BY_DELEGATE', 'REVOKED_BY_CUSTOMER')),
    -- Une fin a toujours un motif, et un motif une fin : sinon on ne saurait
    -- plus distinguer une session reprise par le client d'une session quittée.
    CONSTRAINT chk_delegated_sessions_end
        CHECK ((ended_at IS NULL) = (end_reason IS NULL)),
    -- Huit heures au plus (ADR 0158 §3), et jamais une échéance avant l'ouverture.
    CONSTRAINT chk_delegated_sessions_period
        CHECK (expires_at > opened_at AND expires_at <= opened_at + INTERVAL '8 hours')
);

CREATE INDEX idx_delegated_sessions_tenant ON delegated_sessions (tenant_id, opened_at DESC);
CREATE INDEX idx_delegated_sessions_account ON delegated_sessions (account_id, expires_at)
    WHERE ended_at IS NULL;

CREATE TRIGGER trg_delegated_sessions_updated_at
    BEFORE UPDATE ON delegated_sessions
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

ALTER TABLE delegated_sessions ENABLE ROW LEVEL SECURITY;

CREATE POLICY delegated_sessions_isolation_policy ON delegated_sessions
    FOR ALL
    USING (tenant_id::TEXT = current_setting('app.tenant_id', TRUE)
        OR current_setting('app.bypass_rls', TRUE) = 'true');

COMMENT ON TABLE delegated_sessions IS
    'Session déléguée : un consultant agit chez un client, borné par l''accord et par 8 heures';
