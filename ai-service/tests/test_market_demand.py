import unittest

from services.market_demand import (
    build_market_demand_response,
    get_market_demand_insights,
    normalize_skill,
)


class MarketDemandTests(unittest.TestCase):
    def setUp(self):
        self.rows = [
            {
                "rank": 1,
                "skill": "Python",
                "active_jobs": 23931,
                "share_of_tech_jobs_percent": 31.3,
                "snapshot_date": "2026-12-01",
                "observation_window_days": 30,
                "attribution": "Jobspiq (https://jobspiq.in/data), CC BY 4.0",
                "page_url": "https://jobspiq.in/skills/python",
            },
            {
                "rank": 2,
                "skill": "SQL",
                "active_jobs": 18413,
                "share_of_tech_jobs_percent": 24.1,
                "snapshot_date": "2026-12-01",
                "observation_window_days": 30,
                "attribution": "Jobspiq (https://jobspiq.in/data), CC BY 4.0",
                "page_url": "https://jobspiq.in/skills/sql",
            },
        ]

    def test_normalization_is_conservative(self):
        self.assertEqual(normalize_skill("  SQL  "), "sql")
        self.assertNotEqual(normalize_skill("AWS"), normalize_skill("Amazon Web Services"))

    def test_exact_normalized_profile_matches_are_returned(self):
        result = build_market_demand_response([" sql ", "Python", "Unknown"], self.rows)
        self.assertEqual([item["market_skill"] for item in result["matched_profile_skills"]],
                         ["Python", "SQL"])
        self.assertEqual(result["snapshot_date"], "2026-12-01")
        self.assertEqual(result["observation_window_days"], 30)

    def test_duplicate_profile_labels_do_not_duplicate_matches(self):
        result = build_market_demand_response(["SQL", " sql "], self.rows)
        self.assertEqual(len(result["matched_profile_skills"]), 1)

    def test_bundled_jobspiq_snapshot_is_readable_and_matches_common_skills(self):
        result = get_market_demand_insights(["Python", "SQL", "Unknown Skill"])
        self.assertEqual(result["snapshot_date"], "2026-12-01")
        self.assertEqual(result["observation_window_days"], 30)
        self.assertEqual(result["total_skills_in_snapshot"], 76)
        self.assertEqual(
            [item["market_skill"] for item in result["matched_profile_skills"]],
            ["Python", "SQL"],
        )

    def test_response_warns_against_role_fit_interpretation(self):
        result = build_market_demand_response([], self.rows)
        self.assertIn("not hiring probabilities", result["interpretation"])
        self.assertEqual(len(result["top_skills"]), 2)


if __name__ == "__main__":
    unittest.main()
