---
description: Bump the version, commit it and create the annotated release tag
argument-hint: "[major|minor|patch] (optional override)"
---

Create a new MIND release. It always runs every test before anything is bumped, committed or tagged.

**Language: always English.** Commit messages (the version bump included), the annotated tag message and the title and body of the GitHub Release are written in English, whatever language we are talking in and even though the app and its README are in pt-BR.

1. Run `git status --short`. If there are uncommitted changes, stop and tell me; do not commit them on your own.
2. Run the whole verification first, and stop at the first failure (show the output and do not bump, commit or tag anything): `make check` (file headers, formatting, detekt, tests, coverage and the builds). A release is never created without it passing on the exact commit that will be tagged.
3. Find the last tag (`git tag --sort=-v:refname | head -1`) and list the commits since it (`git log <tag>..HEAD --oneline`). If there are no new commits, stop. If `mind.version` in `gradle.properties` is already higher than the last tag, that is the version to release (no bump commit).
4. Otherwise decide the bump from the most significant commit: a breaking change (`!`) -> major, `feat:` -> minor, `fix:`/`chore:`-only -> patch. If `$ARGUMENTS` is given, use it instead. If the choice is ambiguous (e.g. a `feat`/`fix` that is only internal tooling), ask me instead of bumping mechanically.
5. Set `mind.version=X.Y.Z` in `gradle.properties` and commit it alone with the message `chore: bump version to X.Y.Z`.
6. Create the annotated tag `vX.Y.Z` with a short, human-readable title in English summarizing the release (not the raw commit message), e.g. `git tag -a v1.0.1 -m "Fix the study queue after midnight"`. Any body is in English too: the `Release` workflow copies the tag message, title and body, into the notes of the GitHub Release.
7. The `Co-Authored-By:` trailer is allowed on the commit; never add a session link (`Claude-Session:` or similar) to the commit or the tag.
8. Do not push on your own. Report the new version, the commit and the tag message, and offer to push `main` and the tag. Pushing the tag starts the `Release` workflow, which builds `mind_amd64.deb` and `MIND-Setup.msi` and attaches them to the GitHub Release (creating it when missing); that is what makes the `curl` command in the README install the new version.
