# Roadmap

The core foundation and the first versions of the menu, shop, cursor, HUD, hologram, badge and pack modules are implemented, unit tested and checked live on Paper 1.21.4 with a protocol-level test client and a real 1.21.4 Java client (see [ACCEPTANCE.md](ACCEPTANCE.md), which also lists what is still checked by hand).

| Stage | State | Next completion criteria |
| --- | --- | --- |
| Foundation | Lifecycle, validated configuration, safe reload, commands, permission checks, session ownership and the admin panel checked live | Measure behaviour under load on recorded hardware |
| Menu engine | Menus with states, conditions, actions, open commands, arguments and pages checked live | Command actions beyond the allowlist, cooldown display, a person's acceptance pass in a real client |
| Shops | Generated shops with a hub, amount selector, sell-all, limits, stock and a transaction log checked live with Vault, a variable-backed custom currency checked live | Pack icons and backgrounds for shop screens |
| Cursor interfaces | Panels with buttons, toggles, sliders, progress bars, scroll lists, modals, mouse-wheel input, tabs and text input checked live; layout, GUI scale and field of view checked in a real client | Pack assets; cursor feel judged by a person |
| Holograms | Text designs, per-viewer slides, placements, preset and keyframe animation, the placement wand and item and block lines checked live; animation interpolation checked in a real client | Images and animated media; smoothness and item and block lines checked by a person; performance measurements |
| Rank badges | Named pack glyphs with search and click-to-copy | Visual badge generation and styling; glyph checks in a real client |
| Integrations | Vault economy and PlaceholderAPI (text and a separate expansion) checked live | Permission and pack provider adapters; Bedrock bridge |
| Bedrock access | Planned | Optional forms and capability-aware navigation; Java and Bedrock acceptance runs |
| Editing | Planned | Authenticated editing, previews, validation and controlled persistence after a threat review |

Each stage requires documentation, permission review and checks on the supported Paper and client versions.
