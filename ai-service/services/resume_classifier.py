"""Inference service for C0ldSmi1e resume-category classification."""

from functools import lru_cache
from datetime import datetime, timezone
from hashlib import sha256
from pathlib import Path
from uuid import uuid4

import joblib

from services.model_registry import (
    RESUME_MODEL_NAME,
    RESUME_MODEL_VERSION,
    get_resume_model_metadata,
)

BASE = Path(__file__).resolve().parents[1]
MODEL_PATH = BASE / "artifacts" / "resume_classifier_svm_c2.joblib"


class ResumeClassifierUnavailableError(RuntimeError):
    """Raised when the trained classifier cannot be loaded."""


@lru_cache(maxsize=1)
def load_resume_classifier():
    if not MODEL_PATH.is_file():
        raise ResumeClassifierUnavailableError(
            "Resume classification model is unavailable."
        )
    try:
        model = joblib.load(MODEL_PATH)
        if not callable(getattr(model, "predict", None)):
            raise ValueError("Loaded artifact does not support prediction.")
        if not hasattr(model, "classes_"):
            raise ValueError("Loaded artifact has no trained classes.")
        return model
    except Exception as exc:
        raise ResumeClassifierUnavailableError(
            "Resume classification model could not be loaded."
        ) from exc


def classify_resume(resume_text: str) -> dict:
    model = load_resume_classifier()
    try:
        predicted_category = model.predict([resume_text])[0]
    except Exception as exc:
        raise RuntimeError("Resume classification failed.") from exc

    metadata = get_resume_model_metadata()
    if not metadata["artifact_sha256"]:
        raise ResumeClassifierUnavailableError(
            "Resume classification artifact checksum is unavailable."
        )

    return {
        "prediction_id": str(uuid4()),
        "predicted_category": str(predicted_category),
        "model": RESUME_MODEL_NAME,
        "model_version": RESUME_MODEL_VERSION,
        "task": "resume_category_classification",
        "dataset": metadata["dataset"],
        "artifact_sha256": metadata["artifact_sha256"],
        "input_sha256": sha256(resume_text.encode("utf-8")).hexdigest(),
        "created_at": datetime.now(timezone.utc).isoformat(),
    }
