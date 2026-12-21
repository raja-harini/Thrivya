"""
Validate imported THRIVYA role-to-O*NET mappings.

Run from ai-service:
    python -m scripts.validate_role_occupation_mappings
"""
from __future__ import annotations

import json
import os
from pathlib import Path
import psycopg
from psycopg.rows import dict_row

ROOT = Path(__file__).resolve().parents[1]
RULES = ROOT / "data" / "role_onet_candidate_rules.json"


def main() -> None:
    dsn = os.getenv("THRIVYA_PG_DSN")
    if not dsn:
        raise SystemExit("THRIVYA_PG_DSN is not set.")

    rules = json.loads(RULES.read_text(encoding="utf-8"))
    expected_roles = {r["role_title"] for r in rules["roles"]}
    expected_pairs = {
        (r["role_title"], c["onet_soc_code"], rules["dataset_version"])
        for r in rules["roles"] for c in r["candidates"]
    }

    with psycopg.connect(dsn, row_factory=dict_row) as conn:
        with conn.cursor() as cur:
            cur.execute("""
                SELECT role_title, onet_soc_code, dataset_version, review_status
                FROM thrivya_reference.role_onet_mappings
                WHERE dataset_version = %s
            """, (rules["dataset_version"],))
            rows = cur.fetchall()

            actual_pairs = {
                (r["role_title"], r["onet_soc_code"], r["dataset_version"])
                for r in rows
            }
            missing = expected_pairs - actual_pairs
            unexpected = actual_pairs - expected_pairs
            unknown_statuses = sorted({
                r["review_status"] for r in rows
                if r["review_status"] not in {"PENDING", "APPROVED", "REJECTED"}
            })
            actual_roles = {r["role_title"] for r in rows}
            pending = sum(r["review_status"] == "PENDING" for r in rows)
            approved = sum(r["review_status"] == "APPROVED" for r in rows)
            rejected = sum(r["review_status"] == "REJECTED" for r in rows)

            cur.execute("""
                SELECT COUNT(*) AS invalid_count
                FROM thrivya_reference.role_onet_mappings m
                LEFT JOIN thrivya_reference.onet_occupations o
                  ON o.onet_soc_code = m.onet_soc_code
                 AND o.dataset_version = m.dataset_version
                WHERE m.dataset_version = %s AND o.id IS NULL
            """, (rules["dataset_version"],))
            invalid_fk = cur.fetchone()["invalid_count"]

    checks = [
        ("All configured candidate pairs imported", not missing),
        ("No unexpected candidate pairs", not unexpected),
        ("All configured THRIVYA roles represented", expected_roles <= actual_roles),
        ("Review statuses valid", not unknown_statuses),
        ("All O*NET occupation references exist", invalid_fk == 0),
    ]

    print("THRIVYA ROLE-TO-O*NET MAPPING VALIDATION")
    print("=" * 48)
    for label, passed in checks:
        print(f"{'PASS' if passed else 'FAIL'}: {label}")
    print()
    print(f"Candidates: {len(rows)}")
    print(f"Roles: {len(actual_roles)}")
    print(f"APPROVED: {approved}")
    print(f"PENDING:  {pending}")
    print(f"REJECTED: {rejected}")
    if missing:
        print(f"Missing pairs: {sorted(missing)}")
    if unexpected:
        print(f"Unexpected pairs: {sorted(unexpected)}")
    if unknown_statuses:
        print(f"Invalid statuses: {unknown_statuses}")
    print(f"Invalid occupation references: {invalid_fk}")

    if not all(passed for _, passed in checks):
        raise SystemExit(1)
    print("\nALL ROLE MAPPING VALIDATION CHECKS PASSED")


if __name__ == "__main__":
    main()
