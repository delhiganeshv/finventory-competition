"""Exercise the CLI against isolated temporary knowledge files."""

from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "context.py"


def section(identifier, title, body, keywords="", dependencies=""):
    metadata = f"Keywords: {keywords}\n"
    if dependencies:
        metadata += f"Dependencies: {dependencies}\n"
    return f"<!-- SECTION: {identifier} -->\n# {title}\n\n{metadata}\n{body}\n<!-- END_SECTION: {identifier} -->\n"


class ContextTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.scripts = self.root / "scripts"
        self.knowledge = self.root / "knowledge"
        self.scripts.mkdir()
        self.knowledge.mkdir()
        self.cli = self.scripts / "context.py"
        shutil.copyfile(SCRIPT, self.cli)

    def write(self, path, content):
        destination = self.knowledge / path
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_text(content, encoding="utf-8")

    def run_cli(self, *args):
        return subprocess.run(
            [sys.executable, "-B", str(self.cli), *args],
            cwd=self.scripts,  # Prove working directory independence.
            capture_output=True, text=True, encoding="utf-8", timeout=10,
        )

    def fixture(self):
        self.write("BUSINESS.md", section("CORE.FINANCE", "Financial rules", "Money ₹ and Decimal.", "precision"))
        self.write("features/transactions.md", section("FEATURE.TRANSACTIONS.LOGIC", "Transaction posting", "Only posted effects.", "ledger", "CORE.FINANCE"))
        self.write("features/budgets.md", section("FEATURE.BUDGETS.LOGIC", "Spending limits", "Budget body-only secret.", "utilization, budget", "FEATURE.TRANSACTIONS.LOGIC, CORE.FINANCE"))
        self.write("DESIGN.md", section("DESIGN.THEME", "Theme", "Light and dark.", "accent"))

    def identifiers(self, output):
        return re.findall(r"^\[([^]]+)\] ", output, flags=re.M)

    def test_list_recursively_without_content(self):
        self.fixture()
        result = self.run_cli("list")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("FEATURE.BUDGETS.LOGIC\tSpending limits\tknowledge/features/budgets.md", result.stdout)
        self.assertEqual(len(result.stdout.splitlines()), 4)
        self.assertNotIn("body-only secret", result.stdout)

    def test_search_matches_identifier_title_and_keywords_only(self):
        self.fixture()
        for query, expected in [("budgET", "FEATURE.BUDGETS.LOGIC"), ("Spending Limits", "FEATURE.BUDGETS.LOGIC"), ("PRECISION", "CORE.FINANCE")]:
            with self.subTest(query=query):
                result = self.run_cli("search", query)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(result.stdout.split("\t")[0], expected)
                self.assertEqual(len(result.stdout.splitlines()), 1)
        self.assertEqual(self.run_cli("search", "body-only secret").stdout, "")

    def test_single_get_only_requested_section(self):
        self.fixture()
        result = self.run_cli("get", "FEATURE.BUDGETS.LOGIC")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.identifiers(result.stdout), ["FEATURE.BUDGETS.LOGIC"])
        self.assertIn("knowledge/features/budgets.md:1", result.stdout)
        self.assertIn("Budget body-only secret.", result.stdout)
        self.assertNotIn("Only posted effects.", result.stdout)

    def test_multiple_get_in_order_deduplicates_and_preserves_unicode(self):
        self.fixture()
        result = self.run_cli("get", "DESIGN.THEME", "CORE.FINANCE", "DESIGN.THEME")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.identifiers(result.stdout), ["DESIGN.THEME", "CORE.FINANCE"])
        self.assertIn("Money ₹ and Decimal.", result.stdout)

    def test_recursive_dependencies_in_declared_order_once(self):
        self.fixture()
        result = self.run_cli("get", "FEATURE.BUDGETS.LOGIC", "CORE.FINANCE", "--deps")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.identifiers(result.stdout), ["FEATURE.BUDGETS.LOGIC", "FEATURE.TRANSACTIONS.LOGIC", "CORE.FINANCE"])
        self.assertNotIn("Light and dark.", result.stdout)
        self.assertEqual(result.stdout, self.run_cli("get", "FEATURE.BUDGETS.LOGIC", "CORE.FINANCE", "--deps").stdout)
        self.assertEqual(self.run_cli("validate").returncode, 0)

    def test_cycle_retrieval_is_safe_and_validation_reports_cycle(self):
        self.write("cycle.md", section("TEST.A", "A", "First", dependencies="TEST.B") + section("TEST.B", "B", "Second", dependencies="TEST.A"))
        result = self.run_cli("get", "TEST.A", "--deps")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.identifiers(result.stdout), ["TEST.A", "TEST.B"])
        result = self.run_cli("validate")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("circular dependency TEST.A -> TEST.B -> TEST.A", result.stderr)

    def test_unknown_identifier_is_explicit_and_no_partial_output(self):
        self.fixture()
        result = self.run_cli("get", "CORE.FINANCE", "UNKNOWN.SECTION")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("unknown section identifier: UNKNOWN.SECTION", result.stderr)
        self.assertEqual(result.stdout, "")

    def test_unresolved_dependency_reports_source_and_is_opt_in(self):
        self.write("missing.md", section("TEST.A", "A", "Content", dependencies="MISSING.ID"))
        self.assertEqual(self.run_cli("get", "TEST.A").returncode, 0)
        for args in [("get", "TEST.A", "--deps"), ("validate",)]:
            with self.subTest(args=args):
                result = self.run_cli(*args)
                self.assertNotEqual(result.returncode, 0)
                self.assertIn("unresolved dependency MISSING.ID", result.stderr)
                self.assertRegex(result.stderr, r"knowledge/missing.md:\d+")

    def test_marker_validation(self):
        fixtures = {
            "orphan.md": ("# Heading\n<!-- END_SECTION: TEST.ORPHAN -->\n", "has no opening marker"),
            "unclosed.md": ("<!-- SECTION: TEST.OPEN -->\n# Unclosed\n", "missing its closing marker"),
            "mismatch.md": ("<!-- SECTION: TEST.A -->\n# A\n<!-- END_SECTION: TEST.B -->\n", "mismatched closing marker"),
            "nested.md": ("<!-- SECTION: TEST.OUTER -->\n# Outer\n" + section("TEST.INNER", "Inner", "Nested") + "<!-- END_SECTION: TEST.OUTER -->\n", "nested section"),
            "malformed.md": ("<!-- SECTION TEST.INVALID -->\n# Malformed\n", "malformed section marker"),
            "unmarked.md": ("# Unmarked\nPlain content\n", "content outside a section"),
        }
        for path, (content, expected) in fixtures.items():
            with self.subTest(path=path):
                self.write(path, content)
                result = self.run_cli("validate")
                self.assertNotEqual(result.returncode, 0)
                self.assertRegex(result.stderr, rf"knowledge/{re.escape(path)}:\d+: [^\n]*{re.escape(expected)}")

    def test_duplicate_section_across_files(self):
        self.write("a.md", section("DUPLICATE.ID", "First", "A"))
        self.write("nested/b.md", section("DUPLICATE.ID", "Second", "B"))
        result = self.run_cli("validate")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("duplicate section DUPLICATE.ID", result.stderr)
        self.assertIn("knowledge/a.md:1", result.stderr)
        self.assertIn("knowledge/nested/b.md:1", result.stderr)

    def test_missing_knowledge_directory_and_help(self):
        self.knowledge.rmdir()
        result = self.run_cli("list")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("knowledge directory is missing", result.stderr)
        result = self.run_cli("--help")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Examples", result.stdout)


if __name__ == "__main__":
    unittest.main()
