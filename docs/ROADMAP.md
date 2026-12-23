# Roadmap

The core foundation and the first versions of the menu, shop, cursor, HUD, hologram, badge and pack modules are implemented, unit tested and checked live on Paper 1.21.4 with a protocol-level test client (see [ACCEPTANCE.md](ACCEPTANCE.md)). Rendering in a real game client is not yet checked.

| Stage | State | Next completion criteria |
| --- | --- | --- |
| Foundation | Lifecycle, validated configuration, safe reload, commands, permission checks, session ownership and the admin panel checked live | Measure behaviour under load on recorded hardware |
| Menu engine | Menus with states, conditions, actions, open commands, arguments and pages checked live | Command actions beyond the allowlist, cooldown display, player acceptance in a real client |
| Shops | Generated shops with a hub, amount selector, sell-all, limits, stock and a transaction log checked live with Vault, a variable-backed custom currency checked live | Pack icons and backgrounds for shop screens |
| Cursor interfaces | Panels with buttons, toggles, sliders, progress bars, scroll lists, modals, mouse-wheel input, tabs and text input checked live | Calibration for GUI scale and field of view in a real client, pack assets |
| Holograms | Text designs, per-viewer slides, placements, preset and keyframe animation, the placement wand and item and block lines checked live | Images and animated media; smoothness in a real client; performance measurements |
| Rank badges | Named pack glyphs with search and click-to-copy | Visual badge generation and styling; client checks |
| Integrations | Vault economy and PlaceholderAPI (text and a separate expansion) checked live | Permission and pack provider adapters; Bedrock bridge |
| Bedrock access | Planned | Optional forms and capability-aware navigation; Java and Bedrock acceptance runs |
| Editing | Planned | Authenticated editing, previews, validation and controlled persistence after a threat review |

Each stage requires documentation, permission review and checks on the supported Paper and client versions.
