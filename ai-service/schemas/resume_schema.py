"""Schemas for resume classification."""

from pydantic import BaseModel, Field, field_validator


class ResumeClassificationRequest(BaseModel):
    resume_text: str = Field(
        min_length=1,
        max_length=100000,
        description="Extracted plain-text content of a resume.",
    )

    @field_validator("resume_text")
    @classmethod
    def validate_resume_text(cls, value: str) -> str:
        value = value.strip()

        if not value:
            raise ValueError("Resume text cannot be empty.")

        return value


class ResumeClassificationResponse(BaseModel):
    prediction_id: str
    predicted_category: str
    model: str
    model_version: str
    task: str
    dataset: str
    artifact_sha256: str
    input_sha256: str
    created_at: str
