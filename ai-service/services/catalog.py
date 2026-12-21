
import os
from functools import lru_cache

import psycopg
from psycopg.rows import dict_row


def get_database_dsn() -> str:
    """Read PostgreSQL connection settings."""

    dsn = os.getenv("THRIVYA_PG_DSN")

    if not dsn:
        raise RuntimeError(
            "THRIVYA_PG_DSN environment variable is not configured."
        )

    return dsn


def get_latest_dataset_version() -> str:
    """Get the latest imported reference dataset version."""

    dsn = get_database_dsn()

    with psycopg.connect(dsn, row_factory=dict_row) as conn:

        result = conn.execute(
            """
            SELECT MAX(dataset_version) AS dataset_version
            FROM thrivya_reference.skill_crosswalk
            """
        ).fetchone()

    version = result["dataset_version"]

    if not version:
        raise RuntimeError("No skill reference dataset found.")

    return version


def get_reference_health() -> dict:
    """Return safe, read-only diagnostics for the selected reference snapshot."""

    dsn = get_database_dsn()

    with psycopg.connect(dsn, row_factory=dict_row) as conn:
        result = conn.execute(
            """
            SELECT MAX(dataset_version) AS dataset_version
            FROM thrivya_reference.skill_crosswalk
            """
        ).fetchone()

        version = result["dataset_version"]
        if not version:
            raise RuntimeError("No skill reference dataset found.")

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

    return {
        "dataset_version": version,
        **dict(counts),
    }


@lru_cache(maxsize=2)
def get_skill_records(dsn: str, dataset_version: str):
    """
    Retrieve the skill crosswalk and cache it in memory.

    The cache avoids querying all 8,763 records
    for every API request.
    """

    with psycopg.connect(dsn, row_factory=dict_row) as conn:

        records = conn.execute(
            """
            SELECT
                id,
                onet_skill,
                onet_skill_key,
                skill_group,
                source,
                canonical_skill,
                esco_uri,
                aliases,
                mapping_method,
                match_score,
                review_status,
                dataset_version,
                technology_key

            FROM thrivya_reference.skill_crosswalk

            WHERE dataset_version = %s

            ORDER BY skill_group, onet_skill
            """,
            (dataset_version,)
        ).fetchall()

    if not records:
        raise RuntimeError("No skills found in the selected dataset.")

    return tuple(records)
