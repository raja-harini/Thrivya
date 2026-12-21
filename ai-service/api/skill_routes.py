
import logging

import psycopg

from fastapi import APIRouter, HTTPException

from schemas.skill_schema import SkillNormalizeRequest
from services.skill_normalizer import normalize_skills


logger = logging.getLogger(__name__)


router = APIRouter(
    prefix="/v1/skills",
    tags=["Skills"]
)


@router.post("/normalize")
def normalize_skill_request(
    request: SkillNormalizeRequest
):

    try:

        return normalize_skills(request.skills)

    except (RuntimeError, psycopg.Error) as exc:
        logger.exception("THRIVYA skill normalization failed while accessing reference data")

        raise HTTPException(
            status_code=503,
            detail=(
                "The PostgreSQL skill reference catalogue "
                "is unavailable. Check the database connection."
            )
        ) from exc
