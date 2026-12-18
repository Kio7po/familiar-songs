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
| `clienttests` | PR opened, reopened or pushed to; pushes to `main` | Runs the client tests of each loader (`tools/clienttest.sh fabric` and `neoforge`) in two parallel jobs, in a virtual display with software rendering. Uploads the report, the screenshots and the game log as an artifact. |
| `tag-release` | PR merged | Creates the annotated tag `v<mod_version>` on the merge commit, message `v<mod_version> - <PR title>`, tagger `github-actions[bot]`. Fails if the tag already exists. |

- A cold `gametests` run takes about 2.5 min per loader (measured on the first run, v0.4.0), mostly Minecraft download and Loom / NeoForm setup. The tests themselves take about 12 s.
- The checks are not required status checks: a failing check does not block a merge. Making them required is a repository setting (rules for `main`), not part of the workflows.
- `[skip ci]` is not used. A PR whose head commit carries it starts none of its `pull_request` workflows, including `tag-release` when it is merged (v0.6.0 was merged that way and its tag was created by hand).
- Actions from their tool's own publisher or that are widely used are referenced by major version (currently all of them: `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`). Any other action is pinned to a full commit SHA.

### Decisions and rejected options
- **Gradle cache through the run on `main`.** `setup-gradle` only writes its cache from the default branch, and a PR's caches are only visible to that PR. Running `gametests` on pushes to `main` (once per release) fills a cache that every PR can read. Rejected: letting PR runs write the cache (`cache-read-only: false`), since each new PR would still start cold, and the approach above is the one the `setup-gradle` docs are designed around.
- **No path filters.** GitHub's `paths-ignore` compares the whole PR (three-dot diff), and every release PR changes `gradle.properties`, so it would never skip. `dorny/paths-filter` can compare against the previous push instead, but a skipped job reports "Success": a failing code push followed by a docs-only push would show the PR as green. Docs-only commits run the checks like any other commit.
- **Tags pushed with `GITHUB_TOKEN` do not start other workflows.** A future "build and publish a release on tag" step must go in `tag-release` itself, or use another token.
- **Script safety.** The PR title is passed to the tag script through an environment variable, never inlined in the script, so it cannot run as shell code.

## Running the tests locally
```bash
./gradlew :fabric:runGametest
./gradlew :neoforge:runGameTestServer
```
- Test worlds live in `fabric/build/gametest` and `neoforge/build/gametest` and are reused between runs.
- How the tests are written and their pitfalls: see "Testing notes" in [IMPLEMENTATION_NOTES.md](IMPLEMENTATION_NOTES.md).

```bash
tools/clienttest.sh fabric
tools/clienttest.sh neoforge
```
- Client tests need `xvfb-run` (or a real display: `./gradlew :<loader>:runClientTest`). Their game directory is `<loader>/build/clienttest`; each run deletes and recreates its world. The report is `clienttest-report.txt` there, screenshots are in its `screenshots` folder. Nothing of it is committed.

## Client tests
Tests that need a real client (screens, clicks, rendering), which game tests cannot cover.
- The harness (`common/src/clienttest/.../clienttest/harness`) knows nothing of the mod, so it can be moved out later. The mod's tests are in `clienttest`, and each loader has a small test mod (`familiarsongs_clienttest`) that runs them on every client tick when `-Dfamiliarsongs.clienttest=true` is set (the `runClientTest` tasks set it).
- A test is a named list of steps, run on consecutive ticks: `run` (an action or a check), `waitTicks`, `waitUntil`. A step that throws fails the test, and the next test runs. Each test has 1200 ticks.
- Tests use the mod as a player's client would: public entry points (e.g. `OcarinaClient.onOpenBook`) and the screen's widgets (including those inside lists), found by their text or type and clicked at their centre. Assertions check state (the page, the open screen, the widgets shown), not pixels; screenshots are for a person to look at.
- Input: keys go to the open screen (`pressKey`), key mappings are clicked or held in the game (`click`, `hold`), and `onServer` sets up state on the integrated server (e.g. items in hand). The real keyboard state (GLFW) is not changed, so code that reads it directly cannot be tested.
- Screenshots are taken at the end of a tick; with slow (software) rendering the frame may lag a tick or two behind, and a run that fails can end before a screenshot being saved is written. Nothing asserts on them.
- Tests find widgets by their text in English: a fresh client starts in `en_us`. Assumed, since it holds for these tests; a mod or test that needs another language would have to set it.
- A test should fail when the feature breaks: check it once with the bug put back. The first book tests missed a wrong page split (the clicked links still landed on the right pages) until the number of links shown on each index page was checked.
