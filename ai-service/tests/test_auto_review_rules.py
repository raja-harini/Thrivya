"""Unit tests for conservative automatic crosswalk triage (stdlib unittest)."""
import unittest
import pandas as pd

from scripts.auto_review_skill_mappings import classify


def row(source, target, method, score=1.0, uri="esco:test"):
    return pd.Series({
        "onet_skill": source,
        "canonical_skill": target,
        "mapping_method": method,
        "match_score": score,
        "esco_uri": uri,
    })


class AutoReviewRulesTest(unittest.TestCase):
    def test_exact_canonical_is_approved(self):
        status, _, _ = classify(row("JavaScript", "JavaScript", "EXACT_CANONICAL"))
        self.assertEqual(status, "APPROVED")

    def test_weak_exact_alias_stays_pending(self):
        status, _, _ = classify(row("Keras", "computer vision", "EXACT_ALIAS"))
        self.assertEqual(status, "PENDING")

    def test_related_exact_alias_can_be_approved(self):
        status, _, _ = classify(row("Python", "Python (computer programming)", "EXACT_ALIAS"))
        self.assertEqual(status, "APPROVED")

    def test_very_weak_unrelated_fuzzy_candidate_is_rejected(self):
        status, _, _ = classify(row(
            "zzzz", "yyyy",
            "FUZZY_CANDIDATE", 0.75
        ))
        self.assertEqual(status, "REJECTED")

    def test_ambiguous_fuzzy_candidate_stays_pending(self):
        status, _, _ = classify(row(
            "Critical Thinking", "think critically", "FUZZY_CANDIDATE", 0.7858
        ))
        self.assertEqual(status, "PENDING")

    def test_missing_candidate_is_unmatched(self):
        status, _, _ = classify(row("Unknown skill", "", "UNMATCHED", 0, ""))
        self.assertEqual(status, "UNMATCHED")


if __name__ == "__main__":
    unittest.main()
