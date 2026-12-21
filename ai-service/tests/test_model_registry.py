import hashlib
import json

from services.model_registry import sha256_file, get_resume_model_metadata


def test_sha256_file_returns_stable_digest(tmp_path):
    artifact = tmp_path / "model.joblib"
    artifact.write_bytes(b"thrivya-model-artifact")

    assert sha256_file(artifact) == hashlib.sha256(
        b"thrivya-model-artifact"
    ).hexdigest()


def test_sha256_file_returns_none_for_missing_file(tmp_path):
    assert sha256_file(tmp_path / "missing.joblib") is None


def test_resume_model_metadata_contains_version_and_artifact_identity():
    metadata = get_resume_model_metadata()

    assert metadata["task"] == "resume_category_classification"
    assert metadata["model_version"] == "c0ldsmi1e_svm_c2"
    assert metadata["model"] == "tfidf_linear_svm"
    assert metadata["artifact_available"] is True
    assert len(metadata["artifact_sha256"]) == 64
