
from pathlib import Path
import pandas as pd

# ============================================================
# CONFIGURATION
# ============================================================

DATA_DIR = Path("data/processed")

FILES = {
    "essential_crosswalk": "essential_skill_crosswalk.csv",
    "software_crosswalk": "software_skill_crosswalk.csv",
    "essential_relationships": "essential_skill_relationships.csv",
    "software_relationships": "software_skill_relationships.csv",
}

EXPECTED_ROWS = {
    "essential_relationships": 9100,
    "software_relationships": 31821,
}

VALID_STATUSES = {"PENDING", "APPROVED", "REJECTED", "UNMATCHED"}


# ============================================================
# LOAD DATA
# ============================================================

data = {}

print("\nLoading crosswalk files...\n")

for name, filename in FILES.items():
    filepath = DATA_DIR / filename

    if not filepath.exists():
        raise FileNotFoundError(f"Missing file: {filepath}")

    data[name] = pd.read_csv(filepath)

    print(f"Loaded: {filename} - {data[name].shape}")


essential = data["essential_crosswalk"]
software = data["software_crosswalk"]

essential_rel = data["essential_relationships"]
software_rel = data["software_relationships"]


# ============================================================
# VALIDATION HELPER
# ============================================================

results = []

def check(condition, message):
    passed = bool(condition)

    results.append((passed, message))

    status = "PASS" if passed else "FAIL"

    print(f"{status}: {message}")


# ============================================================
# 1. UNIQUE SKILL KEYS
# ============================================================

print("\n=== 1. UNIQUE SKILL KEY VALIDATION ===\n")

check(
    essential["onet_skill_key"].is_unique,
    "Essential crosswalk has unique skill keys"
)

check(
    software["onet_skill_key"].is_unique,
    "Software crosswalk has unique skill keys"
)


# ============================================================
# 2. RELATIONSHIP ROW PRESERVATION
# ============================================================

print("\n=== 2. RELATIONSHIP ROW VALIDATION ===\n")

check(
    len(essential_rel) == EXPECTED_ROWS["essential_relationships"],
    "All 9,100 essential relationships preserved"
)

check(
    len(software_rel) == EXPECTED_ROWS["software_relationships"],
    "All 31,821 software relationships preserved"
)


# ============================================================
# 3. MISSING ORIGINAL IDENTIFIERS
# ============================================================

print("\n=== 3. MISSING IDENTIFIER VALIDATION ===\n")

for name, df in data.items():

    check(
        df["onet_skill_key"].notna().all(),
        f"{name}: no missing O*NET skill keys"
    )


# ============================================================
# 4. REVIEW STATUS VALIDATION
# ============================================================

print("\n=== 4. REVIEW STATUS VALIDATION ===\n")

for name, df in [
    ("Essential", essential),
    ("Software", software),
]:

    statuses = set(df["review_status"].dropna().unique())

    check(
        statuses <= VALID_STATUSES,
        f"{name}: contains only valid review statuses"
    )

    check(
        df["review_status"].notna().all(),
        f"{name}: no missing review statuses"
    )

    # Every unmatched skill must have UNMATCHED status.
    check(
        (
            df["mapping_method"] == "UNMATCHED"
        ).equals(
            df["review_status"] == "UNMATCHED"
        ),
        f"{name}: mapping methods and review statuses are consistent"
    )

    # No unreviewed mapping should be marked approved or rejected
    # unless explicitly reviewed.
    pending_candidates = df["mapping_method"] != "UNMATCHED"

    check(
        df.loc[
            pending_candidates & (df["review_status"] == "PENDING"),
            "esco_uri"
        ].notna().all(),
        f"{name}: pending candidates have ESCO URIs"
    )


# ============================================================
# 5. MAPPING CONSISTENCY
# ============================================================

print("\n=== 5. MAPPING CONSISTENCY VALIDATION ===\n")

for name, df in [
    ("Essential", essential_rel),
    ("Software", software_rel),
]:

    mapped = df["mapping_method"] != "UNMATCHED"

    unmatched = df["mapping_method"] == "UNMATCHED"

    check(
        df.loc[mapped, "esco_uri"].notna().all(),
        f"{name}: mapped relationships have ESCO URIs"
    )

    check(
        df.loc[unmatched, "esco_uri"].isna().all(),
        f"{name}: unmatched relationships have no ESCO URI"
    )

    check(
        df.loc[mapped, "canonical_skill"].notna().all(),
        f"{name}: mapped relationships have canonical skill labels"
    )

    check(
        df.loc[unmatched, "canonical_skill"].isna().all(),
        f"{name}: unmatched relationships have no canonical skill label"
    )


# ============================================================
# 6. RELATIONSHIP KEY INTEGRITY
# ============================================================

print("\n=== 6. RELATIONSHIP KEY INTEGRITY ===\n")

for name, rel, crosswalk in [
    ("Essential", essential_rel, essential),
    ("Software", software_rel, software),
]:

    missing_keys = (
        set(rel["onet_skill_key"])
        - set(crosswalk["onet_skill_key"])
    )

    check(
        len(missing_keys) == 0,
        f"{name}: every relationship has a crosswalk entry"
    )

    # Verify that relationship mapping details match
    # the corresponding crosswalk record.
    merged = rel[
        ["onet_skill_key", "esco_uri", "mapping_method"]
    ].merge(
        crosswalk[
            ["onet_skill_key", "esco_uri", "mapping_method"]
        ],
        on="onet_skill_key",
        how="left",
        suffixes=("_relationship", "_crosswalk"),
        validate="many_to_one"
    )

    check(
        merged["esco_uri_relationship"].fillna("").equals(
            merged["esco_uri_crosswalk"].fillna("")
        ),
        f"{name}: relationship ESCO URIs match crosswalk"
    )

    check(
        (
            merged["mapping_method_relationship"]
            == merged["mapping_method_crosswalk"]
        ).all(),
        f"{name}: relationship mapping methods match crosswalk"
    )


# ============================================================
# 7. FINAL SUMMARY
# ============================================================

print("\n" + "=" * 60)
print("THRIVYA CROSSWALK VALIDATION SUMMARY")
print("=" * 60)

passed_count = sum(1 for passed, _ in results if passed)
failed_count = sum(1 for passed, _ in results if not passed)

print(f"\nTotal checks : {len(results)}")
print(f"Passed       : {passed_count}")
print(f"Failed       : {failed_count}")

print("\nEssential skills:")
print(f"  Unique skills       : {len(essential)}")
print(f"  Relationships       : {len(essential_rel)}")
print(f"  Pending candidates  : {(essential['review_status'] == 'PENDING').sum()}")
print(f"  Unmatched skills    : {(essential['review_status'] == 'UNMATCHED').sum()}")

print("\nSoftware skills:")
print(f"  Unique skills       : {len(software)}")
print(f"  Relationships       : {len(software_rel)}")
print(f"  Pending candidates  : {(software['review_status'] == 'PENDING').sum()}")
print(f"  Unmatched skills    : {(software['review_status'] == 'UNMATCHED').sum()}")

print("\n" + "=" * 60)

if failed_count == 0:
    print("ALL VALIDATION CHECKS PASSED")
else:
    print(f"VALIDATION FAILED: {failed_count} CHECK(S) NEED ATTENTION")

print("=" * 60)
