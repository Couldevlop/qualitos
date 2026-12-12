-- ============================================================================
-- V16 : échéance de l'accès d'un auditeur externe (ADR 0159).
--
-- Copie pour l'affichage dans l'écran de l'équipe : c'est l'attribut du compte
-- Keycloak, publié dans le jeton sous `access_until`, qui ferme l'accès sur les
-- deux services. Nulle pour tout autre rôle.
-- ============================================================================

ALTER TABLE app_users ADD COLUMN access_until TIMESTAMPTZ NULL;

COMMENT ON COLUMN app_users.access_until IS
    'Fin de l''accès d''un auditeur externe (ADR 0159) ; nulle pour les autres rôles.';
