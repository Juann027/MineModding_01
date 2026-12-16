# Holographic UI Phenomena — contract (Stage 4.16.1)

**Visual-only** modifiers for the holographic interface. Nothing here changes game state, the character sheet, quests or
notices; the real text is never altered (corruption is a copy used only for drawing).

## Parts

| Part | Role |
|---|---|
| `ui.HoloPhenomenaRules` | Pure (in `SelfTest`): ids, spec parsing, time envelope, safety limits, visual text corruption, deterministic noise. |
| `client.holo.HoloPhenomena` | Registry (`register(id, Modifier)`), active sources, `apply(Look, notice, age)` and `overlay(...)` (rectangles on top of the panel). |
| `HoloCinematic`, `HoloToasts`, `QuestTrackerHud`, `HoloMenu` | Build a `Look`, call `apply` and draw; the menu draws the `overlay` in the regular 3D pass (WORLD and SCREEN). |
| `TimeWarpClient.holoStrength()` | `time_warp` intensity from the already-synced exposure stage (0 outside the dimension). |

## Phenomena

`static` (noise lines), `glitch` (offset and corruption blocks in bursts, swapped letters),
`haunted` (violet fog, slow breathing), `danger` (red theme), `low_power` (dims, small dropouts),
`time_warp` (teal, rippling; interference from INSTABILITY on, swapped letters at CRITICAL).

## Specification

`[phenomenon:|preview:]<id>[@intensity][/seconds]`: intensity 0..1 (default 0.6), seconds 0..60 (0 = for as long as the
source lasts). Unknown ids (e.g. `phenomenon:none`) are ignored. In `HoloNotice.modifiers` (max. 4):
`phenomenon:*` applies to that notice; `preview:*` also turns the phenomenon on in the K menu for the given time.

## Composition

Per-frame order: ambient (Time Warp) → temporary (preview/command; max. 8, the oldest is dropped) → the notice's ids.
`Look` fields combine by maximum (tint, fog, interference, dimming) or by sum (offsets);
opacity is multiplied.

## Rules

- **Hitboxes:** the menu never moves panels or content; phenomena are rectangles in the panel's frame of reference, on
  top. Offsets (`offsetX/Y`) only on cards and windows (non-interactive).
- **Accessibility:** `phenomenaIntensity` (client config, 0 = off); reduced motion = no offset, burst or swapped
  letters; high contrast = intensity ≤ 0.4 and text never corrupted.
- **No flashing:** opacity drops by at most 35%; nothing alternates faster than ~3 Hz (the noise lines change position,
  at low alpha). No fullscreen pass and no new framebuffer; `Look` is reused in the menu and on the cards.
- **Cleanup:** logout (`HoloClient`), level/dimension change (detected in `apply`) and when the duration ends.

## Command

`/respectcraft notice phenomena` lists the ids. `/respectcraft notice phenomenon <id> [seconds] [intensity] [players]`
(permission 2; default 6 s, 0.6; no players = whoever ran it) sends a sample notice (window + card) with the phenomenon
and turns it on in the K menu for the same time.

## New phenomenon

`HoloPhenomena.register("<id>", (look, strength, time) -> ...)` + the id in `HoloPhenomenaRules.IDS` (for the command
and parsing) + `notice.respectcraft.phenomenon.<id>` in `en_us.json`. Respect `look.motion` and `look.highContrast`.
