
from pydantic import BaseModel, ConfigDict, Field, field_validator


class SkillNormalizeRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    skills: list[str] = Field(
        min_length=1,
        max_length=100,
        description="Skills to normalize."
    )

    @field_validator("skills")
    @classmethod
    def validate_skills(cls, values):

        cleaned = [value.strip() for value in values]

        if any(not value for value in cleaned):
            raise ValueError("Skill names cannot be empty.")

        if any(len(value) > 150 for value in cleaned):
            raise ValueError(
                "Each skill name must contain at most 150 characters."
            )

        return cleaned
