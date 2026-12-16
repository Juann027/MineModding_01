# Handoff — Stage 4.19: Unlock & Progression Framework (finishers first)

Status: implemented on branch `claude/stage-4-19-unlock-progression`, stacked on PR #75
(`claude/stage-4-18-4-relic-synergies`) because quest/relic reward plumbing lives there. Draft PR, no merge, no release.
The stage number is provisional (owner decision).

Authoring and commands: [`docs/UNLOCK_GUIDE.md`](../UNLOCK_GUIDE.md).

## 1. Scope

Roadmap item 5 (`docs/ROADMAP.md`), as recommended by project-management and approved by Juan on 2026-12-16
("depois continuamos como sugeriu"):

- Shared registry of locked content (data driven), per-player ledger, requirements, persistence, client sync.
- First consumer: finishers. Today's common finishers stay unlocked for everyone; only content a data file marks as
  locked needs unlocking.
- Sources: requirements (skill, quest, credited boss defeat/execution, other unlocks, `all`/`any`), quest reward
  `unlock`, admin command.
- No UI, art, VFX or gameplay content. Dev fixtures only (`dev_only`, off by default).

## 2. Architecture

| Layer | Classes |
|---|---|
| Pure rules (`com.respectcraft.unlock.rules`, only `java.*`) | `UnlockRequirement` (sealed), `Unlockable`, `UnlockFacts`, `UnlockLedger`, `UnlockCatalog` (validation: categories, targets, one lock per target, shape limits, cycles, missing references), `UnlockRules` (allowed, evaluate to a fixpoint, explain), `UnlockRulesCheck` (deterministic + property test). |
| Minecraft adapter (`com.respectcraft.unlock`) | `UnlockConfig` (`respectcraft-unlocks-server.toml`, `[unlocks] dev_fixtures = false`), `UnlockData` (ledger codec), `Unlockables` (reload listener for `data/<ns>/unlockable/`, JSON reader with field paths, finisher target rule), `UnlockService` (single owner: grant, revoke, evaluate, events, sync), `UnlockCommands`. |
| Network | `network.UnlockNetworking` (`respectcraft:unlock_sync`, ≤ 2048 ids of ≤ 256 chars), `network.UnlockClientCache` (cleared on logout). |
| Integrations | `ModAttachments.UNLOCKS` (`respectcraft:unlocks`, `copyOnDeath`); `FinisherSelection.candidates` / `Finishers.pickFor` take an `unlocked` predicate (old overloads delegate with "everything unlocked"); `FinisherTestMechanic` passes `UnlockService.finisherGate(player)` and refuses a locked start for player attackers; `QuestReward` type `unlock` + `QuestService` grant; `RespectCraftCommands` registers `unlock`. |

Catalog rebuilds: at datapack apply, again at `ServerStartedEvent` (server configs load after datapacks, so the dev
switch is known only then), and cleared at `ServerStoppedEvent`.

Events: login (evaluate, else sync), respawn and dimension change (sync), `QuestCompletedEvent` (evaluate),
`BossDefeatEvent` (marks for the credited player, then evaluate), `OnDatapackSyncEvent` on `/reload` (evaluate/sync every
player). A sync goes out only on those events or when the ledger changes.

## 3. Save format (stable from now on)

Attachment `respectcraft:unlocks`:

```
{ grants: [ { id: "<unlockable id>", source: "requirements" | "quest:<id>" | "admin", time: <overworld game time> } ],
  marks:  [ "boss_defeat/<entity id>", "boss_execution/<entity id>" ] }
```

Ledger limits: 2048 grants, 2048 marks, strings ≤ 256 characters (extra entries are dropped, never crash). Grants for
ids that are no longer in the catalog are kept (they reappear if the file comes back) and shown as `[not in catalog]`.

## 4. Decisions taken with conservative defaults (pending Juan)

1. Stage number 4.19 (provisional).
2. No gameplay unlockables shipped; current finishers stay free.
3. Boss-exclusive and NPC-exclusive finishers are not lockable (catalog refuses them as targets).
4. Grants are permanent; only admin revoke removes them; requirement-based grants return while requirements hold.
5. PM item about 4.18.4 QA fixes: already done in PR #75.

Other choices made in this stage (easy to change):

- Mob/boss attackers are never gated.
- Skill requirements are evaluated lazily (login, quest, boss, `/reload`, before a finisher pick/start); no new hook in
  the skill system.
- Quest ids in requirements are not validated at load (quests reload separately); `unlock validate` reports them.

## 5. Tests

| Test | Where | What |
|---|---|---|
| `tools/unlock/run.sh` | CI step "Unlock rules" (before Gradle) and locally | Import purity, `javac -Xlint:all -Werror`, deterministic cases (idempotence, revoke/regrant, quests, chains, `all`/`any`, boss marks, isolation, validation messages, cycles, limits, dev skip, ledger limits/copy) and a property test (2000 random rounds, seed 20261216: idempotent, monotone, only automatic ids granted, fixpoint, empty catalog is a no-op). Local result: `Unlock rules check: OK (9772 checks, 0 failures, seed 20261216, 2000 rounds)`; also OK with seed 7 / 5000 rounds (24224 checks). |
| `/respectcraft unlock rules 300` | dedicated server (smoke) | Same pure check inside the server. |
| `/respectcraft unlock probe` | dedicated server (smoke), dev fixtures on | Fake players: empty-catalog identity over 300 seeds (player and mob victims), locked finishers never picked/started, synthetic quest reward claimed twice, chained unlock, exactly one sync, boss defeat/execution marks for the credited player only, isolation, admin idempotence, codec round trip, death copy through the real `PlayerEvent.Clone`, one sync per login/respawn/dimension handler, reader error messages, dev files skipped without the switch. |
| `probe save` → second server start → `probe verify` | dedicated server (smoke) | A fake player's full entity data written to `<world>/respectcraft_probe/unlock_probe.dat`, read back after a real restart into a new fake player, compared, file deleted. |
| `stats` twice, 5 s apart | dedicated server (smoke) | No sync is sent while nothing happens. |

The smoke test enables `[unlocks] dev_fixtures = true` only when `data/respectcraft/unlockable/dev/` exists and
restores the previous config on exit; without the folder it expects `Unlock probe: skipped`.

## 6. Manual validation (not done by CI)

1. Turn on `dev_fixtures` in `config/respectcraft-unlocks-server.toml`, start a world, run `/respectcraft unlock list`.
2. With a combo-only loadout, finish a zombie: the combo is never used; `/respectcraft unlock check @s` shows it locked.
3. `/respectcraft unlock grant @s respectcraft:dev/lock_combo`: the chat says `Unlocked: combo` (the finisher's
   translated name when it has one) and the chained rasteira; the combo is now used. Relog, die and change dimension: still unlocked.
4. Kill a Wither yourself: `check @s` shows the `boss_defeat/minecraft:wither` mark and the takedown unlocked.
5. Second client: the other player has none of this.

## 7. Limits and follow-ups

- No UI (chat line only); the client cache is ready for a panel.
- Dimension Rifter content does not post boss defeats (Rifter paused).
- More categories (powers, mounts, appearances, boss summons) each need a target rule and a consumer.
- Real two-client relog was not tested here (only fake players and a dedicated-server restart).
