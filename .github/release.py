"""Prepare a version PR or validate its squash commit before publishing."""

import os
from pathlib import Path
import re
import subprocess
import sys


PROPERTIES = Path("gradle.properties")


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def read_version(text):
    name = re.search(r"^smartLedgerVersionName=(\d+\.\d+\.\d+)$", text, re.M)
    code = re.search(r"^smartLedgerVersionCode=(\d+)$", text, re.M)
    if not name or not code:
        raise SystemExit("Expected smartLedgerVersionName and smartLedgerVersionCode in gradle.properties")
    return name[1], int(code[1])


def versions(current, previous_tag):
    if not previous_tag:
        return {"initial": current}
    if previous_tag != f"v{current}":
        raise SystemExit(f"Version {current} does not match {previous_tag}. Finish the previous release first.")
    major, minor, patch = map(int, current.split("."))
    return {
        "patch": f"{major}.{minor}.{patch + 1}",
        "minor": f"{major}.{minor + 1}.0",
        "major": f"{major + 1}.0.0",
    }


def main(mode, selection):
    # Only the release PR itself is excluded from the published change list.
    base = "HEAD" if mode == "prepare" else "HEAD^"
    tags = git("tag", "--merged", base, "--sort=-version:refname").splitlines()
    previous = next((t for t in tags if re.fullmatch(r"v\d+\.\d+\.\d+", t)), None)
    properties = git("show", f"{base}:{PROPERTIES}")
    current, code = read_version(properties)
    if not previous and code != 1:
        raise SystemExit("The initial version PR already merged. Publish it before preparing another release.")
    options = versions(current, previous)
    if mode == "prepare":
        if selection not in options:
            raise SystemExit("Choose one of: " + ", ".join(options))
        version = options[selection]
        updated = properties.replace(f"smartLedgerVersionName={current}", f"smartLedgerVersionName={version}")
        updated = updated.replace(f"smartLedgerVersionCode={code}", f"smartLedgerVersionCode={code + 1}")
        PROPERTIES.write_text(updated + "\n")
    elif mode == "publish":
        version, new_code = read_version(PROPERTIES.read_text())
        if selection != f"release/v{version}" or version not in options.values() or new_code != code + 1:
            raise SystemExit("The merged release branch, version name or version code is incorrect.")
    else:
        raise SystemExit("Expected prepare or publish")

    revision = f"{previous}..{base}" if previous else base
    changes = git("log", "--reverse", "--no-merges", "--format=- %s (%h)", revision)
    if not changes:
        raise SystemExit("No new commits to release.")
    heading = f"Changes since {previous}" if previous else "Initial release"
    notes = Path(os.environ["RUNNER_TEMP"]) / "notes.md"
    notes.write_text(f"## {heading}\n\n{changes}\n")
    print(f"v{version}")


if __name__ == "__main__":
    main(*sys.argv[1:])
