"""Read-only Jobspiq India technology skill-demand snapshot service.

This is descriptive market data, not a candidate-outcome or role-fit model.
"""
import csv
import re
from pathlib import Path
from typing import Iterable

DATA_FILE = (
    Path(__file__).resolve().parents[1]
    / "data"
    / "processed"
    / "jobspiq_skill_demand.csv"
)
TOP_SKILL_LIMIT = 10


def normalize_skill(value: str) -> str:
    """Conservative label normalization; deliberately does not infer aliases."""
    value = str(value or "").casefold().strip()
    value = value.replace("&", " and ")
    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    return re.sub(r"\s+", " ", value).strip()


def _read_snapshot(path: Path = DATA_FILE) -> list[dict]:
    if not path.is_file():
        raise FileNotFoundError("The processed Jobspiq skill-demand snapshot is missing.")

    with path.open("r", encoding="utf-8-sig", newline="") as handle:
        reader = csv.DictReader(handle)
        required = {
            "rank", "skill", "active_jobs", "share_of_tech_jobs_pct",
            "as_of", "window_days", "attribution",
        }
        if not reader.fieldnames or not required.issubset(set(reader.fieldnames)):
            raise ValueError("The Jobspiq skill-demand snapshot has an unexpected schema.")

        rows = []
        for row in reader:
            skill = (row.get("skill") or "").strip()
            if not skill:
                continue
            try:
                rows.append({
                    "rank": int(row["rank"]),
                    "skill": skill,
                    "active_jobs": int(row["active_jobs"]),
                    "share_of_tech_jobs_percent": float(row["share_of_tech_jobs_pct"]),
                    "snapshot_date": row["as_of"],
                    "observation_window_days": int(row["window_days"]),
                    "attribution": row["attribution"],
                    "page_url": row.get("page_url") or None,
                })
            except (TypeError, ValueError, KeyError) as exc:
                raise ValueError("The Jobspiq snapshot contains an invalid numeric value.") from exc

    if not rows:
        raise ValueError("The Jobspiq skill-demand snapshot contains no usable rows.")
    return sorted(rows, key=lambda item: (item["rank"], item["skill"].casefold()))


def build_market_demand_response(
    skills: Iterable[str],
    rows: list[dict],
) -> dict:
    """Build a response from a supplied snapshot; useful for deterministic tests."""
    profile_skills = []
    seen = set()
    for raw in skills or []:
        label = str(raw or "").strip()
        key = normalize_skill(label)
        if label and key and key not in seen:
            seen.add(key)
            profile_skills.append((label, key))

    demand_by_key = {normalize_skill(row["skill"]): row for row in rows}
    matched = []
    for label, key in profile_skills:
        row = demand_by_key.get(key)
        if row:
            matched.append({
                "profile_skill": label,
                "market_skill": row["skill"],
                "rank": row["rank"],
                "active_jobs": row["active_jobs"],
                "share_of_tech_jobs_percent": row["share_of_tech_jobs_percent"],
            })

    matched.sort(key=lambda item: (item["rank"], item["market_skill"].casefold()))
    first = rows[0]
    return {
        "source": "Jobspiq",
        "dataset_name": "Jobspiq India technology skills demand",
        "snapshot_date": first["snapshot_date"],
        "observation_window_days": first["observation_window_days"],
        "market_scope": "India technology jobs",
        "total_skills_in_snapshot": len(rows),
        "matched_profile_skills": matched,
        "top_skills": [
            {
                "rank": row["rank"],
                "skill": row["skill"],
                "active_jobs": row["active_jobs"],
                "share_of_tech_jobs_percent": row["share_of_tech_jobs_percent"],
            }
            for row in rows[:TOP_SKILL_LIMIT]
        ],
        "attribution": first["attribution"],
        "interpretation": (
            "Counts describe observed job-market demand in this dated dataset snapshot. "
            "They are not hiring probabilities, candidate suitability scores, or "
            "role-specific requirements. Profile matches use conservative normalized "
            "label equality; aliases are not inferred."
        ),
    }


def get_market_demand_insights(skills: Iterable[str]) -> dict:
    return build_market_demand_response(skills, _read_snapshot())
