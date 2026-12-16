# Instructions for Claude (regular chat, Chrome + `/blockbench-web-geckolib-v2`)

You are going to animate a RespectCraft **finisher scene** in Blockbench Web, in the owner's browser. You do **not**
have a terminal or access to the repository: deliver the saved project and the animation export; Claude Code splits
and integrates them afterwards. Read this kit's `README.md` and `CONTRACT.md` before you start.

## Setup

1. Use the `/blockbench-web-geckolib-v2` skill to operate Blockbench Web (<https://web.blockbench.net>) with the
   **GeckoLib Models & Animations** plugin installed. **There is no modelling this time**: animation only. Ignore the
   skill's blockout, modelling and texturing stages.
2. Open the template the owner asked for (`scenes/<scene>/<scene>.bbmodel`) with File → Open Model. Confirm the
   *GeckoLib Animated Model* format and the groups `STAGE_ATTACKER` (rig `ATK_*`) and `STAGE_VICTIM` (rig `VIC_*`).

## Inviolable rules

- Only touch **keyframes** of `ATK_*` and `VIC_*` bones and the *timeline* channel of the Effects tab.
- **Never** rename, create, delete, move or reparent bones, cubes or pivots; never edit UV or texture; never change the
  project format.
- **Never** animate `STAGE_ATTACKER`, `STAGE_VICTIM` or `STAGE_VICTIM_SCALE` (the scale keyframe that already exists on
  `STAGE_VICTIM_SCALE` is calibration: do not delete it, do not change it; for a new animation, duplicate an existing
  one to carry it over).
- Duration in multiples of 0.05 s (snapping 20); all keyframes at tick instants (0.05 s).
- Roots (`ATK_Root`, `VIC_root`) may move during the scene, but return to `0,0,0` at the end. The entity does not walk.
- Do not use the *sound* and *particle* channels: everything goes on the **timeline** channel, one line per event, with
  an owner (`@attacker`, `@victim`, `@scene`). The accepted formats are in `CONTRACT.md`; nothing outside them.
- `@scene execute` only at the scene's last instant. `rig:hide/show` only with part names from the manifest
  (`victim_parts` in the `.scene.json`; e.g. strawberry: `face_normal`, `eyes_wide`, `eyes_closed`, `brows_panic`,
  `mouth_open`, `mouth_scream`, `damage_head`, `damage_torso`, `shell`, `core`, `leaves`, `stem`, `top`, `earrings`).
  Expression = hide `face_normal` + show one eye, `brows_panic` and one mouth.
- An event has **one** owner: sound, hit and instruction never on both participants.
- Do not export geometry (*Export GeckoLib Model*): only *Export Animations*.

## Workflow

1. Select (or duplicate) the `scene.<scene>` animation; set the requested length.
2. Blocking: key poses of both at the hit instants; use `VIC_socket_impact_point` / `VIC_socket_grab_point`
   and `ATK_RightHandAttachment` / `ATK_LeftHandAttachment` to bring hand and target into contact. Then refine
   (easing/bezier).
3. Write the events on the timeline at the same instant as the contact (`@attacker hit 1..3`, camera, sounds,
   expressions...).
4. Play the animation from start to finish and take screenshots at the hits (side and top view) for the owner to
   approve.
5. Save: File → Save Project (`<scene>.bbmodel`). Export: File → Export → Export Animations (`<scene>.animation.json`).
6. Deliver **both files** to the owner, with: the animation name, the duration in ticks, the list of events (tick,
   owner, event) and any limitation or open question. Do not invent sound/effect ids: use the ones the owner gives you
   or leave a `@<owner> note audio ...`/`note vfx ...` line describing what is missing.

## What Claude Code does afterwards

`split_scene.py <scene>.scene.json --export <scene>.animation.json --animation scene.<anim> --out ...` splits the clips,
checks bones, duration, event owners and stage, and generates the report; the integration (registering the player's
clip, the victim's binding/family and the finisher) is done by Claude Code, with the owner's approval.
