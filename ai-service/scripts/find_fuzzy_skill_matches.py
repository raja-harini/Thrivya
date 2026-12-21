
import re
from pathlib import Path

import pandas as pd
from rapidfuzz import process, fuzz

BASE = Path(__file__).resolve().parents[1]
DATA = BASE / "data" / "processed"

ESCO_FILE = DATA / "esco_skills.csv"
UNMATCHED_FILE = DATA / "onet_unmatched_skills.csv"

OUTPUT_FILE = DATA / "onet_fuzzy_candidates.csv"


def normalize(text):

    if pd.isna(text):
        return ""

    text = str(text).lower().strip()
    text = re.sub(r"[^a-z0-9+#. ]", " ", text)
    return re.sub(r"\s+", " ", text)


def main():

    esco = pd.read_csv(ESCO_FILE).fillna("")
    unmatched = pd.read_csv(UNMATCHED_FILE).fillna("")

    # Build lookup of ESCO preferred labels and aliases.
    lookup = {}

    for _, row in esco.iterrows():

        names = [row["canonical_label"]]
        names.extend(str(row["aliases"]).split("|"))

        for name in names:

            key = normalize(name)

            if key:
                lookup.setdefault(key, []).append(row)

    choices = list(lookup.keys())

    results = []

    for _, row in unmatched.iterrows():

        query = normalize(row["onet_skill"])

        if not query:
            continue

        candidates = process.extract(
            query,
            choices,
            scorer=fuzz.WRatio,
            limit=3,
            score_cutoff=80
        )

        for matched_name, score, _ in candidates:

            for esco_row in lookup[matched_name]:

                results.append({
                    "onet_skill": row["onet_skill"],
                    "onet_element_id": row["onet_element_id"],
                    "occupation": row["occupation"],
                    "esco_skill": esco_row["canonical_label"],
                    "esco_uri": esco_row["source_id"],
                    "similarity_score": score,
                    "mapping_method": "FUZZY_CANDIDATE",
                    "review_status": "PENDING"
                })

    output = pd.DataFrame(results)

    if not output.empty:

        output = output.drop_duplicates(
            subset=[
                "onet_skill",
                "onet_element_id",
                "esco_uri"
            ]
        )

        output = output.sort_values(
            ["onet_skill", "similarity_score"],
            ascending=[True, False]
        )

    output.to_csv(OUTPUT_FILE, index=False)

    print("\nFUZZY MATCHING COMPLETED")
    print("------------------------")
    print("Candidate mappings:", len(output))
    print("Output:", OUTPUT_FILE)


if __name__ == "__main__":
    main()
