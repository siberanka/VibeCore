# VibeCore

> Türkçe: [aşağıda](#türkçe)

[![Status](https://img.shields.io/badge/status-under%20development-orange)](#development-status)
[![Version](https://img.shields.io/badge/version-0.1.0--SNAPSHOT-6d5dfc)](CHANGELOG.md)
[![Paper](https://img.shields.io/badge/Paper-1.21.4%2B-3fa9f5)](docs/COMPATIBILITY.md)
[![Java](https://img.shields.io/badge/Java-21%2B-e76f00)](docs/COMPATIBILITY.md)
[![License: VibeCore License (PolyForm Noncommercial 1.0.0 with additional terms)](https://img.shields.io/badge/license-VibeCore%20License%20%28PolyForm%20NC%20%2B%20terms%29-blue.svg)](LICENSE)

VibeCore is a modular Paper plugin for server interfaces and visual content: inventory menus, cursor-driven screens, HUDs and pop-ups, holograms, rank badges and resource pack generation, managed through one project model, one condition/action/variable engine and one visual workspace.

## Development status

> **VibeCore is under construction.** There is no release yet. The modules marked as implemented below pass unit tests and, where noted, live checks on Paper 1.21.4; the rest are planned. Configuration, commands and data formats may still change before the first release.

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
| Hologram animation (presets and keyframes) and the placement wand | Implemented, unit tested; checked on a live Paper 1.21.4 server with a protocol-level test client; smoothness in a real client not yet checked |
| Hologram media, Bedrock fallback | Planned |
| Rank badges: named pack glyphs with search and click-to-copy forms | Implemented, unit tested; not yet checked in a client |
| Badge pixel studio, text rasterizing, Bedrock badge fonts | Planned |
| Java resource pack: glyphs and item models built deterministically from `assets/` | Implemented, unit tested; not yet checked in a client |
| Pack delivery: offer on join or by command, response tracking, keep-or-kick policy | Implemented; the offer is checked live; download and apply in a real client not yet checked |
| Built-in pack hosting: only the current pack by hash, rate limited, off by default | Implemented, unit tested; HTTP behaviour checked live on Paper 1.21.4 |
| Bedrock pack | Planned |
| Visual editor and deployment | Planned |
| Bedrock access through an optional bridge | Planned |

Enabling a planned module in `config.yml` reports it as `not-implemented` in `/vibecore status`; nothing claims to work before it does. See [the roadmap](docs/ROADMAP.md).

## Requirements

- Paper 1.21.4 or newer (each later version needs its own acceptance run; see [compatibility](docs/COMPATIBILITY.md))
- Java 21 or newer on the server

## Building

Requirements: JDK 25 and Apache Maven 3.9 or newer.

```sh
mvn verify
```

The plugin JAR is written to `target/`.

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
| `/vibecore popup <popup> <player>`, `<popup> *` | `vibecore.popup`, `vibecore.popup.all` | operators |
| `/vibecore screen open <screen> [player]` | `vibecore.screen.open`, plus `vibecore.screen.open.others` for a named player | self: everyone, others: operators |
| `/vibecore screen close [player]` | `vibecore.screen.close.others` for a named player | self: everyone, others: operators |
| `/vibecore screen list` | `vibecore.screen.list` | operators |
| `/vibecore hologram designs`, `list`, `nearest`, `place`, `move`, `tp`, `remove` | `vibecore.hologram` | operators |
| `/vibecore hologram wand`, `undo` and using the wand | `vibecore.hologram.wand` | operators |
| `/vibecore badge list [search]`, `preview <badge>` | `vibecore.badge` | everyone |
| `/vibecore pack status` | `vibecore.pack.status` | operators |
| `/vibecore pack build` | `vibecore.pack.build` | operators |
| `/vibecore pack send [player]`, `send *` | `vibecore.pack.send`, `vibecore.pack.send.all` | operators |

`/vc` is a short alias of `/vibecore`. `vibecore.admin` grants exactly the administration permissions listed above. Help and tab completion show only the commands the sender may use.

`/vibecore reload` validates `config.yml` and the message files as a whole on a background worker. If any problem is found, the previous configuration stays active and the problems are reported.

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
- Items accept `model: namespace:key` (item_model component), `custom-model-data: number` and, for `player_head`, `head: viewer`, a player UUID or a skin texture value that points to textures.minecraft.net.
- `emit: {type: input, var: nickname, prompt: "...", timeout: 30}` closes the menu and waits for one chat message. The message is not broadcast; `cancel` stops, the value is validated against the variable (online-player or persistent-player only), and the menu reopens.
- Text accepts `<data:name>` for built-in player data and `<papi:identifier>` for PlaceholderAPI when it is installed; conditions can compare `{data: name}`. Built-in data: name, uuid, world, biome, gamemode, health, max-health, food, saturation, armor, air, level, exp, x, y, z, ping, online, time, flying and sneaking.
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
- Clicks: left buys one bundle, right sells one bundle, shift + left buys `shift-multiplier` bundles, shift + right sells every plain matching item up to `sell-all-max`. Purchases take the money first and then give the items (reverted when the inventory is full); sales take the exact plain items first and then pay. Named, enchanted or customised items are never taken. Without Vault and an economy plugin the shop still opens and buying and selling is refused with a clear message. The click legend and messages are localized (`shop.*` keys in `lang/`); `feedback` overrides the message and sound per shop.
- With `confirm: true` (shop or entry) a click opens a four-row amount selector for that entry: `-64`, `-16`, `-1`, `+1`, `+16`, `+64` change the quantity (in bundles), the buy and sell buttons show the live total and run the transaction. The amount selector checks affordability for the whole quantity: the buy button greys out when the total price is more than the player has, and the sell button when the player holds fewer items than the quantity needs. Its back button reopens the shop on the page the player came from.
- **Hub:** shops with a `category` (`name`, `icon`, `slot` as sort order, `lore`) are listed in a paginated menu opened by `/vibecore shop`; shops the viewer may not open are hidden. The reserved file `shops/hub.yml` can set the hub's `title`, `permission` and `open-command` (for example `/shops`). The hub is `vibecore:shops/hub`.
- `/vibecore shop export <shop>` writes the generated menus as normal YAML to `menus/shop-<shop>.yml`, menu `vibecore:shop-<shop>` (and `menus/shop-<shop>/<entry>.yml` for amount selectors) so you can edit beyond the wizard. Existing files are never overwritten, files are written atomically, and the `open-command` is left out so the copy does not clash with the shop; remove or rename the shop file and run `/vibecore reload` to use the copy.
- **Hidden entries leave no gap.** An entry hidden by `permission` or a `visible` condition is left out for that viewer and the entries after it move up, so pages are always full and the page count follows what the viewer can see. Clicks use what is on the screen but are checked again at click time, so a permission lost after the screen was drawn is refused.
- **Opening on a page:** `/vibecore menu open <menu> [player] [page:N]` and `/vibecore shop open <shop> [player] [page:N]` open on page N (from 1; a page past the end opens the last page). `page:N` may stand anywhere after the menu name; the first one is taken as the page and is not passed on as a menu argument. In menus, `emit: {type: open, menu: ..., page: 3}` opens a page and `page: return` reopens the menu on the page this one was opened from, which is what the selector's back button and the shop's hub button use.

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

Screen files live in `screens/`. For example, `screens/shop/main.yml` is `vibecore:shop/main`. Set `schema-version: 1`, width and height from 0.5 to 6 blocks, and distance from 1 to 5 blocks. Optional settings include a viewer `permission`, a quoted eight-digit ARGB `background`, and a MiniMessage `sneak-hint`. Set the hint to an empty string to hide it.

Each element has a unique `key` and normalized `x`, `y`, `width` and `height` from the top-left corner of its parent. The last visible and enabled interactive element under the cursor receives the input. Widgets accept an optional `visible` condition, except for modal wrappers. Buttons, toggles, sliders and lists also accept `enabled`. Conditions are checked again at input time. Actions use menu syntax, including the command allowlist. Reload keeps the previous catalog if validation fails.

| `type` | Widget keys |
| --- | --- |
| `button` (default) | `text`, optional `hover-text`, `click` |
| `toggle` | Boolean `var`, `text-on`, `text-off`, optional `hover-text-on`, `hover-text-off`, `on-change` |
| `slider` | Number `var`, `min`, `max`, `step`, optional `text`, `hover-text`, `on-change`. Click along the track or scroll while hovering. |
| `progress` | Numeric `value` operand (literal, `{var: key}` or `{data: name}`), `min`, `max`, optional `text` with `{percent}`. Display only. |
| `list` | `rows-visible` (1–10), normalized `row-height`, up to 200 `entries` with `key`, `text` and optional `hover-text`, `visible`, `enabled`, `click`. The position indicator shows the first visible row and total visible entries. Row templates resolve to single-line text fitted inside each row. |
| `modal` | `elements` with coordinates relative to the modal, optional `dismiss-outside` (default false). Hidden until opened. One modal can be active per session, and its rectangle confines hit testing. |

Use `emit: {type: modal, open: controls}` to open or replace the active modal, and `emit: {type: modal, close: controls}` or `close: true` to close it. Use `emit: {type: scroll, list: shortcuts, by: -1}` or `by: 1` to scroll an active list via a button. Offsets are per session. Hotbar changes are consumed only over an eligible slider or list. Scrolling down moves a list down; scrolling up raises a slider. The shortest circular slot change determines direction (8→0 counts as down, 0→8 as up). Number keys produce the same event as the wheel. Clicks are debounced at 150 ms and wheel notches separately at 40 ms.

Slider ranges have a finite span and at most 1,000 steps. The endpoints are selectable even when the final interval is shorter than `step`. `on-change` sees the widget's staged write in the same action chain. Effects run after commit. Each screen allows up to 64 elements including modal children and 128 TextDisplays per session including the background and marker. Lists use one display per viewport row plus the indicator. Bars use one track display and one display for an optional caption. Each modal has a background display.

## HUDs and popups

Enable the module with `modules.hud: true`. HUDs are YAML files in `huds/` and popups in `popups/`; the bundled examples show both.

- Each player sees the first HUD, by highest `priority` and then name, whose `when` condition holds. Conditions and text use the same variables, data, PlaceholderAPI and glyph tags as menus.
- A HUD has an `actionbar` text, a `bossbar` (text, colour, overlay and progress as `value`/`max`) or both, refreshed every `refresh-ticks` (5 to 200). Text is only re-sent when it changed or the action bar is about to fade.
- `/vibecore hud show <hud>`, `hide`, `reset` and `who` change or explain a player's HUD until they leave; acting on others needs `vibecore.hud.others`.
- `/vibecore popup <popup> <player|*>` queues a title or action-bar popup for 0.5 to 600 seconds. Each player has a queue of 8; an action-bar popup takes the action bar while it is shown.

## Holograms

Enable the module with `modules.hologram: true`. Designs are YAML files in `holograms/` with timed slides of text lines, billboard, view range, scale, shadow, background and an optional per-viewer `visible` condition; the bundled example shows two slides. A design is placed with `/vibecore hologram place <design>` and can be placed many times; editing the design updates every placement.

- Every viewer gets a separate text display that only they can see, so `<player>`, variables and data show each viewer's own values, and nobody sees another viewer's text.
- Displays are never saved with the world: they exist only near viewers in loaded chunks and are removed when the viewer leaves the range, quits, or the module stops or reloads.
- Placements are stored in `data/holograms.txt` with ids `h1`, `h2`, … that are never reused. `/vibecore hologram list`, `nearest`, `move <id>`, `tp <id>` and `remove <id>` manage them.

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

Enable the module with `modules.badge: true`. A badge in `badges/` names a glyph from `assets/pack.yml` with a display name and description. `/vibecore badge list [search]` finds badges by id or name (Turkish dotted and dotless i match either way) and `/vibecore badge preview <badge>` shows the badge with click-to-copy forms: the character, its `XXXX` escape, its code point and the `<glyph:id>` tag for chat, tab or name-tag plugins. A badge is only a picture: it never grants a permission or a group.

## Resource pack

Enable the module with `modules.pack: true`. Declare content in `plugins/VibeCore/assets/pack.yml` and put PNG files in `assets/images/`:

```yaml
schema-version: 1
glyphs:
  coin: {image: coin.png, height: 8, ascent: 7}
items:
  ruby: {texture: ruby.png}
```

`/vibecore pack build` validates every file and writes `packs/vibecore-java.zip` with its SHA-1 for Java Edition 1.21.4 (pack format 46). Glyphs form their own font `vibecore:glyphs`, so no existing font is replaced; menus show them with `<glyph:coin>`. Items become `model: vibecore:ruby`. The same input always produces the same file. A glyph keeps its character across builds, and a removed glyph's character is never handed to another one. A failed build keeps the previous pack. Images are limited to 1 MiB, and glyph images to 256×256.

To deliver the pack, upload `packs/vibecore-java.zip` after every build to an HTTPS address you control and set `pack.url` in `config.yml`. Clients check the file against the build's SHA-1, so the uploaded file must be the built one. `pack.send-on-join` offers it when players join and `/vibecore pack send [player|*]` offers it on demand. `pack.on-decline` decides whether players who decline or cannot load it stay online (`keep`) or are disconnected (`kick`); a pack is never re-offered in a loop. `/vibecore pack status` shows the responses of online players.

Instead of uploading, you can let VibeCore host the pack with `pack.host` (off by default, JDK only, no extra dependency). Set `pack.host.enabled: true`, open the `port` (default 8163) in your firewall and set `public-url` to the address players reach, for example `http://play.example.com:8163`. While `pack.url` is empty, players are sent to `<public-url>/<sha1>.zip` automatically, and a rebuild switches to the new hash at once (the old one answers 404). The host serves only the current pack, with GET and HEAD, at its exact SHA-1 path; every other path answers 404 and every other method 405, and no file path is ever taken from a request. Each client address is limited to `requests-per-minute` (default 30, then 429), at most `max-concurrent` requests (default 8) run at once, and slow transfers are cut off after `request-timeout-seconds`. If the port is busy the pack module reports the problem and the rest of VibeCore keeps working; `/vibecore pack status` shows the listening address, served hash and request counts. Behind a reverse proxy, bind to `127.0.0.1`; the per-address limit then sees the proxy's address.

## Development

Read [CONTRIBUTING.md](CONTRIBUTING.md), [the architecture](docs/ARCHITECTURE.md), [the roadmap](docs/ROADMAP.md) and [the acceptance plan](docs/ACCEPTANCE.md). Report problems on [GitHub](https://github.com/siberanka/VibeCore/issues) or [GitLab](https://gitlab.com/siberanka/vibecore/-/issues) and security issues as described in [SECURITY.md](SECURITY.md).

## License

VibeCore is maintained by `siberanka` and licensed under the [VibeCore License](LICENSE): the PolyForm Noncommercial License 1.0.0 together with additional terms ([NOTICE](NOTICE) has a summary):

- You may build, install, change and run VibeCore on any server or network you run or administer, including servers and networks that earn money (store, ranks, subscriptions, donations, advertising).
- You may study it and share copies and changed versions free of charge, with LICENSE and NOTICE.
- You may not sell it: not VibeCore, a copy, a changed version, a fork or a renamed copy, not any part of its source code, not as part of a paid bundle or server setup, and not as a paid product or service whose value comes mainly from it.
- If you copy, quote or adapt any part of VibeCore, even a single code block, credit it where readers see it: name VibeCore and siberanka, link to this repository and say whether you changed it, for example `Adapted from VibeCore by siberanka (https://github.com/siberanka/VibeCore), VibeCore License.`

Anything beyond these terms needs a separate written license from siberanka. Third-party components keep their own licenses; see [NOTICE](NOTICE) and the [dependency policy](docs/DEPENDENCIES.md).

Minecraft, Mojang, Microsoft and Paper names belong to their respective owners and indicate compatibility targets, not affiliation. VibeCore is not an official Minecraft product.

---

## Türkçe

### VibeCore

VibeCore; envanter menüleri, imleçle kullanılan ekranlar, HUD ve açılır bildirimler, hologramlar, rütbe rozetleri ve kaynak paketi üretimini tek proje modeli, ortak koşul/eylem/değişken motoru ve tek görsel çalışma alanıyla yöneten modüler bir Paper eklentisidir.

### Geliştirme durumu

> **VibeCore yapım aşamasındadır.** Henüz bir sürüm yayımlanmadı. Aşağıda uygulandı olarak işaretlenen modüller birim testlerinden ve belirtilen yerlerde Paper 1.21.4 üzerindeki canlı denetimlerden geçer; diğerleri planlanmıştır. İlk sürümden önce yapılandırma, komutlar ve veri biçimleri değişebilir.

| Alan | Durum |
| --- | --- |
| Çekirdek: yaşam döngüsü, doğrulanan yapılandırma ve güvenli yeniden yükleme, Türkçe ve İngilizce mesajlar, modül durumları, sınırlı arka plan işçileri, tanı bilgisi | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Ortak model: kimlikler, şema geçişleri, tipli ve kapsamlı değişkenler ve değişken deposu, kalıcı glyph ve model verisi kaydı | Uygulandı, birim testleri var |
| Koşul ve eylem motoru: karşılaştırmalar, dallanma, başarısızlık kapıları, ya hep ya hiç işlenen değişken eylemleri | Uygulandı, birim testleri var |
| Envanter menüleri: durumlar, görünürlük, tıklama eylemleri ve korumalı oturumlarla YAML menüler | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Mağaza eylemleri: Vault ile para, düz eşya alma/verme, alım gücü koşulları, geri alınan işlemler | Uygulandı, birim testleri var; Vault ve bir ekonomi eklentisi, art arda tıklama, dolu envanter ve isimli eşyalarla birlikte Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Menü sayfaları ve üretilen mağazalar: sayfalı menüler, hub'lı kısa mağaza dosyaları, miktar seçici, hepsini satma, oyuncu başı limitler, yenilenen stok ve işlem kaydı | Uygulandı, birim testleri var; Vault ve bir ekonomi eklentisiyle, yeniden başlatma sonrası limitler dahil Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Yönetim paneli: modüller ve ayarlar imleç ekranından veya tıklanabilir sohbet panelinden yönetilir | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| PlaceholderAPI: VibeCore metninde `<papi:...>` ve ayrı `%vibecore_...%` genişlemesi | Uygulandı, birim testleri var; PlaceholderAPI ile Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Koşul ve önceliğe göre actionbar ve bossbar HUD'ları, elle seçim, popup'lar | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| İmleç ekranları: izleyiciye özel panel, üzerine gelme, tıklama eylemleri, anahtarlar, kaydırıcılar, ilerleme çubukları, kaydırmalı listeler, modallar, fare tekerleği; eğilme, menü, ışınlanma, ölüm, çıkış ve yeniden yüklemede güvenli kapanış | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Metin hologramları: süreli slaytlı tasarımlar, izleyiciye özel metin ve görünürlük, yerleşimler | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Hologram animasyonu (hazır ayarlar ve anahtar kareler) ve yerleştirme asası | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi; gerçek istemcide akıcılık henüz denenmedi |
| Hologram medyası, Bedrock yedeği | Planlandı |
| Rütbe rozetleri: aranabilir, kopyalanabilir biçimleriyle adlandırılmış paket glyph'leri | Uygulandı, birim testleri var; henüz istemcide denenmedi |
| Rozet piksel stüdyosu, metin rasterleştirme, Bedrock rozet fontları | Planlandı |
| Java kaynak paketi: `assets/` klasöründen deterministik üretilen glyph ve item modelleri | Uygulandı, birim testleri var; henüz istemcide denenmedi |
| Paket dağıtımı: girişte veya komutla sunma, yanıt takibi, tut ya da at politikası | Uygulandı; paket teklifi canlı denendi; gerçek istemcide indirme ve uygulama henüz denenmedi |
| Dahili paket barındırma: yalnız güncel paket, hash ile, hız sınırlı, varsayılan kapalı | Uygulandı, birim testleri var; HTTP davranışı Paper 1.21.4 üzerinde canlı denendi |
| Bedrock paketi | Planlandı |
| Görsel editör ve dağıtım | Planlandı |
| İsteğe bağlı köprüyle Bedrock erişimi | Planlandı |

Planlanan bir modül `config.yml` içinde açılırsa `/vibecore status` onu `not-implemented` (henüz uygulanmadı) olarak gösterir; hiçbir özellik çalışmadan çalışıyormuş gibi sunulmaz. Ayrıntılar için [yol haritası](docs/ROADMAP.md).

### Gereksinimler ve derleme

Sunucuda Paper 1.21.4 veya daha yeni bir sürüm ve Java 21 ya da daha yenisi gerekir. Derlemek için JDK 25 ve Maven 3.9+ ile `mvn verify` çalıştırın; JAR `target/` klasörüne yazılır.

### Komutlar

`/vibecore help` herkese açıktır. `status`, `diagnostics` ve `reload` varsayılan olarak yalnız operatörlere açıktır (`vibecore.admin.*`). `/vibecore reload` bütün yapılandırmayı doğrular; tek bir hata bile varsa önceki yapılandırma etkin kalır. Menüler için `/vibecore menu open <menü> [oyuncu]`, `close [oyuncu]` ve `list` kullanılır; başka oyuncu adına işlem `.others` yetkisi ister ve menünün kendi yetkisi her zaman görüntüleyen oyuncuya göre denetlenir.

### Yönetim paneli

`/vibecore panel` (kısaca `/vc panel`), imleç modülü çalışıyorsa eklentinin veri klasöründeki düzenlenebilir `screens/admin.yml` ekranını açar. Ekran açılamazsa tıklanabilir sohbet paneli görüntülenir. `/vibecore panel chat` doğrudan sohbet panelini açar. Konsol ve RCON durumu listeler ve aynı işlemleri çalıştırabilir. Her panel komutu ve yönetim efekti varsayılan olarak operatörlere verilen `vibecore.admin.panel` iznini gerektirir.

| Komut | Ek izin |
| --- | --- |
| `/vibecore panel`, `/vibecore panel chat` | ? |
| `/vibecore panel module <id> on\|off\|toggle` | `vibecore.admin.modules` |
| `/vibecore panel setting <key> on\|off\|toggle` | `vibecore.admin.settings` |
| `/vibecore panel locale <en\|tr>` | `vibecore.admin.settings` |
| `/vibecore panel reload` | `vibecore.admin.reload` |
| `/vibecore panel pack-build` | `vibecore.pack.build` |
| `/vibecore panel pack-send-all` | `vibecore.pack.send`, `vibecore.pack.send.all` |
| `/vibecore panel diagnostics` | `vibecore.admin.diagnostics` |

Yönetilebilir modüller `menu`, `cursor`, `hud`, `hologram`, `badge` ve `pack` modülleridir. Ayarlar `pack.send-on-join`, `pack.required` ve `pack.host.enabled` ile sınırlıdır. Değişiklikler `config.yml` dosyasındaki tek bir yalın değeri değiştirir, girintiyi, yorumları ve satır sonlarını korur. Dahili paket sunucusunu açmak için geçerli bir `pack.host.public-url` gerekir. Dil komutu panel dilini ve sunucunun varsayılan mesaj dilini ayarlar.

Menüler ve imleç ekranları `emit: {type: admin, action: module-toggle, module: cursor}` gibi yönetim efektlerini kullanabilir. Oyuncunun izinleri işlem sırasında yeniden denetlenir. Metinde `<module:menu>` ve `<setting:pack.required>`, koşullarda `{module: menu}` ve `{setting: pack.required}` kullanılabilir.

### Menüler

`config.yml` içinde `modules.menu: true` ile açılır. Menüler `plugins/VibeCore/menus/` altındaki YAML dosyalarıdır; `menus/shop/main.yml` dosyası `shop/main` menüsü olur. Değişkenler `variables.yml` içinde tanımlanır, kalıcı değerler `data/variables.txt` dosyasına yazılır. Örnek için `/vibecore menu open example`.

- Açık menüdeki her etkileşim iptal edilir: iki envanterdeki tıklamalar, shift ve sayı tuşu taşımaları, çift tıklama, sürükleme, bırakma ve ikinci ele alma. Yalnız görünür bir öğeye yapılan sol, sağ, shift-sol, shift-sağ ve orta tıklama o öğenin eylemlerini çalıştırır.
- Menü yetkisi her tıklamada yeniden denetlenir; her eylem zinciri kendi koşullarını yeniden kontrol eder ve değişken değişikliklerini ya hep ya hiç kaydeder.
- Tıklamalar oturum başına sınırlanır; önceki tıklama sürerken yenisi yok sayılır. Kapanış eylemleri tam bir kez çalışır ve menüyü yeniden açamaz.
- Öğeler `model: namespace:anahtar` (item_model bileşeni), `custom-model-data: sayı` ve `player_head` için `head: viewer`, oyuncu UUID'si ya da textures.minecraft.net adresine işaret eden bir skin texture değeri alır.
- `emit: {type: input, var: nickname, prompt: "...", timeout: 30}` menüyü kapatıp tek bir sohbet mesajı bekler. Mesaj herkese yayınlanmaz; `iptal` veya `cancel` vazgeçer, değer değişkene göre doğrulanır (yalnız online-player veya persistent-player) ve menü yeniden açılır.
- Metinler yerleşik oyuncu verisi için `<data:ad>`, kuruluysa PlaceholderAPI için `<papi:tanım>` kabul eder; koşullar `{data: ad}` karşılaştırabilir. Yerleşik veriler: name, uuid, world, biome, gamemode, health, max-health, food, saturation, armor, air, level, exp, x, y, z, ping, online, time, flying ve sneaking.
- Diğer eklentiler (skor tablosu, tab listesi, sohbet) VibeCore değerlerini [extensions/placeholderapi](extensions/placeholderapi/README.md) içindeki ayrı PlaceholderAPI genişlemesiyle gösterebilir (PlaceholderAPI'yi genişlettiği için GPL-3.0-or-later; JAR'ı `plugins/PlaceholderAPI/expansions/` içine koyup `/papi reload` çalıştırın): `%vibecore_var_<değişken>%` (oyuncunun değeri ya da persistent-global değişkenin sunucu değeri; oturum değişkenleri asla açılmaz), `%vibecore_glyph_<glyph>%`, `%vibecore_badge_<rozet>%` (rozetin glyph'i) ve `%vibecore_badgename_<rozet>%`. Örnek: `%vibecore_var_example/clicks%`. Bilinmeyen yer tutucular değiştirilmeden kalır. Genişleme yalnız okur. VibeCore metnindeki `<papi:...>` artık `/` içeren tanımları da kabul eder, örneğin `<papi:vibecore_var_example/clicks>`.
- `emit: {type: command, as: console, run: "give <player> diamond 1"}` zincir kaydedildikten sonra komut çalıştırır. Komut adı `config.yml` içindeki `actions.allowed-commands` listesinde olmalıdır; operatör, durdurma ve yeniden yükleme komutları her zaman reddedilir. Yalnız `<player>`, `<uuid>` ve sayı ya da doğru/yanlış `<var:key>` değerleri eklenebilir, böylece oyuncunun yazdığı metin komut sözdizimine dönüşemez. Konsol komutları menü ve oyuncu adıyla günlüğe yazılır; `as: player` oyuncunun kendi yetkileriyle çalışır.
- `cooldown: {var: daily, seconds: 86400, fail: "<red>Bekle: <remaining>"}` sayı değişkeninde tutulan zamandan bu yana süre dolana kadar zinciri durdurur; değişkenin kapsamı bekleme süresini oturum, oyuncu veya sunucu geneli yapar.
- Mağaza efektleri `money-take`, `money-give`, `item-take`, `item-give` ve koşullar `has-money`, `has-item`, `has-permission` her zincirde kullanılabilir. Para için Vault ve bir ekonomi eklentisi gerekir. Yalnız düz eşyalar sayılır ve alınır; isimli veya büyülü bir eşya asla tüketilmez. Alımlar verilmeden önce aynı anlık görüntüde yapılır; bir adım veya değişken değişiklikleri başarısız olursa önceki adımlar geri alınır, geri alınamayan işlem `data/transactions.log` dosyasına yazılır.
- `open-command: [shop, market]` (ad veya liste; küçük harf `a-z0-9_-`, en çok 32 karakter) `/shop` ve `/market` komutlarını `/vibecore menu open` ile aynı yetki denetimleriyle menüyü açan kısa komutlar olarak kaydeder. Yeniden yükleme ve durdurmada eklenir/kaldırılır, tamamlama yenilenir. Başka bir menünün, VibeCore'un (`vibecore`, `vc`) veya mevcut bir sunucu komutunun adı sorun olarak bildirilir, menüler eskisi gibi kalır; hiçbir şey ezilmez.
- Menü komutundan sonra yazılan kelimeler başlık, ad, lore ve mesajlarda `{arg1}`–`{arg9}` ve `{args}` (hepsi) olarak kullanılır; en çok 9 kelime, her biri 64 karakter, kontrol, biçim ve `§` karakteri olmadan; düz metin olarak eklenir, yani MiniMessage etiketleri uygulanmaz, gösterilir. `/vibecore menu open <menü> <oyuncu> kelimeler...` içinde üçüncü kelime oyuncudur; kendin için `-` yaz. Argümanlar asla komutlara eklenmez: `{arg` içeren `emit: command` şablonları reddedilir, çünkü serbest metnin orada güvenli türlü bir biçimi yoktur.
- `/vibecore reload` bütün menü ve değişken dosyalarını birlikte doğrular; hatalı dosya önceki menüleri etkin bırakır.

### Sayfalar

Bir menü sığandan fazla öğe gösterebilir. Bir slot bölgesi tanımla ve girdileri (slotsuz normal öğe tanımları; `material`, `name`, `lore`, `states`, `visible`, `actions` anahtarları aynıdır) altına yaz:

```yaml
rows: 4
title: "<dark_gray>Bloklar <gray>({page}/{pages})"
pages:
  slots: "10-16,19-25"      # aralıklar ve sayılar; girdiler bu sırayla dolar
  entries:
    stone: {material: stone, name: "<white>Taş"}
    dirt:  {material: dirt,  name: "<white>Toprak"}
items:                      # sabit öğeler her sayfada görünür, bölge slotlarını kullanamaz
  next:
    slot: 35
    material: arrow
    states:
      - when: {not: {page: has-next}}   # son sayfada grileşir
        material: gray_dye
    actions:
      left: [{emit: {type: page, to: next}}]    # next, previous, first veya last
```

- `k` bölge slotu için `n`. sayfa `[n*k, (n+1)*k)` girdilerini gösterir; boş bölge tek sayfadır; menü başına en çok 1080 girdi. `{page}` ve `{pages}` (1'den başlar) başlık, ad, lore ve mesajlarda çalışır; sayfa değişince başlık yenilenir.
- Sayfa sunucuda oyuncunun oturumunda tutulur. Tıklama, o slotta o sayfada gösterilen girdiyle eşleştirilir ve tıklama anında yeniden doğrulanır; sayfa değişimi aynı envanteri yerinde çizer. Son sayfada `next` (veya ilk sayfada `previous`) hiçbir şey yapmaz, hata göstermez.
- `{page: has-next}` ve `{page: has-previous}` koşulları `states`, `visible` ve `if` içinde çalışır. Tam örnek: `menus/paged.yml`.
- Miktar seçici için `emit: {type: quantity, add: 16}` (veya `set: 1`; menünün `max-quantity` değeriyle sınırlı, 1–64), `money-*` ve `item-*` etkilerinde miktarı oyuncunun miktarıyla çarpan `times: quantity` ve `{qty}`, `{price:N}`, `{cost:N}` (N × miktar), `{items:N}`, `{item:material}` yer tutucuları vardır. `{lang:shop.key|a|b}` hazır veya değiştirilmiş bir mesajı ekler (`{0}`–`{3}` yerine konur). Fiyatlar dile göre biçimlenir: İngilizce `1,234.50`, Türkçe `1.234,50`.
- `emit: {type: sell-all, material: wheat, amount: 16, price: 8, max: 2304}` oyuncudaki o malzemenin bütün düz eşyalarını (en çok `max`, asla 2304'ten fazla değil) alır ve her `amount` eşya için `price` öder; ödeme iki ondalığa aşağı yuvarlanır, hepsi tek bir ya-hep-ya-hiç işlemdir. Satacak şey yoksa veya ödeme sıfıra yuvarlanıyorsa reddedilir.

### Mağazalar

Alış ve satış eylemlerini elle yazmak yerine `plugins/VibeCore/shops/` içine kısa bir dosya yaz (`modules.menu: true` gerekir; `shops/example.yml` iki sayfalı eksiksiz bir mağazadır):

```yaml
schema-version: 1
title: "<dark_green>Çiftlik mağazası <gray>({page}/{pages})"
rows: 6                          # 3–6, varsayılan 6
open-command: [farmshop]         # menülerle aynı kurallar
permission: vibecore.shop.farm   # isteğe bağlı
category: {name: "<green>Çiftlik", icon: wheat, slot: 1}   # isteğe bağlı: mağazayı merkezde listeler
confirm: false                   # true: tıklama miktar seçiciyi açar (girdi bazında da olur)
shift-multiplier: 4              # shift + sol tıkla alınan paket sayısı
sell-all-max: 2304               # shift + sağ tıkla satılan en çok eşya
filler: gray_stained_glass_pane  # kenar öğesi veya none
feedback:                        # isteğe bağlı; {amount}, {price}, {item} doldurulur
  buy-message: "<green>Teşekkürler! {amount}x {item}, {price}."
  buy-sound: entity.player.levelup   # veya none
entries:                         # dosya sırası görüntü sırasıdır
  wheat:   {material: wheat,   amount: 16, buy: 24.0, sell: 8.0}
  carrot:  {material: carrot,  amount: 16, buy: 30,   sell: 10}
  diamond: {material: diamond, amount: 1,  buy: 500}      # satış fiyatı yok: satılamaz
```

- Fiyatlar `amount` eşya içindir. Fiyat pozitif, sonlu, en çok iki ondalıklı ve en fazla 100.000.000 olmalıdır; `amount` 1–64 ve eşyanın yığın boyutunu aşmaz. Girdi anahtarları: `material` (zorunlu), `amount`, `buy`, `sell` (en az biri), `name`, `lore` (ek satırlar, en çok 8), `permission` (girdiyi gizler, tıklamayı reddeder) ve `confirm`. Her sorun dosya ve yolla bildirilir; geçersiz mağaza önceki menüleri etkin bırakır.
- Her mağaza sıradan sayfalı bir menüye derlenir: `vibecore:shops/<dosya adı>` (`shops/farm.yml` dosyası `vibecore:shops/farm` olur; `wheat` girdisinin miktar seçicisi `vibecore:shops/farm/wheat`). Kenar, uçlarda grileşen önceki/sonraki düğmeleri, sayfa sayacı, kapat düğmesi, fiyat ve tıklama lore'u, karşılanabilir / "elinde yok" durumu ve kategori varsa merkeze dönüş düğmesi içerir.
- Tıklamalar: sol bir paket alır, sağ bir paket satar, shift + sol `shift-multiplier` paket alır, shift + sağ `sell-all-max`'a kadar bütün düz eşleşen eşyaları satar. Alışta önce para alınır sonra eşya verilir (envanter doluysa geri alınır); satışta önce tam düz eşyalar alınır sonra ödeme yapılır. İsimli, büyülü veya özelleştirilmiş eşyalar asla alınmaz. Vault ve ekonomi eklentisi yoksa mağaza yine açılır, alış ve satış açık bir mesajla reddedilir. Tıklama özeti ve mesajlar yerelleştirilmiştir (`lang/` içinde `shop.*` anahtarları); `feedback` mesajı ve sesi mağaza bazında değiştirir.
- `confirm: true` (mağaza veya girdi) ile tıklama o girdi için dört satırlık bir miktar seçici açar: `-64`, `-16`, `-1`, `+1`, `+16`, `+64` miktarı (paket olarak) değiştirir, alış ve satış düğmeleri anlık toplamı gösterir ve işlemi çalıştırır. Miktar seçici alım gücünü bütün miktar için denetler: toplam fiyat oyuncudaki paradan fazlaysa satın alma düğmesi grileşir, oyuncuda miktarın gerektirdiğinden az eşya varsa satış düğmesi grileşir. Geri düğmesi mağazayı oyuncunun geldiği sayfada yeniden açar.
- **Merkez:** `category` (`name`, `icon`, sıralama için `slot`, `lore`) taşıyan mağazalar `/vibecore shop` ile açılan sayfalı bir menüde listelenir; görüntüleyenin açamayacağı mağazalar gizlenir. Ayrılmış `shops/hub.yml` dosyası merkezin `title`, `permission` ve `open-command` (ör. `/shops`) değerlerini belirler. Merkez `vibecore:shops/hub` menüsüdür.
- `/vibecore shop export <mağaza>` üretilen menüleri normal YAML olarak `menus/shop-<mağaza>.yml` (menü `vibecore:shop-<mağaza>`; miktar seçiciler için `menus/shop-<mağaza>/<girdi>.yml`) dosyalarına yazar; sihirbazın ötesinde düzenleyebilirsin. Var olan dosyalar asla ezilmez, dosyalar atomik yazılır ve kopya mağazayla çakışmasın diye `open-command` dışarıda bırakılır; kopyayı kullanmak için mağaza dosyasını kaldır veya yeniden adlandır ve `/vibecore reload` çalıştır.
- **Gizli girdiler boşluk bırakmaz.** `permission` veya `visible` koşuluyla gizlenen girdi o oyuncu için listeden çıkar ve sonrakiler yukarı kayar; sayfalar hep dolu olur, sayfa sayısı oyuncunun gördüklerine göre değişir. Tıklama ekrandakini kullanır ama tıklama anında yeniden denetlenir; ekran çizildikten sonra yetkisi giden oyuncunun tıklaması reddedilir.
- **Belirli sayfada açma:** `/vibecore menu open <menü> [oyuncu] [page:N]` ve `/vibecore shop open <mağaza> [oyuncu] [page:N]` N. sayfada açar (1'den başlar; sondan büyük sayfa son sayfayı açar). `page:N` menü adından sonra herhangi bir yerde olabilir; ilki sayfa olarak alınır ve menü argümanı olarak iletilmez. Menülerde `emit: {type: open, menu: ..., page: 3}` sayfa açar, `page: return` menüyü, bu menünün açıldığı sayfada yeniden açar; seçicinin geri düğmesi ve mağazanın merkez düğmesi bunu kullanır.

#### Limit ve stok

```yaml
entries:
  golden_carrot:
    material: golden_carrot
    amount: 8
    buy: 96
    limit: {amount: 5, per: day, scope: player, sells: false}   # per: day | week | forever; scope: player | server
    stock: {amount: 100, restock: 6h}                         # tüm oyuncular için ortak; restock isteğe bağlı
```

- İkisi de **paket** sayar (bir alış tıklaması bir pakettir; shift ile `shift-multiplier` paket, seçici miktarı kadar paket alınır). `limit.amount` bir oyuncunun (`scope: server` ile bütün oyuncuların toplamda) dönem başına alabileceği en çok pakettir. `sells: true` ile aynı miktar satışı da sınırlar ve ayrı sayılır; bu durumda o girdi için "hepsini sat" (shift + sağ) sunulmaz, çünkü kaç paket satacağı önceden bilinmez. `stock.amount` mağazanın herkes için tuttuğu miktardır; mağazaya satış stoku artırmaz. `restock` (`30m`, `6h`, `1d12h`, `1w`; 1 dakika–366 gün) stoku o uzunluktaki her sınırda tam doluya getirir; verilmezse stok hiç dolmaz.
- Dönemler `config.yml` içindeki **saat dilimine** göre işler: `shop.timezone: system` (varsayılan, sunucunun işletim sistemi dilimi), `Europe/Istanbul` gibi bir ad veya `UTC+03:00` gibi bir sapma. Gün gece yarısından gece yarısına, hafta Pazartesi 00:00'dan Pazartesi 00:00'a sürer; yeniden stok aralığı o dilimde 1970-01-01 gece yarısından sayılır (`6h` 00:00, 06:00, 12:00 ve 18:00'de sıfırlanır). Yaz saati değişimi en çok bir pencereyi kısaltır veya uzatır. Dilim değişikliği yeniden yüklemede uygulanır; sayaçlar saklı pencerelerini korur, bu yüzden değişiklik bir kez sıfırlamayı birkaç saat kaydırabilir.
- Lore "Sınır: x/N kaldı" veya "Stokta: x/N" gösterir; bir şey kullanıldıysa sıfırlanmaya kalan süreyi de ekler. Stok bittiğinde veya sınıra ulaşıldığında girdi "şu an alınamaz" gösterir ve tıklama, ne kadar kaldığını söyleyen bir mesajla reddedilir. Sınırı veya stoku aşacak bir alış bütünüyle reddedilir, asla kısmen verilmez; sayaçlar para ve eşyalarla aynı adımda yazılır, sayaç kaydedilemezse işlem geri alınır.
- **Sayaçlar nerede:** her limit ve stok, `window:used` tutan gizli kalıcı bir metin değişkenidir: `vibecore-generated:shop/<mağaza>/<girdi>/<buy|sell|stock>`. `vibecore-generated` ad alanı ayrılmıştır: `variables.yml` kullanamaz, değişkenler `variables.yml` içinde veya menülerde görünmez ve oyuncu başına değer sınırına sayılmaz. Her yeniden yüklemeden sonra yeniden tanımlanırlar; değerler diğer kalıcı değerlerle birlikte (`data/variables.txt`) alıştan yaklaşık bir saniye sonra ve kapanışta kaydedilir. Mağaza dosyasından kaldırılan limit veya stokun değeri yetim değer olarak saklanır, geri eklenirse yeniden alınır. Oyuncu başına sayaçlar pencere geçse de dosyada kalır; sonraki alışta üzerine yazılır.
- `/vibecore shop export` limit ve stoku dışarıda bırakır, çünkü bunlar mağaza dosyasına aittir.
- `has-money` ve `has-item` `times: quantity` kabul eder (`has-money: {amount: 24, times: quantity}`); `has-quota: {key: ..., amount: 1, times: quantity}` bir limit veya stokta yer olup olmadığını sorar. Mağaza derleyicisi bunları seçicinin düğmeleri için kullanır; `times: quantity` yalnız miktar seçici menülerinde çalışır.

#### Mağaza günlüğü

Tamamlanan her mağaza işlemi `data/transactions.log` dosyasına eklenir (geri alınamayan işlemlerin kaydedildiği aynı dosya): `2026-12-05T10:15:30Z shop-trade player=<uuid> name=Steve shop=farm entry=wheat kind=buy material=wheat amount=16 price=24`. `/vibecore shop log [oyuncu] [sınır]` (`vibecore.shop.log`) en yeniden başlayarak zaman (mağaza saat diliminde), oyuncu, eşya, miktar ve fiyatı gösterir; `sınır` 1–50'dir (varsayılan 10). Dosyanın yalnız son 512 KiB'ı okunur ve 8 MiB'ı aşınca dosya `transactions.log.1` olarak kenara alınır.

Komutlar: `/vibecore shop` (merkez), `/vibecore shop open <mağaza> [oyuncu] [page:N]` (`vibecore.shop.open`, başka oyuncu için `vibecore.shop.open.others`), `/vibecore shop list` (`vibecore.shop.list`), `/vibecore shop export <mağaza>` (`vibecore.shop.export`), `/vibecore shop log [oyuncu] [sınır]` (`vibecore.shop.log`); mağazanın kendi yetkisi her zaman görüntüleyen oyuncuya göre denetlenir.

### İmleç ekranları

`modules.cursor: true` ile açılır; yeniden yükleyip `/vibecore screen open example` çalıştırın. Nişangâhla hedefleyin, iki fare tuşundan biriyle tıklayın, kapatmak için eğilin. Panel açıldığı yerde kalır; açılış noktasından üç bloktan fazla uzaklaşınca, menü açılınca, ışınlanma, dünya değişimi, ölüm, çıkış veya yeniden yüklemede kapanır. Ekran açıkken blok kırma, koyma ve saldırı engellenir. Panel yalnız açan oyuncuya gösterilir ve dünyaya kaydedilmez.

Ekran dosyaları `screens/` altındadır; `screens/shop/main.yml` dosyası `vibecore:shop/main` olur. `schema-version: 1`, 0,5–6 blok genişlik/yükseklik ve 1–5 blok `distance` gerekir; isteğe bağlı `permission`, sekiz haneli ARGB `background` ve MiniMessage `sneak-hint` verilebilir.

Her öğe benzersiz bir `key` ve üst kapsayıcının sol üst köşesinden normalleştirilmiş `x`, `y`, `width`, `height` alır. İmlecin altındaki son görünür ve etkin etkileşimli öğe girdiyi alır. Modal kapsayıcısı dışındaki öğeler isteğe bağlı `visible` koşulu kabul eder. Düğme, anahtar, kaydırıcı ve listelerde `enabled` da kullanılabilir. Koşullar girdi anında yeniden denetlenir. Eylemler menü sözdizimini ve komut izin listesini kullanır. Doğrulama başarısız olursa yeniden yükleme önceki kataloğu korur.

| `type` | Öğe anahtarları |
| --- | --- |
| `button` (varsayılan) | `text`, isteğe bağlı `hover-text`, `click` |
| `toggle` | Mantıksal `var`, `text-on`, `text-off`, isteğe bağlı `hover-text-on`, `hover-text-off`, `on-change` |
| `slider` | Sayısal `var`, `min`, `max`, `step`, isteğe bağlı `text`, `hover-text`, `on-change`. Çubuğa tıklayın veya üzerindeyken tekerleği çevirin. |
| `progress` | Sayısal `value` (sabit değer, `{var: key}` veya `{data: name}`), `min`, `max`, isteğe bağlı `{percent}` içeren `text`. Yalnızca gösterim içindir. |
| `list` | `rows-visible` (1–10), normalleştirilmiş `row-height`, en çok 200 `entries` kaydı. Her kayıt `key`, `text` ve isteğe bağlı `hover-text`, `visible`, `enabled`, `click` alır. Gösterge ilk görünür satırı ve görünür kayıtların toplamını gösterir. Satır metni tek satıra sığdırılır. |
| `modal` | Koordinatları modala göre belirlenen `elements` ve isteğe bağlı `dismiss-outside` (varsayılan false). Açılana kadar gizlidir. Oturumda bir modal etkin olabilir ve imleç girdisi modalın sınırları içinde değerlendirilir. |

`emit: {type: modal, open: controls}` modalı açar veya etkin modalın yerine geçirir. `emit: {type: modal, close: controls}` veya `close: true` ile kapatılır. `emit: {type: scroll, list: shortcuts, by: -1}` veya `by: 1` ile bir düğme etkin listeyi kaydırabilir. Kaydırma konumu oturuma özeldir. Hızlı erişim çubuğu değişikliği, imleç uygun bir kaydırıcının veya listenin üzerindeyken engellenir. Aşağı kaydırma listeyi aşağı götürür; yukarı kaydırma kaydırıcının değerini artırır. Dokuz yuvalı çubuktaki en kısa geçiş yönü belirler (8→0 aşağı, 0→8 yukarı sayılır). Sayı tuşları tekerlekle aynı olayı üretir. Tıklamalar 150 ms, tekerlek adımları ayrıca 40 ms aralıkla işlenir.

Kaydırıcı aralığı sonludur ve en çok 1.000 adım içerir. Son aralık `step` değerinden kısa olsa bile uç değerler seçilebilir. `on-change`, aynı eylem zincirinde hazırlanmış yeni değeri görür. Efektler değişiklik kaydedildikten sonra uygulanır. Ekran başına modal içeriği dahil 64 öğe ve arka plan ile imleç dahil oturum başına 128 TextDisplay sınırı vardır. Listeler görünümdeki her satır ve gösterge için bir görüntü kullanır. Çubuklar için bir görüntü ve isteğe bağlı açıklama için bir görüntü ayrılır. Her modal bir arka plan görüntüsü kullanır.

`/vibecore screen open <ekran> [oyuncu]`, `close [oyuncu]` ve `list` komutları ayrı yetkilerle çalışır.

### HUD ve popup'lar

`modules.hud: true` ile açılır. HUD'lar `huds/`, popup'lar `popups/` klasöründeki YAML dosyalarıdır. Her oyuncu, en yüksek `priority` ve sonra ada göre `when` koşulu tutan ilk HUD'u görür; HUD actionbar metni, bossbar (metin, renk, görünüm ve `value`/`max` ilerlemesi) ya da ikisini birden içerir ve `refresh-ticks` aralığıyla yenilenir. `/vibecore hud show|hide|reset|who` oyuncu çıkana kadar seçimi değiştirir veya açıklar. `/vibecore popup <popup> <oyuncu|*>` 0,5–600 saniyelik başlık veya actionbar popup'ını oyuncu başına 8'lik sıraya ekler.

### Hologramlar

`modules.hologram: true` ile açılır. Tasarımlar `holograms/` klasöründeki YAML dosyalarıdır: süreli metin slaytları, billboard, görüş mesafesi, ölçek, gölge, arka plan ve isteğe bağlı izleyiciye özel `visible` koşulu. `/vibecore hologram place <tasarım>` ile yerleştirilir; bir tasarım birçok kez yerleştirilebilir ve tasarım değişince bütün yerleşimler güncellenir. Her izleyici yalnız kendisinin görebildiği ayrı bir metin görüntüsü alır, böylece kimse başkasının değerlerini görmez. Görüntüler dünyaya kaydedilmez; yalnız yüklü chunk'larda izleyicinin yakınında var olur. Yerleşimler `data/holograms.txt` dosyasında tekrar kullanılmayan `h1`, `h2`… kimlikleriyle tutulur.

#### Animasyon

Bir tasarımı hareket ettirmek için `animation` bölümü ekleyin. Sunucu her parça için tek bir dönüşüm gönderir, aradaki akıcılığı istemci sağlar; bu yüzden akıcı bir animasyon izleyici başına saniyede birkaç güncellemeye mal olur (tüm sunucu için tick başına en çok 40 güncelleme; fazlası kuyruğa alınmaz, atlanır). Tüm izleyiciler aynı saati paylaşır.

```yaml
animation:            # hazır ayar
  preset: float       # float, spin, pulse, bounce veya sway
  amplitude: 0.12     # blok (float, bounce), periyot başına derece (spin, sway), ölçek değişimi (pulse)
  period: 3           # çevrim süresi (saniye), en az 0.25
  phase: 0.5          # saniye; farklı fazlı yerleşimler aynı anda hareket etmez
  loop: true          # true, false (bir kez oynar ve durur) veya ping-pong
```

Bunun yerine en çok 64 anahtar kare (mutlak pozlar, kesin artan zamanlar) verilebilir: `time` (saniye, en çok 3600), `x`, `y`, `z` (blok, en çok 16), `scale` (0.05 - 8, tasarım ölçeğiyle çarpılır), `yaw`, `pitch`, `roll` (derece, en çok 3600) ve sonraki kareye giden yolu belirten `easing` (`linear`, `ease-in`, `ease-out`, `ease-in-out`, `step`). Ya hazır ayar ya anahtar kare kullanın, ikisini birden değil. Geçersiz değerler yoluyla birlikte bildirilir ve tasarım yüklenmez. Paketle gelen `animated` ve `keyframes` tasarımları örnektir.

#### Yerleştirme asası

`/vibecore hologram wand` işaretli bir eşya verir (`vibecore.hologram.wand` gerekir, her kullanımda yeniden denetlenir). Elde tutulurken blok kırma, koyma, saldırı ve varlıkla etkileşim iptal edilir.

- Bloğa sağ tık: seçili tasarımı o yüzün üstüne (veya yan yüze bitişik) yerleştirir.
- Sol tık: 8 blok içindeki en yakın yerleşimi seçer; kimliği action bar'da görünür.
- Eğilip fare tekerleği: seçili yerleşimi 0,1 blok yukarı veya aşağı taşır.
- Eğilip havaya sağ tık: sonraki tasarımı seçer.
- `/vibecore hologram undo` son 10 yerleşim değişikliğinizi (yerleştirme, taşıma, silme) geri alır. Geçmiş yalnız bellekte tutulur ve oyundan çıkınca silinir. Her değişiklik yerleşim deposundan geçer ve atomik olarak kaydedilir.

### Rütbe rozetleri

`modules.badge: true` ile açılır. `badges/` klasöründeki bir rozet, `assets/pack.yml` içindeki bir glyph'i ad ve açıklamayla adlandırır. `/vibecore badge list [arama]` rozetleri kimlik veya ada göre bulur (Türkçe noktalı ve noktasız i iki yönde de eşleşir); `/vibecore badge preview <rozet>` karakteri, `XXXX` kaçışını, kod noktasını ve `<glyph:id>` etiketini tıklayıp kopyalanabilir biçimde gösterir. Rozet yalnız bir resimdir; hiçbir yetki veya grup vermez.

### Kaynak paketi

`modules.pack: true` ile açılır. İçerik `plugins/VibeCore/assets/pack.yml` dosyasında tanımlanır, PNG dosyaları `assets/images/` klasörüne konur. `/vibecore pack build` bütün dosyaları doğrular ve Java Edition 1.21.4 için (paket biçimi 46) `packs/vibecore-java.zip` dosyasını SHA-1 değeriyle yazar. Glyph'ler kendi `vibecore:glyphs` fontunu oluşturur, mevcut hiçbir font ezilmez; menüler bunları `<glyph:coin>` ile gösterir. Item'lar `model: vibecore:ruby` olur. Aynı girdi her zaman aynı dosyayı üretir; bir glyph karakterini korur ve silinen glyph'in karakteri başka birine verilmez. Başarısız derleme önceki paketi yerinde bırakır.

Paketi dağıtmak için her derlemeden sonra `packs/vibecore-java.zip` dosyasını kontrol ettiğin bir HTTPS adresine yükle ve `config.yml` içindeki `pack.url` değerini ayarla; istemci dosyayı derlemenin SHA-1 değeriyle doğrular. `pack.send-on-join` girişte, `/vibecore pack send [oyuncu|*]` istendiğinde sunar. `pack.on-decline` reddeden veya yükleyemeyen oyuncunun kalmasını (`keep`) ya da atılmasını (`kick`) belirler; paket döngü halinde tekrar sunulmaz.

Yüklemek yerine paketi VibeCore da barındırabilir: `pack.host` (varsayılan kapalı, yalnız JDK). `pack.host.enabled: true` yap, `port` değerini (varsayılan 8163) güvenlik duvarında aç ve `public-url` değerine oyuncuların eriştiği adresi yaz, örneğin `http://play.example.com:8163`. `pack.url` boşken oyuncular otomatik olarak `<public-url>/<sha1>.zip` adresine yönlendirilir; yeniden derleme yeni özetine anında geçer (eskisi 404 döner). Sunucu yalnız güncel paketi, GET ve HEAD ile, tam SHA-1 yolunda sunar; diğer her yol 404, diğer her yöntem 405 döner ve istekten hiçbir dosya yolu alınmaz. Her istemci adresi dakikada `requests-per-minute` (varsayılan 30, sonrası 429) ile sınırlıdır, aynı anda en fazla `max-concurrent` (8) istek çalışır, yavaş aktarımlar `request-timeout-seconds` sonra kesilir. Port doluysa paket modülü sorunu bildirir, VibeCore'un geri kalanı çalışmaya devam eder; `/vibecore pack status` dinlenen adresi, sunulan özeti ve istek sayılarını gösterir.

### Lisans

VibeCore'un bakımını `siberanka` yapar; [VibeCore License](LICENSE) ile, yani ek koşullarla birlikte PolyForm Noncommercial License 1.0.0 ile lisanslanmıştır (özeti [NOTICE](NOTICE) içindedir):

- VibeCore'u yönettiğiniz veya işlettiğiniz her sunucuda ve ağda derleyebilir, kurabilir, değiştirebilir ve çalıştırabilirsiniz; para kazanan sunucular ve ağlar (mağaza, rütbeler, abonelikler, bağışlar, reklam) da buna dahildir.
- İnceleyebilir; kopyalarını ve değiştirilmiş sürümlerini LICENSE ve NOTICE ile birlikte ücretsiz paylaşabilirsiniz.
- Satamazsınız: ne VibeCore'u ne bir kopyasını, değiştirilmiş bir sürümünü, bir fork'unu, adı değiştirilmiş bir kopyasını veya kaynak kodunun herhangi bir parçasını; ne ücretli bir paketin veya sunucu kurulumunun parçası olarak ne de değerini esas olarak ondan alan ücretli bir ürün veya hizmet olarak.
- VibeCore'un herhangi bir parçasını, tek bir kod bloğu bile olsa, kopyalar, alıntılar veya uyarlarsanız okuyanların gördüğü yerde kaynak gösterin: VibeCore'u ve siberanka'yı adlandırın, bu depoya bağlantı verin ve değiştirip değiştirmediğinizi belirtin; örneğin `Adapted from VibeCore by siberanka (https://github.com/siberanka/VibeCore), VibeCore License.`

Bu koşulların ötesindeki her şey siberanka'dan ayrı ve yazılı bir lisans gerektirir.

Minecraft, Mojang, Microsoft ve Paper adları ilgili sahiplerine aittir ve herhangi bir bağlılığı değil, uyumluluk hedeflerini belirtir.
