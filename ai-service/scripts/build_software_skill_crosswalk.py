"""
THRIVYA - Software Skill Crosswalk

Input:
    ONET_SOFTWARE_SKILL

Output:
    software_skill_crosswalk.csv
    software_skill_review.csv
    software_skill_unmatched.csv
    software_skill_relationships.csv

Run independently:
    python -m scripts.build_software_skill_crosswalk
"""

from scripts.build_skill_crosswalk import build_source_crosswalk


# ============================================================
# CONFIGURATION
# ============================================================

SOURCE_NAME = "ONET_SOFTWARE_SKILL"

OUTPUT_PREFIX = "software_skill"

# Higher threshold because technology/product names can
# produce misleading fuzzy matches.
FUZZY_THRESHOLD = 0.82


# ============================================================
# MANUAL OVERRIDES
# ============================================================

MANUAL_OVERRIDES = {

    # Add only verified ESCO equivalents.
    #
    # Format:
    #
    # "onet software skill": "exact ESCO canonical label"
    #
    # Example:
    #
    # "some software skill": "some ESCO canonical skill",
}


# ============================================================
# BUILD FUNCTION
# ============================================================

def build():

    print("\nStarting software skill crosswalk...")

    result = build_source_crosswalk(
        source_name=SOURCE_NAME,
        output_prefix=OUTPUT_PREFIX,
        fuzzy_threshold=FUZZY_THRESHOLD,
        manual_overrides=MANUAL_OVERRIDES,
        software_mode=True,
    )

    return result


# ============================================================
# STANDALONE EXECUTION
# ============================================================

if __name__ == "__main__":

    build()