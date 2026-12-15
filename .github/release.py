"""Prepare a version PR or validate its squash commit before publishing."""

import json
import os
from pathlib import Path
import re
import subprocess
import sys


PROPERTIES = Path("gradle.properties")
SETTINGS = Path(".github/release.json")
VERSION_TAG = re.compile(r"v\d+\.\d+\.\d+")
CATEGORIES = {
    "Features": {"feat"},
    "Bug fixes": {"fix", "revert"},
    "Improvements": {"perf", "refactor", "style"},
    "Maintenance": {"build", "chore", "ci", "docs", "test"},
}


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def previous_tag(base):
    tags = git("tag", "--merged", base, "--sort=-version:refname").splitlines()
    return next((t for t in tags if VERSION_TAG.fullmatch(t)), None)


def validate_supersession(settings, previous):
    if "supersede" not in settings:
        return
    if not previous or settings["supersede"]["tag"] != previous:
        raise SystemExit("Only the previous release can be superseded. The initial release has no predecessor.")
    if not settings["supersede"]["reason"].strip():
        raise SystemExit("Enter a public reason for superseding the previous release.")


def warning(tag, reason):
    url = f"{os.environ['GITHUB_SERVER_URL']}/{os.environ['GITHUB_REPOSITORY']}/releases/tag/{tag}"
    quoted = "\n".join(f"> {line}" for line in reason.strip().splitlines())
    return f"> [!WARNING]\n> **This release has been superseded by [{tag}]({url}).**\n>\n{quoted}"


def supersede(tag):
    if not VERSION_TAG.fullmatch(tag):
        raise SystemExit("Expected a stable version tag.")
    settings = json.loads(git("show", f"refs/tags/{tag}:{SETTINGS}"))
    if "supersede" not in settings:
        return
    if tag != f"v{settings['version']}":
        raise SystemExit("The published tag does not match the release settings.")
    previous = previous_tag(f"refs/tags/{tag}^")
    validate_supersession(settings, previous)
    api = f"repos/{os.environ['GITHUB_REPOSITORY']}/releases"

    def published(version):
        release = json.loads(subprocess.check_output(["gh", "api", f"{api}/tags/{version}"]))
        if release["draft"] or release["prerelease"] or not release["published_at"]:
            raise SystemExit(f"{version} is not a published stable release.")
        return release

    published(tag)
    old = published(previous)
    name = old["name"] or previous
    body = old["body"] or ""
    notice = warning(tag, settings["supersede"]["reason"])
    if body.replace("\r\n", "\n").startswith(notice):
        return
    if not name.endswith(" [SUPERSEDED]"):
        name += " [SUPERSEDED]"
    update = {"name": name, "body": f"{notice}\n\n{body}", "make_latest": "false"}
    subprocess.run(["gh", "api", "--method", "PATCH", f"{api}/{old['id']}", "--input", "-", "--silent"],
                   input=json.dumps(update), text=True, check=True)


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
    if mode == "supersede":
        supersede(selection)
        return
    # Only the release PR itself is excluded from the published change list.
    base = "HEAD" if mode == "prepare" else "HEAD^"
    previous = previous_tag(base)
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
        if os.environ.get("SUPERSEDE_PREVIOUS") == "true":
            settings["supersede"] = {"tag": previous, "reason": os.environ.get("SUPERSEDE_REASON", "").strip()}
            validate_supersession(settings, previous)
        SETTINGS.write_text(json.dumps(settings, indent=2, ensure_ascii=False) + "\n")
        updated = properties.replace(f"smartLedgerVersionName={current}", f"smartLedgerVersionName={version}")
        updated = updated.replace(f"smartLedgerVersionCode={code}", f"smartLedgerVersionCode={code + 1}")
        PROPERTIES.write_text(updated + "\n")
    elif mode == "publish":
        version, new_code = read_version(PROPERTIES.read_text())
        if selection != f"release/v{version}" or version not in options.values() or new_code != code + 1:
            raise SystemExit("The merged release branch, version name or version code is incorrect.")
        settings = json.loads(SETTINGS.read_text())
        validate_supersession(settings, previous)
        if settings["version"] != version or settings["publication"] not in ("draft", "publish"):
            raise SystemExit("Release settings do not match the merged version or publication mode.")
        if not isinstance(settings["include_maintenance"], bool):
            raise SystemExit("include_maintenance must be a boolean.")
    else:
        raise SystemExit("Expected prepare or publish")

    tag = f"v{version}"
    body = release_notes(changes, previous, tag, settings)
    if mode == "prepare":
        if "supersede" in settings:
            notice = warning(tag, settings["supersede"]["reason"])
            body = f"**Warning to add to {previous} after publication:**\n\n{notice}\n\n---\n\n{body}"
        body = f"**Publication mode:** {settings['publication']}\n\n---\n\n{body}"
    notes = Path(os.environ["RUNNER_TEMP"]) / "notes.md"
    notes.write_text(body)
    print(tag)


if __name__ == "__main__":
    main(*sys.argv[1:])
