import json
import os
import unittest
from unittest.mock import patch

from release import release_notes, supersede, validate_supersession


@patch.dict(os.environ, GITHUB_SERVER_URL="https://github.com", GITHUB_REPOSITORY="example/ledger")
class ReleaseNotesTest(unittest.TestCase):
    def test_supersession_requires_previous_version_and_reason(self):
        for previous, reason in [(None, "Startup crash"), ("v1.0.0", "  ")]:
            with self.assertRaises(SystemExit):
                validate_supersession({"supersede": {"tag": previous, "reason": reason}}, previous)

    @patch("release.subprocess.run")
    @patch("release.subprocess.check_output")
    @patch("release.git")
    def test_warning_only_after_publication_and_only_once(self, git, get, update):
        git.return_value = '{"version":"1.0.1"}'
        supersede("v1.0.1")
        get.assert_not_called()
        settings = json.dumps({"version": "1.0.1", "supersede": {
            "tag": "v1.0.0", "reason": "Startup crash.\nInstall the update.",
        }})
        git.side_effect = [settings, "v1.0.0"] * 3
        stable = {"draft": False, "prerelease": False, "published_at": "2026-12-15"}
        get.return_value = json.dumps(dict(stable, draft=True))
        with self.assertRaises(SystemExit):
            supersede("v1.0.1")
        update.assert_not_called()

        old = dict(stable, id=42, name="SmartLedger v1.0.0", body="Original notes")
        get.side_effect = [json.dumps(stable), json.dumps(old)]
        supersede("v1.0.1")
        self.assertIn("repos/example/ledger/releases/42", update.call_args.args[0])
        edit = json.loads(update.call_args.kwargs["input"])
        self.assertEqual(edit["name"], "SmartLedger v1.0.0 [SUPERSEDED]")
        self.assertIn("[v1.0.1](https://github.com/example/ledger/releases/tag/v1.0.1)", edit["body"])
        self.assertTrue(edit["body"].endswith("> Startup crash.\n> Install the update.\n\nOriginal notes"))
        self.assertEqual(edit["make_latest"], "false")
        get.side_effect = [json.dumps(stable), json.dumps({**old, **edit})]
        supersede("v1.0.1")
        update.assert_called_once()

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
