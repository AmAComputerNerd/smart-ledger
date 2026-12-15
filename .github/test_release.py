import os
import unittest
from unittest.mock import patch

from release import release_notes


@patch.dict(os.environ, GITHUB_SERVER_URL="https://github.com", GITHUB_REPOSITORY="example/ledger")
class ReleaseNotesTest(unittest.TestCase):
    def test_grouped_notes_keep_references_and_legacy_subjects(self):
        changes = """aaa1111 Initial project
bbb2222 fix(ui): Correct totals (#3)
ccc3333 feat: Add groups (#4)
ddd4444 perf: Speed up search
eee5555 ci: Update build tools"""
        notes = release_notes(changes, "v1.0.0", "v1.1.0", {
            "introduction": "Now with groups!", "include_maintenance": True,
        })
        self.assertTrue(notes.startswith("Now with groups!\n\n## Features\n\n- Add groups (#4)"))
        self.assertIn("## Bug fixes\n\n- ui: Correct totals (#3) (bbb2222)", notes)
        self.assertIn("## Improvements\n\n- Speed up search", notes)
        self.assertIn("## Maintenance\n\n- Update build tools", notes)
        self.assertIn("## Other changes\n\n- Initial project", notes)
        self.assertIn("https://github.com/example/ledger/compare/v1.0.0...v1.1.0", notes)

    def test_hiding_maintenance_keeps_breaking_changes_and_initial_history_link(self):
        notes = release_notes("aaa1111 docs: Update README\nbbb2222 build!: Require Android 10",
                              None, "v1.0.0", {"introduction": "", "include_maintenance": False})
        self.assertNotIn("README", notes)
        self.assertNotIn("Maintenance", notes)
        self.assertIn("## Breaking changes\n\n- Require Android 10", notes)
        self.assertIn("https://github.com/example/ledger/commits/v1.0.0", notes)
