# Snowberry

A client-side Fabric mod that searches the chunks you have loaded for configurable
block patterns and highlights every match with its minimal bounding box, optionally
through walls.

## Features

- Define **presets** made of relative block offsets and block ids.
- Matches are found in all client-loaded chunks (the search never forces chunks to load).
- Each match is highlighted with an always-on-top wireframe box around its minimal bounding box.
- Presets only match by block id; block state properties (facing, axis, ...) are ignored.
- Scanning is sliced at chunk-section granularity and scheduled against a per-tick time budget.
- Updates incrementally when chunks load/unload or blocks change; only affected sections are queued.
- The anchor entry is chosen automatically per session from block frequencies in the sections around the player
  (using section palette counts); the configured anchor is only a tie-break.
- Reaching `maxMatchesPerPreset` is tracked per preset and shown as a `*` next to that preset's match count.
- Global settings and presets are stored in `config/snowberry.json`.
- In-game GUI (default key `B`, rebind under Controls → Misc) to manage presets and settings.
- The preset list can be searched live by name, id or block id; each row shows entry count,
  match count and truncation state, and supports enable/disable, edit, copy and delete.
- Entries can pick a block through a searchable block picker that shows localized names,
  namespaces and recently used blocks, instead of typing ids by hand.
- The block picker can also enter **Pick in world**: aim at any block and press the confirm key
  (default `H`) to write that block into the entry; `Esc` cancels.
- **Select region** lets you pick two block corners with the crosshair. All non-air blocks in the
  selected box become preset entries (offsets relative to the box minimum corner). The capture
  only reads already-loaded chunks and is rejected if the selection is larger than 32768 blocks
  or contains more than 2048 non-air blocks.
- A **Results** screen groups matches by preset and shows coordinates and distance. Each match can
  be hidden/shown individually, and its coordinates can be copied.
- **Clear results** clears the current matches and pauses scanning until **Search again** is pressed.
- A compact HUD in the top-left shows total visible matches, hidden count, nearest match distance,
  per-preset counts and truncation markers. It can be turned off in **Settings**.
- Preset **Edit** and **New preset** open the interactive 3D editor rendered with real vanilla block
  models using perspective projection. A **Classic Editor** button inside it opens the original
  metadata/entry editor; both views share the same working copy. Drag to rotate, right-drag to pan,
  scroll to zoom, and use **Mode: Select** for click-selection plus **Replace**, **Remove**,
  **Anchor**, **Undo** and **Redo**. In **Mode: Place**, right-click places the current block tile
  directly, left-click deletes the hovered block, and translucent face/ground-cell
  overlays show the placement target. The **Layer** button cycles between all layers and each
  individual Y layer. Selected blocks are outlined in cyan and the configured anchor entry in white.
  The camera stays fixed while blocks are placed or edited; **Reset view** refits it to the current
  pattern. Leaving either editor with unsaved changes prompts to **Save**, **Discard** or **Cancel**.
  `Delete`/`Backspace`, `Ctrl+Z`, `Ctrl+Y` and `Ctrl+Shift+Z` work as editing shortcuts.

## Usage

1. Press `B` in game (or click the key binding in the controls menu).
2. Search the preset list by name/id/block id, or click **New preset**. Both **Edit** and **New preset**
   open the 3D editor first.
3. In the 3D editor click **Classic Editor** to edit the id, name, color and entries. Each entry has:
   - `X`, `Y`, `Z`: its offset within the pattern;
   - `block`: a block id such as `minecraft:obsidian`.
   Use **Pick** to choose a block from the searchable icon-grid block picker (recently used blocks are shown first),
   or click **Pick in world** in that picker and press the confirm key (default `H`) while aiming at a block.
4. **Anchor** selects the entry used when several entries tie for rarity; the scanner
   automatically picks the rarest entry block present in a sample of loaded sections.
5. Save: use **Save** in the Classic Editor, or leave the 3D editor and choose **Save** in the
   unsaved-changes prompt. Matching is direct: all entries must be present at the translated positions.
   The highlighted box is the smallest axis-aligned box containing the matched entries.
6. Use **Settings** to toggle scanning/through-wall drawing and tune the scan budget,
   result cap, render range and line width. The HUD can also be toggled here.
7. Each preset row also offers **Copy** (creates a unique `<id>_copy` duplicate) and **Delete**.
8. Click **Select region** in the editor, aim at two corners of the desired box and press the
   confirm key (default `H`) at each corner. The editor replaces the current entries with the
   captured non-air blocks; save to keep them. `Esc` cancels the capture.
9. Open **Results** from the preset list to review matches by preset. Use **Hide**/**Show** per
   match or **Copy** to copy its coordinates. **Clear results** clears the matches and pauses
   scanning; use **Search again** to rescan loaded chunks.
10. **Edit** or **New preset** opens the 3D editor directly; use **Classic Editor** to switch to the
    original editor. Drag to rotate, right-drag to pan and scroll to zoom. In **Mode: Select**, click
    a block to select it (cyan outline), then use **Replace**, **Remove** or **Anchor**. Switch to
    **Mode: Place** to right-click place the block shown on the sidebar's block tile (icon + short
    name); left-click deletes the hovered block. Block faces and ground cells show translucent
    placement overlays. Clicking the block tile opens the icon-grid picker once and the chosen block
    is reused for subsequent placements. **Undo**/**Redo** restore preview edits (also `Ctrl+Z`/`Ctrl+Y`), and
    `Delete`/`Backspace` removes the selected entry. Use **Layer** to cycle All → each Y → All.
    Leaving either view with unsaved changes prompts to Save, Discard or Cancel.

The **Reload file** button re-reads `config/snowberry.json`, which is useful if you
edited it by hand. Editing through the GUI saves the file automatically.

## Configuration

The file is created on first launch at `config/snowberry.json`. Presets are global
(shared by all worlds and servers), and match results are recomputed for each session.

```json
{
  "schemaVersion": 1,
  "settings": {
    "enabled": true,
    "throughWalls": true,
    "showHud": true,
    "scanBudgetMs": 2.0,
    "maxMatchesPerPreset": 256,
    "renderRange": 256.0,
    "lineWidth": 2.0
  },
  "presets": [
    {
      "id": "obsidian_square",
      "name": "Obsidian 2x2",
      "enabled": true,
      "color": "#FFD24A",
      "anchorEntry": 0,
      "entries": [
        { "x": 0, "y": 0, "z": 0, "block": "minecraft:obsidian" },
        { "x": 1, "y": 0, "z": 0, "block": "minecraft:obsidian" },
        { "x": 0, "y": 0, "z": 1, "block": "minecraft:obsidian" },
        { "x": 1, "y": 0, "z": 1, "block": "minecraft:obsidian" }
      ]
    }
  ]
}
```

Notes:

- `scanBudgetMs` is the time spent scanning chunks in each client tick (0.5–20 ms).
- `maxMatchesPerPreset` caps stored matches (1–10000); excess matches are ignored and the preset
  is marked with `*` in the preset list. The flag resets on the next full rescan.
- `renderRange` hides boxes whose center is farther than this many blocks from the camera (16–2048).
- `lineWidth` is the stroke width of the box (1–10).
- `throughWalls` toggles always-on-top box drawing; `showHud` toggles the top-left HUD.
- Colors are `#RRGGBB` or `#AARRGGBB`.
- A preset needs at least one non-air block. If the chosen anchor entry is air, the first
  non-air entry is used as the scan anchor automatically.
- Patterns only match when every required position is in a loaded chunk; matches near
  still-loading chunk borders appear once those chunks are loaded.
- The GUI stores the most recently picked block ids in `recentBlocks` for the block picker.
- Hiding a match only suppresses its box and its HUD count; the match stays in the result list.
  Hidden flags are cleared by a full rescan (config reload, level change, or Search again).
- The 3D and Classic editors are two views of one edit session and share the same working copy;
  switching between them does not save. Use **Save** in the Classic Editor or the unsaved-changes
  prompt when leaving 3D to write changes to the config file.
- The 3D preview uses each block's default state and does not yet handle every block-entity/special
  model. It shows one block per coordinate; if a preset contains duplicate coordinates, only the
  last visible entry for that coordinate is edited from the 3D view.
- The preview uses perspective projection and no longer draws a bounding-box wireframe; the selected
  block and configured anchor entry are outlined.
- Preview camera framing is captured when the preview opens; adding, removing or replacing blocks
  does not recenter or auto-zoom the view. **Reset view** refits the camera to the current pattern.
- The anchor outline follows the preset's configured anchor entry; the scanner may automatically
  choose a different anchor at runtime.
- In **Mode: Place** the ground grid sits at the current Y layer, or at the base layer when no layer
  is selected. Right-clicking outside the grid or an occupied cell does nothing.
- The menu key defaults to `B` and the world-selection confirm key defaults to `H`; both can be
  changed under Controls → Misc. (`P` is used by vanilla for the Other Players screen.)
- Leaving an edit session with changes that differ from the last saved preset opens a prompt with
  **Save**, **Discard** and **Cancel**. Saving validates the preset before writing the config.
- Block pickers use inventory block icons. Blocks without an item form show a placeholder tile;
  long tile names are truncated and show the full name and ID in a tooltip.

## Restrictions

- Client-side only: no server mod, commands or networking are involved.
- Only current-dimension, loaded chunks are searched.
- Blocks that are not loaded are never queried; nothing is saved about match results.
- Patterns are not rotated or mirrored; add separate presets/entries for rotated variants.

## Build

Requires Java 25 and the Gradle wrapper.

```bash
./gradlew build
```

The mod jar is written to `build/libs/snowberry-1.0.0.jar`. Put it together with
Fabric API in the `mods` folder of a Minecraft 26.4 Fabric profile. For development
use `./gradlew runClient`.

## Tests

`./gradlew runClientGameTest` starts a development client with Fabric's client gametest API,
creates a flat singleplayer world, places a test pattern behind a wall, and verifies scanning,
automatic anchor selection, cross-chunk patterns, incremental removal, the through-wall
highlight path, truncation reporting, preset search/copy, the block picker and recent-block
tracking, in-world block picking, two-corner region capture, the result list (pagination,
hide/show, coordinate copy, clear/pause/resume), the HUD, the default 3D editor entry,
the Classic Editor button and shared session, unsaved-changes prompts (Save, Discard, Cancel),
the block icon tile and icon-grid picker,
block-model perspective rendering with correct rotation direction and zoom, layer slicing, the
anchor outline, 3D ray picking, replacing/adding/removing blocks, anchor selection,
undo/redo (including keyboard shortcuts), right-drag panning, select/place mode switching,
place-mode face and ground-cell overlays, direct right-click placement and left-click deletion, the
persistent placement block, stable camera framing while placing, picker cancellation,
empty-preset ground placement, layer-change selection
clearing, resizing with the picker open, reloading resources while editing, editor selection/page
sync, window resizing, resource reload and model-cache invalidation, and the preset/settings screens.

## License

This template-derived project is available under the CC0 license.
