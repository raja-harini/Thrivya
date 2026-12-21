"""
Run the complete THRIVYA skill mapping pipeline in one command.

From ai-service:
    python -m scripts.run_skill_mapping_pipeline

This rebuilds the raw candidate crosswalks and then applies conservative
automatic triage to APPROVED / REJECTED / PENDING statuses.
"""
from scripts.build_skill_crosswalk import main as build_crosswalk
from scripts.auto_review_skill_mappings import main as auto_review


def main() -> None:
    print("\n[1/2] Building O*NET–ESCO candidate crosswalks...")
    build_crosswalk()
    print("\n[2/2] Applying automatic review classification...")
    auto_review()
    print("\nTHRIVYA skill mapping pipeline completed.")


if __name__ == "__main__":
    main()
