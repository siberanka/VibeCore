# Bedrock players (experimental)

VibeCore has no hard dependency on [Geyser](https://geysermc.org/) or [Floodgate](https://geysermc.org/wiki/floodgate/). Forms need Floodgate on this server. The resource pack needs Geyser, on this server or on a proxy.

**Testing status:** run against Paper 1.21.4 with Floodgate 2.2.5 and a Bedrock protocol client through Geyser 2.10.1 (with ViaVersion): the pack is offered, downloaded and applied, the forms and HUD fallback work and the custom item arrives. Geyser 2.12.2 loads the item mappings but no Bedrock client was joined through it. Nothing has been run on a Bedrock device, so how the pack characters and forms look is unchecked.

## Turning it on

```yaml
modules:
  bedrock: true   # forms for Floodgate players
  pack: true      # also builds the Bedrock pack
```

Without Floodgate the `bedrock` module reports `unsupported` and everyone counts as a Java player.

## The resource pack

Every pack build (start, `/vibecore pack build`, the admin hub) also writes `plugins/VibeCore/packs/bedrock/`:

| File | Purpose |
| --- | --- |
| `vibecore-bedrock.mcpack` | Manifest, font pages `font/glyph_E2.png` to `glyph_F8.png`, item textures and translations |
| `vibecore-geyser-mappings.json` | Geyser custom item mappings (`format_version` 2) |
| `INSTALL.txt` | The steps below |

To install by hand, copy the pack into Geyser's `packs` folder and the mappings into Geyser's `custom_mappings` folder, keep `gameplay.enable-custom-content: true` in Geyser's configuration and restart Geyser.

```yaml
bedrock:
  copy-to-geyser: false   # true: place both files in a Geyser-Spigot on this server after every build
  pack-applied: auto      # auto, always or never
  item-bases: [paper]
```

Geyser reads packs and mappings when it starts, so a changed pack applies after a restart.

- The same input gives the same bytes. The pack ids come from a random server id kept in `data/bedrock-pack-id.txt`; the version follows the content, so clients fetch a changed pack again.
- Characters are glyphs, badges and HUD pictures. Each fills one cell of its font page; cells are 16 to 64 pixels, the smallest that holds the largest picture of the page. How large Bedrock draws them has not been checked.
- Menu backgrounds, space characters and the HUD shader exist only on Java and are not in the pack.
- An item model is mapped once for every Java material it can appear on: `item-bases`, plus each `material` or `icon` written next to a `model` in menu and shop files. Items that other plugins give with the model on another material keep the vanilla look unless you list that material.
- English and Turkish translations of merged Java packs are carried over.

## Characters in text

Bedrock players get `<glyph:>` characters and badge pictures only when they have the pack. With `pack-applied: auto` this means a Geyser on this server has loaded exactly the current pack. With Geyser on a proxy, install the pack there and set `always`. Otherwise glyphs are left out and badges read `[id]`. A player who declines the pack while Geyser does not force it cannot be detected and sees missing characters.

## Forms

- **Menus and shops** open as button forms. A button stands for one visible item; its first lore line is shown under the name, and items without actions become text above the buttons. An item that reacts to several click kinds first asks which one.
- **Cursor screens** open as forms: tabs, buttons, toggles and list rows are buttons; labels, progress bars and disabled parts are text; sliders and text inputs open a form with one field; a panel with exactly two buttons is a yes or no form. The sneak hint and cursor hover do not apply. The live preview of the screen builder is not available to Bedrock players.
- **The admin hub** opens as forms. A button with several Java clicks asks which one; a confirmation is a yes or no form; a name or value is typed into a form field instead of chat. Its Bedrock page shows the pack, the Floodgate and Geyser state and a rebuild button.

Forms are a view only. Permissions, visibility, conditions, limits and transactions are checked again on the server when an answer arrives. Only the first answer to the latest form counts, within five minutes.

## Other surfaces

- HUD elements need the Java shader. For Bedrock players they are written after the action bar text: bars as coloured marks after the element name, text as is, pictures only with the pack. Action bar text, boss bars and sidebars work as for Java players.
- Menu `emit: {type: input}` prompts ask in chat.
- Holograms are not shown. The Java resource pack is not offered.
- Placeholders `%vibecore_glyph_*%` are empty and `%vibecore_badge_*%` reads `[id]` for a Bedrock player without the pack.
