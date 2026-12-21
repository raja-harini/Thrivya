"""
THRIVYA - Essential Skill Crosswalk

Input:
    ONET_ESSENTIAL_SKILL

Output:
    essential_skill_crosswalk.csv
    essential_skill_review.csv
    essential_skill_unmatched.csv
    essential_skill_relationships.csv

Run independently:
    python -m scripts.build_essential_skill_crosswalk
"""

from scripts.build_skill_crosswalk import build_source_crosswalk


# ============================================================
# CONFIGURATION
# ============================================================

SOURCE_NAME = "ONET_ESSENTIAL_SKILL"

OUTPUT_PREFIX = "essential_skill"

# Conservative threshold for generating fuzzy candidates.
FUZZY_THRESHOLD = 0.74


# ============================================================
# MANUAL OVERRIDES
# ============================================================

MANUAL_OVERRIDES = {

    # Add only mappings that have been manually verified.
    #
    # Format:
    #
    # "onet skill name": "exact ESCO canonical label"
    #
    # Example:
    #
    # "some onet skill": "some esco canonical skill",
}


# ============================================================
# BUILD FUNCTION
# ============================================================

def build():

    print("\nStarting essential skill crosswalk...")

    result = build_source_crosswalk(
        source_name=SOURCE_NAME,
        output_prefix=OUTPUT_PREFIX,
        fuzzy_threshold=FUZZY_THRESHOLD,
        manual_overrides=MANUAL_OVERRIDES,
        software_mode=False,
    )

    return result


# ============================================================
# STANDALONE EXECUTION
# ============================================================

if __name__ == "__main__":

    build()