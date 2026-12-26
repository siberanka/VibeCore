# Hologram content

Designs live in `holograms/<name>.yml`. A slide has either `lines`, stacked from top to bottom, or `elements`, a free canvas. Both can be edited from `/vibecore admin` (Holograms, drop key on a design), which works on a draft that you validate and apply; slides, their timing, the animation preset and a preview are there too (see [EDITOR.md](EDITOR.md#hologram-slides-and-animation)).

## Content

| Kind | Example | Notes |
| --- | --- | --- |
| Text | `"<gold>Welcome, <player>"` or `{text: "..."}` on a canvas | MiniMessage, per viewer |
| Item | `{item: {material: diamond_sword, display: gui, spin: 45}}` | `display`: `none`, `gui`, `ground`, `fixed`, `head`; `item-model` and `custom-model-data` work |
| Block | `{block: {data: "minecraft:oak_log[axis=x]"}}` | |
| Head | `{head: {skin: viewer, spin: 30}}` | A player head item: `viewer`, a player UUID or a texture value of `textures.minecraft.net` |
| Face | `{face: {skin: viewer, hat: true}}` | The 8x8 face of a skin as coloured cells; also `file:<skin.png>` from `assets/images/` |
| Image | `{image: {file: banner.gif, width: 64}}` | PNG or GIF from `assets/images/` |
| QR code | `{qr: {text: "https://example.org", module-pixels: 2}}` | Up to 213 bytes, error correction level M |

One font pixel is 1/40 of a block at scale 1, so a 64 pixel wide image is 1.6 blocks wide.

## Images and GIFs

Every frame becomes one character of the resource pack, so the pack must be built and accepted by the player; a viewer without it sees the file name. An animation costs one text display per viewer and one small text change per frame.

Limits: source files of at most 1 MiB and 512x512 pixels, 64 frames and 4 MiB of decoded pixels; in the pack at most 128x128 per frame and 524288 pixels per animation (`width` defaults to 64 or less); 256 frames and 2097152 pixels for all holograms together; 8 pictures per slide. Frames are shown for at least 100 ms. Only PNG and GIF are opened, and sizes are checked from the headers before pixels are decoded.

A QR code or an image can also be a menu or chat character: in `assets/pack.yml`, `glyphs: {invite: {qr: "https://example.org", height: 64}}` and then `<glyph:invite>`.

## Free canvas

```yaml
slides:
  - seconds: 10
    elements:
      - image: {file: banner.gif, width: 96}
        offset: [0, 1.5, 0]      # blocks: right, up, towards the viewer
        anchor: center           # the point that sits on the offset and is the centre of rotation
        rotation: [0, 0, 0]      # yaw, pitch, roll in degrees
        scale: 1.0
        billboard: center        # center, vertical, horizontal or fixed
        layer: 0                 # small steps towards the viewer
      - text: "<gold>Join us"
        offset: [0, 0.6, 0]
```

`anchor` is `center`, `top`, `bottom`, `left`, `right` or a corner; text takes only `center`, `top` and `bottom`, because the server does not know how wide a line is. Elements that share a billboard setting form one board that turns together. A slide holds at most 32 elements.

## Skins and privacy

A face or head of a player uses the skin data the server already has for that player. A face downloads the picture from `https://textures.minecraft.net` only, without following redirects, with a time limit and a 64 KiB size limit. No name or UUID is looked up anywhere.

## Badges in game

`/vibecore admin`, Badges, New badge (or the drop key on a badge) opens a form for its text, colours, layers and a 9x5 icon painter. The spyglass item's tooltip previews the badge from the draft, one coloured cell per pixel. Apply the draft to publish it.
