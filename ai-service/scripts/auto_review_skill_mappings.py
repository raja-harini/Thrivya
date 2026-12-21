"""
THRIVYA automatic O*NET–ESCO crosswalk triage.

This script does NOT pretend to prove semantic equivalence with an ML score.
It applies conservative, explainable rules:
  * APPROVED: exact canonical labels, or exact aliases with strong lexical support.
  * REJECTED: clearly weak fuzzy candidates with negligible lexical overlap.
  * PENDING: ambiguous mappings requiring later review.
  * UNMATCHED: records for which the builder found no ESCO candidate.

The output includes a complete audit trail. Only APPROVED mappings should be
used as validated ESCO equivalences by downstream services.
"""
from __future__ import annotations

import json
import re
from datetime import datetime, timezone
from pathlib import Path
from difflib import SequenceMatcher

import pandas as pd

BASE = Path(__file__).resolve().parents[1]
DATA = BASE / "data" / "processed"

GROUPS = {
    "essential_skill": "ESSENTIAL_SKILL",
    "software_skill": "SOFTWARE_SKILL",
}

VALID_STATUSES = {"APPROVED", "REJECTED", "PENDING", "UNMATCHED"}


def norm(value: object) -> str:
    if value is None or pd.isna(value):
        return ""
    value = str(value).casefold().replace("&", " and ")
    value = re.sub(r"[^a-z0-9+#.]+", " ", value)
    return re.sub(r"\s+", " ", value).strip()


def tokens(value: object) -> set[str]:
    return {t for t in norm(value).split() if len(t) > 1}


def lexical_similarity(left: object, right: object) -> float:
    a, b = norm(left), norm(right)
    if not a or not b:
        return 0.0
    seq = SequenceMatcher(None, a, b).ratio()
    ta, tb = tokens(a), tokens(b)
    overlap = len(ta & tb) / max(1, len(ta | tb))
    containment = len(ta & tb) / max(1, min(len(ta), len(tb)))
    return round(max(seq, 0.65 * overlap + 0.35 * containment), 4)


def acronym_equivalent(left: object, right: object) -> bool:
    """Allow acronym/expanded-form equivalence when all acronym letters align."""
    a, b = norm(left), norm(right)
    if not a or not b:
        return False
    for short, long in ((a, b), (b, a)):
        words = long.split()
        initials = "".join(w[0] for w in words if w)
        compact = short.replace(" ", "")
        if len(compact) >= 2 and compact == initials:
            return True
    return False


def classify(row: pd.Series) -> tuple[str, str, float]:
    method = str(row.get("mapping_method", "")).strip().upper()
    source = row.get("onet_skill", "")
    target = row.get("canonical_skill", "")
    score_raw = row.get("match_score", 0)
    try:
        match_score = float(score_raw) if pd.notna(score_raw) else 0.0
    except (TypeError, ValueError):
        match_score = 0.0

    if method == "UNMATCHED" or not str(row.get("esco_uri", "")).strip():
        return "UNMATCHED", "No ESCO candidate was produced by the crosswalk builder.", 0.0

    similarity = lexical_similarity(source, target)
    shared = tokens(source) & tokens(target)

    # Exact canonical label is the strongest evidence in this taxonomy join.
    if method == "EXACT_CANONICAL" and norm(source) == norm(target):
        return "APPROVED", "Exact normalized O*NET and ESCO canonical label.", 1.0

    # An exact alias can still be dangerously broad (e.g. a product name
    # mapped to a generic concept). Require independent lexical evidence.
    if method == "EXACT_ALIAS":
        source_tokens = tokens(source)
        target_tokens = tokens(target)
        if (
            similarity >= 0.72
            or (source_tokens and source_tokens.issubset(target_tokens))
            or acronym_equivalent(source, target)
        ):
            return "APPROVED", (
                "Exact ESCO alias with strong lexical overlap or acronym equivalence."
            ), max(similarity, 0.90)
        return "PENDING", (
            "Exact alias is not enough: source and canonical label are lexically "
            "different, so semantic equivalence is not auto-approved."
        ), similarity

    if method in {"FUZZY_CANDIDATE", "FUZZY"}:
        # Auto-approve only exceptionally close labels, not ordinary fuzzy hits.
        if match_score >= 0.96 and similarity >= 0.92:
            return "APPROVED", (
                "Very-high fuzzy score plus strong independent lexical similarity."
            ), min(1.0, 0.5 * match_score + 0.5 * similarity)

        # Reject only clearly weak candidates. Intermediate cases remain pending.
        if match_score < 0.78 and similarity < 0.30:
            return "REJECTED", (
                "Fuzzy candidate has low score and no meaningful token overlap."
            ), max(0.0, 1.0 - match_score)

        return "PENDING", (
            "Fuzzy similarity alone cannot establish equivalence; retained for review."
        ), similarity

    # Unknown methods are not trusted.
    return "PENDING", f"Unrecognized mapping method '{method}'; manual review required.", similarity


def read_csv(name: str) -> pd.DataFrame:
    path = DATA / name
    if not path.exists():
        raise FileNotFoundError(f"Missing required file: {path}")
    return pd.read_csv(path, dtype=str, keep_default_na=False)


def write_csv(df: pd.DataFrame, name: str) -> None:
    df.to_csv(DATA / name, index=False, encoding="utf-8-sig")


def process_group(prefix: str) -> tuple[pd.DataFrame, pd.DataFrame, dict]:
    crosswalk_name = f"{prefix}_crosswalk.csv"
    relationship_name = f"{prefix}_relationships.csv"
    df = read_csv(crosswalk_name)
    # Make reruns idempotent: remove prior generated audit columns before
    # recalculating statuses from the underlying mapping candidate.
    generated_columns = [
        "auto_review_status", "auto_review_reason", "auto_review_confidence"
    ]
    df = df.drop(columns=[c for c in generated_columns if c in df.columns])

    required = {
        "onet_skill", "onet_skill_key", "canonical_skill", "esco_uri",
        "mapping_method", "match_score", "review_status", "skill_group",
    }
    missing = required - set(df.columns)
    if missing:
        raise ValueError(f"{crosswalk_name} missing columns: {sorted(missing)}")

    classifications = df.apply(classify, axis=1, result_type="expand")
    classifications.columns = ["auto_review_status", "auto_review_reason", "auto_review_confidence"]
    df = pd.concat([df, classifications], axis=1)

    # Preserve builder's UNMATCHED state; classify all candidate rows.
    df["review_status"] = df["auto_review_status"]
    df["review_status"] = df["review_status"].where(
        df["mapping_method"].str.upper() != "UNMATCHED", "UNMATCHED"
    )

    # Keep source-specific crosswalk, review candidates, and unmatched files synchronized.
    write_csv(df, crosswalk_name)
    write_csv(df[df["review_status"].isin(["APPROVED", "REJECTED", "PENDING"])].copy(),
              f"{prefix}_review.csv")
    write_csv(df[df["review_status"] == "UNMATCHED"].copy(),
              f"{prefix}_unmatched.csv")

    rel_path = DATA / relationship_name
    if rel_path.exists():
        rel = read_csv(relationship_name)
        status_cols = df[[
            "onet_skill_key", "review_status", "auto_review_status",
            "auto_review_reason", "auto_review_confidence",
        ]].drop_duplicates("onet_skill_key")
        rel = rel.drop(columns=[
            c for c in ["review_status", "auto_review_status",
                        "auto_review_reason", "auto_review_confidence"]
            if c in rel.columns
        ]).merge(status_cols, on="onet_skill_key", how="left", validate="many_to_one")
        if rel["review_status"].isna().any():
            raise ValueError(f"{relationship_name}: failed to propagate review status.")
        write_csv(rel, relationship_name)

    counts = df["review_status"].value_counts().to_dict()
    report = {
        "file_prefix": prefix,
        "rows": int(len(df)),
        "status_counts": {str(k): int(v) for k, v in counts.items()},
    }
    return df, (rel if rel_path.exists() else pd.DataFrame()), report


def main() -> None:
    DATA.mkdir(parents=True, exist_ok=True)
    all_crosswalks = []
    all_relationships = []
    reports = []

    for prefix in GROUPS:
        crosswalk, relationships, report = process_group(prefix)
        all_crosswalks.append(crosswalk)
        if not relationships.empty:
            all_relationships.append(relationships)
        reports.append(report)

    combined = pd.concat(all_crosswalks, ignore_index=True)
    combined_rel = pd.concat(all_relationships, ignore_index=True) if all_relationships else pd.DataFrame()

    # Stable output ordering and basic integrity checks.
    if combined.duplicated(["skill_group", "onet_skill_key"]).any():
        raise ValueError("Duplicate skill_group + onet_skill_key records found.")
    if not set(combined["review_status"]).issubset(VALID_STATUSES):
        raise ValueError("Invalid review status found.")

    write_csv(combined, "skill_crosswalk.csv")
    if not combined_rel.empty:
        write_csv(combined_rel, "skill_relationships.csv")

    summary_path = DATA / "skill_crosswalk_summary.json"
    if summary_path.exists():
        summary = json.loads(summary_path.read_text(encoding="utf-8"))
    else:
        summary = {"project": "THRIVYA"}

    # Refresh the top-level summary so it does not continue reporting every
    # generated candidate as PENDING after automatic triage.
    for report, prefix, frame in [
        (reports[0], "essential_skills", all_crosswalks[0]),
        (reports[1], "software_skills", all_crosswalks[1]),
    ]:
        summary.setdefault(prefix, {})
        summary[prefix]["unique_skills"] = int(len(frame))
        summary[prefix]["mapped_candidates"] = int((frame["review_status"] != "UNMATCHED").sum())
        summary[prefix]["unmatched"] = int((frame["review_status"] == "UNMATCHED").sum())
        summary[prefix]["statistics"] = {
            str(k): int(v) for k, v in frame["mapping_method"].value_counts().items()
        }
        summary[prefix]["review_status_counts"] = {
            str(k): int(v) for k, v in frame["review_status"].value_counts().items()
        }

    summary.setdefault("combined", {})
    summary["combined"]["unique_skill_records"] = int(len(combined))
    summary["combined"]["occupation_skill_relationships"] = int(len(combined_rel))
    summary["combined"]["mapped_candidates"] = int((combined["review_status"] != "UNMATCHED").sum())
    summary["combined"]["unmatched"] = int((combined["review_status"] == "UNMATCHED").sum())
    summary["combined"]["review_status_counts"] = {
        str(k): int(v) for k, v in combined["review_status"].value_counts().items()
    }

    summary["automatic_review"] = {
        "reviewed_at_utc": datetime.now(timezone.utc).isoformat(),
        "policy": (
            "Conservative deterministic triage. APPROVED requires exact canonical "
            "identity or exact alias plus lexical support, or an exceptionally "
            "strong fuzzy match. Weak fuzzy candidates may be REJECTED; ambiguous "
            "candidates remain PENDING."
        ),
        "groups": reports,
        "combined_status_counts": {
            str(k): int(v) for k, v in combined["review_status"].value_counts().items()
        },
        "important_note": (
            "Automated status is a triage decision, not proof of semantic truth. "
            "PENDING rows must not be used as validated equivalences. "
            "REJECTED rows retain their candidate for audit but must not be used."
        ),
    }
    summary_path.write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")

    audit_cols = [
        "onet_skill", "skill_group", "canonical_skill", "esco_uri",
        "mapping_method", "match_score", "auto_review_confidence",
        "review_status", "auto_review_reason", "dataset_version",
    ]
    write_csv(combined[audit_cols], "skill_mapping_auto_review_audit.csv")

    print("\nTHRIVYA AUTOMATIC SKILL MAPPING REVIEW")
    print("=" * 52)
    for report in reports:
        print(f"\n{report['file_prefix']}: {report['rows']:,} skills")
        for status, count in sorted(report["status_counts"].items()):
            print(f"  {status:<10} {count:>6,}")
    print("\nCombined status:")
    for status, count in combined["review_status"].value_counts().items():
        print(f"  {status:<10} {count:>6,}")
    print("\nGenerated:")
    print("  data/processed/skill_crosswalk.csv")
    print("  data/processed/skill_relationships.csv")
    print("  data/processed/skill_mapping_auto_review_audit.csv")
    print("  data/processed/skill_crosswalk_summary.json")
    print("\nDone. Inspect PENDING and REJECTED rows in the audit CSV before production use.")


if __name__ == "__main__":
    main()
