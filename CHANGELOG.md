# Changelog

## Unreleased

### Bedrock (experimental)

- Every pack build also writes a Bedrock pack (font pages for glyphs, badges and HUD pictures, item textures, translations) and Geyser item mappings to `packs/bedrock/`; `bedrock.copy-to-geyser` places them in a Geyser on the same server (off by default). See [docs/BEDROCK.md](docs/BEDROCK.md).
- With the bedrock module, cursor screens and `/vibecore admin` open as forms for Bedrock players, and HUD elements are written on the action bar.
- Bedrock players get pack characters when they have the pack and plain text otherwise. New hub page for the pack and the Floodgate and Geyser state.
- Unit tested only; not run against a live Geyser or a Bedrock device.

### Web editor and store delivery

- An offline web editor in one HTML file (menus, cursor screens, holograms, HUD elements, badges, a small texture editor). Designs come back with `/vibecore editor import` or the `web-editor/inbox/` folder and only ever make a draft. See [docs/WEB-EDITOR.md](docs/WEB-EDITOR.md).
- `/vibecore deliver` for a store's console commands: packages in `stores.yml`, once per transaction, queued for offline players, refunds of reversible rewards, and a read-only page in `/vibecore admin`. New permissions `vibecore.deliver` and `vibecore.deliver.view`. See [docs/STORE.md](docs/STORE.md).

### Fixed

- The built resource pack is the same after every restart. The order of its font list, and so its SHA-1, could differ from one server start to the next.
- A player who declined the pack no longer sees missing-character boxes from `<glyph:>` text or badges, or missing-texture items in menus and holograms.
- An upgraded server keeps its pack free of the new hub art and preview characters until it asks for them: `hub-theme` is `none` when `pack.yml` has no such line, and new installs write `hub-theme: dark`.
- Editor form titles, property names and layer names, and the badge copy hint, follow the player's language (Turkish showed English words).

### Screen builder and hologram slides

- Cursor screens can be built in game in a draft (`/vibecore editor screen`, or from `/vibecore admin`): templates and themes, adding, placing, resizing, ordering and deleting widgets, texts, colours, variables, list entries, actions and tabs. See [docs/EDITOR.md](docs/EDITOR.md).
- Placing with the crosshair on the real screen (wheel to move or resize, swap-hands to change what it does), and a try-out view that runs nothing.
- New cursor widget type `label` for text and pictures that cannot be clicked.
- Hologram forms edit every slide: add, copy, reorder, remove, timing, animation preset and parameters, and an in-world preview.

### Holograms and badges

- Images and animated GIFs from `assets/images/` as pack characters, one text display and one small change per frame, with hard limits and checks before decoding.
- Player head items, skin faces drawn as coloured cells, item display poses and QR codes (also as `assets/pack.yml` glyphs).
- A free canvas slide: offset, anchor, rotation, scale, billboard and layer per element. See [docs/HOLOGRAMS.md](docs/HOLOGRAMS.md).
- From `/vibecore admin`, in a draft: canvas editing, adding images, QR codes, heads, faces and items, and creating badges with text, colours, layers, a preview and a small icon painter (`/vibecore editor badge`).

### Administration

- `/vibecore admin`: chest menus that manage every module: module switches, settings, menus, shops, HUDs and popups, hologram placements, badges, resource pack, cursor screens, variables and editor drafts. Every button keeps the permission check of its command.
- With the resource pack loaded, the hub and its forms use the plugin's own background and icons with grouped modules, state panes, descriptions and click hints; `hub-theme` in `pack.yml` picks dark, light or none.
- With the editor module running, the menus edit a menu item's name, lore, material, glow and click action, shop entries and prices, and hologram text, all in a draft. New commands `/vibecore editor shop` and `editor hologram`; shift + left click opens an item's properties in the menu layout editor.
- `/vibecore var` reads and changes declared variables (new permission `vibecore.variables`, operators).
- The admin panel can now switch the editor module (with `vibecore.editor.admin`) and the Bedrock module.

- A chat answer to a menu input is no longer lost when the player opens another menu right after sending it, or while the server is lagging; the value is stored and the menu that was opened stays.
- Custom glyphs keep their own colours in menu titles and item lore, which the client otherwise tints dark grey or purple. A colour written around `<glyph:>` still applies.
- Menu titles and the "Inventory" label are readable on dark drawn backgrounds: an uncoloured title is white there and the label has a light plate. Rebuild the pack to get the plate.
- A looping hologram animation that ends on a whole turn (the `spin` preset) no longer stops for a tick on each loop, and loops that snap back keep their planned length, so placements stay in step.

### Editor (experimental)

- `/vibecore editor`: work on menus, shops, HUDs, popups, screens, holograms, badges, variables and pack design files in a draft, see the diff, validate, apply and undo. Off by default (`modules.editor`); opens no network port.
- An in-game menu layout editor in a chest: move, swap, copy, remove and add items, change title and rows. Comments in the file are kept.
- Changes that could affect which commands run, or who can reach them, need `editor.allow-command-effects` and `vibecore.editor.admin`.
- New permissions `vibecore.editor.use`, `edit`, `apply` and `admin`, all operator by default.
- Design history revisions record which files they cover.

## 0.1.0 - 2026-12-24

First release of VibeCore for Paper 1.21.4, Java 21 or newer. Every module is off until it is enabled in `config.yml`.

### Menus and shops

- YAML inventory menus with states, visibility and open conditions, click chains (variables, branches, cooldowns, money and items, commands from an owner allow list), pages, open-commands with plain-text arguments, private chat input, heads, item models, pack backgrounds, and the `connect` and `link` effects.
- Generated shops from short files, with a category hub, amount selector, sell-all, per-player or server limits, restocking stock, a transaction log and `export` to editable menus. Trades are all or nothing.
- Currencies backed by the server economy (Vault), persistent variables or items.

### Screens and world displays

- Cursor screens: private display panels with hover, click, tabs, toggles, sliders, progress bars, scroll lists, modals and text input.
- HUDs on the action bar, boss bar and a per-player sidebar, with conditions and priorities, and popups.
- Holograms with per-viewer text and visibility, timed slides, item and block lines, preset and keyframe animation and a placement wand with undo.
- Rank badges drawn from a style or layered painting, or from an image; badges never grant permissions.

### Resource pack

- Deterministic Java pack with glyphs, item models, screen backgrounds, slot highlight and an opt-in default font, merging of other packs, design history with undo, redo and revert, delivery on join or by command, and an optional built-in host.

### Glyph characters

- Glyphs use U+E200 to U+F8FF, so none collides with Bedrock's own symbol pages and both editions share one mapping. Installs from development builds are converted on first start, with ids and tombstones kept, fixed `codepoint` entries respected and backups written; see [Upgrading](docs/UPGRADING.md).

### Administration and integrations

- Admin panel (cursor screen, clickable chat or console) for modules and whitelisted settings.
- Validated configuration with safe reload, English and Turkish messages, separate permissions, `/vc` alias, module states and diagnostics.
- Vault economy, permission and chat data; PlaceholderAPI in text, and `%vibecore_...%` through a separate GPL-3.0-or-later expansion JAR.
- Experimental: with Floodgate installed, Bedrock players get menus and shops as forms; other surfaces are not sent to them.

### Security

- Chat typed shortly after a menu or screen text answer is no longer broadcast: it is held for `chat-input.grace-millis` (default 1500) and the player is told the answer was already received.
- YAML files are refused when their aliases multiply into a huge document or refer to themselves, and when they hold serialised objects.
- Imported resource packs are bounded in every entry, and in the size and nesting of their JSON files.
- The built-in pack host closes requests that do not arrive in time and connections that find no free slot, counts one IPv6 /64 as one client and lets one public address use only part of the download turns. Public servers should still prefer `pack.url` or a reverse proxy.
- A player can no longer pick a HUD whose condition excludes them, whether it checks a permission, group or other data.
- Shops need `vibecore.shop.open` however they are opened: commands, open-commands, the `open` effect of a menu or screen, the hub and Bedrock forms.
- Command templates refuse unusual player names and server control commands written with a namespace.
- Hologram saves can no longer land out of order, and damaged files or a legacy colour sign are reported instead of raising an error.

### Known limitations

- Custom glyphs and item models, merged packs beyond one bitmap font, the light and three-row backgrounds and animation smoothness have not been judged in a real Java client; see [the acceptance plan](docs/ACCEPTANCE.md).
- Bedrock support has not been tried with a Bedrock device.
- The built-in pack host cannot tell clients apart before their request arrives, so a connection flood can keep players from downloading; public servers should use `pack.url` or a reverse proxy.
- No visual editor yet; no web store, webhook or payment handling.
- Versions newer than Paper 1.21.4 need their own acceptance run.

Upgrading from a development build: see [UPGRADING.md](docs/UPGRADING.md).
