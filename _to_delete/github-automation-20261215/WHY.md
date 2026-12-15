# Why these files are here

Moved, not deleted. Everything in `workflows/` was at `.github/workflows/` until this commit.

- What: the repository's GitHub automation files (builds and checks that GitHub ran by itself on pushes and pull requests).
- Why moved: the owner's standing rule is no GitHub automation unless he asks for it. They had run 654 times, last on Nov 28 2026. A push to `main` would have started the "Android Build" one again.
- Who decided: the owner. The move was put to him as a stated default on Dec 15 2026 at 12:21 AM ET ("the 27 old GitHub automation files move to the scrap folder on my branch"; the folder holds 28, the count given to him was one short); his answer at 12:23 AM ET was "All 12 but make sure the UI isnt shit", with no objection to the default.
- Source line before the move: `codex/share-save-a-copy-20261210` at b5a0d54.
- To bring one back: move the file back to `.github/workflows/`. Nothing in the app or the release scripts depends on them; signed builds are made on the owner's PC with `tools/build_signed_release.py`.
