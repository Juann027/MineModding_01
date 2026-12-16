# Unlock & Progression Guide (Stage 4.19)

The Unlock & Progression Framework (roadmap item 5) is the shared way to say "this content is locked until the player
earns it". It stores what each player has unlocked, checks requirements, persists the result with the player and syncs
it to the client. Every category keeps its own gameplay rules: the framework only answers "is this unlocked for this
player?".

**Stage 4.19 ships the framework and its first consumer, finishers.** The repository ships **no** gameplay unlockables:
every finisher that is free today stays free for everyone. Only content that a data file marks as locked needs
unlocking. The three files in `data/respectcraft/unlockable/dev/` are dev-only test fixtures (see section 6).

## 1. How it works

| Piece | What it does |
|---|---|
| `data/<ns>/unlockable/**/*.json` | One locked piece of content each: category, target, optional requirements. Reloads with `/reload`. |
| `unlock.rules` (pure Java) | Catalog validation, requirement checks, grant ledger. No Minecraft imports; tested by `tools/unlock/run.sh` in CI. |
| attachment `respectcraft:unlocks` | Per-player ledger: grants (`id`, `source`, `time`) and progress marks (boss defeats). Saved with the player, kept on death. |
| `UnlockService` | The only owner of changes: grants, revokes, requirement evaluation, events, sync. Server-side only. |
| `UnlockNetworking.Sync` | Granted ids to the client, on login, respawn, dimension change, `/reload` and every change. Display only. |

The server always decides. The client copy (`UnlockClientCache`) is for future UI and is never trusted.

## 2. File format

Path: `data/<namespace>/unlockable/<path>.json`. The unlockable id is `<namespace>:<path>` (from the file path).

```json
{
  "category": "finisher",
  "target": "respectcraft:combo",
  "requires": [
    { "type": "boss_defeat", "entity": "minecraft:wither" }
  ],
  "description": "Optional note for authors and admins (≤ 256 characters).",
  "dev_only": false
}
```

| Field | Required | Meaning |
|---|---|---|
| `category` | yes | What kind of content is locked. Stage 4.19 knows only `finisher`. |
| `target` | yes | The content id inside the category. For `finisher`: a registered **common (generic)** finisher. |
| `requires` | no | Requirements, all of which must hold (an implicit `all`). Empty or missing = unlocked only by an explicit grant (quest reward or admin). |
| `description` | no | Free text shown by `/respectcraft unlock list` (not translated, not shown to players). |
| `dev_only` | no | `true` = test fixture, loaded only when `[unlocks] dev_fixtures = true` in `respectcraft-unlocks-server.toml` (default `false`). Never use it for gameplay content. |

Unknown fields are refused, so a typo never passes silently.

### Requirement types

| `type` | Fields | Holds when |
|---|---|---|
| `skill` | `id` | The player has learned that Skill Tree skill (validated at load). |
| `quest` | `id` | The quest is completed (succeeded) in the player's quest log. Checked against the quest catalog by `/respectcraft unlock validate`, because quests reload in their own listener. |
| `boss_defeat` | `entity` | The player was **credited** with a defeat of that entity type (any method). |
| `boss_execution` | `entity` | The player was credited with a defeat of that entity type **by a finisher**. |
| `unlock` | `id` | Another unlockable is granted (chains). |
| `all` / `any` | `of` (list) | Every / at least one listed requirement holds. Up to 6 levels deep and 32 nodes per file. |

Boss marks come from the existing `BossDefeatEvent`: only the credited player gets them, so a defeat with no credited
player (for example a boss killed by another mob) marks nobody. Marks are permanent progress, like the defeat itself.

### Validation (whole catalog, logged at load)

A file is refused, with the field path in the message, when: the JSON is malformed or has unknown fields, the category
is unknown, the target does not exist or is not a common finisher, another file already locks the same target, a
requirement type or skill/entity id is unknown, a list is empty or too deep/large, a requirement chain is circular, or it
requires an unlockable that is not loaded. Refused files are listed by `/respectcraft unlock validate` and in the log as
`RespectCraft unlockable refused: <id>: <field>: <reason>`.

Example messages:

```
respectcraft:mine/a: category: unknown category mount (known: finisher)
respectcraft:mine/b: requires[0].id: unknown skill respectcraft:nope
respectcraft:mine/c: requires: circular unlock requirement
respectcraft:mine/d: target: respectcraft:combo is already locked by respectcraft:mine/a
```

## 3. Ways to unlock

| Source | How | Recorded source |
|---|---|---|
| Requirements | Evaluated on login, quest completion, credited boss defeat, `/reload`, and just before a finisher is picked or started (so a newly learned skill counts at the next finisher). | `requirements` |
| Quest reward | New reward type `{"type": "unlock", "id": "<unlockable id>"}` in a quest's `rewards` (see `docs/QUESTS.md`). | `quest:<quest id>` |
| Admin | `/respectcraft unlock grant <player> <id>`. | `admin` |

Grants are **idempotent**: a repeated quest claim, a repeatable quest or a second admin grant changes nothing and sends
nothing. The first source and time are kept. The player gets a chat line `Unlocked: <name>` once per new grant.

Grants are **permanent** (pending decision 4, section 7). Only an admin can revoke one, and a requirement-based unlock
comes back at the next evaluation while its requirements still hold.

## 4. Finishers (first consumer)

- A finisher locked by the catalog is never picked for a player attacker who has not unlocked it: not as the preferred
  finisher of the loadout, not by the random pick, and a manual or admin start of it is refused with
  `The <name> finisher is locked (<unlockable id>).`
- Only **common (generic)** finishers can be locked. Boss-exclusive and NPC-exclusive finishers keep their own rules
  (boss profile, NPC pool) and the catalog refuses them as targets (pending decision 3).
- Mob and boss attackers are not gated: unlocks belong to players.
- An empty catalog (the shipped state) gives exactly the same selection as before Stage 4.19. The integration probe
  checks this over many random seeds.

## 5. Commands

All under `/respectcraft unlock`, permission level 2.

| Command | What it does |
|---|---|
| `list` | Loaded unlockables, dev count, refused count, requirements, and which finishers are locked. |
| `validate` | Refused files plus quest references that the quest catalog does not have. `Unlockables: OK (<n>)` when clean. |
| `check <player> [id]` | Grants (source, time), marks, and each unlockable's requirements as `[x]`/`[ ]` lines. |
| `grant <player> <id>` / `revoke <player> <id>` | Admin grant and revoke (both idempotent). |
| `rules [rounds]` | Runs the pure rules check on the server (deterministic seed). |
| `stats` | Sync packets sent since the server started. |
| `probe`, `probe save`, `probe verify` | Dedicated-server integration test with fake players and the dev fixtures (section 6). |

## 6. Dev fixtures and tests

`data/respectcraft/unlockable/dev/` (all `dev_only`, off by default, removable at any time):

| Fixture | Locks | Requires |
|---|---|---|
| `respectcraft:dev/lock_combo` | `respectcraft:combo` | nothing (explicit grant only) |
| `respectcraft:dev/lock_takedown` | `respectcraft:takedown` | credited Wither defeat |
| `respectcraft:dev/lock_rasteira` | `respectcraft:rasteira` | `respectcraft:dev/lock_combo` (chain) |

No game logic knows these ids; only the test commands do. If the folder is removed, the probe reports `skipped` and the
CI smoke test skips the fixture checks.

Tests:

- `bash tools/unlock/run.sh [seed] [rounds]`: pure rules (purity of imports, `javac -Xlint:all -Werror`, deterministic
  cases and a property test). Runs in CI before the Gradle build.
- `/respectcraft unlock probe` on the dedicated server (CI smoke test): empty-catalog identity, locked finishers never
  picked or started, synthetic quest reward claimed twice (one grant, one chained grant, one sync), boss marks for the
  credited player only, two players isolated, admin grant/revoke idempotent, codec round trip, death copy, one sync per
  login/respawn/dimension change, reader error messages, dev files skipped when the switch is off.
- `probe save` + a second server start on the same world + `probe verify`: the ledger survives a real restart.

## 7. Pending decisions (Juan)

These use conservative defaults in Stage 4.19 and are easy to change:

1. **Stage number**: 4.19 is provisional.
2. **Gameplay unlockables**: none shipped. Which finishers (or other content) are locked, and by what, is Juan's call.
3. **Boss/NPC-exclusive finishers**: not lockable now (they keep their own rules).
4. **Permanence**: grants never expire and are lost only by admin revoke. No "relock on requirement loss".
5. **QA fixes for 4.18.4**: already in PR #75, so nothing was needed here.

## 8. Limits and follow-ups

- No UI yet: players see only the chat line. The client cache is ready for a future panel.
- Skill requirements are checked lazily (see section 3); there is no skill-learned event hook.
- The Dimension Rifter does not post boss defeats for its own content (Rifter work is paused).
- New categories (powers, mounts, appearances, boss summons) need a `targetProblem` rule and a consumer each.
