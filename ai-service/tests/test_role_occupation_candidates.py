import csv
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CANDIDATES = ROOT / "data" / "processed" / "role_onet_mapping_candidates.csv"
OCCUPATIONS = ROOT / "data" / "processed" / "onet_occupations.csv"
RULES = ROOT / "data" / "role_onet_candidate_rules.json"

class RoleOccupationCandidateTests(unittest.TestCase):
    def test_every_candidate_code_exists_in_onet_catalogue(self):
        with OCCUPATIONS.open(encoding="utf-8-sig", newline="") as f:
            codes = {r["onet_soc_code"] for r in csv.DictReader(f)}
        with CANDIDATES.open(encoding="utf-8-sig", newline="") as f:
            candidates = list(csv.DictReader(f))
        self.assertTrue(candidates)
        self.assertTrue(all(r["onet_soc_code"] in codes for r in candidates))

    def test_all_candidates_start_pending(self):
        with CANDIDATES.open(encoding="utf-8-sig", newline="") as f:
            candidates = list(csv.DictReader(f))
        self.assertTrue(all(r["review_status"] == "PENDING" for r in candidates))

    def test_all_seeded_roles_have_at_least_one_candidate(self):
        with CANDIDATES.open(encoding="utf-8-sig", newline="") as f:
            candidates = list(csv.DictReader(f))
        roles = {r["role_title"] for r in candidates}
        self.assertEqual(len(roles), 7)

    def test_candidate_count_matches_rules(self):
        rules = __import__("json").loads(RULES.read_text(encoding="utf-8"))
        expected = sum(len(r["candidates"]) for r in rules["roles"])
        with CANDIDATES.open(encoding="utf-8-sig", newline="") as f:
            self.assertEqual(len(list(csv.DictReader(f))), expected)
