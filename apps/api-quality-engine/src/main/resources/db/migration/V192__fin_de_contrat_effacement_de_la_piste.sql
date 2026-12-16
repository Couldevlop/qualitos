-- Fin de contrat d'un client (ADR 0163) : l'export puis l'effacement certifié.
--
-- Deux choses ici.
--
-- 1. Le registre des travaux de fin de contrat (export, effacement) que le
--    moteur exécute en tâche de fond. La colonne s'appelle target_tenant_id,
--    PAS tenant_id : la découverte des tables d'un client (politique RLS,
--    empreinte d'effacement) se fait sur le nom tenant_id, et ce registre doit
--    survivre à l'effacement qu'il raconte.
--
-- 2. La levée, pour UN client et dans UNE transaction, de la protection
--    d'ajout seul de sa piste d'audit (V62, V157). Elle ne passe que par la
--    fonction audit_guard.erase_tenant_audit_trail, exécutée sous le rôle
--    propriétaire, qui inscrit d'abord la levée dans audit_guard.
--    audit_trail_erasures (client, transaction, acteur, date) puis efface. Les
--    déclencheurs ne laissent passer une suppression que si cette inscription
--    existe pour le client de la ligne ET pour la transaction en cours
--    (txid_current) : une autre transaction, un autre client, ou une
--    suppression ordinaire restent refusés comme avant.
--
--    La fonction refuse en outre tout client qui n'a pas, au registre
--    ci-dessus, un export abouti depuis trente jours et un effacement en cours.
--
--    Ce que cela ne fait pas : le rôle applicatif peut appeler la fonction (il
--    le doit, c'est lui qui exécute la purge). La levée n'est donc pas
--    interdite au rôle applicatif ; elle est rendue explicite, limitée à un
--    client par appel, et inscrite dans une table qu'il ne peut ni modifier ni
--    effacer (schéma audit_guard, propriété du propriétaire des migrations).

CREATE TABLE tenant_offboarding_jobs (
    id               UUID         NOT NULL,
    target_tenant_id UUID         NOT NULL,
    kind             VARCHAR(16)  NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    actor            VARCHAR(64),
    started_at       TIMESTAMPTZ  NOT NULL,
    finished_at      TIMESTAMPTZ,
    failure_reason   TEXT,
    result_json      TEXT,
    CONSTRAINT pk_tenant_offboarding_jobs PRIMARY KEY (id),
    CONSTRAINT chk_offboarding_job_kind   CHECK (kind IN ('EXPORT', 'PURGE')),
    CONSTRAINT chk_offboarding_job_status CHECK (status IN ('RUNNING', 'DONE', 'FAILED'))
);

CREATE INDEX idx_offboarding_jobs_target ON tenant_offboarding_jobs (target_tenant_id, kind, started_at DESC);

COMMENT ON TABLE tenant_offboarding_jobs IS
    'Travaux de fin de contrat (ADR 0163). Survit a l''effacement : target_tenant_id n''est pas tenant_id.';

CREATE SCHEMA IF NOT EXISTS audit_guard;

CREATE TABLE audit_guard.audit_trail_erasures (
    id                BIGSERIAL    NOT NULL,
    target_tenant_id  UUID         NOT NULL,
    txid              BIGINT       NOT NULL,
    actor             TEXT         NOT NULL,
    erased_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    events_deleted    BIGINT,
    counters_deleted  BIGINT,
    receipts_deleted  BIGINT,
    CONSTRAINT pk_audit_trail_erasures PRIMARY KEY (id)
);

CREATE INDEX idx_audit_trail_erasures_tx ON audit_guard.audit_trail_erasures (txid, target_tenant_id);

COMMENT ON TABLE audit_guard.audit_trail_erasures IS
    'Chaque levee de la protection d''ajout seul d''une piste d''audit client, pour une transaction (ADR 0163).';

-- La levée est-elle inscrite pour ce client, dans cette transaction ?
-- SECURITY DEFINER : les déclencheurs s'exécutent sous le rôle de l'appelant,
-- qui n'a aucun droit sur le schéma audit_guard.
CREATE OR REPLACE FUNCTION audit_guard.erasure_authorized(p_tenant UUID)
RETURNS BOOLEAN
LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
AS $$
    SELECT EXISTS (SELECT 1
                     FROM audit_guard.audit_trail_erasures
                    WHERE target_tenant_id = p_tenant
                      AND txid = txid_current());
$$;

CREATE OR REPLACE FUNCTION audit_guard.erase_tenant_audit_trail(p_tenant UUID, p_actor TEXT)
RETURNS TABLE (events_deleted BIGINT, counters_deleted BIGINT, receipts_deleted BIGINT)
LANGUAGE plpgsql SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    v_id       BIGINT;
    v_events   BIGINT;
    v_counters BIGINT;
    v_receipts BIGINT;
BEGIN
    IF p_tenant IS NULL OR p_actor IS NULL OR length(trim(p_actor)) = 0 THEN
        RAISE EXCEPTION 'Effacement de piste d''audit : client et acteur obligatoires'
            USING ERRCODE = '22023';
    END IF;

    -- La levée n'est accordée qu'à une fin de contrat en cours d'effacement :
    -- un export abouti depuis au moins trente jours ET un effacement en cours,
    -- tous deux inscrits au registre des travaux. Sans cela, refus.
    IF NOT EXISTS (SELECT 1 FROM public.tenant_offboarding_jobs
                    WHERE target_tenant_id = p_tenant AND kind = 'EXPORT' AND status = 'DONE'
                      AND finished_at <= now() - INTERVAL '30 days')
       OR NOT EXISTS (SELECT 1 FROM public.tenant_offboarding_jobs
                       WHERE target_tenant_id = p_tenant AND kind = 'PURGE' AND status = 'RUNNING') THEN
        RAISE EXCEPTION 'Effacement de piste d''audit refuse : aucune fin de contrat en cours d''effacement pour le client %', p_tenant
            USING ERRCODE = '42501';
    END IF;

    INSERT INTO audit_guard.audit_trail_erasures (target_tenant_id, txid, actor)
    VALUES (p_tenant, txid_current(), p_actor)
    RETURNING id INTO v_id;

    DELETE FROM public.anchor_receipts WHERE tenant_id = p_tenant;
    GET DIAGNOSTICS v_receipts = ROW_COUNT;
    DELETE FROM public.audit_events WHERE tenant_id = p_tenant;
    GET DIAGNOSTICS v_events = ROW_COUNT;
    DELETE FROM public.audit_event_counters WHERE tenant_id = p_tenant;
    GET DIAGNOSTICS v_counters = ROW_COUNT;

    UPDATE audit_guard.audit_trail_erasures
       SET events_deleted = v_events, counters_deleted = v_counters, receipts_deleted = v_receipts
     WHERE id = v_id;

    RETURN QUERY SELECT v_events, v_counters, v_receipts;
END;
$$;

-- L'appel est réservé au propriétaire et au rôle applicatif, à qui RlsSchema
-- l'accorde au démarrage. La vérification, elle, reste ouverte : les
-- déclencheurs l'appellent sous le rôle de l'appelant.
REVOKE ALL ON FUNCTION audit_guard.erase_tenant_audit_trail(UUID, TEXT) FROM PUBLIC;
GRANT USAGE ON SCHEMA audit_guard TO PUBLIC;
GRANT EXECUTE ON FUNCTION audit_guard.erasure_authorized(UUID) TO PUBLIC;

-- Les trois déclencheurs repris de V62 et V157, à l'identique, précédés de la
-- seule exception : une SUPPRESSION levée pour ce client dans cette
-- transaction.

CREATE OR REPLACE FUNCTION anchor_receipts_immutable() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' AND audit_guard.erasure_authorized(OLD.tenant_id) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'anchor_receipts is append-only (UPDATE/DELETE forbidden)';
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION audit_counter_no_delete()
RETURNS TRIGGER AS $$
BEGIN
    IF audit_guard.erasure_authorized(OLD.tenant_id) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION
        'Le compteur du journal d''audit ne se supprime pas (client %).', OLD.tenant_id
        USING ERRCODE = '42501';
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION audit_events_append_only()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF audit_guard.erasure_authorized(OLD.tenant_id) THEN
            RETURN OLD;
        END IF;
        RAISE EXCEPTION
            'Le journal d''audit est en ajout seul : suppression interdite (evenement %).',
            OLD.id
            USING ERRCODE = '42501';
    END IF;

    IF OLD.blockchain_tx_ref IS NOT NULL
       AND NEW.blockchain_tx_ref IS DISTINCT FROM OLD.blockchain_tx_ref THEN
        RAISE EXCEPTION
            'L''ancrage d''un evenement d''audit ne se pose qu''une fois (evenement %).',
            OLD.id
            USING ERRCODE = '42501';
    END IF;

    IF NEW.id                IS DISTINCT FROM OLD.id
       OR NEW.tenant_id      IS DISTINCT FROM OLD.tenant_id
       OR NEW.sequence_no    IS DISTINCT FROM OLD.sequence_no
       OR NEW.occurred_at    IS DISTINCT FROM OLD.occurred_at
       OR NEW.recorded_at    IS DISTINCT FROM OLD.recorded_at
       OR NEW.actor_type     IS DISTINCT FROM OLD.actor_type
       OR NEW.actor_user_id  IS DISTINCT FROM OLD.actor_user_id
       OR NEW.action         IS DISTINCT FROM OLD.action
       OR NEW.resource_type  IS DISTINCT FROM OLD.resource_type
       OR NEW.resource_id    IS DISTINCT FROM OLD.resource_id
       OR NEW.summary        IS DISTINCT FROM OLD.summary
       OR NEW.payload_json   IS DISTINCT FROM OLD.payload_json
       OR NEW.ip_address     IS DISTINCT FROM OLD.ip_address
       OR NEW.user_agent     IS DISTINCT FROM OLD.user_agent
       OR NEW.integrity_hash IS DISTINCT FROM OLD.integrity_hash
       OR NEW.previous_hash  IS DISTINCT FROM OLD.previous_hash THEN
        RAISE EXCEPTION
            'Le journal d''audit est en ajout seul : seul l''ancrage peut etre pose apres coup (evenement %).',
            OLD.id
            USING ERRCODE = '42501';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
