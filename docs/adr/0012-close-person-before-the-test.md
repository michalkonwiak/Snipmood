# ADR-0012: Build the close person before the workshop test

- Status: Accepted
- Date: 2026-11-26
- Amends: decision 5 of [ADR-0011](0011-no-drawn-conversations.md)

## Context

ADR-0011 paused SNIP-M11-004 to SNIP-M11-006 until the workshop test of SNIP-M12-002 has a result. On 2026-11-26 the owner asked to continue with the features that would make older people use the app. The test has not been run.

## Problem

Should the paused help features wait for the test, or can one be built now?

## Considered alternatives

| Option | Fit |
|---|---|
| Keep waiting | Nothing older people can use is built until the owner runs the test. |
| Build the close person (SNIP-M11-004) | Chosen. It works without detection, sends nothing by itself, and needs no permission, so the risk of building it early is low. |
| Build the close person and the message check (SNIP-M11-005) together | Not yet. The check can give false comfort, which is the risk the test is meant to measure. |

## Decision

1. SNIP-M11-004 is built now, as written in [ADR-0010](0010-asking-for-help.md).
2. SNIP-M11-005 and SNIP-M11-006 stay paused until the test has a result, unless the owner lifts the pause again.
3. The close person is shown on Home, so it can be reached without a screenshot.

## Rationale

A call to someone the person trusts helps even when no screenshot exists. ADR-0010 names it as the shortest useful action.

## Trade-offs

- The test may show that people would not use it. It is small and can be removed.
- A scammer may coach the user to save the scammer's number. The form asks for a number known for a long time, and every handoff shows the name and number. This limits the risk, it does not remove it.

## Consequences

- Home shows the close person, or a row to add one.
- The workshop test can include the close person.

## Revisit when

- The test of SNIP-M12-002 has a result.
