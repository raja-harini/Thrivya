
import re

from pydantic import BaseModel, ConfigDict, Field, field_validator


class RoleRankRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    skills: list[str] = Field(
        min_length=1,
        max_length=100,
        description="Skills supplied by the student."
    )

    limit: int = Field(
        default=5,
        ge=1,
        le=10,
        description="Maximum number of occupation suggestions."
    )

    onet_soc_codes: list[str] | None = Field(
        default=None,
        min_length=1,
        max_length=100,
        description=(
            "Optional allow-list of O*NET-SOC codes. When supplied, "
            "only these occupations are ranked."
        )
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

    @field_validator("onet_soc_codes")
    @classmethod
    def validate_onet_soc_codes(cls, values):
        if values is None:
            return values

        cleaned = list(dict.fromkeys(value.strip() for value in values))

        if any(not value for value in cleaned):
            raise ValueError("O*NET-SOC codes cannot be empty.")

        if any(len(value) > 32 for value in cleaned):
            raise ValueError("O*NET-SOC codes must contain at most 32 characters.")

        if any(not re.fullmatch(r"[0-9]{2}-[0-9]{4}(?:\.[0-9]{2})?", value)
               for value in cleaned):
            raise ValueError("Each O*NET-SOC code must use the format 00-0000 or 00-0000.00.")

        return cleaned
