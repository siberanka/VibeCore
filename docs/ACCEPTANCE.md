# Acceptance plan

Unit tests cover the logic of every module. Live checks run on a local Paper server, first with a protocol-level test client, which exercises the server side of every feature, and then with a real Java client, which shows what is actually rendered. Each item below must be checked on recorded server and client versions before the related feature is described as supported.

## Recorded live results

### Protocol-level client

Paper 1.21.4 build 232, Java 25.0.2, offline mode, protocol-level 1.21.4 test client. Economy checks use Vault 1.7.3 with EssentialsX 2.22.1; placeholder checks use PlaceholderAPI 2.12.3 with the expansion from `extensions/placeholderapi`; group and prefix checks use LuckPerms 5.5.96 through Vault.

| Area | Checks | What is covered |
| --- | --- | --- |
| Core, menus, HUD, holograms, badges, pack | 31 | Enable, status, diagnostics, reload, rejected invalid configuration, every inventory transfer path blocked, single trade under repeated clicks, chat input, permissions, HUD and popups, per-viewer holograms, restart cleanup |
| Cursor screens | 15 | Per-viewer visibility, hover, click counting, burst debounce, closing on menu open, sneak, close button, teleport, death, reload and quit |
| Menu commands and pack host | 19 | Open commands with arguments as plain text, `/vc`, command swap on reload, collision refusal, pack host responses (200, HEAD, 404, traversal, 405, 429) and delivery address |
| Cursor widgets | 27 | Slider click and wheel, held slot kept, progress bar not clickable, toggle, list clipping and wheel scrolling, modal blocking, dismiss and back button, entity cleanup |
| Economy and placeholders | 13 | Buy and sell through Vault, single purchase under double click, refusal without money, rollback with a full inventory, named items never sold, `%vibecore_...%` values, `<papi:...>` in menu text |
| Shops | 25 | Generated pages, prices, buy, sell, bulk buy, sell-all with named items kept, paging in place, page-2 clicks, refusal and rollback, hub and back button, amount selector total, export without overwriting, permissions |
| Shop limits and stock | 14 | Permission-hidden entries compacted, per-player daily limit with whole-purchase refusal, shared stock never oversold, remaining amount in lore, transaction log and its permission, `page:N` for shops and menus, limits and stock kept across a restart |
| Hologram animation and wand | 12 | Client-interpolated updates at a bounded rate, wand placement, protected blocks, sneak-scroll move, undo, permission re-check, no stray entities |
| Admin panel | 13 | Chat fallback, module and setting changes from console and panel with comments and line endings kept, whitelist and not-implemented refusals, locale switch, cursor panel toggle, permission refusals |
| Tabs, text input, item and block holograms, custom currency | 30 | Tab hover, click, wheel and action switching, hidden widgets inert, private chat answers including a quick and a slightly later second message, pattern refusal, cancel word, prompt ended on screen close, per-viewer item and block displays with spin and cleanup, buy, sell and sell-all in a variable-backed currency, shop log |
| Pack art, badges, sidebar and permission data | 29 (28 without LuckPerms) | Backgrounds and opt-in default-font entries in the built pack, drawn badge glyphs and previews, pack-font menu and shop titles, page change reopening with clicks still handled, item models and hidden tooltips, sidebar lines and conditions with nothing resent, main scoreboard and teams restored on hide, module disable and quit, Vault balance and LuckPerms group and prefix |
| Badge layers, pack merging, history and new effects | 18 | Layered badge with a fixed character in the built pack, imported font providers, licence and hash records, conflict rejection and keep-first, slot highlight sprites, undo, redo and their permission including unbuilt edits, a reload during a build, the proxy message and the https link with a plain http address refused |
| Bedrock players through Floodgate | 20 | A protocol-level client presenting Geyser handshake data to a real Floodgate 2.2.5: menus and shops as forms, click kind choice, a purchase, chat input, stale, repeated and impossible answers, closing and death, cursor screen and pack refusal, holograms hidden, Java players unaffected, module off |
| Limits on untrusted input and permission gates | 14 (10 without LuckPerms) | Stalled requests cut off by the pack host, a configuration that expands without bound refused, the legacy colour sign in a menu, an oversized imported pack refused, HUDs and shops behind a permission not reachable without it |

### Real client

Paper 1.21.4 build 232 and a real 1.21.4 Java client driven by a local test harness, offline mode, 421 checks in four suites. In the last pass one of them, a sampling-rate check under Loop smoothness, fell short on the test machine (194 samples where 200 are wanted), with the unchanged build as well; the movement checks passed:

| Area | Checks | What is covered |
| --- | --- | --- |
| Cursor screens and widgets | 18 | Hover and click on the rendered screen, counter updates, list wheel scrolling with the held slot kept, slider click and wheel, modal open and outside dismiss, close and entity cleanup |
| Admin panel | 3 | Opening the panel and toggling a module from it |
| Cursor layout | 106 | Admin panel in English and Turkish, the example screen and a screen with tabs and text inputs, at GUI scales 2 and 4: texts inside the panel, no overlaps or unintended wrapping, at least 11 px line height, backdrop matching the panel, one text size across list rows, module cells and tabs, list rows at a scale of 0.5 or more |
| List tooltips | 24 | Long rows shortened with an ellipsis (ids in the middle, so no two rows read the same), the full text shown in a tooltip inside the panel while hovered and removed afterwards, in English and Turkish at GUI scales 2 and 4 |
| GUI scale and FOV matrix | 16 | Aim, hover and click on the example screen at GUI scales 2 and 4 with fields of view 70 and 110 |
| Tabs and text input | 19 | Tab click and wheel switching with the held slot kept, hidden widgets not hit-testable, chat prompt, typed value rendered and stored, the answer cancelled on the server and never shown in chat, ordinary chat public afterwards |
| Item and block hologram lines | 12 | Item, block state and text rendered together, following the float animation with client interpolation, item spin, removal |
| Custom currency shop | 5 | Title and price format of a variable-backed currency, refusal without balance, selling and buying |
| Shop | 7 | `/vcfarmshop` title and lore, left-click buy, right-click sell, page changes, closing |
| Hologram animation | 5 | Animated hologram displayed, transformation changing on the client with interpolation |
| Resource pack | 4 | The client accepts, downloads and loads the built pack |
| Menu backgrounds | 4 | A `panel6` background sits exactly on the slot grid at GUI scales 2 and 4 |
| Drawn badges | 5 | With `default-font: true`, `%vibecore_badge_vip%` in chat is drawn pixel for pixel at GUI scales 2 and 4; the setting restored afterwards |
| Slot highlight | 18 | A recoloured, a hidden and a replaced hover highlight sampled on an inventory at GUI scales 2 and 4, then the original pack restored |
| Merged packs | 4 | A third-party font and texture merged into the pack and drawn in chat at GUI scales 2 and 4 |
| Layered badges | 6 | Frame, half-transparent painting and translucent shadow: colours sampled from the built picture and from chat at GUI scales 2 and 4 |
| Link effect | 3 | Clicking the chat link opens the client's confirm-link screen, which is only closed |
| Sidebar | 4 | Title and lines in order with placeholders, a conditional line appearing and disappearing, the previous sidebar restored on hide |
| Chest menu editor | 16 | Add, move, swap, copy and remove items by real clicks, title, item form, apply and undo |
| Setup | 11 | Client and server connection, starting state, the pack hosted and loaded |
| Own glyphs and item models | 16 | A glyph pixel for pixel and in its own colours in a menu title, item name, item lore, a menu message, chat and the tab list, and an item model in its slot, at GUI scales 2 and 4 |
| Three-row and light backgrounds | 18 | `panel3`, `light3` and `light6` sit on the slot grid in their colours, with a readable title and inventory label, at GUI scales 2 and 4 |
| Merged fonts and item models | 12 | An imported TTF font, a space provider, spacing merged into `minecraft:default` and an imported item model, at GUI scales 2 and 4 |
| Hologram media and admin forms | 4 | Images, an animated GIF, faces, heads and a QR code on a free canvas, the badge form and painter |
| Pack declined | 15 | The custom menu, admin hub, badge form, shop, badge chat, hologram and HUD of a player who declined carry no pack character and no pack item model; accepting brings them back |
| Light hub theme | 4 | Light and dark backgrounds sampled from the frame, pack icons on the tiles |
| Badge layer editing | 6 | Add, hide, show, opacity and remove by real clicks, checked in the draft file |
| Crosshair | 6 | The dot and the cross drawn pixel for pixel in the middle of the screen |
| HUD anchoring | 10 | Five elements at their anchors at GUI scales 2 and 4; fixed anchoring on the assumed screen; a boss bar shown first pushes elements down by 19 pixels, one shown later does not |
| Ultrawide window (2560x1080) | 9 | HUD elements at their anchors, the hub and a cursor screen |
| Turkish client | 25 | Hub pages and forms without English words, HUD and hologram text with Turkish letters |
| Loop smoothness | 6 | A keyframe loop ending on a whole turn and the `float` preset sampled about 30 times a second over several loops: no step beyond the interpolation |

A text prompt keeps private the answer and, for `chat-input.grace-millis` after it (1.5 s by default), any further chat from that player, who is told the answer was already received; chat typed later is ordinary chat, so a correction sent after the window is public. The window is covered by unit tests and the protocol-level client; the real client checks only that chat sent after the window is public.

## Upgrade from 0.1.0

A data folder created by the 0.1.0 JAR with the bundled files, the token shop example, a custom glyph and a placed hologram was started with the current JAR: every module starts, the placement and the glyph characters are kept, no file outside `packs/` changes, and the only pack differences are the label plate of `panel3` and `panel6` and the fixed file order (see [UPGRADING.md](UPGRADING.md)).

## Not yet checked

- Shader mods and other packs that replace the text shader, and a light hub theme judged by a person.
- In a real client: badges in name tags, glyphs through `default-font` in the tab list, and cursor feel and animation smoothness as judged by a person (smoothness is only measured by sampling the client's transformations).
- A transfer through a real BungeeCord or Velocity proxy (only the plugin message was checked).
- Bedrock clients, high latency, multi-player load and performance on recorded hardware.
- Paper builds other than 1.21.4.

## Manual client checklist

These still need a person at a real Java client on the recorded version with the resource pack applied:

1. On `/vibecore screen open example`, confirm that the cursor feels accurate, including near element edges.
2. Buy and sell in `/vcfarmshop` with the shift-click types.
3. Watch `animated` and `keyframes` holograms and item and block lines; motion must look smooth to the eye.
4. Check a badge written by another plugin through `%vibecore_badge_vip%` in the tab list and name tags.

## Ongoing checks

- Verify the chosen build with JDK 25 and inspect metadata and dependency packaging.
- Start the exact Paper build on Java 21 or newer (the plugin is Java 21 bytecode); confirm enable, disable and cleanup.
- Exercise commands and completion with operator, ordinary player and console identities.
- Confirm invalid configuration, import and deploy keep the previous valid state.
- Check every inventory click and drag path, delayed action cancellation and transaction failure.
- Check stable glyph allocation, pack collisions, client rejection and Java/Bedrock differences.
- Check editor authorization, expired links, concurrent saves, unsafe files and unsafe URLs.
- Measure declared capacity on recorded hardware and versions; publish no unmeasured guarantees.
- Inspect the candidate Git tree, history and release archive before publication.
