"""Regression checks for keeping the assistant entry point small and curated."""
import json
import unittest
from pathlib import Path
from sync_legacy_claude import MAX_GUIDE_BYTES, FORBIDDEN_CLAIMS, validate_guide, with_full_text_size

ROOT = Path(__file__).resolve().parents[1]


class AssistantGuideChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.curated = (ROOT / 'docs/claude.txt').read_bytes()
        cls.headings = json.loads((ROOT / 'assistant-guide-headings.json').read_text())['required_headings']

    def test_restored_guide_keeps_all_headings(self):
        validate_guide(self.curated, self.headings)

    def test_size_boundary(self):
        at_limit = self.curated + b' ' * (MAX_GUIDE_BYTES - len(self.curated))
        validate_guide(at_limit, self.headings)
        with self.assertRaisesRegex(ValueError, 'maximum'):
            validate_guide(at_limit + b' ', self.headings)

    def test_missing_or_renamed_heading_fails(self):
        heading = self.headings[1].encode('utf-8')
        for replacement in [b'', b'## Changed heading']:
            with self.subTest(replacement=replacement):
                with self.assertRaisesRegex(ValueError, 'headings'):
                    validate_guide(self.curated.replace(heading, replacement, 1), self.headings)

    def test_whole_site_text_cannot_replace_guide(self):
        with self.assertRaisesRegex(ValueError, 'headings'):
            validate_guide(b'Fluxtion documentation\n## Whole site\n', self.headings)

    def test_size_refresh_only_changes_pointer(self):
        updated = with_full_text_size(self.curated, b'x' * 580_123)
        before = self.curated.decode().splitlines()
        after = updated.decode().splitlines()
        self.assertEqual(len(before), len(after))
        differences = [(a, b) for a, b in zip(before, after) if a != b]
        self.assertEqual(len(differences), 1)
        self.assertTrue(differences[0][0].startswith('Full site text: '))
        self.assertTrue(differences[0][1].endswith('(580,123 bytes).'))
        validate_guide(updated, self.headings)

    def test_missing_or_duplicate_pointer_fails(self):
        pointer = next(line for line in self.curated.splitlines() if line.startswith(b'Full site text: '))
        for data in [self.curated.replace(pointer, b''), self.curated + pointer + b'\n']:
            with self.subTest(data_length=len(data)):
                with self.assertRaisesRegex(ValueError, 'exactly one'):
                    with_full_text_size(data, b'full text')

    def test_unsupported_claims_fail(self):
        for claim in FORBIDDEN_CLAIMS:
            with self.subTest(claim=claim):
                with self.assertRaisesRegex(ValueError, 'Unsupported claim'):
                    validate_guide(self.curated + ('\n' + claim).encode(), self.headings)

    def test_zero_size_fails(self):
        zero = with_full_text_size(self.curated, b'')
        with self.assertRaisesRegex(ValueError, 'positive byte count'):
            validate_guide(zero, self.headings)


if __name__ == '__main__':
    unittest.main(verbosity=2)
