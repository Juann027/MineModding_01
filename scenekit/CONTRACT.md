# Finisher Scene Authoring Kit — contract v1

An **authoring project** (`.bbmodel`, GeckoLib Animated Model) with the two participants of a RespectCraft finisher on
the same stage. It is only for animating both together; the game receives **one clip per participant**, split by
`split_scene.py`. The combined geometry **never** goes into the game.

## Roles

| Role | Who | Prefix in the scene | Clip destination |
|---|---|---|---|
| ATTACKER | always the player (official rig `respectcraft_animated_player`) | `ATK_` | the kit's player file (e.g. `animations/player/respectcraft_authored_scenes.animation.json`), registered as a `PlayerAnimationDef` |
| VICTIM | a CustomRig of any family (strawberry, mannequin...) **or** another player (PvP) | `VIC_` | CustomRig: the `<entity>.animation.json` + the binding's `clip_overrides`; player: the same player file |

The prefixes are temporary: the manifest (`<scene>.scene.json`) stores the explicit map `name in the scene → (role,
original bone)`. Renaming, creating or deleting bones in Blockbench breaks the map (the split reports an `ERROR`).

## Stage (real Finisher Engine conventions)

* Frame of reference = px of the ATTACKER's rig; front `-Z`, `+X` = right, feet at `y = 0`.
* Player: `PlayerRenderer` draws the rig at 15/16 → 1 block = **17.0667 px**. CustomRig: 1 block = 16 / `render_scale` px.
* VICTIM at `distance` blocks in front and `lateral` to the right, facing the ATTACKER (yaw + 180 + `yaw_offset`), like
  `FinisherTestMechanic.start` / `FinisherParticipants.stage`. Distance: the spec's `stage` > the binding's `alignment` >
  the family's > automatic `max(1.15; (width A + width V)/2 + 0.25)`.
* Stage groups (not bones, `export: false`, never exported):
  * `STAGE_ATTACKER` — contains the player's rig unchanged.
  * `STAGE_VICTIM` — rotates the victim (the rotation point is computed to bring its feet to the anchor; no rig
    coordinate changes).
  * `STAGE_VICTIM_SCALE` — only when the scales differ (player × CustomRig): **one constant scale keyframe** in
    each of the scene's animations (16/15 for `render_scale` 1). It is calibration: the split recognises it and
    discards it. New animation in the scene? Copy that keyframe (or create the animation with `compose_scene.py`).
* **Visual movement × real movement:** the session holds both entities at the anchor. Animating `STAGE_*` (the entity
  walking) is an `ERROR`. Offsetting the root (`Root`/`root`) is visual and must return to zero at the end (otherwise
  `WARN`: the model "snaps" back when the clip ends).

## What is preserved

Bones, hierarchy, pivots, rotations, visibility, cubes (from/to/origin/rotation/inflate/box UV/mirror), sockets
(`socket_*`), expressions (`expr_*`), detachable parts and extras. UUIDs are new (deterministic) and unique. The
source models are only read.

**Textures:** default = an **atlas** for the authoring project only (the textures stacked 1 px = 1 UV, per-face UVs and
box UV shifted to each one's region). **The atlas is mandatory:** in Blockbench 5.2.2 the GeckoLib format has no
per-texture UV (verified in real Blockbench by CI), so `--textures multi` (separate original textures) is only useful
for diagnostics: the editor reads all of them at the project's resolution and the victim's UVs come out wrong. In-game
textures remain the originals: nothing from the scene is exported as a texture.

## Timeline (*Effects* tab → *timeline* channel)

One line = one event, **always with an owner**. Several events at the same instant = several lines in the same keyframe.

| Line | Allowed owner | Goes to |
|---|---|---|
| `@attacker hit 1..3` | attacker | `Finishers.EVENT_HIT` of the executor's clip (impact; marker for Calamidade's effects) |
| `@victim fall <strength 1..3>,<knockback>` | victim | `Finishers.EVENT_FALL` of the victim's clip (dust/thud; marker) |
| `@attacker shake a,t` / `@victim shake a,t` | one participant | `PlayerAnimations.EVENT_CAMERA_SHAKE` of **that** player's camera |
| `@attacker fov m,t` / `@victim fov m,t` | one participant | `PlayerAnimations.EVENT_CAMERA_FOV` |
| `@attacker sound <id>` (or `@victim`) | only one | `PlayerAnimations.EVENT_SOUND` (the server plays it for everyone: never on both) |
| `@victim rig:hide:<part>` · `rig:show:<part>` · `rig:reset` | CustomRig participant | timeline keyframe of the mob's clip (`RigVisuals`, server): expressions, cracks, flesh, hiding parts |
| `@victim calamidade:<effect>` | CustomRig participant | the mob's timeline keyframe (`GeoFxKeyframes`, server) |
| `@scene camera yaw,dist,height,look,fov,roll` | scene | the finisher's `CameraTrack.Key` |
| `@scene execute` | scene | marker for the real final blow: **only on the last tick** (the execution happens at the end of the scene) |
| `@<owner> note <type> <texto>` | any | report only (`grab`, `release`, `reaction`, `contact`, `expression`, `crack`, `pulp`, `hide`, `camera`, `audio`, `vfx`, `movement`, `other`) |

Rules: the same `hit`/`fall`/`sound`/instruction on two owners in the same tick is an `ERROR` (it would fire twice);
`rig:`/`calamidade:` on a player is an `ERROR` (players use `hit`/`fall` and the `FinisherFxDef`); a keyframe off the
tick grid (20 fps) is an `ERROR`; keyframes on Blockbench's *sound*/*particle* channels are an `ERROR` (they have no
owner: write the line on the timeline). Lines starting with `//` are comments; the `;` the plugin appends to the end of
each line on export is accepted. In `rig:` use an explicit swap (`hide`/`show`) in the middle of the scene: `rig:reset`
returns **all** parts to their default. The session restores the parts at the end, on cancellation and on a refused blow.

None of this is new API: these are the events the Finisher Engine already understands. Player events become ready Java
lines in the report (`.events.txt`, `export_meta.json` → `java`) for registering the finisher.

## Files

| File | Who writes it | What for |
|---|---|---|
| `scene.spec.json` | by hand | input to `compose_scene.py` (models, prefixes, entity, binding/contract, widths, stage, duration, animations, contacts) |
| `<scene>.bbmodel` | `compose_scene.py`, then Blockbench | authoring project |
| `<scene>.scene.json` | `compose_scene.py` (do not edit) | manifest: bone map, stage, parts, sockets, contacts |
| `<scene>.animation.json` | the GeckoLib plugin's *Export Animations* | **preferred** input to `split_scene.py` (keeps bezier, step, catmullrom, Molang) |
| `<anim>.attacker/victim.animation.json`, `.export_meta.json`, `.events.txt`, `.validation.txt` | `split_scene.py` | split clips (original bone names), metadata (duration, stage, events, Java) and report |

Clip names: `<participant animation_prefix><scene animation without "scene.">_<role>`, e.g.
`animation.strawberry.scene.player_vs_strawberry_demo_victim`. Duration: that of the scene animation, the same on both,
in whole ticks (the spec's `duration_ticks`).

## Spec (`scene.spec.json`)

```json
{
  "format": "respectcraft:finisher_scene", "format_version": 1,
  "name": "respectcraft_player_vs_strawberry_template",
  "animation": "scene.player_vs_strawberry",
  "animations": ["scene.player_vs_strawberry", "scene.player_vs_strawberry_demo"],
  "duration_ticks": 60,
  "attacker": {"kind": "player", "prefix": "ATK_", "bbmodel": "...", "hitbox_width": 0.6,
               "export": {"file": "respectcraft:animations/player/...json", "animation_prefix": "animation.respectcraft.player.scene."}},
  "victim": {"kind": "custom_rig", "prefix": "VIC_", "bbmodel": "...", "entity": "respectcraft:strawberry",
             "rig_id": "respectcraft:fruit_humanoid_v1", "rig": "...rig.json", "binding": "...strawberry.json",
             "geo": "respectcraft:geo/entity/strawberry.geo.json", "hitbox_width": 0.8,
             "export": {"file": "respectcraft:animations/entity/strawberry.animation.json", "animation_prefix": "animation.strawberry.scene."}},
  "stage": {"distance": null, "lateral": 0, "yaw_offset": 0},
  "contacts": [{"event": "hit", "attacker_bone": "RightHandAttachment", "victim_bone": "socket_impact_point", "max_px": 10}]
}
```

PvP: `victim.kind = "player"` with the same `.bbmodel` as the player (no scale group). Any compatible CustomRig
comes in through its `.bbmodel` + contract/binding (family, proportion and number of free bones). `hitbox_width` = width
of the collision box (`EntityType.sized`), used in the automatic distance.
