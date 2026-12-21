import re
from functools import lru_cache

import psycopg
from psycopg.rows import dict_row

from services.catalog import (
    get_database_dsn,
    get_latest_dataset_version,
)


# Matching precedence matters: prefer a direct source-label match, then an
# approved canonical mapping, and use technology_key only as provisional
# evidence. A technology_key match must not be presented as an approved map.
MATCH_BASIS_PRIORITY = (
    "EXACT_REQUIREMENT_LABEL",
    "EXACT_ONET_LABEL",
    "EXACT_ONET_SKILL_KEY",
    "APPROVED_CANONICAL",
    "APPROVED_ALIAS",
    "TECHNOLOGY_KEY",
)


def normalize_text(value: str) -> str:
    """Normalize labels while preserving C++, C#, .NET and similar tokens."""
    value = str(value).casefold().strip()
    value = value.replace("&", " and ")
    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    value = re.sub(r"\s+", " ", value)
    return value.strip()


@lru_cache(maxsize=2)
def get_role_requirement_rows(
    dsn: str,
    dataset_version: str,
    onet_soc_codes: tuple[str, ...] | None = None,
):
    """Load O*NET requirements, optionally restricted to an explicit allow-list."""
    with psycopg.connect(dsn, row_factory=dict_row) as conn:
        rows = conn.execute(
            """
            SELECT
                o.onet_soc_code,
                o.occupation_title,
                o.description,
                r.crosswalk_id,
                r.skill_label,
                r.skill_group,
                r.data_value,
                r.scale_name,
                r.hot_technology,
                r.in_demand,
                c.onet_skill,
                c.onet_skill_key,
                c.canonical_skill,
                c.aliases,
                c.technology_key,
                c.review_status
            FROM thrivya_reference.onet_occupation_skills r
            JOIN thrivya_reference.onet_occupations o
              ON o.id = r.occupation_id
             AND o.dataset_version = r.dataset_version
            JOIN thrivya_reference.skill_crosswalk c
              ON c.id = r.crosswalk_id
             AND c.dataset_version = r.dataset_version
            WHERE r.dataset_version = %s
              AND (
                    %s::varchar[] IS NULL
                    OR o.onet_soc_code = ANY(%s::varchar[])
                  )
            ORDER BY o.occupation_title, r.skill_group, r.skill_label
            """,
            (
                dataset_version,
                list(onet_soc_codes) if onet_soc_codes else None,
                list(onet_soc_codes) if onet_soc_codes else None,
            ),
        ).fetchall()

    if not rows:
        raise RuntimeError("No occupation-skill relationships were found.")
    return tuple(rows)


def get_requirement_match_candidates(row: dict) -> list[tuple[str, str]]:
    """Return normalized keys with the evidence type that authorizes each key."""
    candidates: list[tuple[str, str]] = []

    source_values = (
        (row.get("skill_label"), "EXACT_REQUIREMENT_LABEL"),
        (row.get("onet_skill"), "EXACT_ONET_LABEL"),
        (row.get("onet_skill_key"), "EXACT_ONET_SKILL_KEY"),
    )
    for value, basis in source_values:
        key = normalize_text(value) if value else ""
        if key:
            candidates.append((key, basis))

    # Canonical labels and aliases are semantic crosswalk mappings. Only a
    # human-approved mapping is permitted to contribute these keys.
    if row.get("review_status") == "APPROVED":
        canonical = row.get("canonical_skill")
        if canonical:
            key = normalize_text(canonical)
            if key:
                candidates.append((key, "APPROVED_CANONICAL"))

        for alias in (row.get("aliases") or "").split("|"):
            key = normalize_text(alias)
            if key:
                candidates.append((key, "APPROVED_ALIAS"))

    # technology_key is useful for finding possible technology equivalence,
    # but is not itself proof that an UNMATCHED/PENDING crosswalk is approved.
    technology_key = row.get("technology_key")
    if technology_key:
        key = normalize_text(technology_key)
        if key:
            candidates.append((key, "TECHNOLOGY_KEY"))

    # Preserve order while removing duplicate key/basis pairs.
    return list(dict.fromkeys(candidates))


def get_requirement_keys(row: dict) -> set[str]:
    """Backward-compatible set of keys used by existing callers/tests."""
    return {key for key, _ in get_requirement_match_candidates(row)}


def find_requirement_match(row: dict, student_skill_index: dict[str, str]):
    """Return the strongest deterministic match, or None when not observed."""
    available = {}
    for key, basis in get_requirement_match_candidates(row):
        if key in student_skill_index:
            available.setdefault(basis, []).append(key)

    for basis in MATCH_BASIS_PRIORITY:
        keys = available.get(basis)
        if keys:
            key = sorted(keys)[0]
            return {
                "provided_skill": student_skill_index[key],
                "matched_key": key,
                "match_basis": basis,
                "is_provisional": basis == "TECHNOLOGY_KEY",
            }
    return None


def get_requirement_weight(row: dict) -> float:
    """Return the existing transparent O*NET / technology weight."""
    if row["skill_group"] == "ESSENTIAL_SKILL":
        importance = row.get("data_value")
        # A true zero must not be replaced by the default value.
        importance_value = 1.0 if importance is None else float(importance)
        return max(importance_value, 0.1)

    hot = bool(row.get("hot_technology"))
    demand = bool(row.get("in_demand"))
    return 1.0 + (0.25 if hot else 0.0) + (0.50 if demand else 0.0)


def calculate_group_coverage(
    requirements: list[dict],
    matched_ids: set[int],
) -> float | None:
    """Weighted coverage for one requirement group; None means no group."""
    if not requirements:
        return None

    total_weight = sum(get_requirement_weight(row) for row in requirements)
    if total_weight <= 0:
        return 0.0

    matched_weight = sum(
        get_requirement_weight(row)
        for row in requirements
        if row["crosswalk_id"] in matched_ids
    )
    return round((matched_weight / total_weight) * 100, 2)


def calculate_overall_coverage(
    essential_coverage: float | None,
    technology_coverage: float | None,
) -> float:
    """Preserve the existing equal-weight mean of available skill groups."""
    available = [
        score
        for score in (essential_coverage, technology_coverage)
        if score is not None
    ]
    return round(sum(available) / len(available), 2) if available else 0.0


def _unique_requirements(occupation_rows: list[dict]) -> dict[str, list[dict]]:
    grouped: dict[str, list[dict]] = {}
    seen = set()
    for row in occupation_rows:
        key = (row["crosswalk_id"], row["skill_group"])
        if key in seen:
            continue
        seen.add(key)
        grouped.setdefault(row["skill_group"], []).append(row)
    return grouped


def _requirement_output(row: dict) -> dict:
    return {
        "skill": row["skill_label"],
        "skill_group": row["skill_group"],
        "importance": (
            float(row["data_value"]) if row.get("data_value") is not None else None
        ),
        "hot_technology": bool(row.get("hot_technology")),
        "in_demand": bool(row.get("in_demand")),
        "crosswalk_review_status": row.get("review_status"),
        "canonical_skill": (
            row.get("canonical_skill")
            if row.get("review_status") == "APPROVED"
            else None
        ),
        "requirement_weight": round(get_requirement_weight(row), 4),
    }


def build_role_result(
    occupation_rows: list[dict],
    student_skill_keys: dict[str, str],
) -> dict:
    """Build an explainable role result with profile alignment and gap groups.

    Profile alignment measures the share of distinct profile skill labels that
    match non-provisional O*NET requirement labels. It is not a hiring or
    proficiency prediction. Technology-key-only matches remain provisional.
    """
    requirements_by_group = _unique_requirements(occupation_rows)
    matched = []
    not_observed = []
    matched_ids: set[int] = set()
    confirmed_matched_ids: set[int] = set()
    matched_input_skills: set[str] = set()
    confirmed_input_skills: set[str] = set()
    provisional_input_skills: set[str] = set()

    for group_rows in requirements_by_group.values():
        for row in group_rows:
            match = find_requirement_match(row, student_skill_keys)
            if match:
                matched_ids.add(row["crosswalk_id"])
                provided_skill = match["provided_skill"]
                matched_input_skills.add(provided_skill)
                if match["is_provisional"]:
                    provisional_input_skills.add(provided_skill)
                else:
                    confirmed_input_skills.add(provided_skill)
                    confirmed_matched_ids.add(row["crosswalk_id"])

                item = _requirement_output(row)
                item.update({
                    "required_skill": row["skill_label"],
                    "provided_skill": provided_skill,
                    "match_basis": match["match_basis"],
                    "is_provisional_match": match["is_provisional"],
                })
                matched.append(item)
            else:
                not_observed.append(_requirement_output(row))

    # If a profile skill has at least one non-provisional match, do not count
    # that same skill as provisional as well.
    provisional_input_skills.difference_update(confirmed_input_skills)

    essential = requirements_by_group.get("ESSENTIAL_SKILL", [])
    software = requirements_by_group.get("SOFTWARE_SKILL", [])
    essential_ids = {row["crosswalk_id"] for row in essential}
    software_ids = {row["crosswalk_id"] for row in software}

    essential_coverage = calculate_group_coverage(
        essential, confirmed_matched_ids.intersection(essential_ids)
    )
    software_coverage = calculate_group_coverage(
        software, confirmed_matched_ids.intersection(software_ids)
    )
    overall_score = calculate_overall_coverage(
        essential_coverage, software_coverage
    )

    missing_technical = [
        item for item in not_observed
        if item["skill_group"] != "ESSENTIAL_SKILL"
    ]
    missing_essential = [
        item for item in not_observed
        if item["skill_group"] == "ESSENTIAL_SKILL"
    ]

    # Technical gaps are prioritized by observed O*NET demand indicators;
    # essential gaps are prioritized by their O*NET importance value.
    missing_technical.sort(key=lambda item: (
        not item["hot_technology"],
        not item["in_demand"],
        -(item["importance"] if item["importance"] is not None else 0),
        item["skill"],
    ))
    missing_essential.sort(key=lambda item: (
        -(item["importance"] if item["importance"] is not None else 0),
        item["skill"],
    ))

    input_skill_count = len(student_skill_keys)
    profile_alignment = (
        round((len(confirmed_input_skills) / input_skill_count) * 100, 2)
        if input_skill_count else 0.0
    )

    first = occupation_rows[0]
    return {
        "onet_soc_code": first["onet_soc_code"],
        "role_title": first["occupation_title"],
        "description": first.get("description"),
        # Retained for compatibility and diagnostic use. This is full-catalogue
        # coverage, not the user-facing profile-alignment score.
        "catalogue_overlap_score": overall_score,
        # New accurately named field. Keep the old key temporarily for
        # compatibility with clients that have not yet migrated.
        "profile_skill_overlap_percent": profile_alignment,
        "profile_alignment_percent": profile_alignment,
        "input_skill_count": input_skill_count,
        "matched_input_skill_count": len(matched_input_skills),
        "confirmed_matched_input_skill_count": len(confirmed_input_skills),
        "provisional_matched_input_skill_count": len(provisional_input_skills),
        "essential_coverage_percent": essential_coverage,
        "technology_coverage_percent": software_coverage,
        "matched_requirement_count": len(matched),
        "total_requirement_count": len(matched) + len(not_observed),
        "provisional_match_count": sum(
            1 for item in matched if item["is_provisional_match"]
        ),
        "matched_skills": matched,
        "confirmed_matched_skills": sorted(confirmed_input_skills, key=str.casefold),
        "provisional_matched_skills": sorted(provisional_input_skills, key=str.casefold),
        "missing_technical_skills": missing_technical[:8],
        "missing_technical_skill_count": len(missing_technical),
        "missing_essential_skills": missing_essential[:5],
        "missing_essential_skill_count": len(missing_essential),
        # Backward-compatible field; technical gaps appear first so the list
        # is useful to older clients that only render this property.
        "not_observed_skills": (missing_technical + missing_essential)[:10],
        "not_observed_count": len(not_observed),
    }


def rank_roles(
    skills: list[str],
    limit: int = 5,
    onet_soc_codes: list[str] | None = None,
) -> dict:
    dsn = get_database_dsn()
    dataset_version = get_latest_dataset_version()
    allowed_codes = tuple(sorted(set(onet_soc_codes))) if onet_soc_codes else None
    rows = get_role_requirement_rows(dsn, dataset_version, allowed_codes)

    student_skill_keys = {}
    for skill in skills:
        key = normalize_text(skill)
        if key:
            student_skill_keys.setdefault(key, skill.strip())

    grouped_roles = {}
    for row in rows:
        grouped_roles.setdefault(row["onet_soc_code"], []).append(row)

    results = []
    matched_student_skills = set()
    for occupation_rows in grouped_roles.values():
        result = build_role_result(occupation_rows, student_skill_keys)
        if result["matched_requirement_count"] > 0:
            results.append(result)
            for item in result["matched_skills"]:
                matched_student_skills.add(item["provided_skill"])

    results.sort(key=lambda item: (
        -item["profile_alignment_percent"],
        -(item["technology_coverage_percent"] or 0.0),
        -(item["essential_coverage_percent"] or 0.0),
        -item["catalogue_overlap_score"],
        item["role_title"],
    ))

    unmatched_input_skills = [
        skill for skill in skills
        if skill.strip() not in matched_student_skills
    ]

    return {
        "dataset_version": dataset_version,
        "ranking_method": "PROFILE_SKILL_OVERLAP_WITH_CATALOGUE_COVERAGE_TIEBREAK",
        "score_interpretation": (
            "Profile skill overlap is the percentage of distinct active "
            "profile skill labels that match non-provisional O*NET occupation "
            "requirement labels. It describes label overlap with a broad "
            "occupation catalogue; it is not a role-suitability score, hiring "
            "probability, or verified proficiency score. Technology-key-only "
            "matches are provisional and excluded. Technical and essential "
            "occupation-catalogue coverage are separate diagnostics. Multiple "
            "THRIVYA specializations may share one broad O*NET occupation."
        ),
        "occupation_filter": list(allowed_codes) if allowed_codes else None,
        "input_skill_count": len(skills),
        "matched_input_skill_count": len(skills) - len(unmatched_input_skills),
        "unmatched_input_skills": unmatched_input_skills,
        "total_matching_occupations": len(results),
        "suggestions": results[:max(1, min(limit, 20))],
    }
