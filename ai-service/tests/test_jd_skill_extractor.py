import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from services.jd_skill_extractor import extract_jd_skill_candidates, _load_terms


class JobDescriptionSkillExtractorTests(unittest.TestCase):
    def test_exact_canonical_phrase_is_detected(self):
        result = extract_jd_skill_candidates(
            "Java Developer",
            "The candidate will use Java and SQL to build enterprise applications."
        )
        labels = {item["skill"].casefold() for item in result["candidates"]}
        # ESCO's canonical label is "Java (computer programming)";
        # "Java" is retained as the matched alias in the candidate evidence.
        self.assertIn("java (computer programming)", labels)
        self.assertTrue(any(
            item["matched_as"].casefold() == "java"
            and item["match_type"] == "ALIAS"
            for item in result["candidates"]
        ))
        self.assertIn("sql", labels)
        self.assertEqual(result["matching_method"], "EXACT_CANONICAL_LABEL_OR_ALIAS")

    def test_result_discloses_non_predictive_limitations(self):
        result = extract_jd_skill_candidates("Backend Engineer", "Develop REST APIs.")
        self.assertTrue(result["limitations"])
        self.assertEqual(result["dataset"], "ESCO")

    def test_empty_catalogue_fails_clearly(self):
        _load_terms.cache_clear()
        with patch("services.jd_skill_extractor.DATASET_PATH", Path("/missing/esco_skills.csv")):
            with self.assertRaises(RuntimeError):
                _load_terms()
        _load_terms.cache_clear()


if __name__ == "__main__":
    unittest.main()
