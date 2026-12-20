# Shepit Beads workspace

Tasks: Beads, prefix `shepit-`; the owner reads them on `https://work.morar.dev/p/shepit`. Tasks are written in Russian.
Read `AGENTS.md` first. Owner rules for tasks: `global/AGENTS.md` in `dimamorar/agents`, installed as `~/.claude/CLAUDE.md`.

```sh
bd sync               # before reading and after every write; stop on an unresolved conflict
bd ready
bd show <id>
bd update <id> --claim
bd comments add <id> "..."
```

- Task data: Dolt remote `sync.remote` in `config.yaml`, ref `refs/dolt/data` on `origin`. New machine or fresh clone: `bd bootstrap`.
- The repository is public, so the task data is too. Keep keys, passwords and private paths out of tasks.
- An agent never closes a task it worked on: finishing goes to `ready_to_review` on `d.morar` with the command in the global rule.
- `bd init` detects a fork and adds `.beads/` to `.git/info/exclude`; remove that entry so `config.yaml` and `metadata.json` stay tracked.
