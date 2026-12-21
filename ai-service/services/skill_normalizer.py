
import re
from functools import lru_cache

from services.catalog import (
    get_database_dsn,
    get_latest_dataset_version,
    get_skill_records,
)


def normalize_text(value: str) -> str:
    """
    Normalize skill text for exact catalogue lookup.

    Preserve symbols used in technical skills,
    such as C++, C#, and .NET.
    """

    value = str(value).casefold().strip()
    value = value.replace("&", " and ")

    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    value = re.sub(r"\s+", " ", value)

    return value.strip()


@lru_cache(maxsize=2)
def build_skill_index(dsn: str, dataset_version: str):
    """Build an exact-match index from database records."""

    records = get_skill_records(dsn, dataset_version)

    index = {}

    for record in records:

        labels = [
            (record["onet_skill"], "onet_skill"),
            (record["canonical_skill"], "canonical_skill"),
        ]

        aliases = record["aliases"] or ""

        for alias in aliases.split("|"):
            labels.append((alias, "alias"))

        for label, match_type in labels:

            if not label:
                continue

            key = normalize_text(label)

            if not key:
                continue

            bucket = index.setdefault(key, {})

            entry = bucket.setdefault(
                record["id"],
                {
                    "record": record,
                    "matched_by": set()
                }
            )

            entry["matched_by"].add(match_type)

    return index


def get_candidate_status(review_status: str) -> str:

    statuses = {
        "APPROVED": "APPROVED",
        "PENDING": "PENDING_REVIEW",
        "UNMATCHED": "UNMAPPED_SOURCE_SKILL",
        "REJECTED": "REJECTED_MAPPING"
    }

    return statuses.get(review_status, "UNKNOWN_STATUS")


def normalize_skills(skills: list[str]) -> dict:
    """Look up skills using the PostgreSQL reference catalogue."""

    dsn = get_database_dsn()

    dataset_version = get_latest_dataset_version()

    index = build_skill_index(dsn, dataset_version)

    results = []

    for original_skill in skills:

        normalized_input = normalize_text(original_skill)

        matched_entries = index.get(normalized_input, {})

        candidates = []

        for entry in matched_entries.values():

            record = entry["record"]

            review_status = record["review_status"]

            approved = review_status == "APPROVED"
            pending = review_status == "PENDING"

            candidates.append({

                "crosswalk_id": record["id"],

                "onet_skill": record["onet_skill"],

                "canonical_skill": (
                    record["canonical_skill"] if approved else None
                ),

                "canonical_skill_candidate": (
                    record["canonical_skill"] if pending else None
                ),

                "esco_uri": (
                    record["esco_uri"] if approved else None
                ),

                "esco_uri_candidate": (
                    record["esco_uri"] if pending else None
                ),

                "skill_group": record["skill_group"],

                "review_status": review_status,

                "mapping_status": get_candidate_status(review_status),

                "mapping_method": record["mapping_method"],

                "match_score": (
                    float(record["match_score"])
                    if record["match_score"] is not None
                    else None
                ),

                "technology_key": record["technology_key"],

                "matched_by": sorted(entry["matched_by"])

            })

        candidates.sort(
            key=lambda item: (
                item["skill_group"],
                item["onet_skill"]
            )
        )

        if not candidates:
            result_status = "NOT_FOUND"

        elif len(candidates) > 1:
            result_status = "AMBIGUOUS"

        else:
            result_status = candidates[0]["mapping_status"]

        results.append({

            "input_skill": original_skill,

            "normalized_input": normalized_input,

            "status": result_status,

            "candidates": candidates

        })

    return {

        "dataset_version": dataset_version,

        "total_input_skills": len(skills),

        "results": results

    }
