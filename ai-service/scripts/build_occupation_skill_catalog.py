
from pathlib import Path
import pandas as pd

BASE = Path(__file__).resolve().parents[1]
DATA = BASE / "data" / "processed"

source = DATA / "esco_occupation_skills.csv"
output = DATA / "occupation_skill_catalog.csv"

df = pd.read_csv(source)

df = df.rename(columns={
    "occupationUri": "occupation_id",
    "occupationLabel": "occupation_name",
    "skillUri": "skill_id",
    "skillLabel": "skill_name",
    "relationType": "relation_type",
    "skillType": "skill_type"
})

df["source"] = "ESCO"
df["dataset_version"] = "ESCO_ARCHIVE"

columns = [
    "occupation_id",
    "occupation_name",
    "skill_id",
    "skill_name",
    "relation_type",
    "skill_type",
    "source",
    "dataset_version"
]

df = df[columns].drop_duplicates()

df.to_csv(output, index=False)

print("Occupation-skill catalogue created.")
print("Total relationships:", len(df))
print("Unique occupations:", df["occupation_id"].nunique())
print("Unique skills:", df["skill_id"].nunique())
print("Output:", output)
