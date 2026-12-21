"""API routes for resume classification."""

from fastapi import APIRouter, HTTPException

from schemas.resume_schema import (
    ResumeClassificationRequest,
    ResumeClassificationResponse,
)

from services.resume_classifier import (
    classify_resume,
    ResumeClassifierUnavailableError,
)


router = APIRouter(
    prefix="/v1/resume",
    tags=["Resume Intelligence"],
)


@router.post(
    "/classify",
    response_model=ResumeClassificationResponse,
)
def classify_resume_request(
    request: ResumeClassificationRequest,
):
    try:
        return classify_resume(request.resume_text)

    except ResumeClassifierUnavailableError as exc:
        raise HTTPException(
            status_code=503,
            detail="Resume classification service is unavailable.",
        ) from exc

    except RuntimeError as exc:
        raise HTTPException(
            status_code=500,
            detail="Resume classification failed.",
        ) from exc