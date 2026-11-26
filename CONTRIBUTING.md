# Contributing

Thank you for helping. Snipmood is licensed under the [Apache License 2.0](LICENSE), and by sending a pull request you agree that your contribution is licensed the same way.

## Before you start

1. Read [AGENTS.md](AGENTS.md). Its rules apply to people too.
2. Pick a task from [plan.md](plan.md#execution-instructions): the first `TODO` task whose dependencies are `DONE`. For anything not in the plan, open an issue first.
3. Read the parts of [domain.md](domain.md) and the ADRs the task names.

## Setup

The build needs JDK 21 and an Android SDK with platform `android-37.1`. Set `JAVA_HOME` and `ANDROID_HOME`, or put `sdk.dir` in `local.properties`. Python tools need [uv](https://docs.astral.sh/uv/). The commands are in [AGENTS.md](AGENTS.md#commands).

## Branches, commits, and pull requests

- One task per branch and per pull request, named after the task id, for example `snip-m6-003-accessibility`.
- Conventional commit prefixes: `feat`, `fix`, `test`, `docs`, `build`, `refactor`, `chore`. Put the task id in the subject.
- The pull request gives the task id, what changed for the user, the commands you ran with their results, and the plan updates.
- `./gradlew check verifyRoborazziDebug`, `check-docs`, `license-report --check`, and the Python tool checks must pass.

## Privacy rules

- Never add a network permission or send screenshot content anywhere, including to AI services.
- Test fixtures are synthetic. Never commit a real screenshot, face, name, phone number, or email.
- Log only through `SafeLog`, with enum events and numbers.

## New dependencies

A new library, model, or font needs the checklist in [docs/open-source.md](docs/open-source.md#dependency-rule). Its license must be one that `license-report` allows. Run `uv run --project tools license-report` and commit the updated notices.

## Conduct

Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).
