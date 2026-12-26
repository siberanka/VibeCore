# VibeCore

[Türkçe](README.tr.md)

[![Status](https://img.shields.io/badge/status-released-brightgreen)](#development-status)
[![Version](https://img.shields.io/badge/version-0.1.0-6d5dfc)](CHANGELOG.md)
[![Paper](https://img.shields.io/badge/Paper-1.21.4%2B-3fa9f5)](docs/COMPATIBILITY.md)
[![Java](https://img.shields.io/badge/Java-21%2B-e76f00)](docs/COMPATIBILITY.md)
[![License: VibeCore License (PolyForm Noncommercial 1.0.0 with additional terms)](https://img.shields.io/badge/license-VibeCore%20License%20%28PolyForm%20NC%20%2B%20terms%29-blue.svg)](LICENSE)

VibeCore is a modular Paper plugin for server interfaces and visual content: inventory menus, cursor-driven screens, HUDs and pop-ups, holograms, rank badges and resource pack generation, managed through one project model, one condition/action/variable engine and one visual workspace.

## Gallery

Captured on a Paper 1.21.4 test server with a real 1.21.4 client, using demo menu, screen, shop, HUD and hologram files. The mouse pointer in the inventory animations is drawn in from its recorded position.

### Cursor screens

Panels in the world, aimed with the crosshair: toggles, sliders, progress bars, tabs, scroll lists, text input and modals. See [cursor screens](#cursor-screens).

![Animation of a cursor screen: a toggle is switched and a slider is scrolled](docs/media/cursor-widgets.gif)

Toggles, sliders and progress bars.

| Tabs and lists | Profile tab |
| :---: | :---: |
| ![Animation of switching screen tabs and scrolling a list](docs/media/cursor-tabs.gif) | ![Cursor screen with a nickname field and a scroll list](docs/media/cursor-profile.png) |
| Tabs with a scrolling list. | Text input field and list. |

| Modal | Text input |
| :---: | :---: |
| ![Modal help box over a cursor screen](docs/media/cursor-modal.png) | ![Chat prompt asking for a nickname while the screen stays open](docs/media/text-input.png) |
| Modals that capture input. | Private chat answers. |

### Admin panel

Modules, pack delivery settings, language and diagnostics from one screen, in English and Turkish. See [admin panel](#admin-panel).

| Control panel | Diagnostics |
| :---: | :---: |
| ![VibeCore control panel with module states and pack delivery settings](docs/media/admin-panel.png) | ![Diagnostics box showing revision, module counts and scheduled tasks](docs/media/admin-diagnostics.png) |
| Module and pack controls. | Diagnostics summary. |

![The control panel in Turkish](docs/media/admin-panel-tr.png)

The same panel in Turkish.

### Chest admin hub

`/vibecore admin` manages every module from chest menus and edits items, shops and holograms in a draft. See [admin hub](#admin-hub).

| Hub | HUD element |
| :---: | :---: |
| ![Chest admin hub with a tile per module and module switches](docs/media/admin-hub.png) | ![Element page with show, hide, toggle and animation buttons](docs/media/hub-element.png) |
| Modules and sections. | Visibility and animation controls. |

| Item form | Shop form | Hologram form |
| :---: | :---: | :---: |
| ![Form editing the name, lore, material and actions of a menu item](docs/media/hub-item-form.png) | ![Form listing the entries and prices of a shop](docs/media/hub-shop-form.png) | ![Form arranging the images, QR code, head and face of a hologram canvas](docs/media/hub-hologram-form.png) |
| Menu items. | Shop entries. | Hologram text. |

### Inventory menus

Dark and light panels and custom items from the generated resource pack. See [menus](#menus) and [screen backgrounds](#screen-backgrounds-and-icons).

![Animation of hovering a server navigator menu in the dark and light themes](docs/media/menu-themes.gif)

Hover details, dark and light panels.

| Dark | Light |
| :---: | :---: |
| ![Server navigator menu on a dark panel with a custom gem item](docs/media/menu-dark.png) | ![The same menu on a light panel](docs/media/menu-light.png) |
| Dark panel. | Light panel. |

### Shops and currencies

Short shop files become paged menus with a hub, stock, limits, an amount selector and custom currencies. See [shops](#shops).

| Shop | Amount selector |
| :---: | :---: |
| ![Animation of a mining shop with price, stock and limit tooltips](docs/media/shop-buy.gif) | ![Animation of choosing a purchase amount](docs/media/shop-amount.gif) |
| Prices, stock and limits. | Choose the amount before buying. |

| Hub | Stock and limits |
| :---: | :---: |
| ![Shop hub listing three shop categories](docs/media/shop-hub.png) | ![Diamond tooltip with buy and sell price, stock and daily limit](docs/media/shop-mining.png) |
| Shop hub. | Stock and daily limits. |

| Custom currency | Click actions |
| :---: | :---: |
| ![Gem exchange shop on a light panel with a price in gems](docs/media/shop-currency.png) | ![Farm shop tooltip listing left, right and shift click actions](docs/media/shop-farm.png) |
| Prices in your own currency. | Buy, sell and sell all. |

### HUD and pop-ups

Sidebar, boss bar, action bar and title pop-ups driven by variables and player data, plus bars, text and pictures placed anywhere on screen with pack glyphs, a custom crosshair and the vanilla parts hidden. See [HUDs and popups](#huds-and-popups).

![Health, armour, hunger, air and experience bars with elements in the corners](docs/media/hud-bars.png)

Bars replacing the vanilla HUD, with elements anchored to edges and corners.

![Animation of the health bar dropping and a quest bar being hidden and shown](docs/media/hud-bars.gif)

Bars follow player data; elements can be hidden, shown and animated.

| HUD | Popup |
| :---: | :---: |
| ![Boss bar, sidebar with a rank badge and action bar](docs/media/hud-sidebar.png) | ![Large title popup over the HUD](docs/media/popup.png) |
| Sidebar, boss bar and action bar. | Title popup. |

### Holograms and rank badges

Animated text, item and block lines, and badges drawn by VibeCore. See [holograms](#holograms) and [rank badges](#rank-badges).

![Canvas hologram with a picture, a logo, a face, a QR code, a head and items](docs/media/hologram-canvas.png)

A free canvas with pictures, faces and QR codes; lines also change in timed slides.

| Badge preview | Icon painter |
| :---: | :---: |
| ![Badge form showing the preview of a new rank badge as coloured cells](docs/media/badge-preview.png) | ![Painting the small icon of a badge on a chest grid](docs/media/badge-painter.png) |
| Text, item and block lines. | Badges in the world and in chat. |

### In-game chest editor (experimental)

Rearrange a menu in a draft without touching the live file. See the [editor guide](docs/EDITOR.md).

| Arranging | Draft |
| :---: | :---: |
| ![Animation of moving, adding and copying items in the chest editor](docs/media/chest-editor.gif) | ![Chest editor showing a menu draft](docs/media/chest-editor.png) |
| Move, add and copy items. | Changes stay in the draft until applied. |

## Development status

> **VibeCore 0.1.0 is the first release** (2026-12-24). The modules marked as implemented below pass unit tests and, where noted, live checks on Paper 1.21.4; the rest are planned. Configuration, commands and data formats may still change between 0.x versions; read [the upgrade notes](docs/UPGRADING.md) before updating.

| Area | Status |
| --- | --- |
| Core: lifecycle, validated configuration and safe reload, Turkish and English messages, module states, bounded workers, diagnostics | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Shared model: identifiers, schema migrations, typed and scoped variables with a variable store, persistent glyph and model data registry | Implemented, unit tested |
| Condition and action engine: comparisons, branches, fail gates, variable actions with all-or-nothing commit | Implemented, unit tested |
| Inventory menus: YAML menus with states, visibility, click actions and protected sessions | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Shop actions: money through Vault, plain-item take and give, affordability conditions, reverting transactions | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client, including Vault with an economy plugin, repeated clicks, full inventories and named items |
| Menu pages and generated shops: paginated menus, short shop files with a hub, amount selector, sell-all, per-player limits, stock with restock and a transaction log | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client with Vault and an economy plugin, including limits across a restart |
| Admin panel: modules and settings managed from a cursor screen or a clickable chat panel | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| PlaceholderAPI: `<papi:...>` in VibeCore text and a separate `%vibecore_...%` expansion | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client with PlaceholderAPI |
| HUDs on the action bar and boss bar with conditions and priorities, manual override, popups | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Cursor screens: per-viewer display panels with hover, click actions, toggles, sliders, progress bars, scroll lists, modals, mouse-wheel input and safe close on sneak, menu, teleport, death, quit and reload | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Text holograms: designs with timed slides, per-viewer text and visibility, placements | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Hologram animation (presets and keyframes) and the placement wand | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client; loop movement sampled in a real client; how it looks not yet judged by a person |
| Hologram item and block media, cursor tabs and text input, custom shop currencies (variable backing checked live; item backing unit tested) | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client; item and block lines, tabs, text input and variable currencies checked in a real client |
| Hologram images and animated GIFs, heads, skin faces, QR codes and a free canvas ([guide](docs/HOLOGRAMS.md)); in-game badge creation | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client and in a real client |
| Rank badges: named pack glyphs with search and click-to-copy forms | Implemented, unit tested; a drawn badge in chat checked in a real client |
| Badge pixel studio, text rasterizing, Bedrock badge fonts | Planned |
| Java resource pack: glyphs and item models built deterministically from `assets/` | Implemented, unit tested; glyphs, item models, backgrounds, slot highlight and merged packs checked in a real client |
| Pack delivery: offer on join or by command, response tracking, keep-or-kick policy | Implemented; the offer, download and apply checked in a real client |
| Built-in pack hosting: only the current pack by hash, rate limited, off by default | Implemented, unit tested; HTTP behaviour checked live on Paper 1.21.4 |
| Bedrock pack | Planned |
| Admin hub: chest menus that manage every module, and a `var` command for variables | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client |
| Editor: drafts, diff, apply, undo, and in-game editors for menus, shops, cursor screens, holograms and badges; off by default | Experimental |
| Bedrock access through Floodgate: menus and shops as forms; other surfaces hidden | Experimental; unit tested and checked on a live server with real Floodgate and a protocol-level client posing as a Geyser player; not yet checked with a Bedrock device |

Enabling a planned module in `config.yml` reports it as `not-implemented` in `/vibecore status`; nothing claims to work before it does. See [the roadmap](docs/ROADMAP.md).

## Requirements

- Paper 1.21.4 or newer (each later version needs its own acceptance run; see [compatibility](docs/COMPATIBILITY.md))
- Java 21 or newer on the server

## Building

Requirements: JDK 25 and Apache Maven 3.9 or newer.

```sh
mvn verify
```

The plugin JAR is written to `target/`. The PlaceholderAPI expansion is built the same way in `extensions/placeholderapi`.

Builds are reproducible: entry timestamps are fixed by `project.build.outputTimestamp`, dependency and plugin versions are pinned (the Paper API is a snapshot that is only compiled against, not packaged) and text files are checked out with LF endings. Building the same commit with the same JDK gives byte-identical JARs; 0.1.0 was built with JDK 25.0.2. Compare with `sha256sum`.

## Commands and permissions

| Command | Permission | Default |
| --- | --- | --- |
| `/vibecore help` | `vibecore.command.help` | everyone |
| `/vibecore status` | `vibecore.admin.status` | operators |
| `/vibecore diagnostics` | `vibecore.admin.diagnostics` | operators |
| `/vibecore reload` | `vibecore.admin.reload` | operators |
| `/vibecore menu open <menu>` | `vibecore.menu.open` and the menu's own permission | everyone |
| `/vibecore menu open <menu> <player>` | `vibecore.menu.open.others` | operators |
| `/vibecore menu open <menu> [player] [page:N] [args...]` (`-` = yourself), `/<open-command> [args...]` | `vibecore.menu.open` and the menu's own permission | everyone |
| `/vibecore menu close [player]` | `vibecore.menu.close.others` for other players | operators |
| `/vibecore menu list` | `vibecore.menu.list` | operators |
| `/vibecore shop` (hub), `/vibecore shop open <shop> [player] [page:N]`, `/<open-command>` | `vibecore.shop.open` and the shop's own permission; `vibecore.shop.open.others` for a named player | self: everyone, others: operators |
| `/vibecore shop list` | `vibecore.shop.list` | operators |
| `/vibecore shop export <shop>` | `vibecore.shop.export` | operators |
| `/vibecore shop log [player] [limit]` | `vibecore.shop.log` | operators |
| `/vibecore hud show <hud>`, `hide`, `reset`, `who` | `vibecore.hud`; others need `vibecore.hud.others` | everyone / operators |
| `/vibecore hud element <show\|hide\|toggle> <element>` | `vibecore.hud.element` | everyone |
| `/vibecore hud anim <play\|pause\|restart> <element>` | `vibecore.hud.animation` | everyone |
| `/vibecore popup <popup> <player>`, `<popup> *` | `vibecore.popup`, `vibecore.popup.all` | operators |
| `/vibecore screen open <screen> [player]` | `vibecore.screen.open`, plus `vibecore.screen.open.others` for a named player | self: everyone, others: operators |
| `/vibecore screen close [player]` | `vibecore.screen.close.others` for a named player | self: everyone, others: operators |
| `/vibecore screen list` | `vibecore.screen.list` | operators |
| `/vibecore hologram designs`, `list`, `nearest`, `place`, `move`, `tp`, `remove` | `vibecore.hologram` | operators |
| `/vibecore hologram wand`, `undo` and using the wand | `vibecore.hologram.wand` | operators |
| `/vibecore badge list [search]`, `preview <badge>` | `vibecore.badge` | everyone |
| `/vibecore admin` | `vibecore.admin.panel` | operators |
| `/vibecore var list\|get\|set\|add\|toggle\|reset` | `vibecore.variables` | operators |
| `/vibecore deliver <txid> <player> <package>`, `deliver refund <txid>` ([store delivery](docs/STORE.md)) | `vibecore.deliver`, console only | console |
| Store deliveries page of `/vibecore admin` | `vibecore.deliver.view` | operators |
| `/vibecore pack status` | `vibecore.pack.status` | operators |
| `/vibecore pack build` | `vibecore.pack.build` | operators |
| `/vibecore pack send [player]`, `send *` | `vibecore.pack.send`, `vibecore.pack.send.all` | operators |
| `/vibecore pack history`, `undo`, `redo`, `revert <number>` | `vibecore.pack.history` | operators |

`/vc` is a short alias of `/vibecore`. `vibecore.admin` grants exactly the administration permissions listed above. Help and tab completion show only the commands the sender may use.

`/vibecore reload` validates `config.yml` and the message files as a whole on a background worker. If any problem is found, the previous configuration stays active and the problems are reported.

## Admin hub

`/vibecore admin` (operators, `vibecore.admin.panel`) opens a chest menu that manages every module without editing files. Each button runs an ordinary VibeCore command as you, so it only works with that command's permission, and buttons you may not use are left out. No item can be taken or put in.

Players whose client loaded the VibeCore resource pack see it dressed: its own dark background, one family of icons, the modules in groups with a state pane under each, and the versions at the top. New installs have `hub-theme: dark` in `pack.yml`; `light` switches to the light background and `none`, or no `hub-theme` line at all, keeps the vanilla chest. Without the pack, before it has loaded, after it is declined and on Bedrock the hub uses plain vanilla items with the same names, tooltips and clicks.

| Page | What you can do |
| --- | --- |
| Home | Switch modules on and off (the editor module also needs `vibecore.editor.admin`), reload, diagnostics, module status |
| Settings | Default language; offer the pack on join, require it, built-in pack host |
| Menus, Shops, Cursor screens | Open for yourself or a chosen player; export a shop; shop hub and transaction log; close screens |
| HUDs and popups | Show, hide and reset HUDs; send a popup to one player or everyone |
| Holograms | Place a design, list placements, go there, move, remove, wand, undo |
| Badges | Preview and copy |
| Resource pack | Status, build, send, design history, undo and redo |
| Variables | Read, set and reset declared variables |
| Editor | Drafts with diff, validate, apply and undo; menu layout and item properties; shop entries and prices; cursor screen builder; hologram content, slides, timing and animation preset |

The editor pages work while the editor module runs; see [the editor guide](docs/EDITOR.md). Other keys of `config.yml`, such as the command allow list and `editor.allow-command-effects`, stay file-only.

`/vibecore var list|get|set|add|toggle|reset` (`vibecore.variables`, operators) reads and changes declared variables, so other plugins can drive menus and HUDs: `/vibecore var set <variable> <player|-> <value>` and `/vibecore var add <variable> <player|-> <number>`. Session variables and shop counters cannot be reached.

## Admin panel

`/vibecore panel` (alias `/vc panel`) opens the bundled `screens/admin.yml` when Cursor is running. You can restyle that file in the plugin data folder. The panel falls back to clickable chat if the screen cannot open. `/vibecore panel chat` opens chat directly. Console and RCON print the state and can run the same actions. Every panel command and admin effect requires `vibecore.admin.panel` (operator by default).

| Command | Additional permission |
| --- | --- |
| `/vibecore panel`, `/vibecore panel chat` | ? |
| `/vibecore panel module <id> on\|off\|toggle` | `vibecore.admin.modules` |
| `/vibecore panel setting <key> on\|off\|toggle` | `vibecore.admin.settings` |
| `/vibecore panel locale <en\|tr>` | `vibecore.admin.settings` |
| `/vibecore panel reload` | `vibecore.admin.reload` |
| `/vibecore panel pack-build` | `vibecore.pack.build` |
| `/vibecore panel pack-send-all` | `vibecore.pack.send`, `vibecore.pack.send.all` |
| `/vibecore panel diagnostics` | `vibecore.admin.diagnostics` |

The manageable module IDs are `menu`, `cursor`, `hud`, `hologram`, `badge`, and `pack`. The setting keys are `pack.send-on-join`, `pack.required`, and `pack.host.enabled`. Config edits replace a single plain scalar in `config.yml` and retain indentation, comments, and line endings. Enabling the pack host requires a valid `pack.host.public-url`. The locale command sets the panel language and the server's default message locale.

Cursor screens and menus can use the following effects. The player must have the required permissions at the time the action runs.

```yaml
- emit: {type: admin, action: module-toggle, module: cursor}
- emit: {type: admin, action: setting-toggle, setting: pack.required}
- emit: {type: admin, action: locale, value: tr}
- emit: {type: admin, action: diagnostics}
```

`module-enable` and `module-disable` use the same `module` argument. `reload`, `pack-build`, and `pack-send-all` take no arguments. Use `<module:menu>` and `<setting:pack.required>` in text, or `{module: menu}` and `{setting: pack.required}` as conditions. The module condition checks whether it is running. A cursor toggle can use `module` or `setting` as its state source and run the matching admin effect in `on-change`. A cursor list with `source: panel-catalog` shows the menus and screens available to the viewer.

## Menus

Enable the module with `modules.menu: true` in `config.yml`. Menus are YAML files in `plugins/VibeCore/menus/`; `menus/shop/main.yml` becomes the menu `shop/main`. Variables are declared in `variables.yml`, and persistent values are saved to `data/variables.txt`. The bundled `menus/example.yml` shows states, visibility, sounds, messages and a reset with a fail gate; open it with `/vibecore menu open example`.

- Every interaction with an open menu is cancelled: clicks in either inventory, shift and number-key moves, double clicks, drags, drops and off-hand swaps. Only left, right, shift-left, shift-right and middle clicks on a visible item run that item's actions.
- The menu permission is checked again on every click, and each action chain re-checks its own conditions. Variable changes of a chain are saved all or none.
- Clicks are debounced per session, and a click is ignored while the previous one is still running.
- Close actions run exactly once and cannot reopen a menu.
- `emit: {type: connect, server: lobby}` sends the player to another server of a BungeeCord or Velocity proxy (nothing happens without one). `emit: {type: link, url: "https://store.example.com", text: "<green>Open the store"}` puts a clickable link in chat; only fixed `https://` addresses are accepted, so payment stays entirely with the store. VibeCore has no payment, webhook or fulfilment handling.
- Items accept `model: namespace:key` (item_model component), `custom-model-data: number` and, for `player_head`, `head: viewer`, a player UUID or a skin texture value that points to textures.minecraft.net.
- `emit: {type: input, var: nickname, prompt: "...", timeout: 30}` closes the menu and waits for one chat message. The message is not broadcast; `cancel` stops, the value is validated against the variable (online-player or persistent-player only), and the menu reopens. For 1.5 seconds after an answer (`chat-input.grace-millis` in `config.yml`, 0 to 10000) further chat from that player is also held back and they are told the answer was already received.
- Text accepts `<data:name>` for built-in player data and `<papi:identifier>` for PlaceholderAPI when it is installed; conditions can compare `{data: name}`. Built-in data: name, uuid, world, biome, gamemode, health, max-health, food, saturation, armor, air, level, exp, x, y, z, ping, online, time, flying, sneaking, balance, group, prefix and suffix.
- `balance` is the server economy (Vault). `group`, `prefix` and `suffix` come from whichever permission or chat plugin registered with Vault and are empty without one; `<prefix>` and `<suffix>` show them with their colours, `<data:prefix>` without. VibeCore only reads them and never grants anything. Example: `visible: {compare: {left: {data: group}, op: "==", right: vip}}`.
- Other plugins (scoreboards, tab lists, chat) can show VibeCore values through the separate PlaceholderAPI expansion in [extensions/placeholderapi](extensions/placeholderapi/README.md) (GPL-3.0-or-later, because it extends PlaceholderAPI; put its JAR in `plugins/PlaceholderAPI/expansions/` and run `/papi reload`): `%vibecore_var_<variable>%` (the player's value, or the server value of a persistent-global variable; session variables are never exposed), `%vibecore_glyph_<glyph>%`, `%vibecore_badge_<badge>%` (the badge's glyph) and `%vibecore_badgename_<badge>%`. Example: `%vibecore_var_example/clicks%`. Unknown placeholders are left unchanged. The expansion only reads values. `<papi:...>` in VibeCore text also accepts identifiers with `/`, such as `<papi:vibecore_var_example/clicks>`.
- `emit: {type: command, as: console, run: "give <player> diamond 1"}` runs a command after the chain committed. The command name must be listed in `actions.allowed-commands` of `config.yml`; operator, stop and reload commands are always refused. Only `<player>`, `<uuid>` and number or boolean `<var:key>` values can be inserted, so player-written text never becomes command syntax. Console commands are logged with the menu and player; `as: player` runs with the player's own permissions.
- `cooldown: {var: daily, seconds: 86400, fail: "<red>Wait <remaining>"}` blocks a chain until the period since the time stored in a number variable has passed; the variable's scope makes it per session, per player or global.
- Shop effects `money-take`, `money-give`, `item-take` and `item-give` and the conditions `has-money`, `has-item` and `has-permission` work in any chain. Money needs Vault and an economy plugin. Only plain items are counted and taken, so a named or enchanted item is never consumed. Takes run before gives within one snapshot; if any step or the variable changes fail, the earlier steps are reverted, and a revert that fails is recorded in `data/transactions.log`.
- `open-command: [shop, market]` (a name or a list; lower-case `a-z0-9_-`, up to 32 characters) registers `/shop` and `/market` as short commands that open the menu with the same permission checks as `/vibecore menu open`. They are added and removed on reload and stop, and tab completion is refreshed. A name used by another menu, by VibeCore (`vibecore`, `vc`) or by an existing server command is reported as a problem and the menus stay as they were; nothing is ever overridden.
- Words typed after a menu command are available in titles, names, lore and messages as `{arg1}` to `{arg9}` and `{args}` (all words), for example `/shop weapons` shows `{arg1}` as `weapons`. At most 9 words of 64 characters, without control, formatting or `§` characters; they are inserted as plain text, so MiniMessage tags in them are shown, not applied. With `/vibecore menu open <menu> <player> words...` the third word names the viewer; use `-` for yourself. Arguments are never inserted into commands: `emit: command` templates containing `{arg` are rejected, because free text has no safe typed form there.
- `/vibecore reload` validates every menu and variable file together; an invalid file keeps the previous menus in effect.

### Pages

One menu can show more entries than fit. Declare a region of slots and put the entries (normal item definitions without a slot, with the same `material`, `name`, `lore`, `states`, `visible` and `actions` keys) below it:

```yaml
rows: 4
title: "<dark_gray>Blocks <gray>({page}/{pages})"
pages:
  slots: "10-16,19-25"      # ranges and numbers, in the order entries flow in
  entries:
    stone: {material: stone, name: "<white>Stone"}
    dirt:  {material: dirt,  name: "<white>Dirt"}
items:                      # static items appear on every page and may not use region slots
  next:
    slot: 35
    material: arrow
    states:
      - when: {not: {page: has-next}}   # greyed out on the last page
        material: gray_dye
    actions:
      left: [{emit: {type: page, to: next}}]    # next, previous, first or last
```

- Page `n` shows entries `[n*k, (n+1)*k)` for `k` region slots; an empty region is one page; at most 1080 entries per menu. `{page}` and `{pages}` (1-based) work in the title, names, lore and messages, and the title refreshes when the page changes.
- The page is kept in the viewer's session on the server. A click is matched to the entry shown in that slot on the current page and checked again at click time; changing page redraws the same inventory in place. `emit: page` on the last page (or previous on the first) does nothing and shows no error.
- Conditions `{page: has-next}` and `{page: has-previous}` work in `states`, `visible` and `if`. `menus/paged.yml` is a complete example.
- Amount selectors use `emit: {type: quantity, add: 16}` (or `set: 1`; limited by the menu's `max-quantity`, 1 to 64), `times: quantity` on `money-*` and `item-*` effects to multiply their amount by the viewer's quantity, and the text placeholders `{qty}`, `{price:N}`, `{cost:N}` (N times the quantity), `{items:N}` and `{item:material}`. `{lang:shop.key|a|b}` inserts a bundled or overridden message (`{0}` to `{3}` are replaced). Prices are formatted per language: `1,234.50` in English, `1.234,50` in Turkish.
- `emit: {type: sell-all, material: wheat, amount: 16, price: 8, max: 2304}` takes every plain item of that material the viewer holds (at most `max`, never more than 2304) and pays `price` per `amount` items, rounded down to two decimals, as one all-or-nothing transaction; nothing to sell, or a payout that rounds to zero, is refused.

## Shops

Write a short file in `plugins/VibeCore/shops/` instead of hand-writing buy and sell actions (needs `modules.menu: true`; `shops/example.yml` is a complete shop with two pages):

```yaml
schema-version: 1
title: "<dark_green>Farm shop <gray>({page}/{pages})"
rows: 6                          # 3 to 6, default 6
open-command: [farmshop]         # same rules as menus
permission: vibecore.shop.farm   # optional
category: {name: "<green>Farm", icon: wheat, slot: 1}   # optional: list the shop in the hub
confirm: false                   # true: a click opens the amount selector (per entry too)
shift-multiplier: 4              # bundles bought by shift + left click
sell-all-max: 2304               # most items one shift + right click sells
filler: gray_stained_glass_pane  # border item, or none
feedback:                        # optional; {amount}, {price} and {item} are filled in
  buy-message: "<green>Thanks! {amount}x {item} for {price}."
  buy-sound: entity.player.levelup   # or none
entries:                         # file order is the display order
  wheat:   {material: wheat,   amount: 16, buy: 24.0, sell: 8.0}
  carrot:  {material: carrot,  amount: 16, buy: 30,   sell: 10}
  diamond: {material: diamond, amount: 1,  buy: 500}      # no sell price: cannot be sold
```

- Prices are per `amount` items. A price must be positive, finite, have at most two decimals and not exceed 100,000,000; `amount` is 1 to 64 and at most the item's stack size. Entry keys: `material` (required), `amount`, `buy`, `sell` (at least one), `name`, `lore` (extra lines, up to 8), `permission` (hides the entry and denies the click) and `confirm`. Every problem is reported with file and path; an invalid shop keeps the previous menus in effect.
- Each shop is compiled into an ordinary paginated menu `vibecore:shops/<file name>` (the file `shops/farm.yml` becomes `vibecore:shops/farm`; the amount selector of its entry `wheat` is `vibecore:shops/farm/wheat`). It has a border, previous/next buttons that grey out at the ends, a page counter, a close button, price and click lore with an affordable/"you have none" state, and, when the shop has a category, a back button to the hub.
- Clicks: left buys one bundle, right sells one bundle, shift + left buys `shift-multiplier` bundles, shift + right sells every plain matching item up to `sell-all-max`. Purchases take the money first and then give the items (reverted when the inventory is full); sales take the exact plain items first and then pay. Named, enchanted or customised items are never taken. Trades in the default currency need Vault and an economy plugin; without them the shop still opens and those trades are refused with a clear message. The click legend and messages are localized (`shop.*` keys in `lang/`); `feedback` overrides the message and sound per shop.
- With `confirm: true` (shop or entry) a click opens a four-row amount selector for that entry: `-64`, `-16`, `-1`, `+1`, `+16`, `+64` change the quantity (in bundles), the buy and sell buttons show the live total and run the transaction. The amount selector checks affordability for the whole quantity: the buy button greys out when the total price is more than the player has, and the sell button when the player holds fewer items than the quantity needs. Its back button reopens the shop on the page the player came from.
- **Hub:** shops with a `category` (`name`, `icon`, `slot` as sort order, `lore`) are listed in a paginated menu opened by `/vibecore shop`; shops the viewer may not open are hidden. The reserved file `shops/hub.yml` can set the hub's `title`, `permission` and `open-command` (for example `/shops`). The hub is `vibecore:shops/hub`.
- `/vibecore shop export <shop>` writes the generated menus as normal YAML to `menus/shop-<shop>.yml`, menu `vibecore:shop-<shop>` (and `menus/shop-<shop>/<entry>.yml` for amount selectors) so you can edit beyond the wizard. Existing files are never overwritten, files are written atomically, and the `open-command` is left out so the copy does not clash with the shop; remove or rename the shop file and run `/vibecore reload` to use the copy.
- **Hidden entries leave no gap.** An entry hidden by `permission` or a `visible` condition is left out for that viewer and the entries after it move up, so pages are always full and the page count follows what the viewer can see. Clicks use what is on the screen but are checked again at click time, so a permission lost after the screen was drawn is refused.
- **Opening on a page:** `/vibecore menu open <menu> [player] [page:N]` and `/vibecore shop open <shop> [player] [page:N]` open on page N (from 1; a page past the end opens the last page). `page:N` may stand anywhere after the menu name; the first one is taken as the page and is not passed on as a menu argument. In menus, `emit: {type: open, menu: ..., page: 3}` opens a page and `page: return` reopens the menu on the page this one was opened from, which is what the selector's back button and the shop's hub button use.

### Currencies

Set `currency: tokens` on a shop or override it on an entry. The [currency guide](docs/SHOPS.md) includes configuration for each backing, a token shop, and price and name placeholders.

### Limits and stock

```yaml
entries:
  golden_carrot:
    material: golden_carrot
    amount: 8
    buy: 96
    limit: {amount: 5, per: day, scope: player, sells: false}   # per: day | week | forever; scope: player | server
    stock: {amount: 100, restock: 6h}                         # shared by all players; restock is optional
```

- Both count **bundles** (one click of buying is one bundle; shift-clicking buys `shift-multiplier` bundles; the selector buys its quantity). `limit.amount` is the most bundles one player (or, with `scope: server`, all players together) may buy per period. With `sells: true` the same amount also limits sales, counted separately; then "sell everything" (shift + right) is not offered for that entry, because the number of bundles it sells is not known beforehand. `stock.amount` is what the shop holds for everyone; selling to the shop does not add to it. `restock` (`30m`, `6h`, `1d12h`, `1w`; 1 minute to 366 days) refills the stock to full at every boundary of that length; without it the stock never refills.
- Periods follow the clock of a **time zone** set in `config.yml`: `shop.timezone: system` (the default, the server's operating system zone) or a name such as `Europe/Istanbul` or an offset such as `UTC+03:00`. A day runs from midnight to midnight, a week from Monday 00:00 to Monday 00:00 and a restock interval counts from midnight of 1970-01-01 in that zone (so `6h` resets at 00:00, 06:00, 12:00 and 18:00). A daylight saving change shortens or lengthens one window at most. Changing the zone applies on reload; counters keep their stored window, so a change may move a reset by up to a few hours once.
- The lore shows "Limit: x/N left" or "In stock: x/N" and, once something was used, the time until it resets. When the shop is out of stock or the limit is reached, the entry shows "not available right now", and a click is refused with a message that says how much is left. A purchase that would exceed the limit or the stock is refused as a whole and never partially given; the counters are written in the same step as the money and items, and if the counter cannot be saved the transaction is taken back.
- **Where counters live:** every limit and stock is a hidden persistent text variable `vibecore-generated:shop/<shop>/<entry>/<buy|sell|stock>` holding `window:used`. The namespace `vibecore-generated` is reserved: `variables.yml` may not use it, the variables do not appear in `variables.yml` or in menus, and they do not count toward the per-player value limit. They are declared again after every reload; the values are saved with the other persistent values (`data/variables.txt`), within about a second after a purchase and on shutdown. A counter whose limit or stock is removed from the shop file is kept as an orphan value and picked up again if you add it back. Per-player counters stay in the file after a window has passed; they are overwritten on the next purchase.
- `/vibecore shop export` leaves limits and stock out, because they belong to the shop file.
- `has-money` and `has-item` accept `times: quantity` (`has-money: {amount: 24, times: quantity}`), and `has-quota: {key: ..., amount: 1, times: quantity}` asks whether a limit or stock has room. The shop compiler uses them for the selector's buttons; `times: quantity` works in amount-selector menus only.

### Shop log

Every completed shop transaction is appended to `data/transactions.log` (the same file that records transactions that could not be reverted): `2026-12-05T10:15:30Z shop-trade player=<uuid> name=Steve shop=farm entry=wheat kind=buy material=wheat amount=16 price=24`. `/vibecore shop log [player] [limit]` (`vibecore.shop.log`) shows the newest first with time (in the shop time zone), player, item, amount and price; `limit` is 1 to 50 (default 10). Only the newest 512 KiB of the file are read, and the file moves to `transactions.log.1` when it passes 8 MiB.

## Cursor screens

Set `modules.cursor: true`, reload, and run `/vibecore screen open example`. Aim with your crosshair, click with either mouse button, and sneak to close. The panel stays where you opened it and closes if you move more than three blocks from the opening position. The bundled counter shares the saved click count with the example menu. Enable `modules.menu` to use the example's menu button.

Screens can also be built in game, without editing files: templates, themes, placing widgets with the crosshair and the wheel, and a try-out view (see [the editor guide](docs/EDITOR.md#building-cursor-screens-in-game)).

Screen files live in `screens/`. For example, `screens/shop/main.yml` is `vibecore:shop/main`. Set `schema-version: 1`, width and height from 0.5 to 6 blocks, and distance from 1 to 5 blocks. Optional settings include a viewer `permission`, a quoted eight-digit ARGB `background`, and a MiniMessage `sneak-hint`. Set the hint to an empty string to hide it.

Each element has a unique `key` and normalized `x`, `y`, `width` and `height` from the top-left corner of its parent. The last visible and enabled interactive element under the cursor receives the input. Widgets accept an optional `visible` condition, except for modal wrappers. Buttons, toggles, sliders and lists also accept `enabled`. Conditions are checked again at input time. Actions use menu syntax, including the command allowlist. Reload keeps the previous catalog if validation fails.

| `type` | Widget keys |
| --- | --- |
| `button` (default) | `text`, optional `hover-text`, `click` |
| `label` | `text`, which may be a `<glyph:id>` picture. Cannot be clicked. |
| `toggle` | Boolean `var`, `text-on`, `text-off`, optional `hover-text-on`, `hover-text-off`, `on-change` |
| `slider` | Number `var`, `min`, `max`, `step`, optional `text`, `hover-text`, `on-change`. Click along the track (the whole first and last cell select `min` and `max`) or scroll while hovering. |
| `progress` | Numeric `value` operand (literal, `{var: key}` or `{data: name}`), `min`, `max`, optional `text` with `{percent}`. Display only. |
| `list` | `rows-visible` (1–10), normalized `row-height`, up to 200 `entries` with `key`, `text` and optional `hover-text`, `visible`, `enabled`, `click`. The position indicator shows the first visible row and total visible entries. Row templates resolve to one line of text fitted inside each row; a line too long for the floor below wraps onto a second line when the row is high enough. All visible rows share one text size. Rows never shrink below `min-scale` (0.4–1, default 0.5); longer ones get an ellipsis (ids and paths in the middle, keeping their last segment) and show their full text in a tooltip while hovered. Any widget may set `min-scale` (default 0.4). Give buttons or toggles the same `fit-group: name` to share a size across a grid (the tab bar always does). |
| `modal` | `elements` with coordinates relative to the modal, optional `dismiss-outside` (default false). Hidden until opened. One modal can be active per session, and its rectangle confines hit testing. |

Use `emit: {type: modal, open: controls}` to open or replace the active modal, and `emit: {type: modal, close: controls}` or `close: true` to close it. Use `emit: {type: scroll, list: shortcuts, by: -1}` or `by: 1` to scroll an active list via a button. Offsets are per session. Hotbar changes are consumed only over an eligible slider or list. Scrolling down moves a list down; scrolling up raises a slider. The shortest circular slot change determines direction (8→0 counts as down, 0→8 as up). Number keys produce the same event as the wheel. Clicks are debounced at 150 ms and wheel notches separately at 40 ms.

Slider ranges have a finite span and at most 1,000 steps. The endpoints are selectable even when the final interval is shorter than `step`. `on-change` sees the widget's staged write in the same action chain. Effects run after commit. Each screen allows up to 64 elements including modal children and 128 TextDisplays per session including the background, marker and tooltip. Lists use one display per viewport row plus the indicator. Bars use one track display and one display for an optional caption. Each modal has a background display.

### Tabs and text input

Set `tabs: [{id: profile, label: Profile, icon: "<glyph:profile>", permission: vibecore.profile}]` and assign `tab: profile` to widgets. Unassigned widgets appear on every tab. The bar takes the top 0.15 of the panel, so widgets (except modals) must start below it. Hover, click or scroll over the top bar, or use emit types `tab:profile`, `next-tab` and `previous-tab`.

A `text-input` widget uses `var` to bind a player or session text variable. Set `text: "Name: {value}"` and `prompt: "Type a name"`. Optional fields are `timeout` (1 to 120 seconds), `max-length` (1 to 256) and `pattern` (a full-match regex of at most 128 characters). The reply stays private and the screen refreshes. Type `cancel` or `iptal` to dismiss the prompt. Chat sent within `chat-input.grace-millis` (default 1500) after the answer is not broadcast either.

## HUDs and popups

Enable the module with `modules.hud: true`. HUDs are YAML files in `huds/` and popups in `popups/`; the bundled examples show both.

- Each player sees the first HUD, by highest `priority` and then name, whose `when` condition holds. Conditions and text use the same variables, data, PlaceholderAPI and glyph tags as menus.
- A HUD has an `actionbar` text, a `bossbar` (text, colour, overlay and progress as `value`/`max`), a `sidebar` or any mix of them, refreshed every `refresh-ticks` (5 to 200). Text is only re-sent when it changed or the action bar is about to fade.
- A `sidebar` has a `title` and 1 to 15 `lines`; a line is text or `{text, when}` (left out while the condition fails), and `""` is a blank line. Score numbers are hidden. It uses a scoreboard of its own for each player and puts the previous one back when the HUD hides it, changes or the module stops. If another plugin gives the player a different scoreboard, that one is left alone. The previous scoreboard is also put back on quit, reload and disable. Health, hunger, armour, experience and hotbar cannot be hidden per player by a server.

> **Name-tag teams:** a sidebar gives the player a scoreboard of their own. While it shows, the teams of the server's main scoreboard (name-tag prefixes, colours, visibility and collision rules) do not apply to what that player sees. Do not use a `sidebar` together with a plugin that relies on those teams.

```yaml
sidebar:
  title: "<gold><bold>My Server"
  lines:
    - "<gray>Online: <white><data:online>"
    - ""
    - {text: "<red>Low health!", when: {compare: {left: {data: health}, op: "<", right: 6}}}
```
- `/vibecore hud show <hud>`, `hide`, `reset` and `who` change or explain a player's HUD until they leave; acting on others needs `vibecore.hud.others`. A HUD with a `when` condition can be chosen by yourself only while that condition holds (permission, group or any other data).
- `/vibecore popup <popup> <player|*>` queues a title or action-bar popup for 0.5 to 600 seconds. Each player has a queue of 8; an action-bar popup takes the action bar while it is shown.

### Elements: bars, text and pictures anywhere on screen

A HUD can also carry `elements`, drawn with resource pack glyphs and pinned to one of nine points of the screen (`top-left`, `top`, `top-right`, `left`, `center`, `right`, `bottom-left`, `bottom`, `bottom-right`) with `x`/`y` offsets in GUI pixels (positive is right and down, -400 to 400). They need the `hud` and `pack` modules; run `/vibecore pack build` (or reload) after changing them.

```yaml
# huds/survival.yml
schema-version: 1
priority: 10
refresh-ticks: 5
elements:
  health: {type: bar, source: health, anchor: bottom, x: -50, y: -30}
  food:   {type: bar, source: food, anchor: bottom, x: 50, y: -30, reverse: true}
  armor:  {type: bar, source: armor, anchor: bottom, x: -50, y: -41, fill: "#c9d1d9"}
  air:    {type: bar, source: air, anchor: bottom, x: 50, y: -41, reverse: true}
  xp:     {type: bar, source: xp, style: smooth, segments: 90, anchor: bottom, y: -24}
  level:  {type: text, anchor: bottom, y: -38, text: "<green><data:level>"}
  logo:   {type: image, image: logo.png, anchor: top-right, x: -6, y: 6, animation: {type: sway, period: 40, distance: 3}}
```

- `bar`: `source` is `health`, `food`, `armor`, `air`, `xp` or `custom` (with `value` and `max` as numbers, `{var: ...}` or `{data: ...}`). `style` is `icons`, `segments` or `smooth`, `segments` 1 to 50, colours `fill`, `empty` and `border`; `reverse` fills from the right, `hide-full` hides it while full (default for air), `creative: true` keeps it in creative and spectator mode.
- `text`: MiniMessage with the same tags as other HUD text. It holds printable ASCII and Turkish letters; other characters become `?`, and `<glyph:>` tags are not available here.
- `image`: a PNG from `assets/images/`, `height` to scale it, `frames` pictures stacked vertically.
- Every element takes `when`, `hidden: true` and `animation` (`frames`, `blink` or `sway`, with `period` in ticks, `distance` and `play`).
- `/vibecore hud element <show|hide|toggle> <element> [player]` (`vibecore.hud.element`) and `/vibecore hud anim <play|pause|restart> <element> [player]` (`vibecore.hud.animation`); other players also need `vibecore.hud.others`. Choices last until `hud reset` or quit. Menus and cursor screens can do the same: `emit: {type: hud-element, element: logo, do: toggle}` and `emit: {type: hud-animation, element: logo, do: pause}`. The admin hub's HUD page offers all of them.

Pack settings, all optional, in `assets/pack.yml`:

```yaml
hud:
  anchoring: shader            # or fixed: no shader, positions assume the screen below
  assumed-screen: {width: 480, height: 270}
  carrier-color: white         # this boss bar colour becomes invisible
  hide-vanilla: [health, food, armor, air, experience]
  crosshair: cross             # vanilla, none, dot, cross, circle or {image: aim.png}
```

A vanilla part is only hidden when some element bar shows the same value.

**Limits, plainly:**

- The server does not know a player's window size or GUI scale. With `anchoring: shader` the client places each element on its real screen, so corners stay corners at any GUI scale and on ultrawide screens. Sizes are GUI pixels: at a larger GUI scale elements look larger and may overlap, and a small window can push offset elements into each other.
- The shader replaces the vanilla `rendertype_text` vertex shader. Shader mods (Iris, OptiFine shader packs) or another pack with the same file can override it; elements then appear off screen. Use `anchoring: fixed` there: it is exact only for the assumed screen size, and cannot go above the top few pixels.
- Elements travel in the name of an invisible boss bar. Other boss bars of the carrier colour become invisible too, and a boss bar that another plugin showed first pushes the elements down by 19 pixels.
- Hidden vanilla parts are hidden by the pack for everyone who loaded it, including while your element is hidden or the `hud` module is off. Elements are sent unless the client reported the pack as declined or failed (or is a Bedrock player), so deliver the pack on join: a client that was never given it shows missing-character boxes. Without the pack players keep the vanilla HUD and see no elements. Mount hearts and the jump bar stay. With `experience` hidden, the level number is removed only by the shader.
- The crosshair keeps the vanilla inverting blend, so its colour follows the world behind it.

## Holograms

Enable the module with `modules.hologram: true`. Designs are YAML files in `holograms/` with timed slides of text lines, billboard, view range, scale, shadow, background and an optional per-viewer `visible` condition; the bundled example shows two slides. A design is placed with `/vibecore hologram place <design>` and can be placed many times; editing the design updates every placement.

- Every viewer gets a separate text display that only they can see, so `<player>`, variables and data show each viewer's own values, and nobody sees another viewer's text.
- Displays are never saved with the world: they exist only near viewers in loaded chunks and are removed when the viewer leaves the range, quits, or the module stops or reloads.
- Placements are stored in `data/holograms.txt` with ids `h1`, `h2`, … that are never reused. `/vibecore hologram list`, `nearest`, `move <id>`, `tp <id>` and `remove <id>` manage them.

### Item and block media

In a slide's `lines`, mix text with `item: {material: diamond, scale: 0.55, spin: 90}` and `block: {data: "minecraft:oak_log[axis=x]", scale: 0.4}`. Item lines also accept `custom-model-data` and `item-model`. Spin is in degrees per second. All lines follow the design animation. Place the bundled example with `/vibecore hologram place media`.

### Animation

Add an `animation` section to a design to move it. The server sends one transformation per segment and the client interpolates between them, so a smooth animation costs only a few updates per second per viewer (at most 40 updates per tick for the whole server; extra updates are skipped, never queued). All viewers share one clock.

```yaml
animation:            # a preset
  preset: float       # float, spin, pulse, bounce or sway
  amplitude: 0.12     # blocks (float, bounce), degrees per period (spin, sway), scale change (pulse)
  period: 3           # seconds per cycle, at least 0.25
  phase: 0.5          # seconds; placements with different phases do not move in step
  loop: true          # true, false (play once and hold) or ping-pong
```

```yaml
animation:            # or keyframes: absolute poses, at most 64, strictly increasing times
  loop: ping-pong
  keyframes:
    - {time: 0, y: 0, yaw: -25, easing: ease-in-out}
    - {time: 1.5, y: 0.25, scale: 1.15, yaw: 25, easing: ease-in-out}
    - {time: 3, y: 0, yaw: -25}
```

A keyframe has `time` (seconds, up to 3600), `x`, `y`, `z` (blocks, up to 16), `scale` (0.05 to 8, multiplied with the design scale), `yaw`, `pitch`, `roll` (degrees, up to 3600) and `easing` (`linear`, `ease-in`, `ease-out`, `ease-in-out`, `step`) describing the way to the next keyframe. Use either a preset or keyframes, never both. Invalid values are reported with their path and the design is not loaded. The bundled `animated` and `keyframes` designs are examples.

### Placement wand

`/vibecore hologram wand` gives a marked item (needs `vibecore.hologram.wand`, which is checked at every use). While it is held, breaking, placing, attacking and interacting with entities are cancelled.

- Right-click a block: place the selected design above that face (or flush against its side).
- Left-click: select the nearest placement within 8 blocks; its id is shown in the action bar.
- Sneak and scroll: move the selected placement up or down by 0.1 block.
- Sneak and right-click in the air: select the next design.
- `/vibecore hologram undo` reverts your last 10 placement changes (placing, moving, removing). History is kept in memory only and is dropped on quit. Every change goes through the placement store and is saved atomically.

## Rank badges

Enable the module with `modules.badge: true` (and `modules.pack: true` for the pictures). A badge in `badges/` has a display name, a description and either a `glyph` from `assets/pack.yml` or a `style` that VibeCore draws for you (`vip`, `mvp` and `staff` are written on a first install):

```yaml
schema-version: 1
name: "<gold>VIP"
style:
  text: "★ VIP"        # up to 16: capitals, digits, punctuation, Turkish letters, ★ ♦ ♥ ✔
  preset: gold         # gold, diamond, emerald, ruby, amethyst, iron, dark
```

A style may override `background` and `text-color` (one `"#RRGGBB"`/`"#RRGGBBAA"` colour, two for a gradient, or `none`), `gradient` (`vertical` row by row, or `horizontal`), `border` and `shadow` (a colour or `none`), `highlight`, `rounded`, `icon` (a PNG of at most 16x9 from `assets/images/`), `padding` (1 to 6), `spacing` (0 to 3), `height` and `ascent`. Pictures are 11 pixels high; keep `height: 11` for sharp pixels. The pack build adds the glyph `badge_<file name>` (used by `<glyph:badge_vip>`) and writes an enlarged copy to `packs/badges/`. `/vibecore badge list [search]` finds badges by id or name (Turkish dotted and dotless i match either way) and `/vibecore badge preview <badge>` shows the badge with click-to-copy forms: the character, its `XXXX` escape, its code point and the `<glyph:id>` tag for chat, tab or name-tag plugins. `%vibecore_badge_vip%` (with the PlaceholderAPI expansion) gives the character for prefixes; other plugins' text shows it only with `default-font: true` in `assets/pack.yml` (see Resource pack). A badge is only a picture: it never grants a permission or a group.

### Layers and painting

Besides the keys above a style takes `width` (least width, content centred), `left-spacing` (empty pixels before the picture), `hue` (-180 to 180) and `codepoint` (`"U+E900"`, the fixed character of the glyph). `ascent` is the baseline: how many pixels of the picture stand above the text line.

With `layers`, you decide what is drawn and in which order, on a canvas of `width` by `rows` pixels (4 to 32, default 11):

```yaml
style:
  text: VIP
  preset: gold
  width: 30
  layers:
    - {type: frame}
    - {type: highlight}
    - {type: shadow}
    - {type: text}
    - type: painting
      opacity: 0.8
      ops:
        - {mirror: horizontal}
        - {pencil: [[2, 2], [3, 3]], color: "#ffffff"}
```

Layer types are `frame`, `highlight`, `shadow`, `text`, `icon`, `image` (a PNG up to 256x32) and `painting`; each takes `visible`, `opacity`, `x` and `y`, and uses the style's colours unless it sets its own (at most 16 layers). Reorder or copy list entries to reorder or duplicate layers.

A painting layer runs its `ops` in order (at most 256). Tools: `pencil` (points joined by lines; `brush` 1 to 8, `pixel-perfect`), `erase`, `line: [x1, y1, x2, y2]`, `rect` and `ellipse: [x, y, width, height]` (`filled`), `fill: [x, y]`, `shade` (points or `selection`, `amount` -1 to 1), `select` (`{rect: [...]}`, `{polygon: [...]}` as a lasso, `{wand: [x, y]}` as a magic wand, or `none`), `move: [dx, dy]` and `mirror` (`horizontal`, `vertical`, `both`, `none`). `color` is a colour, `none` (erase) or `"at:x,y"`, which picks a colour already drawn. A selection limits what later operations change. These are file-based forms of pixel-editor tools; there is no graphical editor.

## Resource pack

Enable the module with `modules.pack: true`. Declare content in `plugins/VibeCore/assets/pack.yml` and put PNG files in `assets/images/`:

```yaml
schema-version: 1
glyphs:
  coin: {image: coin.png, height: 8, ascent: 7}
items:
  ruby: {texture: ruby.png}
```

`/vibecore pack build` validates every file and writes `packs/vibecore-java.zip` with its SHA-1 for Java Edition 1.21.4 (pack format 46). Glyphs form their own font `vibecore:glyphs`; menus show them with `<glyph:coin>`. VibeCore's own menus and text need nothing more. Items become `model: vibecore:ruby` (or just `model: ruby`). The same input always produces the same file. A glyph keeps its character across builds, and a removed glyph's character is never handed to another one. A failed build keeps the previous pack. Images are limited to 1 MiB, and glyph images to 256×256.

### Default font (opt-in)

Set `default-font: true` in `assets/pack.yml` and rebuild to also append the pack characters to `minecraft:default`. Badges and glyphs then show in text that other plugins write (chat, tab list, name tags), for example through `%vibecore_badge_vip%`. It is off by default because it has a cost: the pack hash changes, so clients download the pack again, and `minecraft:default` is merged with the providers of every other pack, where the same code point in two packs shows only one of the pictures.

### Fixed characters and artwork sources

A glyph takes `codepoint: "U+E900"` (private use, U+E200 to U+F8FF; Bedrock uses the characters below for its own symbols) when other configuration expects that exact character, and `source: "author, licence, address"` to record where artwork came from; sources are listed in `vibecore-mapping.txt` inside the pack. Badge files take the same `source` key.

### Merging other packs

Put other Java resource packs in `assets/packs/` and list them to get one combined pack:

```yaml
merge:
  - {file: other.zip, license: "CC BY 4.0, by Someone"}
merge-conflicts: reject     # or keep-first
```

Font files are combined by appending providers (VibeCore's first, then the list order), so no font is replaced, and new glyphs avoid private use characters the imported packs already use. Any other path with different content, or a character defined twice in a font, is a conflict: by default the build is rejected and names them; `keep-first` keeps the earlier file and records each conflict in the console and in `vibecore-mapping.txt`, together with every imported pack's hash and stated licence. Licence files are copied to `licenses/<pack>/`. `item` overrides are not combined, packs with `overlays` or `filter` sections are refused, and only packs you are allowed to redistribute may be merged. Limits: 8 packs, 32 MiB each, 128 MiB unpacked.

Other pack plugins can instead take `packs/vibecore-java.zip` and deliver it themselves; leave `pack.send-on-join` off then. Chat, tab list and name tag plugins use the `%vibecore_badge_<id>%` and `%vibecore_glyph_<id>%` placeholders (with `default-font: true`).

### Slot highlight

`slot-highlight: none` hides the client's hover highlight, a colour such as `"#ffd70080"` tints it, and `{back: a.png, front: b.png}` (24x24) replaces it. It is a client texture, so it applies to **every** inventory screen while the pack is loaded, not to single menus or slots: the server is never told which slot the mouse is over. Without the key the vanilla highlight and the pack stay unchanged.

### Design history

Every successful build that changed badge files, `assets/pack.yml` or `assets/images/` is kept in `data/history/` (up to 50 revisions, 64 MiB). `/vibecore pack undo`, `redo` and `revert <number>` restore those files and reload; edits that were not built yet are stored first, so they are not lost. Merged packs are not part of it.

### Screen backgrounds and icons

The `assets/pack.yml` written on a first install already declares four drawn chest panels: `panel3`, `panel6` (dark) and `light3`, `light6`. Add `background: panel6` to a menu, a shop or `shops/hub.yml`, run `/vibecore reload` and offer the built pack:

```yaml
backgrounds:
  panel6: {rows: 6, theme: dark}                       # drawn; fill, border and slot take "#RRGGBB" or "#RRGGBBAA"
  vault: {image: vault.png, ascent: 13, offset-x: -8}  # your own picture, at most 256x256; these are the defaults
```

- A background is drawn behind the title; the title itself stays in place. On a dark drawn panel a title without a colour is written white, and a light plate keeps the client's "Inventory" label readable. A shop with a background has no border unless `filler` is set.
- `model: ruby` on a menu item, state, page entry, shop entry or shop category shows a pack item (checked against `assets/pack.yml`). `model: invisible` with `hide-tooltip: true` makes a click area with nothing in it, for buttons painted on a background.
- `<space:-8>` moves the following text by that many pixels, in any VibeCore text. It and `model: invisible` need a pack with at least one background.
- Upgrading a server does not add backgrounds or badges by itself, so its pack stays as it was; declare them to use them.
- Players whose client reports that it declined or could not load the pack get plain titles, `<glyph:>` and `<space:>` are left out of their text, items with a model of the pack keep the vanilla look of their material, and badges are shown as `[id]`. Players who were never offered the pack by VibeCore are assumed to have it (you may ship it through `server.properties` or another plugin).
- A paginated screen with a background or glyphs in its title is reopened on a page change, because the server can only retitle an open inventory in the default font.

To deliver the pack, upload `packs/vibecore-java.zip` after every build to an HTTPS address you control and set `pack.url` in `config.yml`. Clients check the file against the build's SHA-1, so the uploaded file must be the built one. `pack.send-on-join` offers it when players join and `/vibecore pack send [player|*]` offers it on demand. `pack.on-decline` decides whether players who decline or cannot load it stay online (`keep`) or are disconnected (`kick`); a pack is never re-offered in a loop. `/vibecore pack status` shows the responses of online players.

Instead of uploading, you can let VibeCore host the pack with `pack.host` (off by default, JDK only, no extra dependency). Set `pack.host.enabled: true`, open the `port` (default 8163) in your firewall and set `public-url` to the address players reach, for example `http://play.example.com:8163`. While `pack.url` is empty, players are sent to `<public-url>/<sha1>.zip` automatically, and a rebuild switches to the new hash at once (the old one answers 404). The host serves only the current pack, with GET and HEAD, at its exact SHA-1 path; every other path answers 404 and every other method 405, and no file path is ever taken from a request. Each client address is limited to `requests-per-minute` (default 30, then 429), at most `max-concurrent` downloads (default 8) are sent at once and further players wait their turn (connections beyond eight times that number, at least 64 handled plus 64 waiting, are dropped), a request that does not arrive within ten seconds is closed, and slow transfers are cut off after `request-timeout-seconds`. Addresses of one IPv6 /64 count as one client. If the port is busy the pack module reports the problem and the rest of VibeCore keeps working; `/vibecore pack status` shows the listening address, served hash and request counts. One public address has at most half of `max-concurrent` (at least 2) downloads at once; loopback and private addresses are exempt from that cap. Behind a reverse proxy, bind to `127.0.0.1`; the per-address limit then sees the proxy's address.

**Public servers should not rely on the built-in host.** It bounds what a flood can use (connections beyond the limit above are closed at once), but it cannot tell clients apart before their request has arrived, so someone holding enough connections can keep players from downloading. Upload the pack to an external host or CDN and set `pack.url`, or put a reverse proxy with its own connection limits in front of `pack.host`.

## Editor (experimental)

Off by default (`modules.editor`). Work on design files in a draft, see the diff, apply, and undo. `/vibecore editor` needs `vibecore.editor.use`; creating and editing drafts needs `vibecore.editor.edit`, applying and undo need `vibecore.editor.apply`, and other people's drafts need `vibecore.editor.admin` (all default to operators). Full guide: [docs/EDITOR.md](docs/EDITOR.md).

### Offline web editor

A single HTML file, `plugins/VibeCore/web-editor/index.html` (also [docs/web-editor/index.html](docs/web-editor/index.html)), edits menus, cursor screens, holograms, HUD elements, badges and small textures in your browser without any network access. Its design code or files are imported with `/vibecore editor import` and only ever make a draft. Guide: [docs/WEB-EDITOR.md](docs/WEB-EDITOR.md).

## Store delivery

A store plugin can deliver purchases with the console command `vibecore deliver <txid> <player> <package>`: rewards are defined in `stores.yml`, a transaction is given once, offline players receive it when they join, and `deliver refund <txid>` takes reversible rewards back. No web listener, no secrets, no payment data. Guide: [docs/STORE.md](docs/STORE.md).

## Bedrock players (experimental)

VibeCore has no hard dependency on Floodgate or Geyser. With [Floodgate](https://geysermc.org/wiki/floodgate/) installed on this server and `modules.bedrock: true`, players who join through it are treated as Bedrock players; without Floodgate the module reports `unsupported` and everyone counts as a Java player. The server needs Floodgate itself, not only Geyser on a proxy.

- Menus and shops open as button forms. A button stands for one visible item; its first lore line is shown under the name, and items without actions become text above the buttons. An item that reacts to several click kinds first asks which one. Pressing a button runs the same permission, visibility, condition, limit and transaction checks as an inventory click, and each form can be answered once, within five minutes. Closing the form, dying or changing worlds closes the menu.
- `emit: {type: input}` asks in chat, as for Java players.
- Cursor screens are refused with a message, holograms are not shown, the Java resource pack is not offered and `<glyph:>` and `<space:>` produce nothing.
- Not covered: a Bedrock resource pack, custom item and glyph mappings, and `<badge>` characters sent to other plugins.

## Development

Read [CONTRIBUTING.md](CONTRIBUTING.md), [the architecture](docs/ARCHITECTURE.md), [the roadmap](docs/ROADMAP.md), [the acceptance plan](docs/ACCEPTANCE.md) and [the upgrade notes](docs/UPGRADING.md). Report problems on [GitHub](https://github.com/siberanka/VibeCore/issues) or [GitLab](https://gitlab.com/siberanka/vibecore/-/issues) and security issues as described in [SECURITY.md](SECURITY.md).

## License

VibeCore is maintained by `siberanka` and licensed under the [VibeCore License](LICENSE): the PolyForm Noncommercial License 1.0.0 together with additional terms ([NOTICE](NOTICE) has a summary):

- You may build, install, change and run VibeCore on any server or network you run or administer, including servers and networks that earn money (store, ranks, subscriptions, donations, advertising).
- You may study it and share copies and changed versions free of charge, with LICENSE and NOTICE.
- You may not sell it: not VibeCore, a copy, a changed version, a fork or a renamed copy, not any part of its source code, not as part of a paid bundle or server setup, and not as a paid product or service whose value comes mainly from it.
- If you copy, quote or adapt any part of VibeCore, even a single code block, credit it where readers see it: name VibeCore and siberanka, link to this repository and say whether you changed it, for example `Adapted from VibeCore by siberanka (https://github.com/siberanka/VibeCore), VibeCore License.`

Anything beyond these terms needs a separate written license from siberanka. Third-party components keep their own licenses; see [NOTICE](NOTICE) and the [dependency policy](docs/DEPENDENCIES.md).

Minecraft, Mojang, Microsoft and Paper names belong to their respective owners and indicate compatibility targets, not affiliation. VibeCore is not an official Minecraft product.

---
