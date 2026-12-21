from pydantic import BaseModel, ConfigDict, Field, field_validator


class MarketDemandRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    skills: list[str] = Field(
        default_factory=list,
        max_length=100,
        description="Active profile skill labels; no personal identifiers or resume text.",
    )

    @field_validator("skills")
    @classmethod
    def validate_skills(cls, values):
        cleaned = [value.strip() for value in values]
        if any(not value for value in cleaned):
            raise ValueError("Skill names cannot be empty.")
        if any(len(value) > 150 for value in cleaned):
            raise ValueError("Each skill name must contain at most 150 characters.")
        return list(dict.fromkeys(cleaned))
