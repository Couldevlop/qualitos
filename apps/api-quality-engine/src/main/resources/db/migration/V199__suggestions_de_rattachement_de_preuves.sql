-- LES SUGGESTIONS DE RATTACHEMENT DE PREUVES ENTRE NORMES (ADR 0165).
--
-- Une preuve posée sur ISO 9001 §5.2 ne compte pas pour ISO 14001 §5.2. Quand
-- une preuve de type document est rattachée à une clause, le catalogue de
-- correspondances (norm_clause_mapping, V53) désigne les clauses équivalentes
-- des autres normes adoptées, et l'IA dit si le document y répond. Ce registre
-- garde ce qu'elle propose, et la décision humaine qui suit.
--
-- POURQUOI UNE TABLE A PART, et non un statut de plus sur requirement_evidences :
-- une suggestion ne doit entrer dans AUCUN calcul de conformité tant qu'elle
-- n'est pas validée. Le calcul d'alignement compte toute ligne de
-- requirement_evidences ; une suggestion y glisserait au premier oubli de filtre.
-- Ici, seule une acceptation crée les preuves ordinaires, une par exigence de
-- la clause visée, par le chemin habituel du Standards Hub.
--
-- LA VERSION DU DOCUMENT est figée sur la ligne : l'IA a lu CETTE version, la
-- décision porte sur elle, et le journal d'audit le dit.
CREATE TABLE standard_evidence_suggestions (
    id                       UUID          NOT NULL,
    tenant_id                UUID          NOT NULL,

    -- ---- La preuve d'origine ---------------------------------------------
    source_evidence_id       UUID          NOT NULL,
    source_adoption_id       UUID          NOT NULL,
    source_standard_code     VARCHAR(100)  NOT NULL,
    source_clause_code       VARCHAR(30)   NOT NULL,

    -- ---- Le document lu, et sa version -----------------------------------
    document_id              UUID          NOT NULL,
    document_title           VARCHAR(500)  NOT NULL,
    document_version_id      UUID          NOT NULL,
    document_version_number  INTEGER       NOT NULL,
    document_version_status  VARCHAR(20),
    document_signed          BOOLEAN       NOT NULL DEFAULT FALSE,
    document_content_hash    VARCHAR(64),

    -- ---- La clause visée et le lien du catalogue -------------------------
    target_adoption_id       UUID          NOT NULL,
    target_standard_code     VARCHAR(100)  NOT NULL,
    target_clause_code       VARCHAR(30)   NOT NULL,
    link_type                VARCHAR(20)   NOT NULL,

    -- ---- Le verdict de l'IA (absent pour un lien seulement « Liée ») -------
    verdict                  VARCHAR(20),
    confidence               INTEGER,
    justification            TEXT,
    passage                  TEXT,
    -- Nul quand le format du document ne connaît pas de pages.
    passage_page             INTEGER,
    -- « Ce qui manque », en liste JSON.
    missing_json             TEXT,
    -- Vrai quand le document, trop long, n'a été lu qu'en tête.
    text_truncated           BOOLEAN       NOT NULL DEFAULT FALSE,

    -- ---- La décision -------------------------------------------------------
    --   PENDING          « Suggéré » : n'entre dans aucun calcul
    --   ACCEPTED         accepté : les preuves ordinaires sont posées
    --   ACCEPTED_PARTIAL accepté comme partiel, ce qui manque est noté
    --   REFUSED          refusé, avec son motif
    --   NOT_PROPOSED     lien du catalogue seulement « Liée » : signalé, jamais proposé
    status                   VARCHAR(20)   NOT NULL,
    refusal_reason           VARCHAR(30),
    decided_by               UUID,
    decided_at               TIMESTAMPTZ,
    created_at               TIMESTAMPTZ   NOT NULL,
    -- Verrou optimiste : accepter et refuser en même temps ne peuvent aboutir
    -- tous deux ; la seconde décision échoue et ses preuves sont annulées.
    version                  BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT pk_standard_evidence_suggestions PRIMARY KEY (id),
    -- Une preuve ne se propose qu'une fois par clause visée : une seconde
    -- analyse de la même preuve ne redemande rien à l'IA.
    CONSTRAINT uk_evidence_suggestion_target
        UNIQUE (tenant_id, source_evidence_id, target_standard_code, target_clause_code),
    CONSTRAINT chk_evidence_suggestion_status
        CHECK (status IN ('PENDING','ACCEPTED','ACCEPTED_PARTIAL','REFUSED','NOT_PROPOSED')),
    CONSTRAINT chk_evidence_suggestion_link
        CHECK (link_type IN ('EQUIVALENT','COVERS','RELATED')),
    CONSTRAINT chk_evidence_suggestion_verdict
        CHECK (verdict IS NULL OR verdict IN ('FITS','PARTIAL')),
    CONSTRAINT chk_evidence_suggestion_confidence
        CHECK (confidence IS NULL OR confidence BETWEEN 0 AND 100),
    CONSTRAINT chk_evidence_suggestion_refusal
        CHECK (refusal_reason IS NULL OR refusal_reason IN ('INSUFFICIENT_CONTENT','OUT_OF_SCOPE','OTHER')),
    -- Un lien « Liée » n'a ni verdict ni décision ; une proposition a son verdict.
    CONSTRAINT chk_evidence_suggestion_shape
        CHECK ((status = 'NOT_PROPOSED' AND verdict IS NULL AND link_type = 'RELATED')
            OR (status <> 'NOT_PROPOSED' AND verdict IS NOT NULL AND link_type <> 'RELATED')),
    -- Un refus porte son motif, et seul un refus en porte un.
    CONSTRAINT chk_evidence_suggestion_refusal_reason
        CHECK ((status = 'REFUSED') = (refusal_reason IS NOT NULL))
);

CREATE INDEX idx_evidence_suggestion_tenant_created
    ON standard_evidence_suggestions (tenant_id, created_at DESC);

COMMENT ON TABLE standard_evidence_suggestions IS
    'Standards Hub — suggestions de rattachement d''une preuve aux clauses équivalentes d''autres normes (ADR 0165).';

-- LES ANALYSES RESTÉES SANS PROPOSITION.
--
-- Quand l'IA conclut « ne convient pas », ou que sa réponse est écartée (passage
-- introuvable, réponse incomplète ou absente), rien n'est proposé — et rien ne
-- doit l'être. Sans trace, chaque nouvelle analyse de la même preuve resoumettait
-- pourtant la même version du document à l'IA, et n'importe quel utilisateur
-- pouvait épuiser ainsi le quota et le disjoncteur IA de son organisation
-- (ADR 0017). Cette table garde la seule clé de ce qui a été lu : ni verdict, ni
-- justification. Elle ne s'affiche nulle part et n'entre dans aucun compte ;
-- une nouvelle version du document se réanalyse.
CREATE TABLE standard_evidence_unproposed_analyses (
    id                       UUID          NOT NULL,
    tenant_id                UUID          NOT NULL,
    source_evidence_id       UUID          NOT NULL,
    target_standard_code     VARCHAR(100)  NOT NULL,
    target_clause_code       VARCHAR(30)   NOT NULL,
    document_version_id      UUID          NOT NULL,
    analyzed_at              TIMESTAMPTZ   NOT NULL,

    CONSTRAINT pk_standard_evidence_unproposed_analyses PRIMARY KEY (id),
    CONSTRAINT uk_evidence_unproposed_analysis
        UNIQUE (tenant_id, source_evidence_id, target_standard_code, target_clause_code, document_version_id)
);

COMMENT ON TABLE standard_evidence_unproposed_analyses IS
    'Standards Hub — analyses de preuve restées sans proposition, pour ne pas resolliciter l''IA sur la même version (ADR 0165).';
