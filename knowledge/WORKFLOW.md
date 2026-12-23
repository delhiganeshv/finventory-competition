<!-- SECTION: WORKFLOW.GIT -->
# GitHub Flow and commit conventions

Keywords: Git, GitHub, version control, branch, main, commit, Conventional Commits, repository

GitHub is the central version-control and collaboration platform. The owner selected the separate [finventory-competition repository](https://github.com/delhiganeshv/finventory-competition) for this backend/frontend scaffold and subsequently explicitly approved public visibility. The earlier private repository has its own history and code and is maintained separately. Local `origin` points to the competition repository.

`main` is the only permanent stable branch. Always develop on short-lived task branches created from current `origin/main`, or continue an appropriate existing task branch. Use `feature/<name>`, `fix/<description>`, `refactor/<description>`, `docs/<description>`, `chore/<description>` or `test/<description>`. Add issue numbers or task identifiers where useful.

Before implementing, check branch and working-tree status, preserve unrelated changes, identify the task/issue, fetch the remote, and create the branch from current main. For example:

```bash
git status --short --branch
git fetch origin
git switch -c feature/transaction-management origin/main
```

During implementation, retrieve relevant knowledge, implement focused changes, update affected documentation, test, and review the diff before committing. Use meaningful Conventional Commits such as `feat(transactions): add recurring transaction support`, `fix(accounts): correct transfer balance calculation`, and `docs(knowledge): update transaction rules`. Keep commits focused and avoid trivial intermediate commits. Preserve user commits and attribution. Never commit credentials or sensitive financial data, rewrite published history without permission, or force-push without explicit authorization and repository permission.

After verification, validate relevant knowledge, push the task branch when permitted, create or prepare a PR to `main`, record competition evidence and report outcomes. Only the owner may authorize merging a PR. Use `main` solely as the stable integration branch. The first push of the scaffold baseline initialized the previously empty competition repository. Subsequent work goes through pull requests.
<!-- END_SECTION: WORKFLOW.GIT -->

<!-- SECTION: WORKFLOW.PULL_REQUESTS -->
# Issues, pull requests and competition traceability

Keywords: issues, labels, pull request, PR, review, evidence, acceptance, related tasks
Dependencies: WORKFLOW.GIT

Use GitHub Issues for meaningful features, bugs and improvements. Include objective, expected behavior, acceptance criteria, dependencies and priority when needed. Use simple labels such as `feature`, `bug`, `enhancement`, `documentation`, `testing`, `design` and `priority`. The knowledge base remains the source of functional and financial requirements. Associate issue numbers with branches and pull requests.

Use `.github/pull_request_template.md` for coherent PRs. State changes, related tasks, actual verification, relevant screenshots, knowledge changes, competition evidence IDs and known limitations. Use draft PRs while implementation or verification is incomplete. Only mark checks that actually ran. Require explicit owner approval before merging, even when all checks pass. Delete merged task branches after confirming they are no longer needed.

For significant AI-assisted tasks, maintain the independent evidence pack with task/issue, branch, model/tool, prompt, decisions, actual commit SHA, PR URL, verification and CI results, human review and merge status. Reference GitHub artifacts rather than duplicating their entire content. Use the location convention in AGENTS.md.
<!-- END_SECTION: WORKFLOW.PULL_REQUESTS -->

<!-- SECTION: WORKFLOW.CI -->
# Continuous integration and required checks

Keywords: CI, GitHub Actions, checks, Maven, npm, TypeScript, Python, validation, testing

The lightweight `.github/workflows/ci.yml` workflow targets pull requests into `main`. It has three stable check names:

| Check | Verification |
| --- | --- |
| Backend checks | Java 21, Maven Wrapper `clean verify`, including compilation and backend tests |
| Frontend checks | Node.js 24, `npm ci` with lockfile, available `npm run test --if-present`, `npm run build` including TypeScript |
| Knowledge checks | Python 3.14, `context.py validate` and standard-library utility tests |

The current scaffold has no frontend test script, so the optional test step executes tests when one is introduced. The three jobs run for every main-targeting PR because their initial scope is small. Add change-aware filtering only when justified and ensure required checks continue to report their outcomes. Use public official setup actions at pinned commit references, read-only workflow permissions and cancellation of superseded runs. Deployment pipelines and extra environments are deferred until required.
<!-- END_SECTION: WORKFLOW.CI -->

<!-- SECTION: WORKFLOW.PROTECTION -->
# Main branch protection and repository policy

Keywords: branch protection, rulesets, GitHub Free, private, required checks, force push, deletion
Dependencies: WORKFLOW.CI

Apply a branch protection rule or ruleset to `main` when the repository supports it:

- Require a pull request for every change, with zero mandatory additional reviewer approvals for the single-developer project.
- Require the three CI status checks after their successful first run, and require branches to be up to date before merging.
- Apply the rules to administrators and prevent bypass, direct pushes, force pushes and deletion.

Both initially private repositories returned HTTP 403 when branch protection was queried under the current GitHub plan. The owner explicitly approved making only `finventory-competition` public to enable GitHub Free protected branches. The repository is now public, and GitHub confirmed initial PR-only protection with administrator enforcement, zero additional required approvals, and force pushes and deletion disabled. All three checks were configured after the first successful CI run and verified again during Stage 3. Strict up-to-date checks and administrator enforcement are enabled. Verify the current GitHub settings and do not bypass or weaken existing rules.

GitHub Free supports protected branches for public repositories. Private repositories require an eligible plan. See [GitHub's protected branch documentation](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches).
<!-- END_SECTION: WORKFLOW.PROTECTION -->
