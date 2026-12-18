-- Rédaction de procédures assistée (ADR 0166) : la GED du client comme source.
--
-- Le registre des versions de la GED déjà versées au corpus RAG du client
-- (collection par client côté ai-service, ADR 0046 / 0049). Seule la version
-- publiée en vigueur d'un document actif y entre : c'est celle que tout membre
-- du client peut lire (ADR 0081). Une version publiée ne change plus ; elle
-- n'est versée qu'une fois, et l'empreinte du texte extrait garde la trace de
-- ce qui a été indexé.
--
-- La colonne tenant_id suffit à l'isolement : la politique RLS commune est
-- posée sur toute table qui la porte (RlsSchema).

CREATE TABLE procedure_rag_ingestions (
    id                  UUID         NOT NULL,
    tenant_id           UUID         NOT NULL,
    document_version_id UUID         NOT NULL,
    content_sha256      VARCHAR(64)  NOT NULL,
    ingested_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_procedure_rag_ingestions PRIMARY KEY (id),
    CONSTRAINT uq_procedure_rag_ingestions UNIQUE (tenant_id, document_version_id),
    CONSTRAINT fk_procedure_rag_ingestions_version FOREIGN KEY (document_version_id)
        REFERENCES document_versions (id) ON DELETE CASCADE
);
