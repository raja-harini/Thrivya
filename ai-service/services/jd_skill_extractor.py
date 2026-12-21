"""Conservative ESCO-vocabulary job-description skill candidate extraction.

This is deterministic taxonomy matching, not a trained NER model. It only
returns exact canonical-label/alias phrase matches from the bundled catalogue.
"""
from __future__ import annotations

import csv
import re
from collections import defaultdict
from functools import lru_cache
from pathlib import Path
from typing import Any

DATASET_PATH = Path(__file__).resolve().parents[1] / "data" / "processed" / "esco_skills.csv"
REQUIRED_COLUMNS = {"source_id", "canonical_label", "aliases"}
DATASET_VERSION = "ESCO_ARCHIVE"


def _normalize_phrase(value: str) -> str:
    return re.sub(r"[^a-z0-9+#.]+", " ", value.casefold()).strip()


@lru_cache(maxsize=2)
def _load_terms(path: Path | None = None) -> tuple[dict[str, list[dict[str, str]]], int]:
    path = path or DATASET_PATH
    if not path.exists():
        raise RuntimeError(f"ESCO skill catalogue not found: {path}")

    terms: dict[str, list[dict[str, str]]] = defaultdict(list)
    seen: set[tuple[str, str]] = set()
    max_tokens = 1
    try:
        with path.open("r", encoding="utf-8-sig", newline="") as handle:
            reader = csv.DictReader(handle)
            if not reader.fieldnames or not REQUIRED_COLUMNS.issubset(set(reader.fieldnames)):
                raise RuntimeError("ESCO skill catalogue is missing required columns.")
            for row in reader:
                canonical = (row.get("canonical_label") or "").strip()
                source_id = (row.get("source_id") or "").strip()
                if not canonical or not source_id:
                    continue
                variants = [(canonical, "CANONICAL")]
                variants.extend(
                    (alias.strip(), "ALIAS")
                    for alias in (row.get("aliases") or "").split("|")
                    if alias.strip()
                )
                for label, match_type in variants:
                    normalized = _normalize_phrase(label)
                    if not normalized or len(normalized) < 3:
                        continue
                    key = (source_id, normalized)
                    if key in seen:
                        continue
                    seen.add(key)
                    terms[normalized].append({
                        "source_id": source_id,
                        "canonical_label": canonical,
                        "matched_label": label,
                        "match_type": match_type,
                    })
                    max_tokens = max(max_tokens, len(normalized.split()))
    except OSError as exc:
        raise RuntimeError("Unable to read the ESCO skill catalogue.") from exc
    return dict(terms), max_tokens


def extract_jd_skill_candidates(title: str, description: str) -> dict[str, Any]:
    text = f"{title}\n{description}"
    normalized_tokens = _normalize_phrase(text).split()
    term_lookup, max_phrase_tokens = _load_terms()
    matched: dict[str, dict[str, Any]] = {}
    matched_phrase_to_ids: dict[str, set[str]] = defaultdict(set)

    for start in range(len(normalized_tokens)):
        for width in range(1, min(max_phrase_tokens, len(normalized_tokens) - start) + 1):
            phrase = " ".join(normalized_tokens[start:start + width])
            entries = term_lookup.get(phrase)
            if not entries:
                continue
            # Prefer a canonical-label match over aliases for the same phrase.
            canonical_entries = [entry for entry in entries if entry["match_type"] == "CANONICAL"]
            selected = canonical_entries or entries
            for entry in selected:
                source_id = entry["source_id"]
                matched_phrase_to_ids[phrase].add(source_id)
                current = matched.get(source_id)
                if current is None:
                    matched[source_id] = {
                        "skill": entry["canonical_label"],
                        "source_id": source_id,
                        "matched_as": entry["matched_label"],
                        "match_type": entry["match_type"],
                        "occurrence_count": 1,
                        "ambiguous_phrase": False,
                    }
                else:
                    current["occurrence_count"] += 1
                    if entry["match_type"] == "CANONICAL":
                        current["matched_as"] = entry["matched_label"]
                        current["match_type"] = "CANONICAL"

    for phrase, source_ids in matched_phrase_to_ids.items():
        if len(source_ids) > 1:
            for source_id in source_ids:
                matched[source_id]["ambiguous_phrase"] = True
                matched[source_id]["ambiguous_matched_phrase"] = phrase

    candidates = sorted(
        matched.values(),
        key=lambda item: (-item["occurrence_count"], item["skill"].casefold())
    )
    return {
        "dataset": "ESCO",
        "dataset_version": DATASET_VERSION,
        "matching_method": "EXACT_CANONICAL_LABEL_OR_ALIAS",
        "candidate_count": len(candidates),
        "returned_candidate_count": min(len(candidates), 100),
        "truncated": len(candidates) > 100,
        "candidates": candidates[:100],
        "limitations": [
            "These are taxonomy phrase matches, not verified job requirements.",
            "The extractor does not infer synonyms or understand context.",
            "A matched phrase may be mentioned in a company description or a negated statement.",
            "Ambiguous aliases require manual review.",
            "Review candidates and decide which are required or preferred before saving the job."
        ],
    }
