"""
Import generated THRIVYA role-to-O*NET candidates into PostgreSQL.

Run from ai-service:
    python -m scripts.import_role_occupation_candidates --dry-run
    python -m scripts.import_role_occupation_candidates

Requires THRIVYA_PG_DSN. Existing review_status decisions are preserved on rerun.
"""
from __future__ import annotations
import argparse, csv, os
from pathlib import Path
import psycopg
from psycopg.rows import dict_row

ROOT = Path(__file__).resolve().parents[1]
INPUT = ROOT / "data" / "processed" / "role_onet_mapping_candidates.csv"
SCHEMA = ROOT / "sql" / "reference_schema.sql"
FIELDS = ["role_title","role_domain","onet_soc_code","occupation_title",
          "candidate_rank","rationale","dataset_version","review_status"]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--input", type=Path, default=INPUT)
    args = parser.parse_args()

    dsn = os.getenv("THRIVYA_PG_DSN")
    if not dsn:
        raise SystemExit("THRIVYA_PG_DSN is not set.")
    with args.input.open("r", encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    if not rows:
        raise SystemExit("No candidate rows found.")
    for i, row in enumerate(rows, start=2):
        missing = [k for k in FIELDS if not (row.get(k) or "").strip()]
        if missing:
            raise ValueError(f"Row {i} has missing fields: {missing}")
        if row["review_status"] != "PENDING":
            raise ValueError(f"Generated candidate row {i} must start PENDING.")

    with psycopg.connect(dsn, row_factory=dict_row) as conn:
        with conn.cursor() as cur:
            cur.execute(SCHEMA.read_text(encoding="utf-8"))
            cur.executemany("""
                INSERT INTO thrivya_reference.role_onet_mappings
                    (role_title, role_domain, onet_soc_code, occupation_title,
                     candidate_rank, rationale, review_status, dataset_version)
                VALUES (%s,%s,%s,%s,%s,%s,'PENDING',%s)
                ON CONFLICT (role_title, onet_soc_code, dataset_version)
                DO UPDATE SET
                    role_domain = EXCLUDED.role_domain,
                    occupation_title = EXCLUDED.occupation_title,
                    candidate_rank = EXCLUDED.candidate_rank,
                    rationale = EXCLUDED.rationale
            """, [
                (r["role_title"], r["role_domain"], r["onet_soc_code"],
                 r["occupation_title"], int(r["candidate_rank"]),
                 r["rationale"], r["dataset_version"])
                for r in rows
            ])
            cur.execute("""
                SELECT review_status, COUNT(*) AS count
                FROM thrivya_reference.role_onet_mappings
                GROUP BY review_status ORDER BY review_status
            """)
            counts = cur.fetchall()
            if args.dry_run:
                conn.rollback()
                print("DRY RUN: transaction rolled back; no changes committed.")
            else:
                conn.commit()
                print("Role-to-O*NET candidates imported.")
            print("Current mapping counts:")
            for row in counts:
                print(f"  {row['review_status']}: {row['count']}")
            print(f"Candidate rows processed: {len(rows)}")

if __name__ == "__main__":
    main()
