# Roadmap

The core foundation and the first versions of the menu, shop, cursor, HUD, hologram, badge and pack modules are implemented, unit tested and checked live on Paper 1.21.4 with a protocol-level test client and a real 1.21.4 Java client (see [ACCEPTANCE.md](ACCEPTANCE.md), which also lists what is still checked by hand).

| Stage | State | Next completion criteria |
| --- | --- | --- |
| Foundation | Lifecycle, validated configuration, safe reload, commands, permission checks, session ownership and the admin panel checked live | Measure behaviour under load on recorded hardware |
| Menu engine | Menus with states, conditions, actions, open commands, arguments and pages checked live | Command actions beyond the allowlist, cooldown display, a person's acceptance pass in a real client |
| Shops | Generated shops with a hub, amount selector, sell-all, limits, stock and a transaction log checked live with Vault, a variable-backed custom currency, pack backgrounds and item models checked live, background alignment checked in a real client | Icons in a real client |
| Cursor interfaces | Panels with buttons, toggles, sliders, progress bars, scroll lists, modals, mouse-wheel input, tabs and text input checked live; layout, GUI scale and field of view checked in a real client | Pack assets; cursor feel judged by a person |
| Holograms | Text designs, per-viewer slides, placements, preset and keyframe animation, the placement wand and item and block lines checked live; animation interpolation checked in a real client | Images and animated media; smoothness and item and block lines checked by a person; performance measurements |
| HUD | Action bar, boss bar and per-player sidebar HUDs and popups checked live, sidebar lines checked in a real client | Live check of the Bedrock action bar fallback |
| Rank badges | Named pack glyphs with search and click-to-copy, and badges drawn from configuration checked live, a drawn badge in chat checked in a real client | Badges in the tab list and name tags; a graphical badge editor (badges are layered and painted from files today; the editor handles their files as drafts) |
| Integrations | Vault economy and PlaceholderAPI (text and a separate expansion), Vault permission and chat data, merging of other packs and the proxy message checked live | A real proxy run; store fulfilment after a separate design |
| Bedrock access | Experimental: menus, shops, cursor screens and the hub as forms, a Bedrock pack and Geyser mappings; menu and shop forms checked with a protocol-level client | Live checks of the pack and the new forms, a real Bedrock device |
| Editing | Experimental: drafts with diff, validate, apply and undo, in-game editors and an offline web editor | A person's acceptance pass; live server preview in the web editor |

Each stage requires documentation, permission review and checks on the supported Paper and client versions.
