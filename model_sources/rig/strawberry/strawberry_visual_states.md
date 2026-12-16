# strawberry — suggested visual states

Complements `strawberry.binding.json`. The official schema only declares parts (name, bones, `default_visible`, `detachable`); the combinations and mutual exclusions below are a convention for whoever writes the scenes. Contract timeline syntax: `rig:hide:<part>;rig:show:<part>;rig:reset` (the previous state comes back at the end of the scene).

## Default visibility
- Visible: `shell` (head_shell, torso_shell), `face_normal`, `leaves`, `stem`, `top`, `earrings`.
- Hidden: `core` (torso_core), `eyes_wide`, `eyes_closed`, `brows_panic`, `mouth_open`, `mouth_scream`, `damage_head`, `damage_torso`.

## Expressions (always hide `face_normal` first, then show one eye + brow + mouth)
| State | Timeline |
|---|---|
| Arrogant (default) | `rig:reset` |
| Shock | `rig:hide:face_normal;rig:show:eyes_wide;rig:show:brows_panic;rig:show:mouth_open;` |
| Scream | `rig:hide:face_normal;rig:show:eyes_wide;rig:show:brows_panic;rig:show:mouth_scream;` |
| Squeezed | `rig:hide:face_normal;rig:show:eyes_closed;rig:show:brows_panic;rig:show:mouth_scream;` |

Mutual exclusions: `eyes_wide` × `eyes_closed`; `mouth_open` × `mouth_scream`. The variants occupy the same place as the normal face; showing one of them without hiding `face_normal` causes overlap. The `face` plate (the face's skin) does not belong to any part and is always visible; the variants rest on it.

## Damage and shell
| State | Timeline |
|---|---|
| Cracked | `rig:show:damage_head;rig:show:damage_torso;` (with the shell visible; the cracks sit on top of the shell) |
| Peeled | `rig:hide:shell;rig:show:core;` (hides the shell of the head **and** the torso; the head's flesh is already the interior of `head`) |
| Peeled + no top | add `rig:hide:top;` to expose the chest |
| Peeled + cracked | `rig:hide:shell;rig:show:core;rig:show:damage_torso;` (the torso crack sits at abdomen height, visible on the flesh) |

Schema limit: `shell` is a single part, so you cannot peel only the torso or only the head without a new part in the family manifest.

## Notes
- Sockets: no overrides. All markers follow the contract exactly (bone pivot + offset) and stay on top of the geometry.
- Deliberately not declared: `alignment` (the scene distance is an integration decision) and `animation_file`/`clip_overrides` (there are no own animations).
- Final validation: during integration into RespectCraft (the kit's validator is not available in Blockbench).
