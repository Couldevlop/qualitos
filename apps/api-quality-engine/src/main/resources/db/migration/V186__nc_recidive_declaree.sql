-- LA RECIDIVE SE DECLARE, ELLE NE SE DEVINE PAS.
--
-- Jusqu'ici, l'ecran « Mesure par recidive » RAPPROCHAIT les ecarts tout seul :
-- meme produit et meme mode de defaillance du PFMEA, ou, a defaut, meme
-- categorie. Le second rapprochement est si large que l'API le declare
-- elle-meme « taux indicatif » : deux defauts de categorie « procede » n'ont
-- aucune raison d'etre le meme probleme.
--
-- Desormais c'est un humain qui le dit, au moment ou il declare l'ecart, devant
-- la liste des ecarts passes qui partagent ses trois criteres (categorie,
-- nature du constat, produit -- la severite est volontairement ignoree, un
-- meme defaut pouvant etre mineur une fois et critique la suivante). Il coche
-- « c'est la meme NC ». Ce lot pose le registre de ces liens.
--
-- POURQUOI LA DATE DE FABRICATION, et non celle de la detection : c'est LE
-- point de la specification, et il renverse la mesure. Une piece fabriquee
-- AVANT que l'action corrective ne prenne effet peut revenir en reclamation
-- des mois plus tard -- cela ne dit rien contre la CAPA, qui n'avait pas encore
-- agi sur cette piece. Une piece fabriquee APRES, si. Compter par date de
-- detection, comme on le faisait, imputait donc a la CAPA des defauts nes avant
-- elle.
--
-- La date n'est exigee QUE lorsqu'un lien est coche : sans recidive declaree,
-- il n'y a rien a situer de part et d'autre d'une cloture.

-- QUAND LE PRODUIT DE CET ECART A-T-IL ETE FABRIQUE.
--
-- Une DATE et non un horodatage : un atelier date une fabrication au jour, et
-- se prononcer a la seconde donnerait une precision que personne ne detient.
ALTER TABLE non_conformities ADD COLUMN manufactured_on DATE;

-- L'ORDRE DE FABRICATION, en option, a cote du numero de lot que porte deja la
-- fiche (V171). La maquette les offre au choix -- « + Add a lot or work order »
-- -- parce qu'un atelier identifie sa production par l'un OU par l'autre selon
-- son outil de gestion, et imposer les deux serait inventer une donnee.
ALTER TABLE non_conformities ADD COLUMN work_order VARCHAR(100);

-- DE QUOI REFERENCER UN ECART *AVEC* SON CLIENT.
--
-- `id` est deja unique, donc `(tenant_id, id)` l'est aussi : cette contrainte
-- n'interdit rien de nouveau. Elle existe uniquement parce qu'une cle etrangere
-- composite exige une unicite declaree sur les colonnes visees -- c'est ce qui
-- rend impossible, plus bas, un lien dont les deux bouts n'appartiennent pas au
-- meme client.
ALTER TABLE non_conformities
    ADD CONSTRAINT uk_non_conformities_tenant_id UNIQUE (tenant_id, id);

-- LE REGISTRE DES LIENS DE RECIDIVE.
--
-- POURQUOI UNE TABLE et non une colonne sur l'ecart : la specification dit
-- « si une ou plusieurs precedentes NC sont cochees ». Un ecart peut donc etre
-- la recidive de PLUSIEURS ecarts anterieurs, et chaque lien porte son propre
-- temoignage -- qui l'a declare, et quand.
--
-- POURQUOI LE DECLARANT EST CONSERVE : ce lien decide, plus tard, qu'une CAPA
-- sera jugee inefficace. Une decision de cette portee ne peut pas etre
-- anonyme ; c'est la meme exigence que partout ailleurs dans le moteur.
--
-- LE SENS DU LIEN : `nc_id` est l'ecart NOUVEAU, celui qu'on est en train de
-- declarer ; `previous_nc_id` est celui qu'il repete. La direction compte, car
-- c'est la cloture de la CAPA du PRECEDENT qu'on interrogera.
--
-- PAS DE tenant_id SUR LES DEUX BOUTS, un seul suffit : les deux ecarts
-- appartiennent au meme client par construction, la recherche qui a produit la
-- liste etant deja filtree. La colonne `tenant_id` est la pour que la politique
-- d'isolation de la base s'applique -- elle est posee automatiquement sur toute
-- table qui en porte une (ADR 0086), sans declaration ici.
CREATE TABLE nc_recurrence_links (
    id              UUID        NOT NULL DEFAULT gen_random_uuid(),
    tenant_id       UUID        NOT NULL,

    nc_id           UUID        NOT NULL,
    previous_nc_id  UUID        NOT NULL,

    -- L'identite du COMPTE, comme partout ailleurs dans le moteur : le nom
    -- s'affiche en le resolvant dans l'annuaire, il ne se recopie pas ici ou
    -- il vieillirait.
    declared_by     UUID        NOT NULL,
    declared_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_nc_recurrence_links PRIMARY KEY (id),

    -- Le meme lien ne se declare qu'une fois : cocher deux fois la meme case
    -- ne cree pas deux recidives.
    CONSTRAINT uk_nc_recurrence_links UNIQUE (nc_id, previous_nc_id),

    -- UN ECART N'EST PAS SA PROPRE RECIDIVE. Garde-fou de base, parce que la
    -- liste proposee a l'ecran exclut deja l'ecart en cours : si cette ligne
    -- apparaissait, c'est qu'un appelant aurait contourne l'ecran.
    CONSTRAINT ck_nc_recurrence_links_distincts CHECK (nc_id <> previous_nc_id),

    -- DES CLES ETRANGERES QUI PORTENT LE CLIENT, et c'est tout l'interet de
    -- cette forme composite : une cle vers `non_conformities (id)` seule accepte
    -- un ecart de N'IMPORTE QUEL client. Il suffisait alors de connaitre un
    -- identifiant d'ailleurs pour s'y lier, puis de le relire sur sa propre
    -- fiche. Ici, les deux bouts du lien doivent appartenir au client du lien.
    --
    -- Le service refuse deja ce cas, en verifiant la visibilite des ecarts cites
    -- avant d'ecrire. Les deux defenses sont voulues : « les violations sont
    -- impossibles cote code (interceptor) ET cote base » (CLAUDE.md §10.3).
    CONSTRAINT fk_nc_recurrence_links_nc
        FOREIGN KEY (tenant_id, nc_id)
        REFERENCES non_conformities (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_nc_recurrence_links_previous
        FOREIGN KEY (tenant_id, previous_nc_id)
        REFERENCES non_conformities (tenant_id, id) ON DELETE CASCADE
);

-- L'ACCES NATUREL : « de quels ecarts celui-ci est-il la recidive ? », pose a
-- l'ouverture de la fiche.
CREATE INDEX idx_nc_recurrence_links_nc
    ON nc_recurrence_links (tenant_id, nc_id);

-- L'ACCES INVERSE, celui de l'onglet « Mesure par recidive » : « quels ecarts
-- repetent celui-ci ? ». C'est la lecture chaude du lot 3, faite pour chaque
-- ligne du tableau.
CREATE INDEX idx_nc_recurrence_links_previous
    ON nc_recurrence_links (tenant_id, previous_nc_id);
