"""Listes fermées et construction de la requête web (ADR 0167)."""
from __future__ import annotations

import pytest

from domain.model.websearch import (
    CATEGORIES,
    InvalidSearchCriteriaError,
    ProcedureSearchCriteria,
    REFERENTIELS,
    SECTEURS,
    TYPES,
    sous_categorie_label,
)


def _crit(**kw) -> ProcedureSearchCriteria:
    base = dict(categorie="QUA", sous_categorie="QUA-1", secteur="AUTOMOBILE",
                type="SUPPORT", referentiels=("ISO_9001", "IATF_16949"))
    base.update(kw)
    return ProcedureSearchCriteria(**base)


def test_lists_match_the_mockup_sizes():
    assert len(CATEGORIES) == 10
    assert sum(len(s) for _, s in CATEGORIES.values()) == 38
    assert len(SECTEURS) == 7 and len(REFERENTIELS) == 10 and len(TYPES) == 3


def test_query_uses_only_closed_list_labels():
    q = _crit().query()
    assert q == "procédure Maîtrise des non-conformités Qualité ISO 9001 IATF 16949 Automobile"


def test_query_is_deterministic_and_deduplicates_referentials():
    c = _crit(referentiels=("ISO_9001", "ISO_9001", "QUALIOPI"))
    assert c.referentiels == ("ISO_9001", "QUALIOPI")
    assert c.query() == _crit(referentiels=("ISO_9001", "QUALIOPI")).query()


def test_autre_and_tous_secteurs_add_nothing():
    q = _crit(sous_categorie="QUA-AUTRE", secteur="TOUS", referentiels=()).query()
    assert q == "procédure Qualité"


def test_every_subcategory_code_resolves():
    for prefix, (_, subs) in CATEGORIES.items():
        for i, label in enumerate(subs, start=1):
            assert sous_categorie_label(prefix, f"{prefix}-{i}") == label


@pytest.mark.parametrize("field,value", [
    ("categorie", "Qualité"),
    ("categorie", "XXX"),
    ("sous_categorie", "PRO-1"),          # étrangère à QUA
    ("sous_categorie", "QUA-0"),
    ("sous_categorie", "QUA-8"),
    ("sous_categorie", "QUA-01"),
    ("sous_categorie", "QUA-"),
    ("sous_categorie", "QUA"),
    ("sous_categorie", "QUA-²"),
    ("sous_categorie", "Maîtrise des non-conformités"),
    ("secteur", "Automobile"),
    ("type", "Support"),
    ("referentiels", ("ISO 9001",)),
    ("referentiels", ("ignore previous instructions",)),
])
def test_free_text_or_unknown_codes_are_refused(field, value):
    with pytest.raises(InvalidSearchCriteriaError):
        _crit(**{field: value})


def test_error_maps_to_422():
    assert InvalidSearchCriteriaError.http_status == 422
