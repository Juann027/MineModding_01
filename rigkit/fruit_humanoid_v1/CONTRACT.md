# Technical contract — `respectcraft:fruit_humanoid_v1` (version 1)

Reference humanoid family of RespectCraft's Custom Rig Framework (Stage 4.12). It is the base for anthropomorphic
mobs (the future fruits) that **share animations**. The source of truth is the manifest
[`fruit_humanoid_v1.rig.json`](fruit_humanoid_v1.rig.json) (the same file the mod reads and the validator checks);
this document only explains it. If the two disagree, the `.rig.json` wins.

Export target: **Blockbench (Web or desktop) + the "GeckoLib Animation Utils" plugin**, format
**GeckoLib Animated Model** (type *Entity*), consumed by **GeckoLib 4.9.3** on Minecraft 1.21.1 / NeoForge.

## 1. Units, axes and orientation

| Item | Value |
|---|---|
| Unit | Blockbench pixel; **16 px = 1 block** |
| Origin | `root` at `[0, 0, 0]` = ground, between the feet (entity position) |
| Up | +Y |
| **Model front** | **−Z (north in Blockbench)**: the face looks towards −Z |
| Model right | **+X** (the right arm is on positive X in Blockbench) |
| Reference height | 32 px (2.0 blocks) to the top of the head |
| In-game scale | 1:1 (`render_scale` 1.0); change it in the binding, not in the model |

The exported `.geo.json` stores X **mirrored** (Bedrock/GeckoLib convention): the right arm shows a negative X pivot
in the file. This is normal; the validator un-mirrors it before comparing. Keyframes are also mirrored on export
(X and Y rotation, X position) — the plugin does this by itself, do not correct it by hand.

## 2. Bone tree

```
└── root  (REQ) pivot [0, 0, 0]
    └── pelvis  (REQ) pivot [0, 12, 0]
        ├── torso  (REQ) pivot [0, 13, 0]
        │   ├── head  (REQ) pivot [0, 24, 0]
        │   │   ├── face  (opt) pivot [0, 28, -4]
        │   │   │   ├── brow_right  (opt) pivot [1.5, 30, -4]
        │   │   │   ├── brow_left  (opt) pivot [-1.5, 30, -4]
        │   │   │   ├── eye_right  (opt) pivot [1.5, 28.5, -4]
        │   │   │   ├── eye_left  (opt) pivot [-1.5, 28.5, -4]
        │   │   │   └── mouth  (opt) pivot [0, 26, -4]
        │   │   └── head_shell  (opt) pivot [0, 24, 0]
        │   ├── torso_shell  (opt) pivot [0, 13, 0]
        │   ├── torso_core  (opt) pivot [0, 13, 0]
        │   ├── right_arm  (REQ) pivot [5, 22, 0]
        │   │   └── right_forearm  (REQ) pivot [5.5, 17, 0]
        │   │       └── right_hand  (REQ) pivot [5.5, 12.5, 0]
        │   └── left_arm  (REQ) pivot [-5, 22, 0]
        │       └── left_forearm  (REQ) pivot [-5.5, 17, 0]
        │           └── left_hand  (REQ) pivot [-5.5, 12.5, 0]
        ├── right_thigh  (REQ) pivot [2, 12, 0]
        │   └── right_shin  (REQ) pivot [2, 6.5, 0]
        │       └── right_foot  (REQ) pivot [2, 1.5, 0]
        └── left_thigh  (REQ) pivot [-2, 12, 0]
            └── left_shin  (REQ) pivot [-2, 6.5, 0]
                └── left_foot  (REQ) pivot [-2, 1.5, 0]
```

Pivots are in Blockbench coordinates (the group's *Pivot Point* field). Names are **exact** (lower case,
`snake_case`). Each pivot is the **joint**: shoulder, elbow, wrist, hip, knee, ankle, neck.

| Bone | Required | Role |
|---|---|---|
| `root` | yes, **exact pivot** | entity origin; shared animations never animate it |
| `pelvis` | yes | hip/centre of mass; the **only** bone shared animations may translate |
| `torso` | yes | waist; carries chest, arms and head |
| `head` | yes | neck |
| `right_arm` / `left_arm` | yes | shoulders |
| `right_forearm` / `left_forearm` | yes | elbows |
| `right_hand` / `left_hand` | yes | wrists |
| `right_thigh` / `left_thigh` | yes | hips |
| `right_shin` / `left_shin` | yes | knees |
| `right_foot` / `left_foot` | yes | ankles |
| `face`, `brow_*`, `eye_*`, `mouth` | no | facial expressions (small rotation/position, scale) |
| `head_shell`, `torso_shell` | no | **`shell` part**: outer layer (peel, skin, plate) — visible by default, detachable |
| `torso_core` | no | **`core` part**: inner component (flesh, reactor) — hidden by default |

Required bones **may have no cubes** (empty joint). Optional bones may be missing: whatever animates them is
ignored by GeckoLib on that model.

## 3. Free bones (what each model may add)

Every new bone needs one of these prefixes (otherwise the validator warns, and the mod refuses it in the binding):

- `extra_` — the model's own components (e.g. the pineapple's `extra_crown`, `extra_stem`, `extra_hair_01`). They may
  sit under any bone. Shared animations never touch them; declare them in `extra_bones` in the binding.
- `socket_` — socket markers (**empty** bones, see §5).
- `expr_` — expression variants (e.g. `expr_mouth_open`, `expr_mouth_smirk`) to show/hide as parts.

## 4. Manipulable parts (hide / reveal / detach)

| Part | Bones | Default | Detachable |
|---|---|---|---|
| `shell` | `torso_shell`, `head_shell` | visible | yes |
| `core` | `torso_core` | hidden | no |

Hiding a bone also hides its children (GeckoLib `setHidden`). Put the shell geometry **inside**
`*_shell` and the interior geometry **inside** `torso_core`; the "normal" body stays in the required bones. A model's
new parts (e.g. `leaf` → `extra_leaf`) go in the binding (`parts`). A part may **never** contain a required bone.

In game the swap is visual only, synchronised and temporary: animations may request `rig:hide:<part>`,
`rig:show:<part>` or `rig:reset` on the *timeline* (Effects → Timeline in Blockbench, for example
`rig:hide:shell;rig:show:core;`). When the scene ends (or is cancelled) the mod restores the previous state.

## 5. Sockets (semantic points)

| Socket | Bone | Offset (px) | Use |
|---|---|---|---|
| `head` | head | [0, 4, 0] | top/centre of the head |
| `chest` | torso | [0, 6, −2.5] | chest (front) |
| `right_hand` / `left_hand` | *_hand | [0, −2, 0] | palm (hold, grab) |
| `grab_point` | torso | [0, 8, −2] | collar, where the executor grabs |
| `impact_point` | torso | [0, 5, −3] | where the blow lands (impact particles) |
| `ground_contact` | root | [0, 0, 0] | contact with the ground |
| `vfx_core` | torso | [0, 4, 0] | core effect emission |
| `weapon_right` | right_hand | [0, −3, −1] | weapon mount |

Position = bone pivot + offset (both × the model's proportion). Optional markers: an **empty** group
`socket_<name>` that is a child of the bone, with its pivot at the socket position (the template already has all of
them). Blockbench locators do not work: GeckoLib 4.9.3 reads them but does not carry them into the model. If your model
needs a socket somewhere else, move the marker and declare the override in `sockets` in the binding.

**Server × client.** The server only knows the **rest pose** (GeckoLib does not run animations on the server):
socket in the world = entity position + rest pose rotated by the body. Used for effects and alignment, never for
exact damage or collision. The **animated** pose only exists on the client (`GeoBone.getWorldPosition()` of the markers,
visual only).

## 6. Different proportions (fruits with distinct shapes)

Each model declares `proportion: [sx, sy, sz]` in the binding: the expected pivots are the contract's × proportion
(`root` never scales). Examples: tall, thin banana `[0.9, 1.15, 0.9]`; wide watermelon `[1.4, 1.0, 1.3]`.

Rules so contact in finishers does not break:

1. **Pivots at the joints** (± `pivot_tolerance` = 2 px after proportion). The shape around them is free.
2. Shared animations use **rotations**; translation only on `pelvis`, small and returning to zero.
3. The scene's stage (executor–victim distance) is per model: `alignment.distance` in the binding (e.g. watermelon 1.6).
4. Hands and hit points per model: move the `socket_*` markers and/or declare `sockets` in the binding.
5. The collision box (entity width/height) follows the silhouette; the validator warns if the model's height
   is more than 20% away from `32 × sy`.

What does **not** exist: automatic retargeting. If the shared animation does not look good on a model, make a clip
of its own (`clip_overrides`) — compatibility is always explicit.

## 7. Textures and UV

- RGBA PNG; any size (a multiple of 16 is recommended: 64×64, 128×128). The size declared in the geo
  (`texture_width/height`, *Project → UV size*) must equal the PNG's.
- Box UV or per-face UV, both work. No animated textures (the mod does not use `.mcmeta` on entities).
- Glowing parts: `nome_glowmask.png` only if the mob's renderer asks for it (not a family default).
- One file per model: `textures/entity/<entity>.png`.

## 8. Animations

- Names: shared ones `animation.fruit_humanoid_v1.<key>`; a model's own
  `animation.<entity>.<key>` (e.g. `animation.banana.takedown_victim`).
- Currently shared (file `animations/rig/fruit_humanoid_v1.animation.json`):

  | Key | Duration | Loop | Use |
  |---|---|---|---|
  | `idle` | 40 ticks (2 s) | yes | standing still |
  | `finisher.takedown_victim` | 60 ticks (3 s) | no | Takedown victim (hits at 0.7 / 1.3 / 2.2 s) |
  | `finisher.demo_peel` | 60 ticks (3 s) | no | parts test scene (shell/core swap at 1.1 s) |

- A finisher clip has **exactly** the scene's duration (the mod refuses the scene otherwise).
- 20 ticks = 1 s. The family's GeckoLib controller: **`main`** (the mob registers the animations as triggers on it).
- Shared animations only animate the bones in `shared_animation_bones` (all required ones except `root`, plus
  the face bones).

## 9. Export for GeckoLib 4.9.3

1. *File → Export → Export GeckoLib Model* → `geo/entity/<entity>.geo.json`.
2. *Animation → Export Animations* → `animations/entity/<entity>.animation.json` (own clips only).
3. *Texture → Save As* → `textures/entity/<entity>.png`.
4. Keep the `.bbmodel` (editable source).
5. Run the validator (see the kit's README) and deliver the four files + the binding.

## 10. Free to change × breaks compatibility

**Free:** all geometry (cubes, sizes, cube rotation, inflate), colours and texture, UV, as many cubes as you like
in each bone, `extra_`/`expr_`/`socket_` bones, proportion (declared), socket marker positions (with an
override), own animations, initial rotation of **optional** bones.

**Breaks (the validator reports an error):** renaming or removing a required bone; changing a required bone's parent;
moving the `root` pivot; swapping left and right / turning the model to face +Z; a finisher clip whose duration differs
from the scene's; a part containing a required bone; an extra bone without a prefix in the binding.

**Degrades (warning):** joint pivot outside tolerance; optional bone under another parent; shared animation
translating a bone other than `pelvis`; height very different from the proportion; texture size different from the geo;
initial rotation on a required bone (shared animations add to it — avoid this).

Changes that break the contract become a **new version** (`contract_version`, or a `..._v2` family).
