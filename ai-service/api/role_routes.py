
import psycopg

from fastapi import APIRouter, HTTPException

from schemas.role_schema import RoleRankRequest
from services.role_ranker import rank_roles


router = APIRouter(
    prefix="/v1/roles",
    tags=["Roles"]
)


@router.post("/rank")
def rank_role_request(request: RoleRankRequest):

    try:

        return rank_roles(
            skills=request.skills,
            limit=request.limit,
            onet_soc_codes=request.onet_soc_codes
        )

    except (RuntimeError, psycopg.Error) as exc:

        raise HTTPException(
            status_code=503,
            detail=(
                "The PostgreSQL occupation reference "
                "catalogue is unavailable."
            )
        ) from exc
