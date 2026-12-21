"""
Read-only diagnostics for the THRIVYA O*NET/ESCO reference database.

Run from ai-service:
    python -m scripts.diagnose_reference_data

This script never creates, updates, or deletes database records.
"""
from __future__ import annotations

import os
import sys

import psycopg
from psycopg.rows import dict_row


def main() -> int:
    dsn = os.getenv("THRIVYA_PG_DSN")
    print(f"THRIVYA_PG_DSN configured: {'YES' if dsn else 'NO'}")

    if not dsn:
        print("RESULT: FAIL - set THRIVYA_PG_DSN in this terminal before starting FastAPI.")
        return 1

    try:
        with psycopg.connect(dsn, row_factory=dict_row, connect_timeout=5) as conn:
            identity = conn.execute(
                "SELECT current_database() AS database_name, current_user AS database_user"
            ).fetchone()
            print(f"Database connection: OK ({identity['database_name']})")
            print(f"Database user: {identity['database_user']}")

            row = conn.execute(
                """
                SELECT MAX(dataset_version) AS dataset_version
                FROM thrivya_reference.skill_crosswalk
                """
            ).fetchone()
            version = row["dataset_version"]

            if not version:
                print("RESULT: FAIL - reference schema exists, but skill_crosswalk has no dataset rows.")
                return 2

            counts = conn.execute(
                """
                SELECT
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s) AS skills,
                    (SELECT COUNT(*) FROM thrivya_reference.onet_occupations
                     WHERE dataset_version = %s) AS occupations,
                    (SELECT COUNT(*) FROM thrivya_reference.onet_occupation_skills
                     WHERE dataset_version = %s) AS relationships,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s AND review_status = 'APPROVED') AS approved,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s AND review_status = 'PENDING') AS pending,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s AND review_status = 'UNMATCHED') AS unmatched
                """,
                (version, version, version, version, version, version),
            ).fetchone()

        print(f"Dataset version: {version}")
        for key, value in counts.items():
            print(f"{key}: {value:,}")

        if counts["skills"] == 0:
            print("RESULT: FAIL - no skill rows available.")
            return 3

        print("RESULT: PASS - FastAPI can read the reference catalogue.")
        return 0

    except (psycopg.Error, RuntimeError) as exc:
        # Do not print the DSN; it may contain credentials.
        print(f"RESULT: FAIL - {type(exc).__name__}: {exc}")
        return 4


if __name__ == "__main__":
    raise SystemExit(main())
