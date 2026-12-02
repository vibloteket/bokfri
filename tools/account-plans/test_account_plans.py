"""Offline regression tests; run with the generator's pinned Python dependencies."""

import tempfile
import unittest
from pathlib import Path

import generate_account_plans as generator


class AccountPlanMappingsTest(unittest.TestCase):
    def test_explicit_cross_border_mappings_win_over_legacy_consensus(self):
        expected = {
            4535: "TFEU", 4536: "TFEU", 4537: "TFEU",
            4531: "TFFU", 4532: "TFFU", 4533: "TFFU",
            4515: "VFEU", 4516: "VFEU", 4517: "VFEU",
            4545: "IBU1", 4546: "IBU2", 4547: "IBU3",
            3108: "VTEU", 3105: "E", 3308: "FTEU", 3305: "OTTU",
        }
        for plan in generator.PLAN_SRU_SOURCE:
            with self.subTest(plan=plan):
                accounts = {n: generator.Account(n, "Test") for n in expected}
                generator.apply_vat_codes(accounts, {4535: "wrong-old-code"}, plan)
                self.assertEqual(expected, {n: a.vat_code for n, a in accounts.items()})

    def test_k1_keeps_its_reduced_chart_and_vat_exempt_sales(self):
        accounts = {3100: generator.Account(3100, "Momsfria intäkter")}
        generator.apply_vat_codes(accounts, {}, "ne_k1")
        self.assertEqual({3100}, set(accounts))
        self.assertEqual("MF", accounts[3100].vat_code)

    def test_sru_ambiguity_is_not_resolved_by_guessing(self):
        accounts = {4010: generator.Account(4010, "Inköp"), 8310: generator.Account(8310, "Ränta")}
        issues = []
        generator.apply_sru(accounts, {4010: {"7511", "7512"}, 8310: {"7410"}}, issues, "ink2_ab")
        self.assertEqual("", accounts[4010].sru_code)
        self.assertEqual("7410", accounts[8310].sru_code)
        self.assertEqual(["ambiguous-sru"], [i.category for i in issues])

    def test_streamed_legacy_consensus_and_output_verification_preserve_metadata(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            first = {4535: generator.Account(4535, "Tjänster", "TFEU", "7511", "R5")}
            generator.write_xlsx(root / "first.xlsx", "Test", first.values())
            generator.verify_xlsx(root / "first.xlsx", first)
            consensus, conflicts = generator.read_old_vat_codes(root, [])
            self.assertEqual({4535: "TFEU"}, consensus)
            self.assertFalse(conflicts)
            other = {4535: generator.Account(4535, "Tjänster", "TFFU")}
            generator.write_xlsx(root / "other.xlsx", "Other", other.values())
            consensus, conflicts = generator.read_old_vat_codes(root, [])
            self.assertFalse(consensus)
            self.assertEqual({4535: ["TFEU", "TFFU"]}, conflicts)


if __name__ == "__main__":
    unittest.main()
