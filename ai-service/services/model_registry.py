"""Read-only registry metadata for deployed THRIVYA ML artifacts."""

from __future__ import annotations

import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
RESUME_MODEL_PATH = BASE / "artifacts" / "resume_classifier_svm_c2.joblib"
RESUME_METRICS_PATH = BASE / "artifacts" / "resume_classifier_svm_c2_metrics.json"
RESUME_MODEL_NAME = "tfidf_linear_svm"
RESUME_MODEL_VERSION = "c0ldsmi1e_svm_c2"


def sha256_file(path: Path) -> str | None:
    if not path.is_file():
        return None
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def get_resume_model_metadata() -> dict:
    metrics = {}
    if RESUME_METRICS_PATH.is_file():
        try:
            metrics = json.loads(RESUME_METRICS_PATH.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            metrics = {}

    raw_validation = metrics.get("validation", {})
    validation = {
        key: raw_validation[key]
        for key in ("accuracy", "macro_f1", "weighted_f1")
        if key in raw_validation
    }

    return {
        "task": "resume_category_classification",
        "model": RESUME_MODEL_NAME,
        "model_version": RESUME_MODEL_VERSION,
        "dataset": metrics.get("dataset", "C0ldSmi1e/resume-dataset"),
        "artifact": RESUME_MODEL_PATH.name,
        "artifact_available": RESUME_MODEL_PATH.is_file(),
        "artifact_sha256": sha256_file(RESUME_MODEL_PATH),
        "validation": validation,
    }


def get_model_registry() -> dict:
    return {
        "service": "thrivya-ai-service",
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "models": [get_resume_model_metadata()],
    }
