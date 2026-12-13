# Development

How the project is developed and released: branches, versions, CI and tests.
Decisions taken by Claude without explicit instructions are marked as such until the user approves them.

## Branches and releases
- Work happens on `develop`. Each finished increment goes to `main` through a PR from `develop`, merged with a merge commit.
- Every PR from `develop` into `main` bumps `mod_version` in `gradle.properties`. There are no exceptions; one can be added when a real case appears.
- The PR title becomes the tag message, so it should describe the release (e.g. "Summon minigame and placeholder ocarina (v0.4.0)").
- Merging creates the annotated tag `v<mod_version>` on the merge commit automatically (see `tag-release` below). Tags up to v0.3.0 were created by hand.

## CI (GitHub Actions)
All workflows are in `.github/workflows/`. They only act on PRs from `develop` (same repository) into `main`.

| Workflow | Runs on | What it does |
|---|---|---|
| `version-bump` | PR opened, reopened or pushed to | Fails if `mod_version` is not higher than `main`'s (compared with `sort -V`), or if the tag `v<mod_version>` already exists. |
| `gametests` | PR opened, reopened or pushed to; pushes to `main` | Runs `:fabric:runGametest` and `:neoforge:runGameTestServer` in two parallel jobs (Java 21, Temurin). Both loaders exit with an error code when a test fails. |
| `tag-release` | PR merged | Creates the annotated tag `v<mod_version>` on the merge commit, message `v<mod_version> - <PR title>`, tagger `github-actions[bot]`. Fails if the tag already exists. |

- A cold `gametests` run takes about 2.5 min per loader (measured on the first run, v0.4.0), mostly Minecraft download and Loom / NeoForm setup. The tests themselves take about 12 s.
- The checks are not required status checks: a failing check does not block a merge. Making them required is a repository setting (rules for `main`), not part of the workflows.
- A commit whose message contains `[skip ci]` starts no workflow. It is used only inside an already opened PR, for commits that do not need the checks (for example, docs changes). GitHub reads it from the PR's head commit: a PR opened while its head commit carries `[skip ci]` starts no checks, and while the head commit carries it the PR shows no checks, even if earlier commits ran them. With required checks, a skipped head commit leaves them "Pending" and blocks the merge until a commit without it is pushed ([GitHub docs: skipping workflow runs](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/skip-workflow-runs)).
- Actions from their tool's own publisher or that are widely used are referenced by major version (currently all of them: `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`). Any other action is pinned to a full commit SHA.

### Decisions and rejected options
- **Gradle cache through the run on `main`.** `setup-gradle` only writes its cache from the default branch, and a PR's caches are only visible to that PR. Running `gametests` on pushes to `main` (once per release) fills a cache that every PR can read. Rejected: letting PR runs write the cache (`cache-read-only: false`), since each new PR would still start cold, and the approach above is the one the `setup-gradle` docs are designed around.
- **No path filters.** GitHub's `paths-ignore` compares the whole PR (three-dot diff), and every release PR changes `gradle.properties`, so it would never skip. `dorny/paths-filter` can compare against the previous push instead, but a skipped job reports "Success": a failing code push followed by a docs-only push would show the PR as green. Docs-only commits run the checks like any other commit, except inside an already opened PR (see `[skip ci]` above).
- **Tags pushed with `GITHUB_TOKEN` do not start other workflows.** A future "build and publish a release on tag" step must go in `tag-release` itself, or use another token.
- **Script safety.** The PR title is passed to the tag script through an environment variable, never inlined in the script, so it cannot run as shell code.

## Running the tests locally
```bash
./gradlew :fabric:runGametest
./gradlew :neoforge:runGameTestServer
```
- Test worlds live in `fabric/build/gametest` and `neoforge/build/gametest` and are reused between runs.
- How the tests are written and their pitfalls: see "Testing notes" in [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md).
