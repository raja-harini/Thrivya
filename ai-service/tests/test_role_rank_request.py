import unittest

from pydantic import ValidationError

from schemas.role_schema import RoleRankRequest


class RoleRankRequestTests(unittest.TestCase):
    def test_accepts_approved_occupation_allow_list(self):
        request = RoleRankRequest(
            skills=[" Java ", "Spring Boot"],
            limit=5,
            onet_soc_codes=["15-1252.00", "15-1254.00", "15-1252.00"],
        )
        self.assertEqual(request.skills, ["Java", "Spring Boot"])
        self.assertEqual(
            request.onet_soc_codes,
            ["15-1252.00", "15-1254.00"],
        )

    def test_allow_list_is_optional_for_existing_callers(self):
        request = RoleRankRequest(skills=["Java"], limit=10)
        self.assertIsNone(request.onet_soc_codes)

    def test_rejects_invalid_occupation_code(self):
        with self.assertRaises(ValidationError):
            RoleRankRequest(
                skills=["Java"],
                onet_soc_codes=["not-an-onet-code"],
            )

    def test_rejects_limit_above_ten(self):
        with self.assertRaises(ValidationError):
            RoleRankRequest(skills=["Java"], limit=20)


if __name__ == "__main__":
    unittest.main()
