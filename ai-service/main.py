
import logging

import psycopg

from fastapi import FastAPI, HTTPException

from api.skill_routes import router as skill_router
from api.role_routes import router as role_router
from api.gap_routes import router as gap_router
from api.resume_routes import router as resume_router
from api.market_demand_routes import router as market_demand_router
from api.jd_skill_routes import router as jd_skill_router
from api.model_routes import router as model_router

from services.catalog import get_reference_health


logger = logging.getLogger(__name__)


app = FastAPI(
    title="THRIVYA AI Service",
    description="AI and Career Intelligence Engine",
    version="1.0.0"
)


# Register APIs
app.include_router(skill_router)
app.include_router(role_router)
app.include_router(gap_router)
app.include_router(resume_router)
app.include_router(market_demand_router)
app.include_router(jd_skill_router)
app.include_router(model_router)


@app.get("/")
def home():
    return {
        "message": "THRIVYA AI Service is running!"
    }


@app.get("/v1/health")
def health():
    try:
        diagnostics = get_reference_health()

        return {
            "status": "ok",
            "service": "thrivya-ai-service",
            "database": "connected",
            **diagnostics,
        }

    except (RuntimeError, psycopg.Error) as exc:
        logger.exception("THRIVYA reference-data health check failed")
        raise HTTPException(
            status_code=503,
            detail="Reference database unavailable or no imported skill dataset found. "
                   "Check the FastAPI terminal and run the read-only diagnostic script."
        ) from exc
