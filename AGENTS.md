# Rules for coding agents

These rules apply to every agent and person who changes this repository. Keep this file short. Details live in the linked documents.

## Canonical files

| File | Owns |
|---|---|
| [plan.md](plan.md) | Tasks, status, evidence, decision log. The only place status lives. |
| [domain.md](domain.md) | Domain types, invariants, lifecycle. The names code must use. |
| [docs/adr/](docs/adr/) | Architecture decisions. Change one only with a new or superseding ADR. |
| [docs/requirements.md](docs/requirements.md) | Requirement ids cited by tasks. |

If two documents disagree, the canonical file wins, and you fix the other one in the same change.

## Rules

1. **Read before changing.** Read this file, your task in [plan.md](plan.md), the parts of [domain.md](domain.md) the task names, the ADRs it references, and the existing code and tests in the affected modules. List the constraints you found before you write code.
2. **One task, small and vertical.** Work on exactly one task id. Prefer a narrow slice that works end to end over several half-built layers. Do not combine unrelated changes.
3. **No speculative work.** Build only what the task's scope says. No unused infrastructure, no "while I'm here" refactors. A new dependency needs the checklist in [docs/open-source.md](docs/open-source.md#dependency-rule).
4. **Completion needs evidence.** A task is `DONE` only when the project Definition of Done in [plan.md](plan.md#definition-of-done-project-wide) holds and the evidence field records the commit, the commands you ran, and their results.
5. **Keep the plan true.** Update status, evidence, the decision log, and the progress summary in [plan.md](plan.md). Record blockers and deviations. Never drop a requirement silently. Mark it `BLOCKED` or record the change in the decision log.
6. **Respect the architecture.** Keep the module rules in [docs/architecture.md](docs/architecture.md#rules). To break one, write an ADR first.
7. **Privacy is not negotiable.** Never weaken the global requirements in [plan.md](plan.md#global-non-negotiable-requirements). Never send screenshot content to any remote service, including AI APIs, during development or testing. Never add the `INTERNET` permission.
8. **Preserve other work.** Do not delete unrelated code, rewrite working modules, or revert changes you did not make.
9. **Report honestly.** If a test cannot run, say exactly why. Never write a passing result you did not see. Mark untested claims as untested.
10. **Prefer plain code.** Readable names from [domain.md](domain.md), explicit types, no abstraction without a second real use. Model states as sealed types, not booleans.
11. **Stop at the task boundary.** Finish the task, verify it, update the docs, report, and stop. Do not start the next task.

## Privacy rules that bite in code

- Log only through `SafeLog`, with enum events and numbers. Never log a `String` that could hold user content.
- Share and save functions take `ExportArtifact`, never a source bitmap or file.
- Redaction rects are stored in source space. Convert only through the functions in `core`.
- Session files are created and deleted only by the session store.
- Test fixtures are synthetic. Never commit a real screenshot, face, name, phone number, or email.

## Commands

The build needs JDK 21 and an Android SDK with platform `android-37.1`. Set `JAVA_HOME` and `ANDROID_HOME`, or put `sdk.dir` in `local.properties`, which git ignores.

```sh
./gradlew assembleDebug        # build the app
./gradlew :core:test           # domain unit tests
./gradlew check                # unit tests, lint, raw-logging scan, manifest checks
./gradlew verifyRoborazziDebug # compare screenshots with goldens
./gradlew :app:checkReleaseDownloadSize  # what one phone downloads from Google Play, against the budget
./gradlew :app:api36DebugAndroidTest  # instrumented tests on a managed emulator
uv run --project tools check-docs                 # docs and plan consistency
uv run --project tools license-report --check     # every bundled license is allowed and listed
(cd tools && uv run pytest && uv run mypy && uv run ruff check . && uv run ruff format --check .)
```

`./gradlew check` includes `:app:verifyReleaseManifest`. Python tools need `uv`. After a dependency change, run `license-report` without `--check` and commit `THIRD_PARTY_NOTICES.md` and `licenses/third-party.tsv`.

Gradle verifies every dependency against `gradle/verification-metadata.xml`. After you add or update a dependency, regenerate it:

```sh
./gradlew --write-verification-metadata sha256 --refresh-dependencies --no-configuration-cache \
	check assembleRelease verifyRoborazziDebug :app:api36DebugAndroidTest
```

## Picking the next task

Follow the execution instructions in [plan.md](plan.md#execution-instructions). The progress summary at the end of [plan.md](plan.md#progress-summary) names the next executable task.
