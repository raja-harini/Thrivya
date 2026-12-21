from collections import Counter

from services.catalog import (
    get_database_dsn,
    get_latest_dataset_version,
)
from services.role_ranker import (
    calculate_group_coverage,
    calculate_overall_coverage,
    find_requirement_match,
    get_requirement_weight,
    get_role_requirement_rows,
    normalize_text,
)


class OccupationNotFoundError(Exception):
    """Raised when the supplied O*NET-SOC code is not found."""


def _unique_input_skills(skills: list[str]) -> tuple[list[str], dict[str, str]]:
    """Deduplicate inputs by normalized form, preserving first user wording."""
    index: dict[str, str] = {}
    for skill in skills:
        cleaned = skill.strip()
        key = normalize_text(cleaned)
        if key:
            index.setdefault(key, cleaned)
    return list(index.values()), index


def _requirement_payload(row: dict) -> dict:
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


def _status_counts(rows: list[dict]) -> dict:
    counts = Counter(row.get("review_status") or "UNKNOWN" for row in rows)
    return dict(sorted(counts.items()))


def _group_requirements(requirements: list[dict], group: str) -> list[dict]:
    return [row for row in requirements if row["skill_group"] == group]


def analyze_skill_gaps(skills: list[str], onet_soc_code: str) -> dict:
    """Compare student skills with one O*NET occupation catalogue.

    The legacy overall_coverage_percent is preserved for compatibility. It
    remains the equal-weight mean of available category scores and includes
    exact source-label, approved canonical/alias, and technology-key matches.
    New confirmed_* metrics exclude technology-key-only matches, which are
    surfaced as provisional rather than silently treated as approved mappings.
    """
    dsn = get_database_dsn()
    dataset_version = get_latest_dataset_version()
    all_rows = get_role_requirement_rows(dsn, dataset_version)

    occupation_rows = [
        row for row in all_rows
        if row["onet_soc_code"] == onet_soc_code
    ]
    if not occupation_rows:
        raise OccupationNotFoundError(
            f"No occupation found for O*NET-SOC code: {onet_soc_code}"
        )

    # One O*NET crosswalk skill is one requirement per skill group. This
    # prevents duplicate relationship rows from inflating the denominator.
    requirements = []
    seen = set()
    for row in occupation_rows:
        requirement_key = (row["crosswalk_id"], row["skill_group"])
        if requirement_key in seen:
            continue
        seen.add(requirement_key)
        requirements.append(row)

    unique_skills, student_skill_index = _unique_input_skills(skills)
    matched_requirements = []
    not_observed_requirements = []
    matched_requirement_ids: set[int] = set()
    confirmed_requirement_ids: set[int] = set()
    matched_input_skill_keys: set[str] = set()

    for requirement in requirements:
        match = find_requirement_match(requirement, student_skill_index)
        if not match:
            not_observed_requirements.append(requirement)
            continue

        matched_requirement_ids.add(requirement["crosswalk_id"])
        matched_input_skill_keys.add(normalize_text(match["provided_skill"]))
        if not match["is_provisional"]:
            confirmed_requirement_ids.add(requirement["crosswalk_id"])

        item = _requirement_payload(requirement)
        item.update({
            "required_skill": requirement["skill_label"],
            "provided_skill": match["provided_skill"],
            "match_basis": match["match_basis"],
            "is_provisional_match": match["is_provisional"],
            "canonical_mapping_approved": (
                requirement.get("review_status") == "APPROVED"
            ),
        })
        matched_requirements.append(item)

    essential_requirements = _group_requirements(requirements, "ESSENTIAL_SKILL")
    software_requirements = _group_requirements(requirements, "SOFTWARE_SKILL")
    essential_ids = {row["crosswalk_id"] for row in essential_requirements}
    software_ids = {row["crosswalk_id"] for row in software_requirements}

    essential_coverage = calculate_group_coverage(
        essential_requirements,
        matched_requirement_ids.intersection(essential_ids),
    )
    technology_coverage = calculate_group_coverage(
        software_requirements,
        matched_requirement_ids.intersection(software_ids),
    )
    overall_coverage = calculate_overall_coverage(
        essential_coverage, technology_coverage
    )

    confirmed_essential_coverage = calculate_group_coverage(
        essential_requirements,
        confirmed_requirement_ids.intersection(essential_ids),
    )
    confirmed_technology_coverage = calculate_group_coverage(
        software_requirements,
        confirmed_requirement_ids.intersection(software_ids),
    )
    confirmed_overall_coverage = calculate_overall_coverage(
        confirmed_essential_coverage, confirmed_technology_coverage
    )

    not_observed_requirements.sort(key=lambda row: (
        row["skill_group"] != "ESSENTIAL_SKILL",
        -(float(row["data_value"]) if row.get("data_value") is not None else 0.0),
        not bool(row.get("in_demand")),
        not bool(row.get("hot_technology")),
        row["skill_label"],
    ))
    not_observed_skills = [_requirement_payload(row) for row in not_observed_requirements]

    unmatched_input_skills = [
        skill for skill in unique_skills
        if normalize_text(skill) not in matched_input_skill_keys
    ]

    matched_status_counts = Counter(
        item["crosswalk_review_status"] or "UNKNOWN" for item in matched_requirements
    )
    provisional_count = sum(
        1 for item in matched_requirements if item["is_provisional_match"]
    )
    approved_canonical_match_count = sum(
        1 for item in matched_requirements
        if item["match_basis"] in {"APPROVED_CANONICAL", "APPROVED_ALIAS"}
    )
    approved_crosswalk_matched_requirement_count = sum(
        1 for item in matched_requirements
        if item["crosswalk_review_status"] == "APPROVED"
    )
    direct_source_match_count = sum(
        1 for item in matched_requirements
        if item["match_basis"] in {
            "EXACT_REQUIREMENT_LABEL",
            "EXACT_ONET_LABEL",
            "EXACT_ONET_SKILL_KEY",
        }
    )
    technology_key_match_count = sum(
        1 for item in matched_requirements
        if item["match_basis"] == "TECHNOLOGY_KEY"
    )

    occupation = occupation_rows[0]
    total_count = len(requirements)
    matched_count = len(matched_requirements)

    return {
        "dataset_version": dataset_version,
        "analysis_method": "WEIGHTED_ONET_SKILL_COVERAGE",
        "score_interpretation": (
            "Coverage is weighted overlap with the selected O*NET occupation "
            "catalogue, not proficiency, hiring probability, or proof of mastery. "
            "The legacy overall score is the equal-weight mean of available "
            "essential-skill and software-skill coverage. Exact source-label and "
            "approved canonical/alias matches are treated as confirmed; "
            "technology-key-only matches are provisional and are reported separately."
        ),
        "coverage_method": {
            "group_weighting": "EQUAL_WEIGHT_MEAN_OF_AVAILABLE_GROUPS",
            "within_group_weighting": (
                "ESSENTIAL_SKILL: max(importance, 0.1), default 1.0 when missing; "
                "SOFTWARE_SKILL: 1.0 + 0.25 if hot_technology + 0.50 if in_demand"
            ),
            "legacy_overall_includes_provisional_matches": True,
            "confirmed_overall_excludes_technology_key_only_matches": True,
        },
        "occupation": {
            "onet_soc_code": occupation["onet_soc_code"],
            "role_title": occupation["occupation_title"],
            "description": occupation.get("description"),
        },
        "summary": {
            "total_required_skills": total_count,
            # Backward-compatible field. It counts matched requirements, not
            # distinct student skills and not approved canonical mappings.
            "matched_skill_count": matched_count,
            "matched_requirement_count": matched_count,
            "not_observed_skill_count": len(not_observed_skills),
            "unique_matched_input_skill_count": len(matched_input_skill_keys),
            "confirmed_matched_requirement_count": matched_count - provisional_count,
            "provisional_matched_requirement_count": provisional_count,
            "approved_canonical_match_count": approved_canonical_match_count,
            "approved_crosswalk_matched_requirement_count": approved_crosswalk_matched_requirement_count,
            "direct_source_match_count": direct_source_match_count,
            "technology_key_match_count": technology_key_match_count,
            "overall_coverage_percent": overall_coverage,
            "essential_coverage_percent": essential_coverage,
            "technology_coverage_percent": technology_coverage,
            "confirmed_overall_coverage_percent": confirmed_overall_coverage,
            "confirmed_essential_coverage_percent": confirmed_essential_coverage,
            "confirmed_technology_coverage_percent": confirmed_technology_coverage,
            "provisional_match_percent_of_matched_requirements": round(
                provisional_count / matched_count * 100, 2
            ) if matched_count else 0.0,
            "crosswalk_review_status_counts": _status_counts(requirements),
            "matched_crosswalk_review_status_counts": dict(sorted(matched_status_counts.items())),
            "not_observed_crosswalk_review_status_counts": _status_counts(not_observed_requirements),
        },
        "matched_skills": matched_requirements,
        "not_observed_skills": not_observed_skills,
        "unmatched_input_skills": unmatched_input_skills,
        "crosswalk_review_status_counts": _status_counts(requirements),
    }
