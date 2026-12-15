"""Prepare a version PR or validate its squash commit before publishing."""

import json
import os
from pathlib import Path
import re
import subprocess
import sys


PROPERTIES = Path("gradle.properties")
SETTINGS = Path(".github/release.json")
CATEGORIES = {
    "Features": {"feat"},
    "Bug fixes": {"fix", "revert"},
    "Improvements": {"perf", "refactor", "style"},
    "Maintenance": {"build", "chore", "ci", "docs", "test"},
}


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


def release_notes(changes, previous, tag, settings):
    sections = {name: [] for name in ["Breaking changes", *CATEGORIES, "Other changes"]}
    for line in changes.splitlines():
        sha, _, subject = line.partition(" ")
        match = re.fullmatch(r"([a-z]+)(\([^)]+\))?(!)?: (.+)", subject)
        section = "Other changes"
        if match:
            kind, scope, breaking, description = match.groups()
            if breaking:
                section = "Breaking changes"
            else:
                section = next((name for name, types in CATEGORIES.items() if kind in types), section)
            if section != "Other changes":
                subject = f"{scope[1:-1]}: {description}" if scope else description
        sections[section].append(f"- {subject or 'Untitled commit'} ({sha})")

    parts = [settings["introduction"].strip()]
    for name, items in sections.items():
        if name == "Maintenance" and not settings["include_maintenance"]:
            continue
        if items:
            parts.append(f"## {name}\n\n" + "\n".join(items))
    repo = f"{os.environ['GITHUB_SERVER_URL']}/{os.environ['GITHUB_REPOSITORY']}"
    path = f"compare/{previous}...{tag}" if previous else f"commits/{tag}"
    parts.append(f"[Full changelog]({repo}/{path})")
    return "\n\n".join(filter(None, parts)) + "\n"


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
    revision = f"{previous}..{base}" if previous else base
    changes = git("log", "--reverse", "--no-merges", "--format=%h %s", revision)
    if not changes:
        raise SystemExit("No new commits to release.")
    if mode == "prepare":
        if selection not in options:
            raise SystemExit("Choose one of: " + ", ".join(options))
        version = options[selection]
        settings = {
            "version": version,
            "publication": os.environ["PUBLICATION"],
            "introduction": os.environ.get("INTRODUCTION", ""),
            "include_maintenance": os.environ["INCLUDE_MAINTENANCE"] == "true",
        }
        SETTINGS.write_text(json.dumps(settings, indent=2, ensure_ascii=False) + "\n")
        updated = properties.replace(f"smartLedgerVersionName={current}", f"smartLedgerVersionName={version}")
        updated = updated.replace(f"smartLedgerVersionCode={code}", f"smartLedgerVersionCode={code + 1}")
        PROPERTIES.write_text(updated + "\n")
    elif mode == "publish":
        version, new_code = read_version(PROPERTIES.read_text())
        if selection != f"release/v{version}" or version not in options.values() or new_code != code + 1:
            raise SystemExit("The merged release branch, version name or version code is incorrect.")
        settings = json.loads(SETTINGS.read_text())
        if settings["version"] != version or settings["publication"] not in ("draft", "publish"):
            raise SystemExit("Release settings do not match the merged version or publication mode.")
        if not isinstance(settings["include_maintenance"], bool):
            raise SystemExit("include_maintenance must be a boolean.")
    else:
        raise SystemExit("Expected prepare or publish")

    tag = f"v{version}"
    body = release_notes(changes, previous, tag, settings)
    if mode == "prepare":
        body = f"**Publication mode:** {settings['publication']}\n\n---\n\n{body}"
    notes = Path(os.environ["RUNNER_TEMP"]) / "notes.md"
    notes.write_text(body)
    print(tag)


if __name__ == "__main__":
    main(*sys.argv[1:])
