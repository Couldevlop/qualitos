-- LA RÉCIDIVE DÉCLARÉE À LA SAISIE : ce que le lecteur reconnaît avant de créer.
--
-- Jusqu'ici, le rapprochement entre deux écarts se faisait APRÈS COUP, par le
-- calcul : la mesure par récidive compte les écarts de même signature survenus
-- après la clôture d'une CAPA. Ce calcul reste et garde sa valeur — mais il
-- ignore ce que seul un humain sait dire : « ça, c'est le même problème que la
-- réclamation de mars ». Deux écarts peuvent partager catégorie, nature et
-- produit sans être le même défaut ; deux autres peuvent se répondre sans
-- qu'aucune règle ne puisse l'établir.
--
-- Le geste ajouté est donc une DÉCLARATION, pas une déduction : à la création
-- d'un écart, les écarts antérieurs de même classement lui sont présentés, et
-- celui qui saisit coche ceux qu'il reconnaît. La machine propose, la personne
-- tranche — même règle que pour l'IA (§12), et pour la même raison : un
-- rapprochement faux pollue durablement la mesure d'efficacité des actions.
--
-- UNE TABLE DE LIENS, et non une colonne : un écart peut reprendre PLUSIEURS
-- écarts antérieurs — c'est même le cas qui compte, celui du défaut qui revient
-- pour la troisième fois. Une colonne `recurrence_of` aurait forcé à n'en garder
-- qu'un seul, et le choix de celui-là n'appartient à personne.
CREATE TABLE nc_recurrence_links (
    id               UUID PRIMARY KEY,
    tenant_id        UUID NOT NULL,
    -- L'écart qui recommence. Supprimé, ses liens n'ont plus d'objet.
    nc_id            UUID NOT NULL REFERENCES non_conformities (id) ON DELETE CASCADE,
    -- L'écart antérieur que le lecteur a reconnu.
    previous_nc_id   UUID NOT NULL REFERENCES non_conformities (id) ON DELETE CASCADE,
    -- Qui a reconnu la récidive, et quand : la mesure d'efficacité d'une CAPA en
    -- dépend, et un rapprochement qui change un verdict se justifie devant un
    -- auditeur. Le nom est copié, comme partout ailleurs, pour que la ligne
    -- reste lisible quand le compte aura disparu de l'annuaire.
    declared_at      TIMESTAMPTZ NOT NULL,
    declared_by_id   UUID,
    declared_by_name VARCHAR(255),

    -- Deux fois le même lien ne dit rien de plus, et ferait compter deux fois la
    -- même récidive dans la mesure d'efficacité.
    CONSTRAINT uq_nc_recurrence_links UNIQUE (nc_id, previous_nc_id),
    -- Un écart qui se reprendrait lui-même n'a pas de sens, et fausserait tout
    -- comptage par une récidive née de rien.
    CONSTRAINT ck_nc_recurrence_links_self CHECK (nc_id <> previous_nc_id)
);

-- Les deux sens de lecture servent, et l'unique ne sert que pour l'un :
-- « de quoi cet écart est-il la reprise ? » part de `nc_id`, que l'index unique
-- couvre déjà ; « cet écart a-t-il récidivé ? » part de `previous_nc_id`, et
-- c'est cette question-là que pose l'écran d'efficacité des CAPA, dossier par
-- dossier.
CREATE INDEX idx_nc_recurrence_links_previous
    ON nc_recurrence_links (tenant_id, previous_nc_id);

COMMENT ON TABLE nc_recurrence_links IS
    'Recidives DECLAREES a la saisie : l ecart qui recommence, et les ecarts anterieurs que le lecteur a reconnus.';

-- L'ÉCART CANDIDAT SE CHERCHE PAR SON CLASSEMENT : même catégorie, même nature,
-- même produit. La sévérité est volontairement HORS du rapprochement — un défaut
-- mineur qui revient en majeur reste le même défaut, et c'est précisément ce
-- qu'il faut voir.
--
-- Index partiel : seuls les écarts classés finement ET rattachés à un produit
-- sont candidats. Un index plein paierait les colonnes vides de tous les autres.
CREATE INDEX idx_non_conformities_recurrence_lookup
    ON non_conformities (tenant_id, category, subcategory_code, product_id, detected_at DESC)
    WHERE subcategory_code IS NOT NULL AND product_id IS NOT NULL;
