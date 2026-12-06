# Validation

The package includes `source/validate.py` and its output in `validation-results.txt`. The validator decodes the RGBA PNGs, checks declared dimensions and alpha, compares atlas crops pixel for pixel to the individual PNGs, checks atlas bounds and overlap, checks nine-slice and item anchors, and compares each animation frame to its standalone counterpart. Animation sheets contain 168 distinct frames across 15 sequences. The validator also checks primary screen layout bounds, the journal clipping area, viewport composition, and sample GUI-scale sizing.

The four screens were reviewed as pixel renders. During review, clipped compact labels and stretched frame detail were adjusted. The destination contact sheet was reviewed after replacing planet-shaped subjects with dimensional terrain and anomalies. Atlas dimensions stay at or below 512×1024 and animation sheets stay at or below 256×256.

The resolution checks model Minecraft's 320×240 minimum and integer scale clamping. The tested framebuffer sizes range from 854×480 through 3840×2160. A 1024×768 framebuffer at GUI scale 3 exercises the compact layout. Renderer integration, native font measurements with resource packs and translations, interaction, and in-game rendering remain to be verified when the Screen is wired up.
