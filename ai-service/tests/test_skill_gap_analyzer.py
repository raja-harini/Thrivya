import sys
import types

# Keep pure unit tests runnable without a local PostgreSQL installation.
try:
    import psycopg  # noqa: F401
except ModuleNotFoundError:
    psycopg_stub = types.ModuleType("psycopg")
    psycopg_stub.connect = lambda *args, **kwargs: None
    rows_stub = types.ModuleType("psycopg.rows")
    rows_stub.dict_row = object()
    psycopg_stub.rows = rows_stub
    sys.modules["psycopg"] = psycopg_stub
    sys.modules["psycopg.rows"] = rows_stub

from services.role_ranker import (
    calculate_group_coverage,
    find_requirement_match,
    get_requirement_keys,
    get_requirement_weight,
)


def requirement(**overrides):
    row = {
        "onet_soc_code": "15-1252.00",
        "occupation_title": "Software Developers",
        "description": "Develop software applications.",
        "skill_label": "Web development frameworks",
        "onet_skill": "Web development frameworks",
        "onet_skill_key": "web development frameworks",
        "technology_key": None,
        "canonical_skill": "React",
        "aliases": "React.js|React JS|React framework",
        "review_status": "APPROVED",
        "crosswalk_id": 101,
        "skill_group": "SOFTWARE_SKILL",
        "data_value": None,
        "hot_technology": False,
        "in_demand": True,
    }
    row.update(overrides)
    return row


def test_approved_canonical_and_alias_are_matchable():
    keys = get_requirement_keys(requirement())
    assert "react" in keys
    assert "react.js" in keys


def test_pending_mapping_does_not_expose_canonical_or_alias():
    keys = get_requirement_keys(requirement(review_status="PENDING"))
    assert "react" not in keys
    assert "react.js" not in keys
    assert "web development frameworks" in keys


def test_unmatched_mapping_does_not_expose_canonical_or_alias():
    keys = get_requirement_keys(requirement(review_status="UNMATCHED"))
    assert "react" not in keys
    assert "react.js" not in keys


def test_approved_alias_match_is_confirmed():
    match = find_requirement_match(requirement(), {"react.js": "React.js"})
    assert match["match_basis"] == "APPROVED_ALIAS"
    assert match["is_provisional"] is False


def test_exact_source_label_is_direct_match_even_when_crosswalk_unmatched():
    row = requirement(review_status="UNMATCHED", canonical_skill=None, aliases=None)
    match = find_requirement_match(row, {"web development frameworks": "Web development frameworks"})
    assert match["match_basis"] == "EXACT_REQUIREMENT_LABEL"
    assert match["is_provisional"] is False


def test_technology_key_match_is_provisional_when_mapping_unmatched():
    row = requirement(
        skill_label="Oracle Java",
        onet_skill="Oracle Java",
        onet_skill_key="oracle java",
        technology_key="java",
        review_status="UNMATCHED",
        canonical_skill=None,
        aliases=None,
    )
    match = find_requirement_match(row, {"java": "Java"})
    assert match["match_basis"] == "TECHNOLOGY_KEY"
    assert match["is_provisional"] is True


def test_pending_alias_is_not_used_as_a_match():
    row = requirement(review_status="PENDING")
    assert find_requirement_match(row, {"react.js": "React.js"}) is None


def test_zero_essential_importance_uses_floor_not_default_one():
    row = requirement(skill_group="ESSENTIAL_SKILL", data_value=0)
    assert get_requirement_weight(row) == 0.1


def test_missing_essential_importance_uses_default_one():
    row = requirement(skill_group="ESSENTIAL_SKILL", data_value=None)
    assert get_requirement_weight(row) == 1.0


def test_group_coverage_uses_weighted_requirement_denominator():
    rows = [
        requirement(crosswalk_id=1, hot_technology=False, in_demand=False),
        requirement(crosswalk_id=2, hot_technology=True, in_demand=True),
    ]
    # First weight = 1.0, second = 1.75. Only first is matched.
    assert calculate_group_coverage(rows, {1}) == 36.36


def test_skill_gap_summary_distinguishes_provisional_matches(monkeypatch):
    import services.skill_gap_analyzer as analyzer

    rows = [
        requirement(
            crosswalk_id=1,
            skill_label="React",
            onet_skill="React",
            onet_skill_key="react",
            canonical_skill="React",
            aliases="React.js",
            review_status="APPROVED",
            technology_key="react",
        ),
        requirement(
            crosswalk_id=2,
            skill_label="Oracle Java",
            onet_skill="Oracle Java",
            onet_skill_key="oracle java",
            canonical_skill=None,
            aliases=None,
            review_status="UNMATCHED",
            technology_key="java",
        ),
    ]
    monkeypatch.setattr(analyzer, "get_database_dsn", lambda: "test-dsn")
    monkeypatch.setattr(analyzer, "get_latest_dataset_version", lambda: "2026-12-09")
    monkeypatch.setattr(analyzer, "get_role_requirement_rows", lambda *_: tuple(rows))

    result = analyzer.analyze_skill_gaps(["React.js", "Java"], "15-1252.00")
    summary = result["summary"]
    assert summary["matched_requirement_count"] == 2
    assert summary["confirmed_matched_requirement_count"] == 1
    assert summary["provisional_matched_requirement_count"] == 1
    assert summary["approved_canonical_match_count"] == 1
    assert result["matched_skills"][1]["is_provisional_match"] is True
