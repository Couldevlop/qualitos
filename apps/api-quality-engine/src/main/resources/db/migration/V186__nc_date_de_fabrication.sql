-- La date de fabrication du lot incriminé, sur l'écart.
--
-- UNE DATE DE CALENDRIER, et non un instant : une pièce est fabriquée un JOUR,
-- et ce jour est le même pour tout le monde. Un `timestamptz` aurait fait
-- dépendre le jour affiché du fuseau du lecteur -- une pièce faite le 2 au soir
-- se lisant « le 3 » à Tokyo, ce qui désigne un autre lot.
--
-- Nullable, et sans valeur par défaut : elle n'est pas toujours connue au
-- moment du constat, et une date inventée serait pire qu'une case vide -- c'est
-- sur elle qu'on décide du périmètre d'un tri ou d'un rappel.
ALTER TABLE non_conformities
    ADD COLUMN IF NOT EXISTS manufactured_on DATE;

COMMENT ON COLUMN non_conformities.manufactured_on IS
    'Jour de fabrication du lot incrimine. Date de calendrier : un jour de production, pas un instant.';
