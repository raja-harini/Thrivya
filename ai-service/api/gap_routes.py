
import psycopg

from fastapi import APIRouter, HTTPException

from schemas.gap_schema import SkillGapRequest

from services.skill_gap_analyzer import (
    analyze_skill_gaps,
    OccupationNotFoundError,
)


router = APIRouter(
    prefix="/v1/gaps",
    tags=["Skill Gaps"]
)


@router.post("/analyze")
def analyze_skill_gap_request(
    request: SkillGapRequest
):

    try:

        return analyze_skill_gaps(
            skills=request.skills,
            onet_soc_code=request.onet_soc_code
        )

    except OccupationNotFoundError as exc:

        raise HTTPException(
            status_code=404,
            detail=str(exc)
        ) from exc

    except (RuntimeError, psycopg.Error) as exc:

        raise HTTPException(
            status_code=503,
            detail=(
                "The PostgreSQL occupation reference "
                "catalogue is unavailable."
            )
        ) from exc
