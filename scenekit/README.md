# RespectCraft — Finisher Scene Authoring Kit (v1)

Animate **the player (ATTACKER) and the victim (VICTIM) together** in a single Blockbench Web project and then export
an independent clip for each. It works by hand, or through regular Claude in Chrome with the `/blockbench-web-geckolib-v2`
skill (see [`CLAUDE_CHROME.md`](CLAUDE_CHROME.md)). Splitting and integration into the mod are done afterwards by
Claude Code in the repository. Full contract: [`CONTRACT.md`](CONTRACT.md).

## Contents

| Path | What it is |
|---|---|
| `scenes/player_vs_strawberry/respectcraft_player_vs_strawberry_template.bbmodel` | player × strawberry (`respectcraft:strawberry`, the Stage 4.13.1 art model with textures, sockets, expressions and parts) |
| `scenes/player_vs_fruit_mannequin/respectcraft_player_vs_fruit_mannequin_template.bbmodel` | player × reference mannequin of the `fruit_humanoid_v1` family (starting point for any fruit in the family) |
| `scenes/dev_player_vs_mannequin_b/` | game test fixture (mannequin B, another proportion and distance 1.6): this is where the clips of the `respectcraft:dev/authoring_demo` scene came from |
| `scenes/*/…scene.json` | scene manifest (bone map, stage, parts, sockets). **Do not edit.** |
| `scenes/*/scene.spec.json` | composer input (only for recomposing) |
| `examples/*/` | example export of the technical demo: scene export, the two split clips, metadata, events and validation |
| `tools/compose_scene.py`, `tools/split_scene.py`, `tools/scenekit.py` | composer and splitter (Python 3.9+, standard library only) |

Each template has two animations: `scene.<scene>` (empty, for your finisher) and `scene.<scene>_demo` (a 3 s technical
choreography only for testing the export: hit at tick 14, expression swap, shell → flesh at tick 22, grab,
camera and the execution marker at the end). **It is not a final finisher.**

## Step by step in Blockbench Web

1. Open <https://web.blockbench.net> and install the **GeckoLib Models & Animations** plugin (File → Plugins → search
   for "GeckoLib"). Without it the project opens as a generic model and the export comes out wrong.
2. File → Open Model → choose the template's `.bbmodel`. Check: *GeckoLib Animated Model* format, both rigs, the
   victim facing the player.
3. **Animate** tab. Choose `scene.<scene>` (or create your own with *Duplicate* from it: the duplicate carries the
   `STAGE_VICTIM_SCALE` calibration keyframe). Duration = the finisher's, in multiples of 0.05 s (20 ticks per second);
   leave *snapping* at 20.
4. Animate **only `ATK_*` and `VIC_*` bones**: rotation, position and scale; easing, bezier, step and Molang are all
   fine. Do not touch bones, pivots, cubes or names (the scene map breaks). Do not animate `STAGE_*` (that would be the
   entity walking; the session does not move entities). Root offsets (`ATK_Root`, `VIC_root`) must return to zero at
   the end.
5. Events: Animate tab → *Effects* → **timeline** channel, one keyframe at the instant, one line per event, always with
   an owner (`@attacker`, `@victim`, `@scene`). Examples:
   ```
   @attacker hit 2
   @attacker sound respectcraft:finisher.whoosh
   @victim rig:hide:face_normal;rig:show:eyes_wide;rig:show:brows_panic;rig:show:mouth_open
   @victim rig:hide:shell;rig:show:core;rig:show:damage_torso
   @scene camera 75,3.0,1.2,1.0,0.95,-2
   @attacker note grab LeftHandAttachment -> victim socket_grab_point
   @scene execute
   ```
   Full list and owner rules in [`CONTRACT.md`](CONTRACT.md#timeline-effects-tab--timeline-channel). To *see* an
   expression in the editor, toggle the visibility (eye icon) of the `VIC_expr_*`/`VIC_face`... groups — in game the
   swap is done by the `rig:` line (the manifest lists the groups of each part).
6. Contact: use the `VIC_socket_*` groups (impact, grab, hands, head...) and `ATK_RightHandAttachment` /
   `ATK_LeftHandAttachment` as visual targets for the hits.
7. Save: File → Save Project (`.bbmodel`). Export: File → Export → **Export Animations** (GeckoLib) → one
   `.animation.json` with all of the scene's animations. Deliver **both files** (project + export) for splitting.
8. Never use *Export GeckoLib Model* / *Export Geometry* on this project: the combined geometry does not go into the game.

## Split and integrate (terminal, Claude Code)

In the repository the tools live in `tools/scenekit/`; in the ZIP, in `tools/` (same commands).

```bash
python3 tools/scenekit/split_scene.py scenekit/scenes/player_vs_strawberry/respectcraft_player_vs_strawberry_template.scene.json \
  --export my_scene.animation.json --animation scene.player_vs_strawberry --out build/scenekit/out
```

Output: `<anim>.attacker.animation.json` and `<anim>.victim.animation.json` (original bone names, keyframes as the
plugin exported them, no second axis conversion), `<anim>.export_meta.json` (duration, stage, events, Java lines),
`<anim>.events.txt` and `<anim>.validation.txt`. Exit code 1 = there is an `ERROR` (nothing is silently discarded).
Without the export, `--bbmodel projeto.bbmodel` compiles the project itself (linear/easing keyframes only; anything
else becomes an ERROR). `--install src/main/resources` writes/merges the clips into the spec's target files, refusing
files from other generators (combat library, rig kit), sources and files edited outside the kit. Then: register the
player's clip (`PlayerAnimationDef` with the events from the report), the victim binding's `clip_overrides` (or the
family clip) and the `FinisherDef` — at the owner's request.

## Recompose (another victim, distance, duration)

```bash
python3 tools/scenekit/compose_scene.py scenekit/scenes/player_vs_fruit_mannequin/scene.spec.json --out build/scenekit \
  --name my_fruit_scene [--distance 1.4] [--duration 80] [--textures multi]
```

Change `victim.bbmodel`/`binding`/`entity`/`hitbox_width` in the spec for any compatible CustomRig; for PvP use
`victim.kind = "player"` with the player's `.bbmodel`.
