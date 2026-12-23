# Acceptance plan

Unit tests cover the logic of every module. Live checks run on a local Paper server with a protocol-level test client; they exercise the server side of every feature but do not see what a real game client renders. Each item below must be checked on recorded server and client versions before the related feature is described as supported.

## Recorded live results

Paper 1.21.4 build 232, Java 25.0.2, offline mode, protocol-level 1.21.4 test client. Economy checks use Vault 1.7.3 with EssentialsX 2.22.1; placeholder checks use PlaceholderAPI 2.12.3 with the expansion from `extensions/placeholderapi`.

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
| Tabs, text input, item and block holograms, custom currency | 29 | Tab hover, click, wheel and action switching, hidden widgets inert, private chat answers including a quick second message, pattern refusal, cancel word, prompt ended on screen close, per-viewer item and block displays with spin and cleanup, buy, sell and sell-all in a variable-backed currency, shop log |

## Not yet checked

- Rendering in a real game client: text display scale and alignment, cursor feel, GUI scale and field of view, custom glyphs, and pack download and application.
- Bedrock clients, high latency, multi-player load and performance on recorded hardware.
- Paper builds other than 1.21.4.

## Manual client checklist

Use a real Java client on the recorded version with the resource pack applied:

1. Open `/vibecore screen open example` at GUI scales 2 and 4 and at fields of view 70 and 110; the cursor marker must track the crosshair and every element must be readable and clickable at its edges.
2. Scroll the list and move the slider with the mouse wheel; the held hotbar slot must not change while a widget is hovered.
3. Open `/vibecore panel`, toggle a module, and confirm `config.yml` keeps its comments.
4. Open `/vcfarmshop`, page through it, and buy and sell with every click type; the title must show the right page.
5. Place `animated` and `keyframes` holograms; motion must be smooth with no jumps when the loop restarts.
6. Build and send the pack; check badges, glyphs and menu icons in chat, tab list and menus.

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
