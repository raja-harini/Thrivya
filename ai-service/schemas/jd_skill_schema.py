from pydantic import BaseModel, ConfigDict, Field, field_validator


class JobDescriptionSkillPreviewRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    title: str = Field(min_length=1, max_length=180)
    description: str = Field(min_length=1, max_length=12000)

    @field_validator("title", "description")
    @classmethod
    def strip_required_text(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Title and job description cannot be blank.")
        return cleaned
