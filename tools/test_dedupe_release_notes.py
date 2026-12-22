"""Run with: python3 -m unittest discover tools"""

import os
import subprocess
import tempfile
import unittest

from dedupe_release_notes import dedupe


class DedupeTest(unittest.TestCase):
    def setUp(self):
        self.repo = tempfile.TemporaryDirectory()
        self.addCleanup(self.repo.cleanup)
        start = os.getcwd()
        self.addCleanup(os.chdir, start)
        os.chdir(self.repo.name)
        self.git("init", "-q", "-b", "main")
        self.commit("chore: start")

    def git(self, *args):
        identity = ["-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false"]
        return subprocess.run(["git", *identity, *args], check=True, capture_output=True, text=True).stdout.strip()

    def commit(self, message):
        self.git("commit", "-q", "--allow-empty", "-m", message)
        return self.git("rev-parse", "HEAD")

    def merge_pr(self, title, *messages):
        """Merges a branch with one commit per message; returns the merge and the commits."""
        self.git("switch", "-q", "-c", "pr")
        commits = [self.commit(m) for m in messages]
        self.git("switch", "-q", "main")
        self.git("merge", "-q", "--no-ff", "-m", title, "pr")
        self.git("branch", "-q", "-D", "pr")
        return self.git("rev-parse", "HEAD"), commits

    @staticmethod
    def line(text, sha):
        return f"* {text} ([{sha[:7]}](https://github.com/o/r/commit/{sha}))\n"

    def test_drops_a_merge_whose_own_commit_is_listed(self):
        merge, [commit] = self.merge_pr("fix: a (#1)", "fix: a")
        head, kept = "## [0.2.0](x)\n\n### Bug Fixes\n\n", self.line("a", commit)
        self.assertEqual(dedupe(head + self.line("a ([#1](x))", merge) + kept), head + kept)

    def test_drops_a_merge_that_is_worded_differently(self):
        merge, [one, two] = self.merge_pr("fix: both things (#1)", "fix: one", "fix: two")
        head, kept = "### Bug Fixes\n\n", self.line("one", one) + self.line("two", two)
        self.assertEqual(dedupe(head + kept + self.line("both things", merge)), head + kept)

    def test_keeps_a_merge_that_is_the_only_entry_for_its_change(self):
        merge, _ = self.merge_pr("feat: a (#1)", "wip")
        direct = self.commit("feat: b")
        notes = "### Features\n\n" + self.line("a", merge) + self.line("b", direct)
        self.assertEqual(dedupe(notes), notes)

    def test_keeps_a_merge_listed_under_another_heading_than_its_commits(self):
        merge, [commit] = self.merge_pr("feat: a (#1)", "fix: part of a")
        notes = "### Features\n\n" + self.line("a", merge) + "\n### Bug Fixes\n\n" + self.line("part of a", commit)
        self.assertEqual(dedupe(notes), notes)

    def test_keeps_two_commits_with_the_same_wording(self):
        notes = "### Bug Fixes\n\n" + "".join(self.line("a", self.commit("fix: a")) for _ in range(2))
        self.assertEqual(dedupe(notes), notes)

    def test_leaves_earlier_releases_alone(self):
        merge, [commit] = self.merge_pr("fix: a (#1)", "fix: a")
        old = "## [0.1.0](x)\n\n### Bug Fixes\n\n" + self.line("a", merge) + self.line("a", commit)
        notes = "# Changelog\n\n## [0.2.0](x)\n\n### Features\n\n* b\n\n" + old
        self.assertEqual(dedupe(notes), notes)


if __name__ == "__main__":
    unittest.main()
