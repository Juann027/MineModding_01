# RespectCraft Arcane Dimensional UI Asset Kit V1

Original pixel art for the Dimension Rifter workstation screen. Target Minecraft Java 1.21.1, NeoForge, Java 21.

- Start with the four screen mockups and the destination contact sheet in `previews/`.
- Use the individual RGBA textures in `assets/` or the three packed pages in `atlases/`.
- Read `manifests/assets.json` for source rectangles, anchors, dimensions and slice margins. Read `layouts.json` for the standard and compact screens. Read `animations.json` for animation frames and timing.
- `sequences/` contains the same animation frames as standalone PNGs for editing or inspection. The runtime needs only the sheets.
- `source/` contains the deterministic Pillow build and a validator. From the package root, run `python source/build.py` and then `python source/validate.py`. Rebuilding the mockups requires Pillow and the DejaVu Serif Bold, DejaVu Sans and DejaVu Sans Mono fonts in the Linux locations used by the script.

Mockup labels, destination names, discovery percentages and access states illustrate the design. The library describes visual templates. It does not establish the existence of those destinations or prescribe gameplay rules.
