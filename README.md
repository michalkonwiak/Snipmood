# Snipmood

Screenshots, but better. Your content, your privacy.

Snipmood is an Android app that turns screenshots into Story, square, and chat-card images and lets you cover names, faces, numbers, and links with solid blocks before you share. It works offline and has no permission to access the internet.

## Status

Planning. No app code exists yet. The engineering specification is complete and the first implementation task is SNIP-M0-002 in [plan.md](plan.md).

## What it will do (MVP)

- Open a screenshot from the Photo Picker or from any app's Share menu.
- Cover areas with solid color blocks. Move, resize, undo, and redo.
- Place the screenshot on a Story, square, or chat-card template with backgrounds, padding, and rounded corners.
- Export a flattened PNG with the covered areas replaced and no metadata from the original, then save or share it.

Automatic detection of sensitive content (Smart Hide) comes after the MVP. Snipmood cannot make a screenshot anonymous. Check what you share.

## Documentation

| Document | What it covers |
|---|---|
| [AGENTS.md](AGENTS.md) | Rules for anyone, human or agent, who changes the code |
| [plan.md](plan.md) | Milestones, tasks, and status |
| [domain.md](domain.md) | Domain model and invariants |
| [docs/product.md](docs/product.md) | Users, positioning, success criteria, non-goals |
| [docs/requirements.md](docs/requirements.md) | Functional and non-functional requirements |
| [docs/ux-flows.md](docs/ux-flows.md) | Screens, flows, states, accessibility |
| [docs/architecture.md](docs/architecture.md) | Modules, dependency rules, runtime flow |
| [docs/privacy-security.md](docs/privacy-security.md) | Threat model and security claims |
| [docs/testing-strategy.md](docs/testing-strategy.md) | Test catalog, tools, device matrix |
| [docs/performance.md](docs/performance.md) | Performance targets and measurement |
| [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md) | Smart Hide evaluation plan |
| [docs/legal-compliance.md](docs/legal-compliance.md) | Legal questions and allowed claims |
| [docs/open-source.md](docs/open-source.md) | License options, contribution and release process |
| [docs/assumptions-and-risks.md](docs/assumptions-and-risks.md) | Risk register |
| [docs/research-and-sources.md](docs/research-and-sources.md) | Sources and claims that still need checking |
| [docs/adr/](docs/adr/) | Architecture decision records |

## Technology

Kotlin and Jetpack Compose on Android 9 and later, with a pure Kotlin domain module. Python is used only for development tools. See [ADR-0001](docs/adr/0001-technology-stack.md).

## Contributing

The license is not chosen yet (SNIP-M0-001), so contributions cannot be accepted yet. To check the docs:

```sh
uv run --project tools check-docs
```

## License

Not selected. See [docs/open-source.md](docs/open-source.md#license).
