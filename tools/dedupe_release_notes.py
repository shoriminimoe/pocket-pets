"""Remove merge commits from release notes that already list what they merged.

GitHub puts a pull request's title in its merge commit, so release-please lists
the change twice: once for the commit in the pull request and once for the
merge. It has no setting to skip merge commits, so release-please.yml runs this
on the release pull request afterwards.

Usage, inside a clone with full history:
    python3 tools/dedupe_release_notes.py CHANGELOG.md
"""

import re
import subprocess
import sys
from pathlib import Path

COMMIT_LINK = re.compile(r"/commit/([0-9a-f]{40})\)")


def merged_commits(sha: str) -> set[str]:
    """The commits that merging [sha] brought in; empty if it isn't a merge."""
    parents = _git("rev-list", "--parents", "-n1", sha)[1:]
    return set(_git("rev-list", f"^{parents[0]}", *parents[1:])) if len(parents) > 1 else set()


def dedupe(notes: str) -> str:
    """Drops each merge listed under the same heading as a commit it merged.

    Only looks at the newest release, the first in a changelog.
    """
    lines = notes.splitlines(keepends=True)
    releases = [i for i, line in enumerate(lines) if line.startswith("## ")]
    end = releases[1] if len(releases) > 1 else len(lines)

    entries = []  # (line number, heading, commit)
    heading = None
    for i, line in enumerate(lines[:end]):
        if line.startswith("### "):
            heading = line
        elif line.startswith("* ") and (link := COMMIT_LINK.search(line)):
            entries.append((i, heading, link[1]))

    listed: dict[str | None, set[str]] = {}
    for _, under, sha in entries:
        listed.setdefault(under, set()).add(sha)
    drop = {i for i, under, sha in entries if merged_commits(sha) & listed[under]}
    return "".join(line for i, line in enumerate(lines) if i not in drop)


def _git(*args: str) -> list[str]:
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout.split()


if __name__ == "__main__":
    path = Path(sys.argv[1])
    path.write_text(dedupe(path.read_text()))
