import logging

from fastapi import APIRouter, HTTPException

from schemas.jd_skill_schema import JobDescriptionSkillPreviewRequest
from services.jd_skill_extractor import extract_jd_skill_candidates

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/v1/jobs", tags=["Job Description Intelligence"])


@router.post("/skills/preview")
def preview_job_description_skills(request: JobDescriptionSkillPreviewRequest):
    try:
        return extract_jd_skill_candidates(request.title, request.description)
    except RuntimeError as exc:
        logger.exception("Job description skill extraction unavailable")
        raise HTTPException(
            status_code=503,
            detail="ESCO skill catalogue is unavailable. Check the processed dataset."
        ) from exc
