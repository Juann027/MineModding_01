# RespectCraft — Quest format (Quest Engine, Stage 4.14)

Quests are **data** in the server's datapacks: `data/<namespace>/quest/<path>.json`. The quest id is
`<namespace>:<path>` (e.g. `data/respectcraft/quest/journey/a_journey_begins.json` →
`respectcraft:journey/a_journey_begins`) and it is the **persistent id** of the players' progress — do not rename a
published file. `/reload` reloads everything; an invalid definition is **skipped with a log line** (`RespectCraft quest
definition refused: <id>: <reason>`) and the others load. A player's progress in a quest with no loaded definition is
kept (and becomes valid again when the definition comes back).

Content shipped in the jar or in a datapack can be read outside the game: secret quests are hidden **in game** (nothing
about them is sent to the client before discovery), not cryptographically.

## Fields

| Field | Type | Default | What it is |
|---|---|---|---|
| `format` | int | `1` | Format version. This version reads `1`; higher = refused. |
| `category` | text (≤ 32) | `general` | Label in the menu (`gui.respectcraft.holo.quests.category.<category>` if it exists). |
| `sort` | int | `0` | Order in the menu and in the catalog. |
| `title`, `description` | Component | — | Text (`{"translate": "key"}` recommended; keys in `en_us.json`/`pt_br.json`). |
| `hint` | Component | — | Hint shown as a "rumor" (without a name) while the quest is hidden. Only appears if declared. |
| `discover` | condition | always | When the quest appears. Absent = available from login. |
| `requires` | condition (state only) | — | Prerequisite for accepting. |
| `requirements_text` | list of Component | `[]` | Prerequisites revealed to the player in the detail view. |
| `secret` | bool | `false` | Secret quest (its own color/label; never sent before discovery). |
| `accept` | `manual`/`auto` | `manual` | `auto` = activates when discovered (if `requires` allows). |
| `claim` | `manual`/`auto` | `manual` | `auto` = reward delivered on completion. |
| `repeatable` | bool | `false` | After being claimed, reopens after `cooldown_ticks`. |
| `cooldown_ticks` | long | `0` | Repeat interval (Overworld clock ticks). |
| `time_limit_ticks` | long | `0` | Time to complete after accepting (0 = no limit) → `expired`. |
| `fail_on_death` | bool | `false` | Dying with the quest active → `failed`. |
| `abandonable` | bool | `true` | The player can abandon it (→ `cancelled`). |
| `retry` | bool | `true` | After `failed`/`expired`/`cancelled` it can be accepted again. |
| `objectives` | list (1–8) | — | Objectives (below). |
| `rewards` | list (≤ 8) | `[]` | Rewards (below). |
| `notices` | object | — | `discover`, `complete`, `fail` = window style (`NoticeStyle` ids: `system_info`, `quest_discovered`, `secret_discovered`, `objective_updated`, `quest_completed`, `quest_failed`, `reward_available`, `warning`, `danger`, `portal_available`, `mysterious`); `discover_title` = title of the discovery window. |

## States

`hidden` → `available` (discovered) → `active` (accepted) → `completed` (objectives met) → `claimed`
(reward delivered). Also `failed`, `expired`, `cancelled`. Valid transitions are in `QuestRules.canTransition`; the
client only **requests** Accept / Abandon / Claim / Track / Untrack, and the server checks state, definition and
requirements.

## Conditions (`discover`, `requires`)

Every condition has a `type`. **Persistent state** (holds at login, on reload and on any event):

| `type` | Fields | True when |
|---|---|---|
| `advancement` | `advancement` | the player already has the advancement (earned now or before; never needs to be repeated). |
| `quest` | `quest`, `states` (default `["completed","claimed"]`) | another quest is in one of these states. |
| `in_dimension` | `dimension` | the player is in the dimension. |

**One-off event** (only when evaluating that event):

| `type` | Fields | True when |
|---|---|---|
| `advancement_earned` | `advancement` | the advancement was just earned. |
| `entered_dimension` | `dimension` | the player just arrived in the dimension. |
| `kill` | `entity` (id, `#tag` or `*`) | the player just killed it (including through a finisher's execution). |
| `finisher` | `victim`, `finisher`, `victim_kind` (`player`/`mob`/`boss`) | a finisher just ended with **SUCCESS** and a confirmed death (never CANCELLED/FAILED). |
| `boss_defeat` | `entity`, `finisher_only` | a boss was just defeated with credit to the player. |

Composition: `{"type":"all","conditions":[…]}`, `{"type":"any","conditions":[…]}`, `{"type":"not","condition":{…}}`.
Limits: depth 6, 24 nodes. `requires` accepts only state conditions.

## Objectives

`{"id": "key", "type": "...", "count": N, "target": "...", "description": {…}}`. `id` = progress key
(`a-z 0-9 _ -`, ≤ 32, **stable**). `count` 1–10000. `description` is optional (otherwise the text is generated).

| `type` | `target` | Notes |
|---|---|---|
| `kill` | entity, `#tag` or `*` | Every confirmed death caused by the player. |
| `finisher` | victim (optional) | Also `finisher` (id) and `victim_kind`. SUCCESS only; the execution's death is not counted twice here. |
| `boss_defeat` | boss (optional) | `BossDefeatEvent` with credit. |
| `advancement` | advancement | Retroactive: one already earned counts on accept/at login. Also works for advancements **without a display** (hidden, e.g. `respectcraft:time_warp/*`, Stage 4.15), delivered by `AdvancementProgressEvent`. |
| `enter_dimension` | dimension | Retroactive if already in it when accepting. |
| `complete_quest` | quest | Retroactive if already completed. |

An active quest whose file changed its objectives: progress for ids that remain is kept (capped at the new goal),
nothing is deleted, and if the new goal is already met the quest completes (log `objectives changed in the definition`).

## Rewards

| `type` | Fields | Effect |
|---|---|---|
| `experience` | `amount` | XP points. |
| `item` | `id`, `amount` (1–576) | Items into the inventory; whatever does not fit drops at the player's feet. |
| `skill` | `id` | An existing skill from the Skill Trees, at no cost (ignored if already owned). |
| `skill_points` | `amount` (1–100) | Skill points. |
| `quest` | `id` | Reveals another quest (ignoring its condition). |

No reward runs commands. Claiming writes `claimed` **before** delivering; a repeated request (duplicated packet,
reconnection) finds `claimed` and is refused. Persistence guarantees: see the Stage 4.14 handoff (Portuguese, archived).

## Examples

Automatic secret quest (the mod's three are in `src/main/resources/data/respectcraft/quest/`):

```json
{
  "category": "secret",
  "title": {"translate": "quest.mypack.hidden.title"},
  "description": {"translate": "quest.mypack.hidden.description"},
  "secret": true,
  "discover": {"type": "finisher", "victim": "respectcraft:strawberry"},
  "accept": "auto",
  "claim": "auto",
  "objectives": [{"id": "more", "type": "finisher", "target": "respectcraft:strawberry", "count": 5}],
  "rewards": [{"type": "experience", "amount": 150}]
}
```

Repeatable daily (reopens 1 in-game day after being claimed):

```json
{
  "category": "daily",
  "title": {"text": "Daily Hunt"},
  "description": {"text": "Defeat 10 undead."},
  "repeatable": true,
  "cooldown_ticks": 24000,
  "accept": "auto",
  "objectives": [{"id": "undead", "type": "kill", "target": "#minecraft:undead", "count": 10}],
  "rewards": [{"type": "item", "id": "minecraft:emerald", "amount": 3}]
}
```

Timed challenge, fail on death and a composite chain:

```json
{
  "title": {"text": "Into the Fire"},
  "description": {"text": "Reach the Nether within one day and survive."},
  "discover": {"type": "all", "conditions": [
    {"type": "quest", "quest": "respectcraft:journey/a_journey_begins", "states": ["claimed"]},
    {"type": "not", "condition": {"type": "in_dimension", "dimension": "minecraft:the_nether"}}
  ]},
  "time_limit_ticks": 24000,
  "fail_on_death": true,
  "retry": false,
  "objectives": [{"id": "nether", "type": "enter_dimension", "target": "minecraft:the_nether"}],
  "rewards": [{"type": "skill_points", "amount": 1}]
}
```

## Diagnostics

`/respectcraft quest list | info <quest> | player <player> | diagnose <player> <quest> | discover <player> <quest> |
reset <player> <quest>` (permission 2). `diagnose` shows each node of the condition with its current result. Test
window: `/respectcraft notice cinematic <style> [seconds] [players]`.

## Stage 4.15 example (Time Warp)

`data/respectcraft/quest/secret/echoes_of_an_old_world.json`: secret, discovered by being in the Time Warp, automatic
accept and claim, three `advancement` objectives with vague texts (find land, find where someone lived, go back). The
hidden advancements `respectcraft:time_warp/explored_settlement` and `lingered` (critical exposure) are ready for
future quests without appearing in the menu.
