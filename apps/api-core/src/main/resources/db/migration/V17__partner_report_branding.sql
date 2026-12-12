-- =============================================================================
-- V17 : Les rapports aux couleurs du cabinet (ADR 0160)
-- =============================================================================
--
-- CE QUE CETTE MIGRATION REVIENT SUR. La V11 puis la V13 (ADR 0125) avaient
-- écarté tout habillage d'un cabinet : « un client a un espace à habiller, un
-- cabinet n'en a pas », et des colonnes de marque qui ne s'afficheraient nulle
-- part se rempliraient quand même. Le raisonnement tenait : rien ne les lisait.
--
-- Il ne tient plus parce qu'un écran les lit désormais : le rapport signé
-- produit par un consultant en session déléguée chez un client (ADR 0158)
-- porte le logo et la couleur de son cabinet, si le client l'a accepté. La
-- marque d'un cabinet a donc enfin un endroit où s'afficher, et quelqu'un
-- (l'éditeur) qui la relit dans sa console avant qu'elle n'y parte.
--
-- POURQUOI UNE TABLE À PART, et non trois colonnes de plus sur partner_firms.
-- La raison de V10 pour les clients vaut ici : le logo pèse jusqu'à 512 Kio, la
-- liste des cabinets se lit page par page dans la console. Ranger les octets
-- dans partner_firms les ferait transporter à chaque lecture de la liste.
--
-- LE CONSENTEMENT DU CLIENT porte sur l'accord, pas sur le cabinet : c'est le
-- client qui décide si les rapports établis chez LUI portent la marque d'un
-- tiers, accord par accord. Sans ligne, c'est non : un accord déjà accordé ne
-- se met pas à habiller les rapports du client sans qu'il l'ait demandé.

CREATE TABLE partner_firm_brands (
    firm_id            UUID         NOT NULL,

    -- La couleur de marque, en notation longue. Sa lisibilité sur le blanc
    -- d'un rapport est vérifiée par l'application (WCAG 2.2 AA, 4,5:1) ; la
    -- base ne tient que la forme.
    brand_color        VARCHAR(7),

    -- Le logo. Les quatre colonnes vont ensemble : un logo sans octets, ou des
    -- octets sans type, ne s'imprimerait pas.
    logo_content_type  VARCHAR(32),
    logo_size_bytes    INTEGER,
    logo_sha256        CHAR(64),
    logo_content       BYTEA,

    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_partner_firm_brands PRIMARY KEY (firm_id),
    CONSTRAINT fk_partner_firm_brands_firm
        FOREIGN KEY (firm_id) REFERENCES partner_firms (id) ON DELETE CASCADE,
    CONSTRAINT chk_partner_firm_brands_color
        CHECK (brand_color IS NULL OR brand_color ~ '^#[0-9A-F]{6}$'),
    -- PNG et JPEG seulement, à la différence du logo d'un client (V10) : ce
    -- logo-ci est fait pour être imprimé dans un PDF, et PDFBox n'y incruste
    -- pas le WebP sans une dépendance de plus.
    CONSTRAINT chk_partner_firm_brands_logo_type
        CHECK (logo_content_type IS NULL OR logo_content_type IN ('image/png', 'image/jpeg')),
    -- La même borne que LogoPolicy.MAX_BYTES.
    CONSTRAINT chk_partner_firm_brands_logo_size
        CHECK (logo_size_bytes IS NULL OR (logo_size_bytes > 0 AND logo_size_bytes <= 524288)),
    CONSTRAINT chk_partner_firm_brands_logo_sha256
        CHECK (logo_sha256 IS NULL OR logo_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_partner_firm_brands_logo_complete
        CHECK ((logo_content IS NULL AND logo_content_type IS NULL
                    AND logo_size_bytes IS NULL AND logo_sha256 IS NULL)
            OR (logo_content IS NOT NULL AND logo_content_type IS NOT NULL
                    AND logo_size_bytes IS NOT NULL AND logo_sha256 IS NOT NULL))
);

CREATE TRIGGER trg_partner_firm_brands_updated_at
    BEFORE UPDATE ON partner_firm_brands
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

COMMENT ON TABLE partner_firm_brands IS
    'Logo et couleur d''un cabinet, imprimés sur les rapports des clients qui l''ont accepté';

-- RLS : comme partner_firms, cette table ne porte pas de tenant_id. C'est une
-- donnée de plateforme, écrite par l'éditeur seul et lue pour un client
-- uniquement à travers un accord de CE client (ADR 0160).

-- Le consentement du client, accord par accord. Une table et non une colonne de
-- partner_engagements : le consentement est une DÉCISION, et une décision se
-- date et se signe (qui l'a prise, quand). Une ligne absente vaut « non ».

CREATE TABLE partner_engagement_cobrandings (
    engagement_id  UUID         NOT NULL,
    tenant_id      UUID         NOT NULL,
    allowed        BOOLEAN      NOT NULL,
    decided_by     UUID,
    decided_at     TIMESTAMPTZ  NOT NULL,

    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_partner_engagement_cobrandings PRIMARY KEY (engagement_id),
    CONSTRAINT fk_partner_engagement_cobrandings_engagement
        FOREIGN KEY (engagement_id) REFERENCES partner_engagements (id) ON DELETE CASCADE,
    CONSTRAINT fk_partner_engagement_cobrandings_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE
);

CREATE TRIGGER trg_partner_engagement_cobrandings_updated_at
    BEFORE UPDATE ON partner_engagement_cobrandings
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- Donnée d'un client : sous la même politique que l'accord qu'elle complète.
ALTER TABLE partner_engagement_cobrandings ENABLE ROW LEVEL SECURITY;

CREATE POLICY partner_engagement_cobrandings_isolation_policy ON partner_engagement_cobrandings
    FOR ALL
    USING (tenant_id::TEXT = current_setting('app.tenant_id', TRUE)
        OR current_setting('app.bypass_rls', TRUE) = 'true');

COMMENT ON TABLE partner_engagement_cobrandings IS
    'Le client accepte, ou non, que les rapports établis sous cet accord portent la marque du cabinet';
