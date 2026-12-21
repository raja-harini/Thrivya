
from pydantic import BaseModel, ConfigDict, Field, field_validator


class SkillGapRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    onet_soc_code: str = Field(
        min_length=1,
        max_length=32,
        description="O*NET-SOC code of the selected occupation."
    )

    skills: list[str] = Field(
        min_length=1,
        max_length=100,
        description="Skills supplied by the student."
    )

    @field_validator("onet_soc_code")
    @classmethod
    def validate_soc_code(cls, value):
        value = value.strip()

        if not value:
            raise ValueError("O*NET-SOC code cannot be empty.")

        return value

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
