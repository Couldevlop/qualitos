-- ============================================================================
-- V18 : échéance de l'accès d'un auditeur externe (ADR 0159).
--
-- Numérotée V16 à l'origine, mais fusionnée après la V17 : une base déjà en V17
-- refusait de démarrer (Flyway n'applique pas une version antérieure à la
-- dernière passée). D'où V18, et IF NOT EXISTS pour une base qui l'aurait déjà.
--
-- Copie pour l'affichage dans l'écran de l'équipe : c'est l'attribut du compte
-- Keycloak, publié dans le jeton sous `access_until`, qui ferme l'accès sur les
-- deux services. Nulle pour tout autre rôle.
-- ============================================================================

ALTER TABLE app_users ADD COLUMN IF NOT EXISTS access_until TIMESTAMPTZ NULL;

COMMENT ON COLUMN app_users.access_until IS
    'Fin de l''accès d''un auditeur externe (ADR 0159) ; nulle pour les autres rôles.';
