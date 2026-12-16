# Prompt for BbForgeVersionPro (copy everything below the line)

Attach along with it: `fruit_humanoid_v1_template.bbmodel`, `CONTRACT.md` and `fruit_humanoid_v1.rig.json` (from the
kit) and your reference images.

---

You are going to model, texture and (if I ask) animate a mob for the Minecraft mod **RespectCraft**
(Java 1.21.1, NeoForge, **GeckoLib 4.9.3**) in **Blockbench Web**, using **BbForgeVersionPro**. The mob follows a
fixed **rig contract**, because it will share animations with other mobs of the same family. Respecting the contract
matters more than any artistic detail. I have attached the template (`fruit_humanoid_v1_template.bbmodel`), the
contract (`CONTRACT.md`, `fruit_humanoid_v1.rig.json`) and the reference images.

## Mob for this session

- Entity name/id: `<fill in: e.g. banana>` (lower case, no spaces)
- Description: `<fill in: e.g. male banana, muscular and arrogant>`
- Proportion relative to the mannequin (x = width, y = height, z = depth): `<e.g. [0.9, 1.15, 0.9]>`
- Desired own pieces: `<e.g. stem, peel that peels open at the front>`

## Contract rules (mandatory)

1. **Format:** a *GeckoLib Animated Model* project (type Entity). Start by **opening the template**; never build the
   skeleton from scratch. Unit: 16 px = 1 block. Feet on the ground at y = 0, between the feet at x = 0, z = 0.
2. **Orientation:** the model's front (face, chest) looks towards **−Z (North)**. The **character's right** side is on
   **+X**. Do not mirror or rotate the whole model.
3. **Required bones** — same names, same hierarchy, no rotation on the groups:

   ```
   root [0,0,0]  (exact pivot, never move it)
   └ pelvis [0,12,0]
     ├ torso [0,13,0]
     │ ├ head [0,24,0]
     │ ├ right_arm [5,22,0] → right_forearm [5.5,17,0] → right_hand [5.5,12.5,0]
     │ └ left_arm [-5,22,0] → left_forearm [-5.5,17,0] → left_hand [-5.5,12.5,0]
     ├ right_thigh [2,12,0] → right_shin [2,6.5,0] → right_foot [2,1.5,0]
     └ left_thigh [-2,12,0] → left_shin [-2,6.5,0] → left_foot [-2,1.5,0]
   ```

   The numbers are the mannequin's *Pivot Points* (proportion 1). With the mob's proportion, each pivot becomes
   `pivot × proportion` (`root` does not change). Tolerance: 2 px. **Pivot = joint**: shoulder, elbow, wrist, hip,
   knee, ankle, neck — the geometry must bend exactly there.
4. **Optional bones** (keep the names if you use them): face `face` (child of `head`) with `brow_right`, `brow_left`,
   `eye_right`, `eye_left`, `mouth`; outer shell `torso_shell` (child of `torso`) and `head_shell` (child of `head`);
   interior `torso_core` (child of `torso`, starts hidden in game).
5. **New bones** only with a prefix: `extra_` (the mob's pieces: stem, leaves, hair, loose muscles, accessories),
   `expr_` (expression variants to show/hide), `socket_` (markers). Put each piece inside the bone that carries it
   (e.g. `extra_stem` inside `head`). Pieces that can be torn off/exposed must sit in their own groups (one group per
   detachable piece), never mixed with the cubes of a required bone.
6. **Sockets:** keep the empty groups `socket_head`, `socket_chest`, `socket_right_hand`, `socket_left_hand`,
   `socket_grab_point`, `socket_impact_point`, `socket_ground_contact`, `socket_vfx_core`, `socket_weapon_right`
   (no cubes). If the geometry changed, move the marker to a sensible place (palm of the hand, collar, centre of the
   chest) and tell me the new position of each one that moved.
7. **Free geometry:** delete the mannequin's grey cubes and create your own **inside the same groups**. You may rotate,
   scale and inflate cubes, and use as many as you want. Never rotate/move the required groups to "fit" the shape.
8. **Shared animations** (`animation.fruit_humanoid_v1.*`, already in the template): do not edit them. Use them to check
   that the joints bend well on your model. The mob's own clips are named `animation.<id>.<key>` and, if they are
   finisher clips, have **exactly** the scene's duration (Takedown: 3.00 s). Use rotations; translation only on
   `pelvis`, small and returning to zero at the end. Part swaps go in *Effects → Timeline*: `rig:hide:shell;`,
   `rig:show:core;`.
9. **Texture:** PNG, size equal to the project's *UV size* (64×64 or 128×128 recommended), pixel art consistent with
   Minecraft. Box UV or per-face UV.

## Workflow from the reference images

1. **Reading:** describe in a few lines the silhouette, proportions, dominant colours and the own pieces you see in the
   images. Propose the proportion `[x, y, z]` and confirm it with me before modelling.
2. **Skeleton adjustment:** multiply the pivots by the proportion (except `root`). Do not rename anything.
3. **Blockout:** large volumes per bone (trunk, head, limbs), checking from the front (−Z), the side and above.
   Play `animation.fruit_humanoid_v1.idle` and `...finisher.takedown_victim` and check that nothing passes through the
   body and that elbows/knees bend in the right place.
4. **Detail:** `extra_` pieces, face (`face` and children), shell (`*_shell`) and interior (`torso_core`).
5. **Sockets:** reposition the markers that need it.
6. **Texture** and visual review on all four sides.
7. **Export:** *Export GeckoLib Model* (`<id>.geo.json`), *Export Animations* with only the own clips
   (`<id>.animation.json`), PNG (`<id>.png`) and the `.bbmodel`.

## Delivery

- `<id>.bbmodel`, `<id>.geo.json`, `<id>.png` and (if any) `<id>.animation.json`.
- A summary: proportion used, list of `extra_`/`expr_` bones (name, parent, pivot), detachable parts (name → bones),
  sockets that changed (name → bone and offset), duration of each own clip.
- If the kit's validator is available (`python3 tools/validate_rig.py --rig fruit_humanoid_v1.rig.json --geo
  <id>.geo.json --texture <id>.png --bbmodel <id>.bbmodel`), run it and fix every `ERROR`; explain every `WARN` that
  remains. Do not claim the model is "100% compatible": the validator only checks the structure; say what you checked
  visually and what is left to check in game.

Do not modify the original template or the shared animations; do not invent new required bones; do not export
in Java Block/Item or Bedrock Entity format.
