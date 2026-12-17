# Handoff — Finisher Selection & Loadout (roadmap item 4)

Status: implemented on `claude/gifted-fermi-5e02tq`, **stacked on Stage 4.19** (PR #77, which is stacked on #75). No
stage number yet (the owner decides it), no release, nothing merged. GitHub CI (build, generated-data checks, dedicated
server smoke test with the self-test and `loadout probe`) is green on `db8caea`. Real-client checks still to do
(section 6).

## 1. What it does

A player chooses **how** their finisher is selected when the victim is **another player**:

| Mode | When the finisher is decided | Rule |
|---|---|---|
| **Random** (default) | at accept, as before | exactly the pick from before this stage (`Finishers.pickFor`, elemental preference included) |
| **Preset** | at accept | weighted pick among the preset entries that can execute this target; none fits = the Random draw itself (same `pickFor`, elemental preference included) |
| **Manual** | before the invite | a carousel on the attacker's screen; the answer is checked on the server and bound to the invite |

The loadout never widens what is allowed. It only chooses inside the list the permanent policy already gives
(`FinisherSelection` + Stage 4.19 unlock gate + skill + Element + rig requirements), so **mobs, NPC pools and bosses are
untouched** (the server keeps picking the whole scene for them; boss exclusives stay exclusive), and NPC-exclusive
finishers can never enter a preset (`FinisherSelection.pvpLoadoutAllowed`).

## 2. Architecture

| Piece | File | Role |
|---|---|---|
| Data | `finisher.loadout.FinisherLoadout` | record `mode` + `preset` (≤ 4 ids), Codec; unknown mode = random |
| Pure rules | `finisher.loadout.FinisherLoadoutRules` | `decide` (PICK/ASK/RANDOM/NONE + source; RANDOM = "run the normal draw", so Random is never re-implemented), preset order, Manual options (preset first, ≤ 12), weighted pick, `acceptChoice`, expiry, `toggle`, `sanitize` |
| Owner | `finisher.loadout.FinisherLoadoutService` | editing, sync, `candidates(attacker, target)` (same checks as the start), `pickPreset`, `manual`, `offer`, `choice`, `stillAllowed` |
| Hook | `testgame.FinisherTestMechanic` | `invite` (Manual asks first), `inviteChosen` (re-checks distance, health ≤ 25 %, cooldowns, PvP/teams), `Invite.finisher`, `accept` (re-checks the bound choice), `start` (Preset against players), `pendingInvite` (probe) |
| Shared list | `finisher.Finishers.options` | what `pickFor` draws from (also used by the loadout) |
| Attachments | `registry.ModAttachments` | `respectcraft:finisher_loadout` (saved, copied on death); `respectcraft:finisher_choice` (transient: open offer + limiter) |
| Network | `network.FinisherLoadoutNetworking` (`"1"`) + `FinisherLoadoutClientCache` | `Sync` (mode, preset, status per loadout finisher), `Request` (refresh/mode/toggle/clear), `Offer`, `Choice` |
| Client | `client.finisher.FinisherChoiceScreen`, `FinisherChoiceClient` | non-pausing carousel over a light veil (←/→ or the player's own strafe keys, wheel, click on a side card; Enter or Execute; Esc cancels; timer bar; closes on expiry). Combat input never answers: keys held when it opens are ignored until released and Execute is armed after 6 ticks. Another open screen (chat, inventory, container) is never replaced: the offer waits and opens when it closes, with the time left |
| K menu | `client.holo.FinishersView` (section 10 `FINISHERS`) | mode buttons, scope note, preset with Add/Remove, status per finisher; refresh on enter and when unlocks or the profile change |
| Commands | `finisher.loadout.FinisherLoadoutCommands` | `/respectcraft loadout [mode <m>|preset <id>|clear|choose <id|cancel>]`; permission 2: `show <player>`, `probe` |
| Tests | `selftest.FinisherLoadoutSelfTest`, `loadout probe` | pure rules in `/respectcraft selftest`; fake players on the dedicated server (smoke test) |

## 3. Manual flow and its safety rules

1. Shift + right-click (empty hand) on a player below 25 % health. Same checks as before (cooldown, session, distance,
   PvP/teams, existing invite).
2. Mode Manual: the server computes the allowed list. None = refusal with a message. One = it is used directly. Two or
   more = `Offer` (token, victim name, ids, 200 ticks) and the attacker's transient session keeps it.
3. The attacker answers on the carousel (or `/respectcraft loadout choose <id>`). The server accepts **one** answer per
   offer (session cleared first: a repeated packet does nothing), only with the same token, before expiry, with the
   victim online, and with an id that was offered **and** is still allowed (fresh list: unlocks, skills, Element, rigs).
4. The fight went on while choosing: `inviteChosen` checks everything again (distance, health, availability, PvP) and
   sends the invite bound to the chosen finisher.
5. At accept, the bound finisher is checked once more (`stillAllowed`) and then goes through the usual `start` checks
   (boss rule, unlock lock, Element, rigs). Choosing never pauses the server and protects no one.

Esc, closing the screen or logging out cancels (no invite). An answer after expiry is refused with a message.

## 4. Persistent ids (do not rename)

Attachment `respectcraft:finisher_loadout` (fields `mode` = `random|preset|manual`, `preset` = list of finisher ids),
copied on death. Payloads `respectcraft:finisher_loadout_sync`, `finisher_loadout_request`, `finisher_choice_offer`,
`finisher_choice` (protocol `"1"`). `respectcraft:finisher_choice` is not saved. Preset ids the catalog no longer has
stay in the list (shown as "Not in the catalog", ignored by the pick); nothing is removed silently.

## 5. Tests

- `FinisherLoadoutSelfTest` (in `/respectcraft selftest`): every mode, empty list, preset order/fallback, weights,
  Manual order/single/cap, answers (offered + still allowed), expiry, toggle refusals, sanitize, mode ids, and on the
  real catalog that `pickFor` draws from `Finishers.options` and player-victim options are loadout finishers.
- `/respectcraft loadout probe` (smoke test, fake players, run **before** the 4.19 unlock batch so its "stats" lines are
  untouched): default mode, codec round trip and odd input, preset editing (unknown, NPC exclusive, full, clear), unlock
  gate with the 4.19 dev fixtures (locked = never a candidate and listed as locked; the probe then grants the locks to its
  own fake attacker and clears them after), Preset pick over 64 seeds and, with nothing allowed in the preset, the pick
  left to the normal draw, Manual: preset first, wrong token
  ignored, id not offered closes the offer, valid answer = invite bound to the choice, repeated answer changes nothing,
  expiry.
- Local Gradle could not run in this cloud session (Maven Central answered 429); validation is GitHub CI. The pure rules
  and the pure half of `FinisherLoadoutSelfTest` were also compiled and run on their own with `javac` (a copy of
  `FinisherLoadout` without the codec), which is how the one self-test bug below was reproduced and checked.
- Test pitfall found on the way: a fresh `java.util.Random(seed)` per draw with small consecutive seeds gives the same
  first `nextInt(2)` every time (power-of-two bounds read the high bit). Reachability checks draw from one generator.

## 6. Manual validation (needs two real clients; not done)

1. K → section X "Finishers": the three modes switch and show their rule; Add/Remove fill the preset to 4; "Clear".
   With the 4.19 dev fixtures on, the three common finishers show "Locked"; they can still wait in the preset (same rule
   as the server and the command) and the pick ignores them until they are unlocked.
2. Preset with only Leg sweep: finish the second player (accept the invite): always Leg sweep.
3. Manual: shift + right-click the second player at low health: the carousel opens (game keeps running), pick one,
   the invite goes out; accept: that finisher plays. Esc = no invite; wait 10 s = "expired".
4. Mobs: any mode, finish a zombie and a strawberry: same behaviour as before (server pick, strawberry pool).
5. GUI scale 2, 3 and the smallest (320×240) for the carousel and the section.

## 7. Limits and owner decisions

- Applies only to finishers against players (permanent policy of 4.13.3). Extending Preset/Manual to mobs without an NPC
  pool is a policy change for the owner.
- Preset size 4 and 10 s to choose are development values.
- The section reuses the Bounty Hunt sigil; a sigil of its own belongs in `tools/holo/make_sigils.py`.
- The tenth section has no number key in the fallback screen (keys 1–9 keep their sections).
- No previews (animation thumbnails) on the carousel; names and the `finisher.<ns>.<path>.desc` text only (the four
  common finishers have one in English and Portuguese; a finisher without it shows only its name).
- Stage number not decided.
