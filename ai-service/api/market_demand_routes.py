from fastapi import APIRouter, HTTPException

from schemas.market_demand_schema import MarketDemandRequest
from services.market_demand import get_market_demand_insights

router = APIRouter(prefix="/v1/market", tags=["Market intelligence"])


@router.post("/skills-demand")
def get_skill_demand(request: MarketDemandRequest):
    """Return a dated, read-only Jobspiq skill-demand snapshot."""
    try:
        return get_market_demand_insights(request.skills)
    except (FileNotFoundError, ValueError) as exc:
        raise HTTPException(
            status_code=503,
            detail="The Jobspiq market-demand snapshot is unavailable or invalid.",
        ) from exc
