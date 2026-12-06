-- LA RÉCIDIVE D'UN ÉCART FOURNISSEUR, DÉCLARÉE À LA SAISIE.
--
-- Un écart fournisseur ne portait jusqu'ici que sa référence de pièce et son
-- lot. On savait DE QUI et SUR QUOI il venait, jamais DE QUEL ORDRE il était :
-- un défaut de cote et un défaut d'aspect sur la même pièce se lisaient
-- pareil. Deux colonnes y répondent, et ce sont celles qui permettront de dire
-- « c'est le même problème qu'en mars » :
--
--   * la CATÉGORIE de l'écart ;
--   * la NATURE du constat, dans le catalogue de sous-catégories.
--
-- Le CATALOGUE EST CELUI DES ÉCARTS, et non un second, propre au fournisseur.
-- « Cote hors spécification » désigne la même chose qu'elle vienne de l'atelier
-- ou d'une livraison, et ce catalogue est déjà paramétrable par client
-- (§18.2 #9). En créer un deuxième aurait fait deux vocabulaires pour une seule
-- question, et aucun rapprochement possible entre les deux registres.
--
-- Les deux colonnes sont NULLABLES : les écarts déjà saisis n'ont pas été
-- classés, et personne ne peut le faire à leur place. Un écart non classé ne se
-- voit simplement proposer aucune récidive -- le classement est la question, pas
-- une case à remplir de force.
ALTER TABLE supplier_non_conformities ADD COLUMN category VARCHAR(32);
ALTER TABLE supplier_non_conformities ADD COLUMN nature_code VARCHAR(30);

-- LE RAPPROCHEMENT SE FAIT SUR QUATRE CHAMPS : fournisseur, catégorie, nature
-- et référence de pièce. Le fournisseur en fait partie, et c'est ce qui
-- distingue ce registre de celui des écarts internes : deux fournisseurs
-- peuvent livrer la même pièce avec le même défaut sans que ce soit le même
-- problème -- ce sont deux problèmes, chez deux entreprises, et les confondre
-- ferait porter à l'un la récidive de l'autre.
--
-- LA GRAVITÉ EST HORS DU RAPPROCHEMENT, comme pour les écarts internes : un
-- défaut mineur qui revient en majeur reste le même défaut, et c'est le cas
-- qu'il importe le plus de montrer.
--
-- C'est la requête de l'écran de saisie, appelée à chaque changement de
-- classement : elle doit être servie par l'index, pas par un balayage. Partiel,
-- parce que seuls les écarts CLASSÉS sont candidats -- l'index ne porte donc
-- que les lignes qui peuvent répondre.
CREATE INDEX idx_supplier_nc_recurrence_lookup
    ON supplier_non_conformities (tenant_id, supplier_id, category, nature_code,
                                  part_number, detected_on DESC)
    WHERE category IS NOT NULL AND nature_code IS NOT NULL AND part_number IS NOT NULL;

-- UNE TABLE DE LIENS, pour la raison qui vaut aux écarts internes : un écart
-- peut reprendre PLUSIEURS écarts antérieurs, et c'est le cas qui compte --
-- celui du défaut qui revient pour la troisième fois. Une colonne unique aurait
-- forcé à n'en garder qu'un, et le choix de celui-là n'appartient à personne.
--
-- Une table PROPRE au registre fournisseur, et non la table des écarts
-- internes : les clés étrangères portent sur `supplier_non_conformities`, et
-- c'est la base qui doit garantir qu'un lien ne survit pas à l'écart qu'il
-- désigne -- pas le code.
CREATE TABLE supplier_nc_recurrence_links (
    id                      UUID PRIMARY KEY,
    tenant_id               UUID NOT NULL,
    -- L'écart qui recommence. Supprimé, ses liens n'ont plus d'objet.
    nc_id                   UUID NOT NULL
        REFERENCES supplier_non_conformities (id) ON DELETE CASCADE,
    -- L'écart antérieur que le lecteur a reconnu.
    previous_nc_id          UUID NOT NULL
        REFERENCES supplier_non_conformities (id) ON DELETE CASCADE,
    -- Qui a reconnu la récidive, et quand : un rapprochement se justifie devant
    -- un auditeur, et il change la lecture de la performance du fournisseur. Le
    -- nom est COPIÉ, comme partout ailleurs, pour que la ligne reste lisible
    -- quand le compte disparaît de l'annuaire.
    declared_at             TIMESTAMPTZ NOT NULL,
    declared_by_id          UUID,
    declared_by_name        VARCHAR(255),
    -- Le même écart ne se reconnaît qu'une fois : deux liens identiques
    -- feraient compter deux fois la même récidive.
    CONSTRAINT uq_supplier_nc_recurrence UNIQUE (nc_id, previous_nc_id),
    -- Un écart n'est pas la reprise de lui-même.
    CONSTRAINT ck_supplier_nc_recurrence_distincts CHECK (nc_id <> previous_nc_id)
);

-- « Quels écarts ont été déclarés des reprises de celui-ci ? » : c'est la
-- lecture qui compte les récidives d'un fournisseur, et elle part de l'écart
-- ANTÉRIEUR. Sans cet index, elle balaie la table de liens.
CREATE INDEX idx_supplier_nc_recurrence_previous
    ON supplier_nc_recurrence_links (tenant_id, previous_nc_id);
