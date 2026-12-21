"""
Import the validated THRIVYA O*NET/ESCO skill crosswalk into PostgreSQL.

Run from ai-service:
    python -m scripts.import_reference_data

Set THRIVYA_PG_DSN first. Example DSN:
    host=localhost port=5432 dbname=thrivya user=postgres password=YOUR_PASSWORD
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
from typing import Any

import psycopg
from psycopg.rows import dict_row


AI_SERVICE_DIR = Path(__file__).resolve().parents[1]
DEFAULT_DATA_DIR = AI_SERVICE_DIR / "data" / "processed"
SCHEMA_FILE = AI_SERVICE_DIR / "sql" / "reference_schema.sql"


def read_csv(path: Path) -> list[dict[str, str]]:
    if not path.exists():
        raise FileNotFoundError(f"Required input file not found: {path}")
    with path.open("r", encoding="utf-8-sig", newline="") as file:
        return list(csv.DictReader(file))


def required(row: dict[str, str], key: str, file_name: str) -> str:
    value = (row.get(key) or "").strip()
    if not value:
        raise ValueError(f"{file_name}: required column '{key}' is blank in row: {row}")
    return value


def optional_float(value: str | None) -> float | None:
    value = (value or "").strip()
    return float(value) if value else None


def optional_bool(value: str | None) -> bool | None:
    value = (value or "").strip().upper()
    if not value:
        return None
    if value == "Y":
        return True
    if value == "N":
        return False
    raise ValueError(f"Expected Y, N or blank for boolean source value; got {value!r}")


def row_hash(row: dict[str, str]) -> str:
    payload = json.dumps(row, sort_keys=True, ensure_ascii=False, separators=(",", ":"))
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def load_dataset(data_dir: Path):
    crosswalk = read_csv(data_dir / "skill_crosswalk.csv")
    relationships = read_csv(data_dir / "skill_relationships.csv")
    occupations = read_csv(data_dir / "onet_occupations.csv")

    versions = {
        (row.get("dataset_version") or "").strip()
        for row in crosswalk
        if (row.get("dataset_version") or "").strip()
    }
    if len(versions) != 1:
        raise ValueError(f"Expected exactly one dataset_version in skill_crosswalk.csv; found {versions}")
    dataset_version = versions.pop()

    for filename, rows in [
        ("skill_crosswalk.csv", crosswalk),
        ("skill_relationships.csv", relationships),
    ]:
        row_versions = {
            (row.get("dataset_version") or "").strip()
            for row in rows
            if (row.get("dataset_version") or "").strip()
        }
        if row_versions != {dataset_version}:
            raise ValueError(
                f"{filename} dataset_version mismatch: expected {dataset_version}, found {row_versions}"
            )

    crosswalk_keys: set[tuple[str, str]] = set()
    for row in crosswalk:
        key = (
            required(row, "skill_group", "skill_crosswalk.csv"),
            required(row, "onet_skill_key", "skill_crosswalk.csv"),
        )
        if key in crosswalk_keys:
            raise ValueError(f"Duplicate crosswalk key found: {key}")
        crosswalk_keys.add(key)

    occupation_codes = {
        required(row, "onet_soc_code", "onet_occupations.csv")
        for row in occupations
    }
    missing_occupations = sorted({
        required(row, "onet_soc_code", "skill_relationships.csv")
        for row in relationships
    } - occupation_codes)
    if missing_occupations:
        raise ValueError(
            "Some relationship rows refer to occupations missing from onet_occupations.csv: "
            + ", ".join(missing_occupations[:20])
        )

    missing_crosswalk_keys = sorted({
        (
            required(row, "skill_group", "skill_relationships.csv"),
            required(row, "onet_skill_key", "skill_relationships.csv"),
        )
        for row in relationships
    } - crosswalk_keys)
    if missing_crosswalk_keys:
        raise ValueError(
            "Some relationship rows have no crosswalk entry. Examples: "
            + repr(missing_crosswalk_keys[:10])
        )

    return dataset_version, occupations, crosswalk, relationships


def import_data(dsn: str, data_dir: Path, dry_run: bool = False) -> None:
    version, occupations, crosswalk, relationships = load_dataset(data_dir)

    print(f"Dataset version: {version}")
    print(f"Occupations: {len(occupations):,}")
    print(f"Crosswalk skills: {len(crosswalk):,}")
    print(f"Occupation-skill relationships: {len(relationships):,}")
    print("Pre-import integrity checks: PASS")

    schema_sql = SCHEMA_FILE.read_text(encoding="utf-8")

    with psycopg.connect(dsn, row_factory=dict_row) as conn:
        with conn.cursor() as cur:
            cur.execute(schema_sql)

            cur.executemany(
                """
                INSERT INTO thrivya_reference.onet_occupations
                    (onet_soc_code, occupation_title, description, dataset_version)
                VALUES (%s, %s, %s, %s)
                ON CONFLICT (onet_soc_code, dataset_version)
                DO UPDATE SET
                    occupation_title = EXCLUDED.occupation_title,
                    description = EXCLUDED.description
                """,
                [
                    (
                        required(row, "onet_soc_code", "onet_occupations.csv"),
                        required(row, "occupation_title", "onet_occupations.csv"),
                        (row.get("Description") or "").strip() or None,
                        version,
                    )
                    for row in occupations
                ],
            )

            cur.executemany(
                """
                INSERT INTO thrivya_reference.skill_crosswalk (
                    onet_skill, onet_skill_key, onet_element_ids, skill_group, source,
                    canonical_skill, esco_uri, aliases, esco_skill_type, esco_reuse_level,
                    mapping_method, match_score, review_status, dataset_version, technology_key
                )
                VALUES (
                    %s, %s, %s, %s, %s, %s, %s, %s, %s, %s,
                    %s, %s, %s, %s, %s
                )
                ON CONFLICT (skill_group, onet_skill_key, dataset_version)
                DO UPDATE SET
                    onet_skill = EXCLUDED.onet_skill,
                    onet_element_ids = EXCLUDED.onet_element_ids,
                    source = EXCLUDED.source,
                    canonical_skill = EXCLUDED.canonical_skill,
                    esco_uri = EXCLUDED.esco_uri,
                    aliases = EXCLUDED.aliases,
                    esco_skill_type = EXCLUDED.esco_skill_type,
                    esco_reuse_level = EXCLUDED.esco_reuse_level,
                    mapping_method = EXCLUDED.mapping_method,
                    match_score = EXCLUDED.match_score,
                    review_status = EXCLUDED.review_status,
                    technology_key = EXCLUDED.technology_key
                """,
                [
                    (
                        required(row, "onet_skill", "skill_crosswalk.csv"),
                        required(row, "onet_skill_key", "skill_crosswalk.csv"),
                        (row.get("onet_element_ids") or "").strip() or None,
                        required(row, "skill_group", "skill_crosswalk.csv"),
                        required(row, "source", "skill_crosswalk.csv"),
                        (row.get("canonical_skill") or "").strip() or None,
                        (row.get("esco_uri") or "").strip() or None,
                        (row.get("aliases") or "").strip() or None,
                        (row.get("esco_skill_type") or "").strip() or None,
                        (row.get("esco_reuse_level") or "").strip() or None,
                        required(row, "mapping_method", "skill_crosswalk.csv"),
                        optional_float(row.get("match_score")),
                        required(row, "review_status", "skill_crosswalk.csv"),
                        version,
                        (row.get("technology_key") or "").strip() or None,
                    )
                    for row in crosswalk
                ],
            )

            cur.execute(
                """
                SELECT id, onet_soc_code
                FROM thrivya_reference.onet_occupations
                WHERE dataset_version = %s
                """,
                (version,),
            )
            occupation_ids = {row["onet_soc_code"]: row["id"] for row in cur.fetchall()}

            cur.execute(
                """
                SELECT id, skill_group, onet_skill_key
                FROM thrivya_reference.skill_crosswalk
                WHERE dataset_version = %s
                """,
                (version,),
            )
            crosswalk_ids = {
                (row["skill_group"], row["onet_skill_key"]): row["id"]
                for row in cur.fetchall()
            }

            relationship_values = []
            for row in relationships:
                occupation_code = required(row, "onet_soc_code", "skill_relationships.csv")
                crosswalk_key = (
                    required(row, "skill_group", "skill_relationships.csv"),
                    required(row, "onet_skill_key", "skill_relationships.csv"),
                )
                relationship_values.append(
                    (
                        occupation_ids[occupation_code],
                        crosswalk_ids[crosswalk_key],
                        required(row, "element_id", "skill_relationships.csv"),
                        required(row, "skill_label", "skill_relationships.csv"),
                        optional_float(row.get("Data Value")),
                        (row.get("Scale Name") or "").strip() or None,
                        (row.get("Date") or "").strip() or None,
                        required(row, "source", "skill_relationships.csv"),
                        crosswalk_key[0],
                        optional_bool(row.get("Hot Technology")),
                        optional_bool(row.get("In Demand")),
                        version,
                        row_hash(row),
                    )
                )

            cur.executemany(
                """
                INSERT INTO thrivya_reference.onet_occupation_skills (
                    occupation_id, crosswalk_id, element_id, skill_label, data_value,
                    scale_name, source_date, source, skill_group, hot_technology,
                    in_demand, dataset_version, source_row_hash
                )
                VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
                ON CONFLICT (source_row_hash) DO NOTHING
                """,
                relationship_values,
            )

            cur.execute(
                """
                SELECT
                    (SELECT COUNT(*) FROM thrivya_reference.onet_occupations
                     WHERE dataset_version = %s) AS occupations,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s) AS skills,
                    (SELECT COUNT(*) FROM thrivya_reference.onet_occupation_skills
                     WHERE dataset_version = %s) AS relationships,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s AND review_status = 'PENDING') AS pending,
                    (SELECT COUNT(*) FROM thrivya_reference.skill_crosswalk
                     WHERE dataset_version = %s AND review_status = 'UNMATCHED') AS unmatched
                """,
                (version, version, version, version, version),
            )
            counts = cur.fetchone()

        if dry_run:
            conn.rollback()
            print("DRY RUN: transaction rolled back; no data was committed.")
        else:
            conn.commit()
            print("Import transaction committed.")

    if dry_run:
        print("\nProjected counts inside the transaction (NOT committed; rollback completed):")
    else:
        print("\nCommitted database counts for this dataset version:")
    for key, value in counts.items():
        print(f"  {key}: {value:,}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Import THRIVYA reference datasets into PostgreSQL.")
    parser.add_argument("--data-dir", type=Path, default=DEFAULT_DATA_DIR)
    parser.add_argument("--dry-run", action="store_true", help="Validate and execute, then roll back.")
    args = parser.parse_args()

    dsn = os.getenv("THRIVYA_PG_DSN")
    if not dsn:
        raise SystemExit(
            "THRIVYA_PG_DSN is not set. Set it to a psycopg DSN, "
            "for example: host=localhost port=5432 dbname=thrivya user=postgres password=YOUR_PASSWORD"
        )

    import_data(dsn, args.data_dir.resolve(), args.dry_run)


if __name__ == "__main__":
    main()
