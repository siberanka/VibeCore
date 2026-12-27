# Changelog

## Unreleased

### Fixed

- Geyser on a server whose JVM uses a Turkish locale rejected the Bedrock item mappings, so custom items kept their vanilla look. The mappings no longer contain the values it cannot read there.
- On Bedrock, the form that asks which click of an admin hub button is meant had the button's description line in its title.

## 0.2.0 - 2026-12-26

In-game and browser editing, a chest admin hub, screen-wide HUD elements, richer holograms, store delivery and a Bedrock pack. New features are off or unused until you turn them on. Read [UPGRADING.md](docs/UPGRADING.md) before updating from 0.1.0.

### Added

**Editor (experimental, `modules.editor`, off by default)**

- `/vibecore editor`: work on menus, shops, HUDs, popups, screens, holograms, badges, variables and pack design files in a draft, see the diff, validate, apply and undo. It opens no network port. See [docs/EDITOR.md](docs/EDITOR.md).
- A chest menu layout editor (move, swap, copy, remove and add items, title and rows; comments are kept) and forms for item name, lore, material, glow and click actions, shop entries and prices, and hologram text.
- A cursor screen builder: templates and themes, adding, placing, resizing, ordering and deleting widgets, tabs and windows, placing with the crosshair on the real screen, and a try-out view that runs nothing. New widget type `label` for text and pictures.
- Hologram forms for every slide: add, copy, reorder, remove, timing, animation preset and parameters, and an in-world preview.

**Web editor (experimental)**

- An offline editor in one HTML file for menus, cursor screens, holograms, HUD elements, badges and small textures. Its designs come back with `/vibecore editor import` or the `web-editor/inbox/` folder. See [docs/WEB-EDITOR.md](docs/WEB-EDITOR.md).

**Admin hub and variables**

- `/vibecore admin`: chest menus that manage every module, with the pack's own dark or light look (`hub-theme` in `pack.yml`).
- `/vibecore var` reads and changes declared variables.

**HUD**

- Elements (bars, text, pictures) anchored to nine screen points with pixel offsets, drawn with pack glyphs and a text shader, with a fixed-position fallback (`anchoring: fixed`).
- Health, hunger, armour, air, experience and custom bars in three styles; hidden vanilla parts; a replacement crosshair.
- `/vibecore hud element` and `hud anim`, also as menu and screen effects.

**Holograms and badges**

- Images and animated GIFs from `assets/images/`, player head items, skin faces, item display poses and QR codes (also as pack glyphs).
- A free canvas slide with offset, anchor, rotation, scale, billboard and layer per element. See [docs/HOLOGRAMS.md](docs/HOLOGRAMS.md).
- Creating and editing badges in game (text, colours, layers, preview) with a small icon painter.

**Store delivery**

- `/vibecore deliver` for a store's console commands: packages in `stores.yml`, once per transaction, queued for offline players, refunds of reversible rewards and a read-only page in the hub. See [docs/STORE.md](docs/STORE.md).

**Bedrock (experimental, not tried against a live Geyser or a Bedrock device)**

- Every pack build also writes a Bedrock pack and Geyser item mappings to `packs/bedrock/`; `bedrock.copy-to-geyser` places them in a Geyser on the same server (off by default). See [docs/BEDROCK.md](docs/BEDROCK.md).
- With the bedrock module, cursor screens and the admin hub open as forms and HUD elements are written on the action bar. Pack characters are used only when the player has the pack.

**Documentation**

- A gallery of real client captures and animations in both readmes.

### Changed

- **Breaking:** the built Java pack differs from 0.1.0 (dark panel art and file order), so players download it again; if you set `pack.url`, upload the new zip.
- Uncoloured menu titles are white on dark drawn backgrounds, and the "Inventory" label has a light plate there.
- The admin panel can also switch the editor module (with `vibecore.editor.admin`) and the Bedrock module.
- An upgraded server keeps the vanilla hub look until `pack.yml` sets `hub-theme`; new installs write `hub-theme: dark`.

### Fixed

- The built resource pack is the same after every restart; the order of its font list, and so its SHA-1, could differ between server starts.
- A player who declined the pack no longer sees missing-character boxes from `<glyph:>` text or badges, or missing-texture items in menus and holograms.
- A chat answer to a menu input is no longer lost when another menu is opened right after it is sent or while the server is lagging.
- Custom glyphs keep their own colours in menu titles and item lore. A colour written around `<glyph:>` still applies.
- A looping hologram animation that ends on a whole turn (the `spin` preset) no longer stops for a tick on each loop.
- The shop amount selector no longer draws a taller background over the player inventory.
- Module state reasons in the admin panel and `/vibecore status` follow the reader's language.

### Security

- Editor changes that could affect which commands run, or who can reach them, need `editor.allow-command-effects: true` and `vibecore.editor.admin`, also for undo and revert.
- Web editor imports only ever make a draft and are limited in size, depth, paths and permissions; the page's Content-Security-Policy forbids network requests.
- Store delivery accepts only the server console or RCON, gives a transaction once, journals it before acting and never repeats an interrupted one by itself. VibeCore holds no store secret and opens no HTTP listener for it.
- Images and GIFs are checked against hard limits before they are decoded.
- Bedrock form answers are checked again on the server; only the first answer to the latest form counts.

### Known limitations

- The Bedrock pack, item mappings and new forms are covered by unit tests only.
- Shader mods and other packs that replace the text shader have not been checked with HUD elements.
- The editor and web editor are experimental; store delivery has not been tried with a real store plugin.
- Versions newer than Paper 1.21.4 need their own acceptance run.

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
