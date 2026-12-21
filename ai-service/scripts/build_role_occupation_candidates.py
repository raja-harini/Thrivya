"""
Build THRIVYA role -> O*NET occupation candidate mappings.

Run from ai-service:
    python -m scripts.build_role_occupation_candidates

All generated rows remain PENDING. This script never approves a mapping.
"""
from __future__ import annotations
import argparse, csv, json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RULES = ROOT / "data" / "role_onet_candidate_rules.json"
OCCUPATIONS = ROOT / "data" / "processed" / "onet_occupations.csv"
OUTPUT = ROOT / "data" / "processed" / "role_onet_mapping_candidates.csv"

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()

    rules = json.loads(RULES.read_text(encoding="utf-8"))
    with OCCUPATIONS.open("r", encoding="utf-8-sig", newline="") as f:
        occupations = {r["onet_soc_code"].strip(): r for r in csv.DictReader(f)}

    rows = []
    seen = set()
    for role in rules["roles"]:
        title = role["role_title"].strip()
        for candidate in role["candidates"]:
            code = candidate["onet_soc_code"].strip()
            key = (title.casefold(), code)
            if key in seen:
                raise ValueError(f"Duplicate role/occupation candidate: {key}")
            seen.add(key)
            if code not in occupations:
                raise ValueError(f"{title}: O*NET code {code} not found in {OCCUPATIONS}")
            occ = occupations[code]
            rows.append({
                "role_title": title,
                "role_domain": role["domain"],
                "onet_soc_code": code,
                "occupation_title": occ["occupation_title"].strip(),
                "candidate_rank": int(candidate["rank"]),
                "rationale": candidate["rationale"].strip(),
                "dataset_version": rules["dataset_version"],
                "review_status": "PENDING",
            })

    args.output.parent.mkdir(parents=True, exist_ok=True)
    fields = ["role_title","role_domain","onet_soc_code","occupation_title",
              "candidate_rank","rationale","dataset_version","review_status"]
    with args.output.open("w", encoding="utf-8-sig", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)

    print(f"Validated {len(occupations):,} O*NET occupations.")
    print(f"Generated {len(rows)} role/occupation candidates for {len(rules['roles'])} THRIVYA roles.")
    print(f"All candidates remain PENDING.")
    print(f"Output: {args.output}")

if __name__ == "__main__":
    main()
