-- La troisième question de « Définir » demandait « Quel est le problème (n° de
-- pièce, de lot, etc.) ? ». La question précédente demande déjà le problème :
-- celle-ci porte sur le PRODUIT, et son libellé le disait mal — on y répondait
-- une seconde fois par la description du problème au lieu d'une référence.
--
-- Le catalogue de plateforme est corrigé dans le code (ResolutionDefaults). Ici
-- on reprend les catalogues que des clients ont ENREGISTRÉS, et seulement là où
-- la question porte encore le libellé par défaut d'origine : un client qui a
-- réécrit sa question garde la sienne.
UPDATE dmaic_resolution_settings
SET questions = REPLACE(
        questions,
        '"label":"Quel est le problème (n° de pièce, de lot, etc.) ?"',
        '"label":"Quel est le produit concerné (n° de pièce, de lot, etc.) ?"')
WHERE questions LIKE '%"label":"Quel est le problème (n° de pièce, de lot, etc.) ?"%';
