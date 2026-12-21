import sys
import types
import unittest

# These pure scoring tests do not require a live psycopg installation or DB.
try:
    import psycopg  # noqa: F401
except ModuleNotFoundError:
    psycopg_stub = types.ModuleType("psycopg")
    psycopg_stub.connect = lambda *args, **kwargs: None
    rows_stub = types.ModuleType("psycopg.rows")
    rows_stub.dict_row = object()
    psycopg_stub.rows = rows_stub
    sys.modules["psycopg"] = psycopg_stub
    sys.modules["psycopg.rows"] = rows_stub

from services.role_ranker import build_role_result


def requirement(
    crosswalk_id,
    label,
    group,
    *,
    data_value=None,
    hot=False,
    in_demand=False,
    technology_key=None,
):
    return {
        "crosswalk_id": crosswalk_id,
        "skill_label": label,
        "skill_group": group,
        "data_value": data_value,
        "scale_name": None,
        "hot_technology": hot,
        "in_demand": in_demand,
        "onet_skill": label,
        "onet_skill_key": None,
        "canonical_skill": None,
        "aliases": None,
        "technology_key": technology_key,
        "review_status": "UNMATCHED",
        "onet_soc_code": "15-1252.00",
        "occupation_title": "Software Developers",
        "description": "Develop software.",
    }


class RoleScoringExplanationTests(unittest.TestCase):
    def test_profile_alignment_excludes_provisional_technology_matches(self):
        rows = [
            requirement(1, "Java", "SOFTWARE_SKILL", hot=True, in_demand=True),
            requirement(
                2,
                "Java SE",
                "SOFTWARE_SKILL",
                technology_key="oracle java",
                hot=True,
            ),
            requirement(
                3,
                "Critical Thinking",
                "ESSENTIAL_SKILL",
                data_value=4.0,
            ),
        ]
        student_skills = {
            "java": "Java",
            "oracle java": "Oracle Java",
            "python": "Python",
        }

        result = build_role_result(rows, student_skills)

        self.assertEqual(result["input_skill_count"], 3)
        self.assertEqual(result["confirmed_matched_input_skill_count"], 1)
        self.assertEqual(result["provisional_matched_input_skill_count"], 1)
        self.assertEqual(result["profile_alignment_percent"], 33.33)
        self.assertEqual(result["profile_skill_overlap_percent"], 33.33)
        self.assertEqual(result["confirmed_matched_input_skill_count"], 1)
        self.assertEqual(result["confirmed_matched_skills"], ["Java"])
        self.assertEqual(result["provisional_matched_skills"], ["Oracle Java"])
        self.assertEqual(result["missing_essential_skills"][0]["skill"], "Critical Thinking")

    def test_missing_technical_skills_are_prioritized_before_essential_skills(self):
        rows = [
            requirement(
                1,
                "Kubernetes",
                "SOFTWARE_SKILL",
                hot=True,
                in_demand=True,
            ),
            requirement(
                2,
                "Legacy Tool",
                "SOFTWARE_SKILL",
                hot=False,
                in_demand=False,
            ),
            requirement(
                3,
                "Critical Thinking",
                "ESSENTIAL_SKILL",
                data_value=4.0,
            ),
        ]

        result = build_role_result(rows, {"java": "Java"})

        self.assertEqual(
            [item["skill"] for item in result["missing_technical_skills"]],
            ["Kubernetes", "Legacy Tool"],
        )
        self.assertEqual(
            [item["skill"] for item in result["not_observed_skills"]],
            ["Kubernetes", "Legacy Tool", "Critical Thinking"],
        )
        self.assertEqual(result["missing_technical_skill_count"], 2)
        self.assertEqual(result["missing_essential_skill_count"], 1)

    def test_confirmed_match_in_one_group_does_not_count_provisional_alias(self):
        rows = [
            requirement(1, "Python", "SOFTWARE_SKILL"),
            requirement(
                2,
                "Python 3",
                "SOFTWARE_SKILL",
                technology_key="python",
            ),
        ]

        result = build_role_result(rows, {"python": "Python"})

        self.assertEqual(result["confirmed_matched_input_skill_count"], 1)
        self.assertEqual(result["provisional_matched_input_skill_count"], 0)
        self.assertEqual(result["profile_alignment_percent"], 100.0)


if __name__ == "__main__":
    unittest.main()
