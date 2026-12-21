"""
THRIVYA - Master Skill Crosswalk Builder

Builds source-specific and consolidated O*NET–ESCO skill crosswalks.

Outputs:
    essential_skill_crosswalk.csv
    essential_skill_review.csv
    essential_skill_unmatched.csv
    essential_skill_relationships.csv

    software_skill_crosswalk.csv
    software_skill_review.csv
    software_skill_unmatched.csv
    software_skill_relationships.csv

    skill_crosswalk.csv
    skill_relationships.csv
    skill_crosswalk_summary.json

Run from ai-service:
    python -m scripts.build_skill_crosswalk

Important:
- Exact and fuzzy mappings are candidates, not automatically approved.
- UNMATCHED means no candidate met the configured threshold.
- dataset_version records the preparation snapshot cutoff from
  dataset_manifest.json. It is not a claim about the official ESCO
  or O*NET release number.
"""

import json
import re
from collections import defaultdict
from difflib import SequenceMatcher
from pathlib import Path

import pandas as pd


# ============================================================
# PATHS AND CONFIGURATION
# ============================================================

PROJECT_ROOT = Path(__file__).resolve().parents[1]
PROCESSED_DIR = PROJECT_ROOT / "data" / "processed"

ESCO_FILE = PROCESSED_DIR / "esco_skills.csv"
ONET_FILE = PROCESSED_DIR / "onet_role_skills.csv"
MANIFEST_FILE = PROCESSED_DIR / "dataset_manifest.json"

# These thresholds preserve the thresholds used in the current pipeline.
ESSENTIAL_FUZZY_THRESHOLD = 0.74
SOFTWARE_FUZZY_THRESHOLD = 0.82

ESSENTIAL_SOURCE = "ONET_ESSENTIAL_SKILL"
SOFTWARE_SOURCE = "ONET_SOFTWARE_SKILL"

ESSENTIAL_GROUP = "ESSENTIAL_SKILL"
SOFTWARE_GROUP = "SOFTWARE_SKILL"

# Add reviewed overrides here only when you have verified the equivalence.
# Keys are O*NET skill labels; values are ESCO canonical labels or aliases.
ESSENTIAL_MANUAL_OVERRIDES = {}
SOFTWARE_MANUAL_OVERRIDES = {}

ESCO_REQUIRED_COLUMNS = [
    "source_id",
    "canonical_label",
    "aliases",
]

ONET_REQUIRED_COLUMNS = [
    "skill_label",
    "element_id",
    "source",
]


# ============================================================
# NORMALIZATION
# ============================================================

def normalize_text(value):
    """Normalize labels for deterministic text comparison."""
    if value is None or pd.isna(value):
        return ""

    value = str(value).casefold().strip()
    value = value.replace("&", " and ")
    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    value = re.sub(r"\s+", " ", value)

    return value.strip()


def tokenize(value):
    """Return the set of normalized tokens in a label."""
    return set(normalize_text(value).split())


def split_aliases(value):
    """Split ESCO's pipe-separated aliases and remove empty entries."""
    if value is None or pd.isna(value):
        return []

    return [
        alias.strip()
        for alias in str(value).split("|")
        if alias.strip()
    ]


# ============================================================
# INPUT LOADING AND VALIDATION
# ============================================================

def validate_columns(df, required_columns, filename):
    missing = [
        column
        for column in required_columns
        if column not in df.columns
    ]

    if missing:
        raise ValueError(
            f"Missing required columns in {filename}: {missing}\n"
            f"Available columns: {df.columns.tolist()}"
        )


def load_dataset_version():
    """
    Read the preparation snapshot cutoff from dataset_manifest.json.

    This value identifies the prepared dataset snapshot, not the official
    release version of either ESCO or O*NET.
    """
    if not MANIFEST_FILE.exists():
        print(
            "WARNING: dataset_manifest.json not found. "
            "dataset_version will be recorded as 'unknown'."
        )
        return "unknown"

    with MANIFEST_FILE.open("r", encoding="utf-8") as file:
        manifest = json.load(file)

    version = manifest.get("as_of_cutoff")

    if not version:
        print(
            "WARNING: as_of_cutoff missing from dataset_manifest.json. "
            "dataset_version will be recorded as 'unknown'."
        )
        return "unknown"

    return str(version)


def load_datasets():
    if not ESCO_FILE.exists():
        raise FileNotFoundError(f"ESCO input not found: {ESCO_FILE}")

    if not ONET_FILE.exists():
        raise FileNotFoundError(f"O*NET input not found: {ONET_FILE}")

    esco_df = pd.read_csv(ESCO_FILE, dtype=str).fillna("")
    onet_df = pd.read_csv(ONET_FILE).fillna("")

    validate_columns(
        esco_df,
        ESCO_REQUIRED_COLUMNS,
        ESCO_FILE.name,
    )
    validate_columns(
        onet_df,
        ONET_REQUIRED_COLUMNS,
        ONET_FILE.name,
    )

    return esco_df, onet_df


# ============================================================
# ESCO LOOKUP INDEXES
# ============================================================

def build_esco_lookup(esco_df):
    """
    Build canonical, alias, and token indexes.

    The record lookup is constructed once and reused during fuzzy matching.
    This avoids rebuilding a large dictionary for every O*NET skill.
    """
    canonical_lookup = {}
    alias_lookup = {}
    record_lookup = {}
    token_index = defaultdict(set)

    esco_df = esco_df.sort_values(
        by=["canonical_label", "source_id"],
        kind="stable",
    ).reset_index(drop=True)

    for _, row in esco_df.iterrows():
        canonical = str(row["canonical_label"]).strip()
        uri = str(row["source_id"]).strip()

        if not canonical or not uri:
            continue

        canonical_key = normalize_text(canonical)

        if not canonical_key:
            continue

        raw_aliases = str(row.get("aliases", "")).strip()

        record = {
            "canonical_skill": canonical,
            "esco_uri": uri,
            "esco_skill_type": str(row.get("skillType", "")).strip(),
            "esco_reuse_level": str(row.get("reuseLevel", "")).strip(),
            "aliases": raw_aliases,
        }

        # Deterministic handling of duplicate normalized labels.
        canonical_lookup.setdefault(canonical_key, record)
        record_lookup.setdefault(canonical_key, record)

        for token in tokenize(canonical_key):
            token_index[token].add(canonical_key)

        for alias in split_aliases(raw_aliases):
            alias_key = normalize_text(alias)

            if not alias_key:
                continue

            alias_lookup.setdefault(alias_key, record)
            record_lookup.setdefault(alias_key, record)

            for token in tokenize(alias_key):
                token_index[token].add(alias_key)

    return (
        canonical_lookup,
        alias_lookup,
        record_lookup,
        token_index,
    )


# ============================================================
# FUZZY MATCHING
# ============================================================

def calculate_similarity(source, target):
    """
    Calculate a conservative similarity score:
        65% character similarity
        35% token Jaccard similarity
    """
    source = normalize_text(source)
    target = normalize_text(target)

    if not source or not target:
        return 0.0

    character_score = SequenceMatcher(
        None,
        source,
        target,
    ).ratio()

    source_tokens = tokenize(source)
    target_tokens = tokenize(target)

    union = source_tokens | target_tokens

    token_score = (
        len(source_tokens & target_tokens) / len(union)
        if union
        else 0.0
    )

    return 0.65 * character_score + 0.35 * token_score


def find_fuzzy_candidate(onet_skill, record_lookup, token_index):
    """
    Find the best candidate among ESCO names sharing at least one token.

    Returns:
        (ESCO record or None, best score)
    """
    source_key = normalize_text(onet_skill)
    source_tokens = tokenize(source_key)

    candidate_keys = set()

    for token in source_tokens:
        candidate_keys.update(token_index.get(token, set()))

    best_record = None
    best_score = 0.0
    best_key = ""

    for candidate_key in sorted(candidate_keys):
        score = calculate_similarity(source_key, candidate_key)

        if (
            score > best_score
            or (
                score == best_score
                and (
                    not best_key
                    or candidate_key < best_key
                )
            )
        ):
            best_score = score
            best_key = candidate_key
            best_record = record_lookup[candidate_key]

    if best_record is None:
        return None, 0.0

    return best_record, round(best_score, 4)


# ============================================================
# SKILL MATCHING
# ============================================================

def match_skill(
    onet_skill,
    canonical_lookup,
    alias_lookup,
    record_lookup,
    token_index,
    fuzzy_threshold,
    manual_overrides=None,
):
    """
    Matching priority:
        1. Manual override
        2. Exact canonical match
        3. Exact alias match
        4. Fuzzy candidate above threshold
        5. Unmatched

    All mapped results remain PENDING for human review.
    """
    manual_overrides = manual_overrides or {}

    normalized_overrides = {
        normalize_text(key): value
        for key, value in manual_overrides.items()
    }

    skill_key = normalize_text(onet_skill)

    # 1. Manual override
    override_target = normalized_overrides.get(skill_key)

    if override_target:
        override_key = normalize_text(override_target)

        record = canonical_lookup.get(override_key)
        if record is None:
            record = alias_lookup.get(override_key)

        if record is None:
            raise ValueError(
                f"Manual override target '{override_target}' "
                f"for O*NET skill '{onet_skill}' was not found in ESCO."
            )

        return {
            **record,
            "mapping_method": "MANUAL_OVERRIDE",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 2. Exact canonical match
    if skill_key in canonical_lookup:
        return {
            **canonical_lookup[skill_key],
            "mapping_method": "EXACT_CANONICAL",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 3. Exact alias match
    if skill_key in alias_lookup:
        return {
            **alias_lookup[skill_key],
            "mapping_method": "EXACT_ALIAS",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 4. Fuzzy candidate
    candidate, score = find_fuzzy_candidate(
        onet_skill,
        record_lookup,
        token_index,
    )

    if candidate is not None and score >= fuzzy_threshold:
        return {
            **candidate,
            "mapping_method": "FUZZY_CANDIDATE",
            "match_score": score,
            "review_status": "PENDING",
        }

    # 5. Unmatched
    return {
        "canonical_skill": "",
        "esco_uri": "",
        "esco_skill_type": "",
        "esco_reuse_level": "",
        "aliases": "",
        "mapping_method": "UNMATCHED",
        "match_score": score,
        "review_status": "UNMATCHED",
    }


# ============================================================
# TECHNOLOGY NORMALIZATION
# ============================================================

SOFTWARE_TECHNOLOGY_ALIASES = {
    "oracle java": "java",
    "structured query language sql": "sql",
    "sql": "sql",
    "the mathworks matlab": "matlab",
    "microsoft excel": "microsoft excel",
    "microsoft word": "microsoft word",
    "microsoft powerpoint": "microsoft powerpoint",
    "microsoft outlook": "microsoft outlook",
}


def normalize_technology_name(skill_name):
    """
    Create a normalized technology key.

    This is separate from ESCO equivalence. A technology key does not
    mean that an ESCO mapping has been established.
    """
    key = normalize_text(skill_name)
    return SOFTWARE_TECHNOLOGY_ALIASES.get(key, key)


# ============================================================
# BUILD ONE SOURCE CROSSWALK
# ============================================================

def build_source_crosswalk(
    source_name,
    skill_group,
    output_prefix,
    fuzzy_threshold,
    onet_df,
    dataset_version,
    esco_indexes,
    manual_overrides=None,
    software_mode=False,
):
    print("\n" + "=" * 65)
    print(f"BUILDING {source_name} CROSSWALK")
    print("=" * 65)

    (
        canonical_lookup,
        alias_lookup,
        record_lookup,
        token_index,
    ) = esco_indexes

    source_df = onet_df[
        onet_df["source"].astype(str).str.strip() == source_name
    ].copy()

    if source_df.empty:
        raise ValueError(f"No O*NET records found for source: {source_name}")

    source_df["skill_label"] = (
        source_df["skill_label"].astype(str).str.strip()
    )

    source_df = source_df[
        source_df["skill_label"] != ""
    ].copy()

    source_df["onet_skill_key"] = (
        source_df["skill_label"].apply(normalize_text)
    )

    source_df["skill_group"] = skill_group

    # Aggregate each unique skill once while preserving all O*NET element IDs.
    unique_skills = (
        source_df.groupby("onet_skill_key", as_index=False)
        .agg(
            onet_skill=("skill_label", "first"),
            onet_element_ids=(
                "element_id",
                lambda values: " | ".join(
                    sorted({
                        str(value).strip()
                        for value in values
                        if str(value).strip()
                    })
                ),
            ),
        )
        .sort_values("onet_skill")
        .reset_index(drop=True)
    )

    print(f"ESCO searchable names: {len(record_lookup):,}")
    print(f"Original O*NET relationships: {len(source_df):,}")
    print(f"Unique O*NET skill names: {len(unique_skills):,}")

    results = []

    for _, row in unique_skills.iterrows():
        skill = row["onet_skill"]

        result = match_skill(
            onet_skill=skill,
            canonical_lookup=canonical_lookup,
            alias_lookup=alias_lookup,
            record_lookup=record_lookup,
            token_index=token_index,
            fuzzy_threshold=fuzzy_threshold,
            manual_overrides=manual_overrides,
        )

        output_row = {
            "onet_skill": skill,
            "onet_skill_key": row["onet_skill_key"],
            "onet_element_ids": row["onet_element_ids"],
            "skill_group": skill_group,
            "source": source_name,
            "dataset_version": dataset_version,
            **result,
        }

        if software_mode:
            output_row["technology_key"] = normalize_technology_name(skill)
        else:
            output_row["technology_key"] = ""

        results.append(output_row)

    crosswalk_df = pd.DataFrame(results)

    # Keep a stable, documented column order.
    crosswalk_columns = [
        "onet_skill",
        "onet_skill_key",
        "onet_element_ids",
        "skill_group",
        "source",
        "canonical_skill",
        "esco_uri",
        "aliases",
        "esco_skill_type",
        "esco_reuse_level",
        "mapping_method",
        "match_score",
        "review_status",
        "dataset_version",
        "technology_key",
    ]
    crosswalk_df = crosswalk_df[crosswalk_columns]

    # Preserve prior human decisions across rebuilds. A decision is retained
    # only when the O*NET key still points to the same ESCO URI.
    previous_path = PROCESSED_DIR / f"{output_prefix}_crosswalk.csv"
    if previous_path.exists():
        previous_df = pd.read_csv(previous_path, dtype=str).fillna("")
        required_previous = {"onet_skill_key", "esco_uri", "review_status"}
        if required_previous.issubset(previous_df.columns):
            previous_df = previous_df[
                previous_df["review_status"].isin(["APPROVED", "REJECTED"])
            ].drop_duplicates("onet_skill_key", keep="last")
            decisions = previous_df.set_index("onet_skill_key").to_dict("index")
            for index, current in crosswalk_df.iterrows():
                prior = decisions.get(current["onet_skill_key"])
                if prior and str(prior.get("esco_uri", "")) == str(current["esco_uri"]):
                    crosswalk_df.at[index, "review_status"] = prior["review_status"]

    # Statistics
    statistics = (
        crosswalk_df["mapping_method"]
        .value_counts()
        .sort_index()
        .to_dict()
    )

    mapped_df = crosswalk_df[
        crosswalk_df["mapping_method"] != "UNMATCHED"
    ].copy()

    unmatched_df = crosswalk_df[
        crosswalk_df["mapping_method"] == "UNMATCHED"
    ].copy()

    review_df = mapped_df.copy()

    # Join the unique-skill mapping back to every original relationship.
    mapping_columns = [
        "onet_skill_key",
        "skill_group",
        "canonical_skill",
        "esco_uri",
        "aliases",
        "esco_skill_type",
        "esco_reuse_level",
        "mapping_method",
        "match_score",
        "review_status",
        "dataset_version",
        "technology_key",
    ]

    relationship_df = source_df.merge(
        crosswalk_df[mapping_columns],
        on=["onet_skill_key", "skill_group"],
        how="left",
        validate="many_to_one",
    )

    # Ensure the join did not lose or multiply original relationships.
    if len(relationship_df) != len(source_df):
        raise RuntimeError(
            f"{source_name}: relationship count changed during mapping. "
            f"Before={len(source_df)}, after={len(relationship_df)}"
        )

    # Save source-specific outputs.
    PROCESSED_DIR.mkdir(parents=True, exist_ok=True)

    outputs = {
        "crosswalk": PROCESSED_DIR / f"{output_prefix}_crosswalk.csv",
        "review": PROCESSED_DIR / f"{output_prefix}_review.csv",
        "unmatched": PROCESSED_DIR / f"{output_prefix}_unmatched.csv",
        "relationships": (
            PROCESSED_DIR / f"{output_prefix}_relationships.csv"
        ),
    }

    crosswalk_df.to_csv(
        outputs["crosswalk"],
        index=False,
        encoding="utf-8-sig",
    )
    review_df.to_csv(
        outputs["review"],
        index=False,
        encoding="utf-8-sig",
    )
    unmatched_df.to_csv(
        outputs["unmatched"],
        index=False,
        encoding="utf-8-sig",
    )
    relationship_df.to_csv(
        outputs["relationships"],
        index=False,
        encoding="utf-8-sig",
    )

    print("\nMATCHING STATISTICS")
    for method, count in sorted(statistics.items()):
        print(f"{method:<25}: {count:,}")

    print("\nTOTALS")
    print(f"Unique skills: {len(crosswalk_df):,}")
    print(f"Mapped candidates: {len(mapped_df):,}")
    print(f"Unmatched skills: {len(unmatched_df):,}")
    print(f"Original relationships: {len(relationship_df):,}")

    print("\nOUTPUT FILES")
    for label, path in outputs.items():
        print(f"{label.title()}: {path}")

    return {
        "source": source_name,
        "skill_group": skill_group,
        "unique_skills": len(crosswalk_df),
        "mapped_candidates": len(mapped_df),
        "unmatched": len(unmatched_df),
        "relationships": len(relationship_df),
        "statistics": {
            key: int(value)
            for key, value in statistics.items()
        },
        "crosswalk": crosswalk_df,
        "relationships_df": relationship_df,
    }


# ============================================================
# CONSOLIDATED OUTPUT VALIDATION
# ============================================================

def validate_consolidated_outputs(crosswalk_df, relationships_df):
    """Run essential integrity checks before writing the summary."""
    composite_key = ["skill_group", "onet_skill_key"]

    if crosswalk_df.duplicated(composite_key).any():
        duplicates = crosswalk_df.loc[
            crosswalk_df.duplicated(composite_key, keep=False),
            composite_key,
        ]
        raise ValueError(
            "Duplicate skill-group/O*NET keys found:\n"
            f"{duplicates.head(20)}"
        )

    if crosswalk_df["onet_skill_key"].isna().any():
        raise ValueError("Missing onet_skill_key in consolidated crosswalk.")

    if relationships_df["onet_skill_key"].isna().any():
        raise ValueError("Missing onet_skill_key in relationships.")

    valid_statuses = {
        "PENDING",
        "APPROVED",
        "REJECTED",
        "UNMATCHED",
    }

    invalid_statuses = (
        set(crosswalk_df["review_status"].dropna().unique())
        - valid_statuses
    )

    if invalid_statuses:
        raise ValueError(
            f"Invalid review_status values: {sorted(invalid_statuses)}"
        )

    mapped = crosswalk_df["mapping_method"] != "UNMATCHED"
    unmatched = ~mapped

    if crosswalk_df.loc[mapped, "esco_uri"].eq("").any():
        raise ValueError("Mapped crosswalk records are missing ESCO URIs.")

    if crosswalk_df.loc[unmatched, "esco_uri"].ne("").any():
        raise ValueError("Unmatched records unexpectedly contain ESCO URIs.")

    if crosswalk_df.loc[mapped, "canonical_skill"].eq("").any():
        raise ValueError(
            "Mapped crosswalk records are missing canonical skill labels."
        )

    if crosswalk_df.loc[unmatched, "review_status"].ne("UNMATCHED").any():
        raise ValueError("Unmatched records have inconsistent review status.")

    if crosswalk_df.loc[mapped, "review_status"].eq("UNMATCHED").any():
        raise ValueError("Mapped records are incorrectly marked UNMATCHED.")

    # Confirm that every relationship has a matching composite crosswalk key.
    crosswalk_keys = set(
        zip(
            crosswalk_df["skill_group"],
            crosswalk_df["onet_skill_key"],
        )
    )
    relationship_keys = set(
        zip(
            relationships_df["skill_group"],
            relationships_df["onet_skill_key"],
        )
    )

    missing_relationship_keys = relationship_keys - crosswalk_keys

    if missing_relationship_keys:
        raise ValueError(
            "Some relationships do not have crosswalk entries: "
            f"{list(missing_relationship_keys)[:10]}"
        )

    print("\nConsolidated output integrity checks: PASS")


# ============================================================
# MASTER EXECUTION
# ============================================================

def main():
    print("\n" + "=" * 65)
    print("THRIVYA MASTER SKILL CROSSWALK BUILDER")
    print("=" * 65)

    # Load source data and ESCO indexes once.
    esco_df, onet_df = load_datasets()
    dataset_version = load_dataset_version()

    print(f"\nESCO records: {len(esco_df):,}")
    print(f"O*NET relationship records: {len(onet_df):,}")
    print(f"Dataset snapshot version: {dataset_version}")

    esco_indexes = build_esco_lookup(esco_df)

    print(
        "ESCO searchable names: "
        f"{len(esco_indexes[2]):,}"
    )

    # Build essential-skill crosswalk.
    essential_result = build_source_crosswalk(
        source_name=ESSENTIAL_SOURCE,
        skill_group=ESSENTIAL_GROUP,
        output_prefix="essential_skill",
        fuzzy_threshold=ESSENTIAL_FUZZY_THRESHOLD,
        onet_df=onet_df,
        dataset_version=dataset_version,
        esco_indexes=esco_indexes,
        manual_overrides=ESSENTIAL_MANUAL_OVERRIDES,
        software_mode=False,
    )

    # Build software-skill crosswalk.
    software_result = build_source_crosswalk(
        source_name=SOFTWARE_SOURCE,
        skill_group=SOFTWARE_GROUP,
        output_prefix="software_skill",
        fuzzy_threshold=SOFTWARE_FUZZY_THRESHOLD,
        onet_df=onet_df,
        dataset_version=dataset_version,
        esco_indexes=esco_indexes,
        manual_overrides=SOFTWARE_MANUAL_OVERRIDES,
        software_mode=True,
    )

    # Combine unique-skill crosswalks.
    combined_crosswalk = pd.concat(
        [
            essential_result["crosswalk"],
            software_result["crosswalk"],
        ],
        ignore_index=True,
    )

    # Combine original occupation-skill relationships.
    combined_relationships = pd.concat(
        [
            essential_result["relationships_df"],
            software_result["relationships_df"],
        ],
        ignore_index=True,
    )

    # Validate before writing consolidated outputs.
    validate_consolidated_outputs(
        combined_crosswalk,
        combined_relationships,
    )

    # Save consolidated CSV files.
    crosswalk_path = PROCESSED_DIR / "skill_crosswalk.csv"
    relationships_path = PROCESSED_DIR / "skill_relationships.csv"

    combined_crosswalk.to_csv(
        crosswalk_path,
        index=False,
        encoding="utf-8-sig",
    )
    combined_relationships.to_csv(
        relationships_path,
        index=False,
        encoding="utf-8-sig",
    )

    # Build summary.
    mapped_count = int(
        (combined_crosswalk["mapping_method"] != "UNMATCHED").sum()
    )
    unmatched_count = int(
        (combined_crosswalk["mapping_method"] == "UNMATCHED").sum()
    )

    summary = {
        "project": "THRIVYA",
        "description": "Consolidated ESCO and O*NET skill crosswalk",
        "dataset_version": dataset_version,
        "dataset_version_note": (
            "Preparation snapshot cutoff from dataset_manifest.json; "
            "not the official ESCO or O*NET release number."
        ),
        "matching_configuration": {
            "essential_fuzzy_threshold": ESSENTIAL_FUZZY_THRESHOLD,
            "software_fuzzy_threshold": SOFTWARE_FUZZY_THRESHOLD,
            "mapped_records_require_human_review": True,
        },
        "essential_skills": {
            key: value
            for key, value in essential_result.items()
            if key not in {"crosswalk", "relationships_df"}
        },
        "software_skills": {
            key: value
            for key, value in software_result.items()
            if key not in {"crosswalk", "relationships_df"}
        },
        "combined": {
            "unique_skill_records": int(len(combined_crosswalk)),
            "occupation_skill_relationships": int(
                len(combined_relationships)
            ),
            "mapped_candidates": mapped_count,
            "unmatched": unmatched_count,
            "review_status_counts": {
                str(key): int(value)
                for key, value in (
                    combined_crosswalk["review_status"]
                    .value_counts()
                    .to_dict()
                    .items()
                )
            },
            "skill_group_counts": {
                str(key): int(value)
                for key, value in (
                    combined_crosswalk["skill_group"]
                    .value_counts()
                    .to_dict()
                    .items()
                )
            },
        },
        "outputs": {
            "skill_crosswalk.csv": int(len(combined_crosswalk)),
            "skill_relationships.csv": int(len(combined_relationships)),
        },
    }

    summary_path = PROCESSED_DIR / "skill_crosswalk_summary.json"

    with summary_path.open("w", encoding="utf-8") as file:
        json.dump(
            summary,
            file,
            indent=4,
            ensure_ascii=False,
        )

    # Final report.
    print("\n" + "=" * 65)
    print("THRIVYA MASTER CROSSWALK COMPLETED")
    print("=" * 65)

    print(
        "Essential unique skills: "
        f"{essential_result['unique_skills']:,}"
    )
    print(
        "Software unique skills: "
        f"{software_result['unique_skills']:,}"
    )
    print(
        "Combined unique records: "
        f"{len(combined_crosswalk):,}"
    )
    print(
        "Combined relationships: "
        f"{len(combined_relationships):,}"
    )
    print(f"Mapped candidates: {mapped_count:,}")
"""
THRIVYA - Master Skill Crosswalk Builder

Builds source-specific and consolidated O*NET–ESCO skill crosswalks.

Outputs:
    essential_skill_crosswalk.csv
    essential_skill_review.csv
    essential_skill_unmatched.csv
    essential_skill_relationships.csv

    software_skill_crosswalk.csv
    software_skill_review.csv
    software_skill_unmatched.csv
    software_skill_relationships.csv

    skill_crosswalk.csv
    skill_relationships.csv
    skill_crosswalk_summary.json

Run from ai-service:
    python -m scripts.build_skill_crosswalk

Important:
- Exact and fuzzy mappings are candidates, not automatically approved.
- UNMATCHED means no candidate met the configured threshold.
- dataset_version records the preparation snapshot cutoff from
  dataset_manifest.json. It is not a claim about the official ESCO
  or O*NET release number.
"""

import json
import re
from collections import defaultdict
from difflib import SequenceMatcher
from pathlib import Path

import pandas as pd


# ============================================================
# PATHS AND CONFIGURATION
# ============================================================

PROJECT_ROOT = Path(__file__).resolve().parents[1]
PROCESSED_DIR = PROJECT_ROOT / "data" / "processed"

ESCO_FILE = PROCESSED_DIR / "esco_skills.csv"
ONET_FILE = PROCESSED_DIR / "onet_role_skills.csv"
MANIFEST_FILE = PROCESSED_DIR / "dataset_manifest.json"

# These thresholds preserve the thresholds used in the current pipeline.
ESSENTIAL_FUZZY_THRESHOLD = 0.74
SOFTWARE_FUZZY_THRESHOLD = 0.82

ESSENTIAL_SOURCE = "ONET_ESSENTIAL_SKILL"
SOFTWARE_SOURCE = "ONET_SOFTWARE_SKILL"

ESSENTIAL_GROUP = "ESSENTIAL_SKILL"
SOFTWARE_GROUP = "SOFTWARE_SKILL"

# Add reviewed overrides here only when you have verified the equivalence.
# Keys are O*NET skill labels; values are ESCO canonical labels or aliases.
ESSENTIAL_MANUAL_OVERRIDES = {}
SOFTWARE_MANUAL_OVERRIDES = {}

ESCO_REQUIRED_COLUMNS = [
    "source_id",
    "canonical_label",
    "aliases",
]

ONET_REQUIRED_COLUMNS = [
    "skill_label",
    "element_id",
    "source",
]


# ============================================================
# NORMALIZATION
# ============================================================

def normalize_text(value):
    """Normalize labels for deterministic text comparison."""
    if value is None or pd.isna(value):
        return ""

    value = str(value).casefold().strip()
    value = value.replace("&", " and ")
    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    value = re.sub(r"\s+", " ", value)

    return value.strip()


def tokenize(value):
    """Return the set of normalized tokens in a label."""
    return set(normalize_text(value).split())


def split_aliases(value):
    """Split ESCO's pipe-separated aliases and remove empty entries."""
    if value is None or pd.isna(value):
        return []

    return [
        alias.strip()
        for alias in str(value).split("|")
        if alias.strip()
    ]


# ============================================================
# INPUT LOADING AND VALIDATION
# ============================================================

def validate_columns(df, required_columns, filename):
    missing = [
        column
        for column in required_columns
        if column not in df.columns
    ]

    if missing:
        raise ValueError(
            f"Missing required columns in {filename}: {missing}\n"
            f"Available columns: {df.columns.tolist()}"
        )


def load_dataset_version():
    """
    Read the preparation snapshot cutoff from dataset_manifest.json.

    This value identifies the prepared dataset snapshot, not the official
    release version of either ESCO or O*NET.
    """
    if not MANIFEST_FILE.exists():
        print(
            "WARNING: dataset_manifest.json not found. "
            "dataset_version will be recorded as 'unknown'."
        )
        return "unknown"

    with MANIFEST_FILE.open("r", encoding="utf-8") as file:
        manifest = json.load(file)

    version = manifest.get("as_of_cutoff")

    if not version:
        print(
            "WARNING: as_of_cutoff missing from dataset_manifest.json. "
            "dataset_version will be recorded as 'unknown'."
        )
        return "unknown"

    return str(version)


def load_datasets():
    if not ESCO_FILE.exists():
        raise FileNotFoundError(f"ESCO input not found: {ESCO_FILE}")

    if not ONET_FILE.exists():
        raise FileNotFoundError(f"O*NET input not found: {ONET_FILE}")

    esco_df = pd.read_csv(ESCO_FILE, dtype=str).fillna("")
    onet_df = pd.read_csv(ONET_FILE).fillna("")

    validate_columns(
        esco_df,
        ESCO_REQUIRED_COLUMNS,
        ESCO_FILE.name,
    )
    validate_columns(
        onet_df,
        ONET_REQUIRED_COLUMNS,
        ONET_FILE.name,
    )

    return esco_df, onet_df


# ============================================================
# ESCO LOOKUP INDEXES
# ============================================================

def build_esco_lookup(esco_df):
    """
    Build canonical, alias, and token indexes.

    The record lookup is constructed once and reused during fuzzy matching.
    This avoids rebuilding a large dictionary for every O*NET skill.
    """
    canonical_lookup = {}
    alias_lookup = {}
    record_lookup = {}
    token_index = defaultdict(set)

    esco_df = esco_df.sort_values(
        by=["canonical_label", "source_id"],
        kind="stable",
    ).reset_index(drop=True)

    for _, row in esco_df.iterrows():
        canonical = str(row["canonical_label"]).strip()
        uri = str(row["source_id"]).strip()

        if not canonical or not uri:
            continue

        canonical_key = normalize_text(canonical)

        if not canonical_key:
            continue

        raw_aliases = str(row.get("aliases", "")).strip()

        record = {
            "canonical_skill": canonical,
            "esco_uri": uri,
            "esco_skill_type": str(row.get("skillType", "")).strip(),
            "esco_reuse_level": str(row.get("reuseLevel", "")).strip(),
            "aliases": raw_aliases,
        }

        # Deterministic handling of duplicate normalized labels.
        canonical_lookup.setdefault(canonical_key, record)
        record_lookup.setdefault(canonical_key, record)

        for token in tokenize(canonical_key):
            token_index[token].add(canonical_key)

        for alias in split_aliases(raw_aliases):
            alias_key = normalize_text(alias)

            if not alias_key:
                continue

            alias_lookup.setdefault(alias_key, record)
            record_lookup.setdefault(alias_key, record)

            for token in tokenize(alias_key):
                token_index[token].add(alias_key)

    return (
        canonical_lookup,
        alias_lookup,
        record_lookup,
        token_index,
    )


# ============================================================
# FUZZY MATCHING
# ============================================================

def calculate_similarity(source, target):
    """
    Calculate a conservative similarity score:
        65% character similarity
        35% token Jaccard similarity
    """
    source = normalize_text(source)
    target = normalize_text(target)

    if not source or not target:
        return 0.0

    character_score = SequenceMatcher(
        None,
        source,
        target,
    ).ratio()

    source_tokens = tokenize(source)
    target_tokens = tokenize(target)

    union = source_tokens | target_tokens

    token_score = (
        len(source_tokens & target_tokens) / len(union)
        if union
        else 0.0
    )

    return 0.65 * character_score + 0.35 * token_score


def find_fuzzy_candidate(onet_skill, record_lookup, token_index):
    """
    Find the best candidate among ESCO names sharing at least one token.

    Returns:
        (ESCO record or None, best score)
    """
    source_key = normalize_text(onet_skill)
    source_tokens = tokenize(source_key)

    candidate_keys = set()

    for token in source_tokens:
        candidate_keys.update(token_index.get(token, set()))

    best_record = None
    best_score = 0.0
    best_key = ""

    for candidate_key in sorted(candidate_keys):
        score = calculate_similarity(source_key, candidate_key)

        if (
            score > best_score
            or (
                score == best_score
                and (
                    not best_key
                    or candidate_key < best_key
                )
            )
        ):
            best_score = score
            best_key = candidate_key
            best_record = record_lookup[candidate_key]

    if best_record is None:
        return None, 0.0

    return best_record, round(best_score, 4)


# ============================================================
# SKILL MATCHING
# ============================================================

def match_skill(
    onet_skill,
    canonical_lookup,
    alias_lookup,
    record_lookup,
    token_index,
    fuzzy_threshold,
    manual_overrides=None,
):
    """
    Matching priority:
        1. Manual override
        2. Exact canonical match
        3. Exact alias match
        4. Fuzzy candidate above threshold
        5. Unmatched

    All mapped results remain PENDING for human review.
    """
    manual_overrides = manual_overrides or {}

    normalized_overrides = {
        normalize_text(key): value
        for key, value in manual_overrides.items()
    }

    skill_key = normalize_text(onet_skill)

    # 1. Manual override
    override_target = normalized_overrides.get(skill_key)

    if override_target:
        override_key = normalize_text(override_target)

        record = canonical_lookup.get(override_key)
        if record is None:
            record = alias_lookup.get(override_key)

        if record is None:
            raise ValueError(
                f"Manual override target '{override_target}' "
                f"for O*NET skill '{onet_skill}' was not found in ESCO."
            )

        return {
            **record,
            "mapping_method": "MANUAL_OVERRIDE",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 2. Exact canonical match
    if skill_key in canonical_lookup:
        return {
            **canonical_lookup[skill_key],
            "mapping_method": "EXACT_CANONICAL",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 3. Exact alias match
    if skill_key in alias_lookup:
        return {
            **alias_lookup[skill_key],
            "mapping_method": "EXACT_ALIAS",
            "match_score": 1.0,
            "review_status": "PENDING",
        }

    # 4. Fuzzy candidate
    candidate, score = find_fuzzy_candidate(
        onet_skill,
        record_lookup,
        token_index,
    )

    if candidate is not None and score >= fuzzy_threshold:
        return {
            **candidate,
            "mapping_method": "FUZZY_CANDIDATE",
            "match_score": score,
            "review_status": "PENDING",
        }

    # 5. Unmatched
    return {
        "canonical_skill": "",
        "esco_uri": "",
        "esco_skill_type": "",
        "esco_reuse_level": "",
        "aliases": "",
        "mapping_method": "UNMATCHED",
        "match_score": score,
        "review_status": "UNMATCHED",
    }


# ============================================================
# TECHNOLOGY NORMALIZATION
# ============================================================

SOFTWARE_TECHNOLOGY_ALIASES = {
    "oracle java": "java",
    "structured query language sql": "sql",
    "sql": "sql",
    "the mathworks matlab": "matlab",
    "microsoft excel": "microsoft excel",
    "microsoft word": "microsoft word",
    "microsoft powerpoint": "microsoft powerpoint",
    "microsoft outlook": "microsoft outlook",
}


def normalize_technology_name(skill_name):
    """
    Create a normalized technology key.

    This is separate from ESCO equivalence. A technology key does not
    mean that an ESCO mapping has been established.
    """
    key = normalize_text(skill_name)
    return SOFTWARE_TECHNOLOGY_ALIASES.get(key, key)


# ============================================================
# BUILD ONE SOURCE CROSSWALK
# ============================================================

def build_source_crosswalk(
    source_name,
    skill_group,
    output_prefix,
    fuzzy_threshold,
    onet_df,
    dataset_version,
    esco_indexes,
    manual_overrides=None,
    software_mode=False,
):
    print("\n" + "=" * 65)
    print(f"BUILDING {source_name} CROSSWALK")
    print("=" * 65)

    (
        canonical_lookup,
        alias_lookup,
        record_lookup,
        token_index,
    ) = esco_indexes

    source_df = onet_df[
        onet_df["source"].astype(str).str.strip() == source_name
    ].copy()

    if source_df.empty:
        raise ValueError(f"No O*NET records found for source: {source_name}")

    source_df["skill_label"] = (
        source_df["skill_label"].astype(str).str.strip()
    )

    source_df = source_df[
        source_df["skill_label"] != ""
    ].copy()

    source_df["onet_skill_key"] = (
        source_df["skill_label"].apply(normalize_text)
    )

    source_df["skill_group"] = skill_group

    # Aggregate each unique skill once while preserving all O*NET element IDs.
    unique_skills = (
        source_df.groupby("onet_skill_key", as_index=False)
        .agg(
            onet_skill=("skill_label", "first"),
            onet_element_ids=(
                "element_id",
                lambda values: " | ".join(
                    sorted({
                        str(value).strip()
                        for value in values
                        if str(value).strip()
                    })
                ),
            ),
        )
        .sort_values("onet_skill")
        .reset_index(drop=True)
    )

    print(f"ESCO searchable names: {len(record_lookup):,}")
    print(f"Original O*NET relationships: {len(source_df):,}")
    print(f"Unique O*NET skill names: {len(unique_skills):,}")

    results = []

    for _, row in unique_skills.iterrows():
        skill = row["onet_skill"]

        result = match_skill(
            onet_skill=skill,
            canonical_lookup=canonical_lookup,
            alias_lookup=alias_lookup,
            record_lookup=record_lookup,
            token_index=token_index,
            fuzzy_threshold=fuzzy_threshold,
            manual_overrides=manual_overrides,
        )

        output_row = {
            "onet_skill": skill,
            "onet_skill_key": row["onet_skill_key"],
            "onet_element_ids": row["onet_element_ids"],
            "skill_group": skill_group,
            "source": source_name,
            "dataset_version": dataset_version,
            **result,
        }

        if software_mode:
            output_row["technology_key"] = normalize_technology_name(skill)
        else:
            output_row["technology_key"] = ""

        results.append(output_row)

    crosswalk_df = pd.DataFrame(results)

    # Keep a stable, documented column order.
    crosswalk_columns = [
        "onet_skill",
        "onet_skill_key",
        "onet_element_ids",
        "skill_group",
        "source",
        "canonical_skill",
        "esco_uri",
        "aliases",
        "esco_skill_type",
        "esco_reuse_level",
        "mapping_method",
        "match_score",
        "review_status",
        "dataset_version",
        "technology_key",
    ]
    crosswalk_df = crosswalk_df[crosswalk_columns]

    # Statistics
    statistics = (
        crosswalk_df["mapping_method"]
        .value_counts()
        .sort_index()
        .to_dict()
    )

    mapped_df = crosswalk_df[
        crosswalk_df["mapping_method"] != "UNMATCHED"
    ].copy()

    unmatched_df = crosswalk_df[
        crosswalk_df["mapping_method"] == "UNMATCHED"
    ].copy()

    review_df = mapped_df.copy()

    # Join the unique-skill mapping back to every original relationship.
    mapping_columns = [
        "onet_skill_key",
        "skill_group",
        "canonical_skill",
        "esco_uri",
        "aliases",
        "esco_skill_type",
        "esco_reuse_level",
        "mapping_method",
        "match_score",
        "review_status",
        "dataset_version",
        "technology_key",
    ]

    relationship_df = source_df.merge(
        crosswalk_df[mapping_columns],
        on=["onet_skill_key", "skill_group"],
        how="left",
        validate="many_to_one",
    )

    # Ensure the join did not lose or multiply original relationships.
    if len(relationship_df) != len(source_df):
        raise RuntimeError(
            f"{source_name}: relationship count changed during mapping. "
            f"Before={len(source_df)}, after={len(relationship_df)}"
        )

    # Save source-specific outputs.
    PROCESSED_DIR.mkdir(parents=True, exist_ok=True)

    outputs = {
        "crosswalk": PROCESSED_DIR / f"{output_prefix}_crosswalk.csv",
        "review": PROCESSED_DIR / f"{output_prefix}_review.csv",
        "unmatched": PROCESSED_DIR / f"{output_prefix}_unmatched.csv",
        "relationships": (
            PROCESSED_DIR / f"{output_prefix}_relationships.csv"
        ),
    }

    crosswalk_df.to_csv(
        outputs["crosswalk"],
        index=False,
        encoding="utf-8-sig",
    )
    review_df.to_csv(
        outputs["review"],
        index=False,
        encoding="utf-8-sig",
    )
    unmatched_df.to_csv(
        outputs["unmatched"],
        index=False,
        encoding="utf-8-sig",
    )
    relationship_df.to_csv(
        outputs["relationships"],
        index=False,
        encoding="utf-8-sig",
    )

    print("\nMATCHING STATISTICS")
    for method, count in sorted(statistics.items()):
        print(f"{method:<25}: {count:,}")

    print("\nTOTALS")
    print(f"Unique skills: {len(crosswalk_df):,}")
    print(f"Mapped candidates: {len(mapped_df):,}")
    print(f"Unmatched skills: {len(unmatched_df):,}")
    print(f"Original relationships: {len(relationship_df):,}")

    print("\nOUTPUT FILES")
    for label, path in outputs.items():
        print(f"{label.title()}: {path}")

    return {
        "source": source_name,
        "skill_group": skill_group,
        "unique_skills": len(crosswalk_df),
        "mapped_candidates": len(mapped_df),
        "unmatched": len(unmatched_df),
        "relationships": len(relationship_df),
        "statistics": {
            key: int(value)
            for key, value in statistics.items()
        },
        "crosswalk": crosswalk_df,
        "relationships_df": relationship_df,
    }


# ============================================================
# CONSOLIDATED OUTPUT VALIDATION
# ============================================================

def validate_consolidated_outputs(crosswalk_df, relationships_df):
    """Run essential integrity checks before writing the summary."""
    composite_key = ["skill_group", "onet_skill_key"]

    if crosswalk_df.duplicated(composite_key).any():
        duplicates = crosswalk_df.loc[
            crosswalk_df.duplicated(composite_key, keep=False),
            composite_key,
        ]
        raise ValueError(
            "Duplicate skill-group/O*NET keys found:\n"
            f"{duplicates.head(20)}"
        )

    if crosswalk_df["onet_skill_key"].isna().any():
        raise ValueError("Missing onet_skill_key in consolidated crosswalk.")

    if relationships_df["onet_skill_key"].isna().any():
        raise ValueError("Missing onet_skill_key in relationships.")

    valid_statuses = {
        "PENDING",
        "APPROVED",
        "REJECTED",
        "UNMATCHED",
    }

    invalid_statuses = (
        set(crosswalk_df["review_status"].dropna().unique())
        - valid_statuses
    )

    if invalid_statuses:
        raise ValueError(
            f"Invalid review_status values: {sorted(invalid_statuses)}"
        )

    mapped = crosswalk_df["mapping_method"] != "UNMATCHED"
    unmatched = ~mapped

    if crosswalk_df.loc[mapped, "esco_uri"].eq("").any():
        raise ValueError("Mapped crosswalk records are missing ESCO URIs.")

    if crosswalk_df.loc[unmatched, "esco_uri"].ne("").any():
        raise ValueError("Unmatched records unexpectedly contain ESCO URIs.")

    if crosswalk_df.loc[mapped, "canonical_skill"].eq("").any():
        raise ValueError(
            "Mapped crosswalk records are missing canonical skill labels."
        )

    if crosswalk_df.loc[unmatched, "review_status"].ne("UNMATCHED").any():
        raise ValueError("Unmatched records have inconsistent review status.")

    if crosswalk_df.loc[mapped, "review_status"].eq("UNMATCHED").any():
        raise ValueError("Mapped records are incorrectly marked UNMATCHED.")

    # Confirm that every relationship has a matching composite crosswalk key.
    crosswalk_keys = set(
        zip(
            crosswalk_df["skill_group"],
            crosswalk_df["onet_skill_key"],
        )
    )
    relationship_keys = set(
        zip(
            relationships_df["skill_group"],
            relationships_df["onet_skill_key"],
        )
    )

    missing_relationship_keys = relationship_keys - crosswalk_keys

    if missing_relationship_keys:
        raise ValueError(
            "Some relationships do not have crosswalk entries: "
            f"{list(missing_relationship_keys)[:10]}"
        )

    print("\nConsolidated output integrity checks: PASS")


# ============================================================
# MASTER EXECUTION
# ============================================================

def main():
    print("\n" + "=" * 65)
    print("THRIVYA MASTER SKILL CROSSWALK BUILDER")
    print("=" * 65)

    # Load source data and ESCO indexes once.
    esco_df, onet_df = load_datasets()
    dataset_version = load_dataset_version()

    print(f"\nESCO records: {len(esco_df):,}")
    print(f"O*NET relationship records: {len(onet_df):,}")
    print(f"Dataset snapshot version: {dataset_version}")

    esco_indexes = build_esco_lookup(esco_df)

    print(
        "ESCO searchable names: "
        f"{len(esco_indexes[2]):,}"
    )

    # Build essential-skill crosswalk.
    essential_result = build_source_crosswalk(
        source_name=ESSENTIAL_SOURCE,
        skill_group=ESSENTIAL_GROUP,
        output_prefix="essential_skill",
        fuzzy_threshold=ESSENTIAL_FUZZY_THRESHOLD,
        onet_df=onet_df,
        dataset_version=dataset_version,
        esco_indexes=esco_indexes,
        manual_overrides=ESSENTIAL_MANUAL_OVERRIDES,
        software_mode=False,
    )

    # Build software-skill crosswalk.
    software_result = build_source_crosswalk(
        source_name=SOFTWARE_SOURCE,
        skill_group=SOFTWARE_GROUP,
        output_prefix="software_skill",
        fuzzy_threshold=SOFTWARE_FUZZY_THRESHOLD,
        onet_df=onet_df,
        dataset_version=dataset_version,
        esco_indexes=esco_indexes,
        manual_overrides=SOFTWARE_MANUAL_OVERRIDES,
        software_mode=True,
    )

    # Combine unique-skill crosswalks.
    combined_crosswalk = pd.concat(
        [
            essential_result["crosswalk"],
            software_result["crosswalk"],
        ],
        ignore_index=True,
    )

    # Combine original occupation-skill relationships.
    combined_relationships = pd.concat(
        [
            essential_result["relationships_df"],
            software_result["relationships_df"],
        ],
        ignore_index=True,
    )

    # Validate before writing consolidated outputs.
    validate_consolidated_outputs(
        combined_crosswalk,
        combined_relationships,
    )

    # Save consolidated CSV files.
    crosswalk_path = PROCESSED_DIR / "skill_crosswalk.csv"
    relationships_path = PROCESSED_DIR / "skill_relationships.csv"

    combined_crosswalk.to_csv(
        crosswalk_path,
        index=False,
        encoding="utf-8-sig",
    )
    combined_relationships.to_csv(
        relationships_path,
        index=False,
        encoding="utf-8-sig",
    )

    # Build summary.
    mapped_count = int(
        (combined_crosswalk["mapping_method"] != "UNMATCHED").sum()
    )
    unmatched_count = int(
        (combined_crosswalk["mapping_method"] == "UNMATCHED").sum()
    )

    summary = {
        "project": "THRIVYA",
        "description": "Consolidated ESCO and O*NET skill crosswalk",
        "dataset_version": dataset_version,
        "dataset_version_note": (
            "Preparation snapshot cutoff from dataset_manifest.json; "
            "not the official ESCO or O*NET release number."
        ),
        "matching_configuration": {
            "essential_fuzzy_threshold": ESSENTIAL_FUZZY_THRESHOLD,
            "software_fuzzy_threshold": SOFTWARE_FUZZY_THRESHOLD,
            "mapped_records_require_human_review": True,
        },
        "essential_skills": {
            key: value
            for key, value in essential_result.items()
            if key not in {"crosswalk", "relationships_df"}
        },
        "software_skills": {
            key: value
            for key, value in software_result.items()
            if key not in {"crosswalk", "relationships_df"}
        },
        "combined": {
            "unique_skill_records": int(len(combined_crosswalk)),
            "occupation_skill_relationships": int(
                len(combined_relationships)
            ),
            "mapped_candidates": mapped_count,
            "unmatched": unmatched_count,
            "review_status_counts": {
                str(key): int(value)
                for key, value in (
                    combined_crosswalk["review_status"]
                    .value_counts()
                    .to_dict()
                    .items()
                )
            },
            "skill_group_counts": {
                str(key): int(value)
                for key, value in (
                    combined_crosswalk["skill_group"]
                    .value_counts()
                    .to_dict()
                    .items()
                )
            },
        },
        "outputs": {
            "skill_crosswalk.csv": int(len(combined_crosswalk)),
            "skill_relationships.csv": int(len(combined_relationships)),
        },
    }

    summary_path = PROCESSED_DIR / "skill_crosswalk_summary.json"

    with summary_path.open("w", encoding="utf-8") as file:
        json.dump(
            summary,
            file,
            indent=4,
            ensure_ascii=False,
        )

    # Final report.
    print("\n" + "=" * 65)
    print("THRIVYA MASTER CROSSWALK COMPLETED")
    print("=" * 65)

    print(
        "Essential unique skills: "
        f"{essential_result['unique_skills']:,}"
    )
    print(
        "Software unique skills: "
        f"{software_result['unique_skills']:,}"
    )
    print(
        "Combined unique records: "
        f"{len(combined_crosswalk):,}"
    )
    print(
        "Combined relationships: "
        f"{len(combined_relationships):,}"
    )
    print(f"Mapped candidates: {mapped_count:,}")
    print(f"Unmatched skills: {unmatched_count:,}")

    print("\nCONSOLIDATED OUTPUTS")
    print(f"Crosswalk: {crosswalk_path}")
    print(f"Relationships: {relationships_path}")
    print(f"Summary: {summary_path}")

    print("\nIMPORTANT:")
    print("All mapped records remain PENDING until human review.")
    print("Unmatched O*NET skills are preserved.")
    print("Aliases, skill groups, and dataset snapshot version are included.")
    print("=" * 65)


if __name__ == "__main__":
    main()
    print(f"Unmatched skills: {unmatched_count:,}")

    print("\nCONSOLIDATED OUTPUTS")
    print(f"Crosswalk: {crosswalk_path}")
    print(f"Relationships: {relationships_path}")
    print(f"Summary: {summary_path}")

    print("\nIMPORTANT:")
    print("All mapped records remain PENDING until human review.")
    print("Unmatched O*NET skills are preserved.")
    print("Aliases, skill groups, and dataset snapshot version are included.")
    print("=" * 65)


if __name__ == "__main__":
    main()
