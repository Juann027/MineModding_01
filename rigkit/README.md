# RespectCraft Rig Kit (Blockbench Development Kit)

A kit for producing mob models, textures and animations **outside the repository** (Blockbench Web) that are compatible
with RespectCraft's Custom Rig Framework (Stage 4.12), and delivering them ready to integrate. Available family:
**`respectcraft:fruit_humanoid_v1`** (reference humanoid for the future anthropomorphic fruits).

```
rigkit/
├── README.md                          ← this guide (production + integration)
├── BBFORGE_PROMPT.md                  ← ready-made prompt for another Claude conversation with BbForgeVersionPro
├── tools/                             ← (in the ZIP) validate_rig.py + rigkit.py
└── fruit_humanoid_v1/
    ├── CONTRACT.md                    ← technical contract: bones, pivots, axes, sockets, parts, rules
    ├── fruit_humanoid_v1.rig.json     ← machine-readable contract (the same one the mod reads)
    ├── fruit_humanoid_v1_template.bbmodel  ← editable TEMPLATE (mannequin + shared animations)
    ├── reference/                     ← export of the template (geo, png, animations) for comparison
    └── examples/banana.binding.example.json ← example entity manifest
```

In the repository the validator lives in `tools/rigkit/` and the ZIP is built by `python3 tools/rigkit/package_kit.py`.

## Part 1 — Production in Blockbench Web

**Setup (once):** open <https://web.blockbench.net>, go to *File → Plugins → Available* and install
**"GeckoLib Animation Utils"** (the template uses the *GeckoLib Animated Model* format). Without the plugin the file
does not open in the right format.

1. *File → Open Model* → `fruit_humanoid_v1_template.bbmodel`. Save it under another name right at the start
   (*File → Save Model*, e.g. `banana.bbmodel`) and, in *File → Project*, change *Model Identifier* to the entity's
   name (`banana`).
2. **Do not touch the required groups** (see the tree in `CONTRACT.md` §2): name, parent and *Pivot Point* stay as
   they are (or × the proportion you choose, §6). To change the shape, **delete the mannequin's grey cubes and create
   your own inside the same group**. You may rotate/scale cubes freely; do not rotate the required groups.
3. The front is **north (−Z)**: the model's face looks at the "North" camera. The **right** arm is on **+X**.
4. Your own pieces (stem, leaf crown, hair, accessories): new groups with the **`extra_`** prefix, inside the group
   that carries them (e.g. `extra_crown` inside `head`).
5. Skin/outer layer → cubes inside `torso_shell` / `head_shell`. Interior (flesh, core) → `torso_core`
   (starts hidden in game). Face variants → `expr_*` groups inside `face`.
6. Sockets: the empty `socket_*` groups mark hands, grab point, impact point, etc. If the geometry changed a lot
   (bigger hands, chest further forward), **drag the marker** to the right place and note it in the binding (`sockets`).
7. Texture: the template's *Texture* is only a colour reference; paint your own (or create another), keeping the PNG
   size equal to the project's *UV size*.
8. Animations: the shared ones already come in the template (`animation.fruit_humanoid_v1.*`) so you can check how
   your model looks with them — **do not edit them for a single model**. For a clip of your own, create
   `animation.<entity>.<key>` with the **same duration** as the scene (Takedown = 3.00 s). Part swaps:
   *Animation → Effects → Timeline* with `rig:hide:shell;` / `rig:show:core;` / `rig:reset;`.
9. Export (*File → Export*):
   - *Export GeckoLib Model* → `<entity>.geo.json`
   - *Export Animations* (only if there are clips of your own; delete the shared ones first, or use a separate file)
     → `<entity>.animation.json`
   - the texture PNG → `<entity>.png`
   - the `.bbmodel` (source)
10. Check with the validator (Part 3) and deliver: `.bbmodel`, `.geo.json`, `.png`, `.animation.json` (if any) and the
    filled-in binding.

**Starting from reference images:** use the workflow in `BBFORGE_PROMPT.md` (silhouette blockout over the mannequin →
joint check → details → texture → validator).

## Part 2 — Integration into RespectCraft (developer)

For each new entity of the family:

1. Copy the files into `src/main/resources/assets/respectcraft/`:
   `geo/entity/<e>.geo.json`, `textures/entity/<e>.png`, `animations/entity/<e>.animation.json` (optional).
2. Create the binding `rigs/entities/<e>.json` (template: `fruit_humanoid_v1/examples/banana.binding.example.json`):
   proportion, `extra_` bones, own parts and sockets, alignment, capabilities and `clip_overrides`.
3. Register the entity type in `registry.ModEntities` (extend `entity.rig.CustomRigMob`, like `entity.fruit.StrawberryEntity`: a
   `main` controller with the family's `idle` and `triggerableAnim` for `CustomRigRegistry.GLOBAL.triggerables(binding)`; the subclass
   only defines AI and attributes), its attributes and, on the client, the generic renderer:
   `event.registerEntityRenderer(TYPE, ctx -> new RigGeoRenderer<>(ctx, id))`.
4. Bind the family in `rig.Rigs.bootstrap()`: `bind(RespectCraft.id("<e>"))`.
5. Validate: `python3 tools/rigkit/validate_rig.py --repo`, `./gradlew build`, `bash .github/scripts/server-smoke-test.sh`
   (SelfTest) and, in game, `/respectcraft rig clips @e[type=respectcraft:<e>,limit=1]`.

Finishers: a clip for the whole family goes in `FinisherDef.withRigClip(new FinisherRigs.Clip(family, papel,
chave))`; participant requirements (family, capabilities, type, tag, required animated clip) go in
`withRigRequirement(...)`. Resolution order for a mob's clip: the finisher's explicit clip for the type →
binding override → family clip → hold still (which a `requiresClip` requirement refuses **before** the scene).
Bosses still follow the usual rule: a regular finisher never executes a boss, rigged or not.

## Part 3 — Validator

Python 3.9+, no dependencies. It only reads files.

```bash
python3 tools/validate_rig.py --rig fruit_humanoid_v1/fruit_humanoid_v1.rig.json \
    --geo banana.geo.json --texture banana.png --anim banana.animation.json \
    --bbmodel banana.bbmodel --binding banana.json
```

```bash
python3 tools/validate_rig.py --rig fruit_humanoid_v1/fruit_humanoid_v1.rig.json \
    --shared-anim fruit_humanoid_v1/reference/fruit_humanoid_v1.animation.json
```

In the repository: `python3 tools/rigkit/validate_rig.py --repo` (all families and bindings) and
`python3 tools/rigkit/test_rigkit.py` (deliberately broken cases).

Output by level:

| Level | Meaning |
|---|---|
| `ERROR` | blocks integration (missing required bone, wrong hierarchy, left/right swapped, wrong duration…) |
| `WARN` | possible incompatibility (pivot outside tolerance, bone without a prefix, texture of a different size…) |
| `OK` | valid optional feature found (expressions, shell/core, sockets, declared extras) |
| `CHECK` | only visual inspection can settle it — **the validator never declares visual compatibility** |

Example (missing required bone and shifted pivot):

```
== banana.geo.json
  ERROR bones: required bone right_hand is missing (right wrist)
  WARN  pivots: right_forearm pivot [5.5, 21, 0] is 4.00 px from expected [5.5, 17, 0] (contract x proportion [1, 1, 1], tolerance 2.0 px): shared animations will bend at a different joint
  OK    parts: part shell present (visible by default)
  CHECK visual: play every shared animation on THIS model: joints bend where the geometry bends, ...
  -> NOT COMPATIBLE: 1 error(s), 1 warning(s). Visual compatibility is NOT verified by this tool (see CHECK items).
```

## In-game test commands (permission level 2)

| Command | Expected result |
|---|---|
| `/respectcraft rig list` | `respectcraft:fruit_humanoid_v1 v1: 25 bones (16 required), 9 sockets, 2 parts, 3 shared animations; bound: [...]` |
| `/respectcraft rig fixtures` | summons the two test mannequins in front of the player |
| `/respectcraft rig inspect <entity>` | family, proportion, capabilities, part state, sockets in the world (rest pose); `none` for a mob without a rig |
| `/respectcraft rig clips <entity>` | per finisher and role: `PLAYER`/`ENTITY`/`BINDING`/`FAMILY`/`HOLD` + animation, or `REFUSED (reason)` |
| `/respectcraft rig check <executor> <target>` | the same query made at scene start (bosses, PvP, rigs) for each finisher: `ELIGIBLE` or the reason |
| `/respectcraft rig part <entity> <part> hide\|show`, `... reset` | temporary, synchronised visual swap (`Rig parts of ...: {shell=false}`) |
| `/respectcraft rig demo <target>` | parts test scene (outside the catalogue) against the target, under the `admin finisher` rules |
| `/respectcraft admin finisher <executor> <target> respectcraft:takedown` | Takedown: mannequin A plays its own override, B plays the family clip |
