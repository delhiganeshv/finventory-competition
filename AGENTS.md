# Agent Instructions

## Approach

- Keep solutions simple and maintainable, follow established conventions and avoid unnecessary dependencies.
- Clarify significant requirement, architectural and financial-policy changes.
- Structural conventions are approved. Stage 3 decisions and roadmap are approved. Begin business feature implementation following owner review of the documentation PR. Develop and verify one module at a time, using reviewed Google Stitch designs for UI work.

## Context

- Project knowledge lives in `knowledge/`.
- Understand the requested behavior before discovering context.
- Use `python scripts/context.py list` to discover sections and `python scripts/context.py search "keyword"` to locate relevant knowledge.
- Use `python scripts/context.py get SECTION_ID` for required context, adding `--deps` only when necessary.
- Retrieve incrementally and inspect only task-relevant documentation, source files and tests.

## Development

- Follow the established stack and design system. Make focused changes and preserve existing behavior.
- Preserve financial integrity. Use exact decimal arithmetic, transactional writes, validated ownership and Flyway migrations.
- Keep credentials secure and out of client code and version control.
- Test affected workflows, edge cases, data integrity and user isolation before completion.

## Knowledge maintenance

- Update affected knowledge when functionality, rules, architecture, decisions or progress change. Keep planned and implemented behavior distinct.
- Investigate documentation/code discrepancies and resolve within approved scope. Clarify significant decisions.
- Preserve section identifiers and valid dependencies. Record meaningful decisions and implementation status, and remove obsolete information.
- Run `python scripts/context.py validate` before completing changes to knowledge.

## Git Workflow

- Never develop or push directly to protected main.
- Use focused feature, fix, refactor or maintenance branches.
- Preserve unrelated user changes and existing commit history.
- Use meaningful Conventional Commits.
- Verify changes before preparing a pull request.
- Do not merge pull requests without explicit owner approval.
- Record relevant issue, branch, commit and PR references in the evidence pack.

## Competition Evidence

- Maintain significant AI-assisted tasks in the separate evidence pack (`FINVENTORY_EVIDENCE_DIR` or `../personal-finance-evidence/`).
- Record actual models, prompts, decisions, human involvement and verification.
- Associate evidence with task IDs and application commits where available.
- Never fabricate evidence or expose sensitive information.
- Report inaccessible evidence locations instead of creating duplicate packs.
