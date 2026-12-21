import sys
import types

# Unit tests for pure matching logic do not need a live psycopg install or DB.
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

from services.role_ranker import get_requirement_keys, build_role_result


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
        "data_value": 4.0,
        "hot_technology": False,
        "in_demand": True,
    }
    row.update(overrides)
    return row


def test_approved_canonical_label_and_aliases_are_matchable():
    keys = get_requirement_keys(requirement())
    assert "react" in keys
    assert "react.js" in keys
    assert "react js" in keys
    assert "react framework" in keys


def test_pending_crosswalk_does_not_expose_canonical_or_aliases():
    keys = get_requirement_keys(requirement(review_status="PENDING"))
    assert "react" not in keys
    assert "react.js" not in keys
    assert "web development frameworks" in keys


def test_rejected_crosswalk_does_not_expose_canonical_or_aliases():
    keys = get_requirement_keys(requirement(review_status="REJECTED"))
    assert "react" not in keys
    assert "react.js" not in keys


def test_role_matching_accepts_approved_alias():
    row = requirement()
    result = build_role_result([row], {"react.js": "React.js"})
    assert result["matched_requirement_count"] == 1
    assert result["matched_skills"][0]["provided_skill"] == "React.js"
    assert result["not_observed_count"] == 0


def test_role_matching_does_not_accept_pending_alias():
    row = requirement(review_status="PENDING")
    result = build_role_result([row], {"react.js": "React.js"})
    assert result["matched_requirement_count"] == 0
    assert result["not_observed_skills"][0]["skill"] == "Web development frameworks"


def test_skill_gap_analysis_accepts_approved_alias(monkeypatch):
    import services.skill_gap_analyzer as gap_analyzer

    row = requirement()
    monkeypatch.setattr(gap_analyzer, "get_database_dsn", lambda: "test-dsn")
    monkeypatch.setattr(gap_analyzer, "get_latest_dataset_version", lambda: "2026-12-09")
    monkeypatch.setattr(gap_analyzer, "get_role_requirement_rows", lambda *_: (row,))

    result = gap_analyzer.analyze_skill_gaps(["React.js"], "15-1252.00")

    assert result["summary"]["matched_skill_count"] == 1
    assert result["matched_skills"][0]["provided_skill"] == "React.js"
    assert result["summary"]["not_observed_skill_count"] == 0


def test_skill_gap_analysis_ignores_pending_alias(monkeypatch):
    import services.skill_gap_analyzer as gap_analyzer

    row = requirement(review_status="PENDING")
    monkeypatch.setattr(gap_analyzer, "get_database_dsn", lambda: "test-dsn")
    monkeypatch.setattr(gap_analyzer, "get_latest_dataset_version", lambda: "2026-12-09")
    monkeypatch.setattr(gap_analyzer, "get_role_requirement_rows", lambda *_: (row,))

    result = gap_analyzer.analyze_skill_gaps(["React.js"], "15-1252.00")

    assert result["summary"]["matched_skill_count"] == 0
    assert result["summary"]["not_observed_skill_count"] == 1
