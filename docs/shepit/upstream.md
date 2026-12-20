# Shepit and its upstream

Shepit is a fork of [DevEmperor/DictateKeyboard](https://github.com/DevEmperor/DictateKeyboard), which is a fork of [FlorisBoard](https://github.com/florisboard/florisboard). Shepit keeps merging upstream (owner's decision, 2026-12-20), so every divergence has a cost at the next merge. This file is the ledger of those divergences.

## Base

| | |
|---|---|
| Upstream remote | `upstream` → `https://github.com/DevEmperor/DictateKeyboard.git`, push disabled |
| Last merged upstream commit | `3a2dd37b` (`v6.5.1` + 11 commits, 2026-12-15) |

Update the second row in the same PR as every upstream merge.

## Merging upstream

Every two to four weeks, or when an upstream fix is wanted.

1. `git fetch upstream`, then branch from `main` and `git merge upstream/main`.
2. Resolve conflicts by the ledger below. A conflict in a file the ledger does not list means Shepit changed an upstream file without recording it: resolve it, then add the file to the ledger.
3. Read the upstream commits that touch the hook sites in [architecture.md](architecture.md) (`FlorisImeService`, `DictateController` stop and start paths, the manifest). Upstream reworks this area often.
4. Update the base row above and the "checked against" date in [architecture.md](architecture.md).
5. One PR for the merge alone, merged with a merge commit so upstream history stays intact.

## Ledger

### Replaced: keep Shepit's version

| File | Why |
|---|---|
| `README.md` | Describes Shepit. Upstream edits its own README often; take ours and skim theirs for news. |
| `SECURITY.md` | Upstream's routes reports to the upstream maintainer. |
| `.gitignore` | Shepit appends Beads entries at the end; keep both sides. |

### Deleted: keep deleted

| File | Why |
|---|---|
| `.github/FUNDING.yml` | Sponsor button for the upstream author. |
| `.github/workflows/monthly-maintenance.yml`, `.github/monthly-maintenance.md` | Upstream's monthly provider upkeep; it would open issues here. |
| `.github/ISSUE_TEMPLATE/config.yml` | Links to upstream's advisories and discussions. |

### Added: Shepit only

`AGENTS.md`, `CLAUDE.md`, `docs/shepit/`, `.beads/`, `.github/workflows/ci.yml`.

### Modified upstream source files

None yet. Add a row for each upstream file a PR edits: the file, the hook, and how to re-apply it after a conflict.

## Upstream parts outside Shepit's scope

They stay in the tree unchanged so merges stay cheap (owner's decision, 2026-12-20). Leave them as upstream ships them, and take upstream's side in any conflict.

- `cloud/`: the Cloudflare Worker behind upstream's paid credit service.
- `app/.../dictate/cloud/` and the Play Billing dependency: the client of that service.
- `wear/`: the Wear OS app.
- `PRIVACY_POLICY.md`: upstream's policy for its own published app and service.
- `.github/assets/`, `img/`, `docs/zh-TW-ui-contribution.md`.
- Branches `website`, `website-dev`, `legacy-java`, `prompt-library`.

## What must not change

- The code package `dev.patrickgold.florisboard`. Renaming it would conflict with every upstream commit.
- `LICENSE` and `NOTICE`. They carry the Apache 2.0 terms and the attribution the licence requires.
