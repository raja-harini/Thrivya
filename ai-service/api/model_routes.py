"""Read-only model registry endpoint."""

from fastapi import APIRouter

from services.model_registry import get_model_registry

router = APIRouter(prefix="/v1/models", tags=["Model Registry"])


@router.get("")
def list_models():
    """Return deployed model versions and artifact fingerprints."""
    return get_model_registry()
