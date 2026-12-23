# Changelog

## Unreleased

### Added

- Experimental `bedrock` module: with Floodgate installed, Bedrock players get menus and shops as button forms that run the same checks as inventory clicks; cursor screens, holograms, the Java resource pack and pack characters are not sent to them. No hard dependency and nothing bundled.
- Badge styles take `layers` (frame, highlight, shadow, text, icon, image and painting, with order, visibility and opacity), file-based pixel tools (pencil, eraser, line, rectangle, ellipse, fill, shade, eyedropper, brush, pixel-perfect, mirroring, rectangle, lasso and magic-wand selection, move), plus `width`, `left-spacing`, `hue` and a fixed `codepoint`; glyphs and badges can record their artwork `source`.
- Other Java resource packs in `assets/packs/` can be merged into the built pack: font providers are appended, conflicts reject the build or are recorded with `keep-first`, and imported licences are listed.
- `slot-highlight` in `assets/pack.yml` tints, hides or replaces the client's inventory hover highlight.
- Design history with `/vibecore pack history`, `undo`, `redo` and `revert` (`vibecore.pack.history`).
- Menu effects `connect` (send through a proxy) and `link` (clickable fixed `https://` link).
- Menu, shop and hub screens take `background: <id>` from `assets/pack.yml`, either a picture drawn by VibeCore (dark or light chest panels, four declared on a first install) or your own PNG; titles stay in place through negative advances, also shown to `<space:pixels>` in any text.
- `model:` accepts a bare pack item id on menu items, shop entries and shop categories and is checked against the pack; the built-in `invisible` model and `hide-tooltip` make click areas over a background.
- Badges can be drawn from a `style` section (colour presets, gradients, border, shadow, highlight, icon, Turkish letters) instead of naming an image; `vip`, `mvp` and `staff` are written on a first install and enlarged previews are written to `packs/badges/`.
- HUDs take a `sidebar` with up to 15 lines, optionally conditional, on a per-player scoreboard that is restored when the HUD hides or changes.
- Built-in data `balance`, `group`, `prefix` and `suffix`, plus `<prefix>` and `<suffix>` tags, read through Vault from the economy and permission or chat plugins; empty or unavailable without them.
- Opt-in `default-font: true` in `assets/pack.yml` appends the pack characters to the default font, so badges show in other plugins' text; it is off by default and a pack without backgrounds builds as before.
- Cursor screens support permission-gated tabs and private chat text input bound to player or session variables.
- Hologram slides support item and block lines. Media follows the design animation and the per-viewer display lifecycle.
- Shops support currencies backed by the server economy, persistent player variables or inventory items. Prices and sell-all payouts use the configured currency formats.
- Shop limits and stock: per entry `limit: {amount, per: day|week|forever, scope: player|server, sells}` and `stock: {amount, restock}` (for example `6h`), counted in bundles, with "x/N left" and the reset time in the lore, atomic refusal of any purchase that would exceed them, and the counters written in the same step as the money and items (the transaction is taken back if they cannot be saved). Counters are hidden persistent variables in the reserved namespace `vibecore-generated`, declared again after every reload, kept when a limit is removed, saved within a second of a purchase and not counted toward the per-player value limit. Day, week and restock boundaries follow the new `shop.timezone` setting (default: the system zone).
- Shop entries hidden by a permission or a `visible` condition no longer leave a gap: the entries are compacted per viewer, the page count follows, and clicks are checked again at click time.
- The amount selector checks affordability for the whole quantity (`times: quantity` on `has-money` and `has-item`, new `has-quota` condition), and its back button reopens the shop on the page the player came from (`emit: open` with `page: return` or a page number).
- `/vibecore menu open <menu> [player] [page:N]` and `/vibecore shop open <shop> [player] [page:N]`.
- `/vibecore shop log [player] [limit]` (`vibecore.shop.log`) shows recent shop transactions; completed shop transactions are appended to `data/transactions.log`, which rotates at 8 MiB.
- Hologram animation: an `animation` section with presets (`float`, `spin`, `pulse`, `bounce`, `sway`; amplitude, period of at least 0.25 s, phase, loop) or up to 64 keyframes (time, x/y/z, scale, yaw/pitch/roll, easing `linear`, `ease-in`, `ease-out`, `ease-in-out`, `step`; `loop: true|false|ping-pong`). One transformation is sent per segment and the client interpolates; large rotations are split so the client never takes the short way round, and updates are capped at 40 per tick server-wide. Invalid values are reported with their path. Bundled `holograms/animated.yml` and `holograms/keyframes.yml`.
- Hologram wand (`/vibecore hologram wand`, permission `vibecore.hologram.wand` checked at every use): right-click places the selected design, left-click selects the nearest placement within 8 blocks, sneak and scroll moves it by 0.1, sneak and right-click in the air cycles designs; breaking, placing and attacking are cancelled while it is held. `/vibecore hologram undo` reverts the last 10 placement changes (kept in memory). Changes go through the placement store with atomic saves.
- Fixed: the title of a paged menu showed the wrong page count on first open; `shop export` no longer clashes with existing menus.
- Add the VibeCore admin panel with a cursor screen, clickable chat fallback, console controls, and permission-checked configuration edits.

- PlaceholderAPI expansion `vibecore` as a separate JAR under `extensions/placeholderapi` (GPL-3.0-or-later, because it extends PlaceholderAPI; it does not link against VibeCore and reads values through the public `VibeCorePlugin#placeholder(OfflinePlayer, String)` method): `%vibecore_var_<variable>%`, `%vibecore_glyph_<glyph>%`, `%vibecore_badge_<badge>%` and `%vibecore_badgename_<badge>%`. It only reads values, never offers session variables and leaves unknown placeholders unchanged. `<papi:...>` in VibeCore text now accepts identifiers containing `/`.
- Cursor screen widgets: toggles bound to boolean variables, sliders bound to number variables (click along the track or use the mouse wheel), display-only progress bars, scroll lists with real clipping and wheel scrolling, and modal layers that block clicks underneath. The bundled example screen shows every widget.
- Shops: a short `shops/<name>.yml` (title, rows, prices per bundle, optional sell price, per-entry name, lore, permission and confirm) compiles into a paginated menu `vibecore:shops/<name>` with border, previous/next/close buttons, page counter, price lore with affordable and "you have none" states and a localized click legend (left buys, right sells, shift-left buys several bundles, shift-right sells everything plain up to a bound). Prices must be positive, finite, at most two decimals and at most 100,000,000; amounts are limited to the stack size. Purchases and sales use the existing all-or-nothing transaction plan; without an economy the shop opens and trading is refused with a message.
- Shop hub: shops with a `category` are listed in a paginated hub opened by `/vibecore shop`, with an optional `shops/hub.yml` (title, permission, open-command) and a back button in each categorized shop.
- Optional amount selector (`confirm`, per shop or entry): -64/-16/-1/+1/+16/+64, buy and sell buttons with a live total, using the session `quantity` effect and `times: quantity` scaling.
- `/vibecore shop list`, `open <shop> [player]` and `export <shop>` with `vibecore.shop.open`, `.open.others`, `.list` and `.export`; export writes normal editable menu files named `menus/shop-<shop>.yml` (so they never clash with your own menus) and never overwrites existing ones.
- Menu pages: `pages: {slots, entries}` lets one menu show more entries than fit, with `emit: {type: page, to: next|previous|first|last}`, `{page}` and `{pages}` in text, the `{page: has-next}` and `{page: has-previous}` conditions, server-owned page state and in-place redraw (the title refreshes too).
- `emit: sell-all` (bounded, rounded down to two decimals, atomic), text placeholders `{qty}`, `{price:N}`, `{cost:N}`, `{items:N}`, `{item:key}` and `{lang:shop.key|...}`, and price formatting per language (`1,234.50` / `1.234,50`).
- Bundled `shops/example.yml`, `shops/hub.yml` and `menus/paged.yml`; English and Turkish `shop.*` and `shopcmd.*` messages.
- Cursor screens (`modules.cursor`): YAML layouts under `screens/` shown to each viewer as private text-display panels, with hover text, visible and enabled conditions, click chains that share the menu action syntax, debounced clicks and closing on sneak, menu open, teleport, world change, death, quit, reload and module stop. `/vibecore screen open`, `close` and `list` with separate permissions, and a bundled example.
- Menus can declare `open-command` (one or several short commands such as `/shop`), registered on enable and reload and removed on reload and stop; collisions with another menu, VibeCore or an existing server command are reported as problems and never override anything. `/vc` is a short alias of `/vibecore`.
- Menu arguments: `/vibecore menu open <menu> [player|-] [args...]` and open-command words become `{arg1}` to `{arg9}` and `{args}` in menu text, limited to 9 words of 64 characters, checked for control and formatting characters and inserted as plain text only. They are never inserted into command templates, which refuse `{arg` outright.
- Optional built-in resource pack host (`pack.host`, off by default, JDK only): serves only the current built pack at `/<sha1>.zip` with GET and HEAD, per-address rate limit, bounded concurrency, transfer timeout, atomic switch to a rebuilt pack, automatic delivery address when `pack.url` is empty, and listening address, hash and request counts in `/vibecore pack status`.
- Maven build for JDK 25 against the Paper 1.21.4 API, compiled to Java 21 bytecode so the plugin loads on Paper 1.21.4 and runs on Java 21 or newer.
- Plugin lifecycle with tracked scheduler tasks and a bounded background worker pool.
- Validated `config.yml` and message loading. `/vibecore reload` validates on a worker and keeps the previous configuration when any problem is found.
- English and Turkish messages with safe placeholder insertion; players see their client language when available.
- Module registry with isolated start-up and honest states: enabled, disabled, not implemented, unsupported and failed.
- `/vibecore help`, `status`, `diagnostics` and `reload` with separate permissions and permission-aware completion.
- Shared model foundations: namespaced identifiers, project headers, schema migration chain, typed and scoped variables, and a persistent glyph and model data identity registry.
- Variable store with per-player isolation, scope-aware lifecycle clearing, bounded per-player values and lossless persistence of persistent scopes.
- Condition and action engine: typed comparisons and boolean logic, variable actions, branches and fail gates, all-or-nothing commit of variable changes, step and nesting budgets, and a bounded YAML parser.
- Chat input for menus: the menu closes, one chat message is captured without being broadcast, validated against an online-player or persistent-player variable, and the menu reopens; cancel and a 5 to 300 second timeout are supported.
- Menu items accept an item model key, custom model data and player heads (the viewer, a UUID or a texture value restricted to the official skin host), and state overrides can change them.
- Built-in player data in conditions (`{data: name}`) and text (`<data:name>`), and optional PlaceholderAPI text (`<papi:identifier>`), looked up at run time without a build dependency.
- Command actions: `emit: {type: command, as: console|player, run: ...}` with an owner allow list in `actions.allowed-commands`, a fixed refusal of operator, stop and reload commands, typed `<player>`, `<uuid>` and number or boolean `<var:key>` placeholders, single-line templates without a leading slash, and an audit log line for console commands.
- `cooldown` action: blocks a chain until a period has passed since the time stored in a number variable, with a message showing the remaining time; the variable's scope makes it per session, per player or global. Number variables accept bounds up to 1e15 and decimal bounds.
- Shop actions: `money-take` and `money-give` through an optional Vault economy, `item-take` and `item-give` on plain items only, and the `has-money`, `has-item` and `has-permission` conditions. Takes run before gives on one snapshot; failures revert earlier steps, and an unrevertable step is logged as compensation-required in `data/transactions.log`.
- `Facts` and `SideEffects` let the logic engine consult and change the outside world together with variables, all or none.
- Inventory menus at runtime: protected sessions that cancel every inventory interaction, debounced clicks with an in-flight lock, permission re-check on click, state and visibility rendering with `<var:key>` and `<player>` text, message, sound, open, close and refresh effects, exactly-once close actions, and `/vibecore menu open`, `close` and `list` with separate permissions.
- Menu and variable files under `menus/` and `variables.yml` validated together on start-up and reload, including references to unknown variables and menus; persistent variables saved atomically to `data/variables.txt`.
- Bundled example menu and variables.
- Inventory menu definitions: title, rows, open permission and condition, open and close actions, items with slots, look, ordered state overrides, visibility and per-click actions, validated as a whole with path-qualified errors.
- Atomic file replacement and contained path resolution utilities.
- VibeCore License (PolyForm Noncommercial 1.0.0 with additional terms) and NOTICE, packaged in the JAR.
- Unit tests for configuration, messages, modules, workers, files, project model, variables and identity registry.

### Security

- Chat typed shortly after a menu or screen text answer is no longer broadcast: it is held for `chat-input.grace-millis` (default 1500) and the player is told the answer was already received.
- YAML files are refused when their aliases multiply into a huge document or refer to themselves, and when they hold serialised objects.
- Imported resource packs are bounded in every entry, and in the size and nesting of their JSON files.
- The built-in pack host closes requests that do not arrive in time and connections that find no free slot, and counts one IPv6 /64 as one client.
- A HUD that checks a permission can no longer be picked by a player its condition excludes.
- Shops need `vibecore.shop.open` through every command, including open-commands and `/vibecore menu open`.
- Command templates refuse unusual player names and server control commands written with a namespace.
- Hologram saves can no longer land out of order, and damaged files or a legacy colour sign are reported instead of raising an error.

### Documentation

- Architecture, roadmap, compatibility and dependency documents describe the implemented foundation.
- Contribution, issue, merge request and local publication review templates.
