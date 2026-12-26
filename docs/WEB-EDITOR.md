# Web editor (offline, experimental)

The web editor is one HTML file. It runs in your browser from your own disk, contains no external resources, and cannot make network requests (a Content-Security-Policy forbids them). The plugin opens no port for it.

- On your server: `plugins/VibeCore/web-editor/index.html` (written at start-up; download it and open it).
- In this repository: [web-editor/index.html](web-editor/index.html).

It needs a current browser (it uses `CompressionStream`).

## What it edits

| File | Editor |
| --- | --- |
| `menus/*.yml` | 9-column grid; drag to move or swap, item properties, click actions, states |
| `screens/*.yml` | canvas; drag and resize widgets, per-widget properties |
| `holograms/*.yml` | slides, lines, and a canvas for free elements |
| `huds/*.yml` | screen preview with anchors; drag elements |
| `badges/*.yml` | layers and a pixel painter |
| `assets/images/*.png` | pixel editor with palette and layers, up to 128 pixels |

Other files you paste (`shops/`, `popups/`, `assets/pack.yml`) are edited as text. The previews are approximations: fonts, item pictures and text widths differ in the game.

To change an existing design, paste its YAML (give its path, such as `menus/shop.yml`), open the file from disk, or paste a design code. The editor reads ordinary YAML; anchors, aliases, tags and multi-line plain values are refused. **Comments are not kept**, and numbers such as `3.0` are written as `3`.

## Getting a design into the game

Turn the editor module on (`modules.editor: true`, see [EDITOR.md](EDITOR.md)). Then either:

1. **File (recommended).** Download the code, a YAML file or a PNG, upload it to `plugins/VibeCore/web-editor/inbox/`, and run `/vibecore editor import file <name>`. A YAML file must start with `# vibecore-path: menus/<name>.yml` (downloads from the editor do); a PNG goes to `assets/images/<name>`. `/vibecore editor inbox` lists what is there. Imported files are renamed to `<name>.imported`.
2. **Command.** `/vibecore editor import <code>`. Chat allows about 256 characters, so only tiny designs fit; the console takes longer lines.
3. **Parts.** `/vibecore editor import part 1/3 <chunk>`, then `2/3`, `3/3`. At most 64 parts, within five minutes.

Put a draft name first (`import summer file design.txt`) to add to a draft of yours; otherwise a new draft `web1`, `web2`, ... is made. Importing needs `vibecore.editor.use` and `vibecore.editor.edit`.

**An import never changes the live files.** It makes a draft. Then `/vibecore editor diff`, `validate` and `apply` as for any other draft, with the same confirmation and the same rule for command effects: a design that runs commands needs `editor.allow-command-effects: true` and `vibecore.editor.admin`.

## The design code

`VC1:<size>:<base64>` is the gzip of a list of files. It is not signed and grants nothing: anyone can make one, so read the diff before you apply a code you did not make yourself.

The server refuses a code or file when it is longer than 256 KiB, declares more than 1 MiB unpacked, does not unpack to exactly the declared size, lists more than 32 files or a file twice, names anything but `menus/`, `shops/`, `screens/`, `holograms/`, `huds/`, `popups/`, `badges/` (`.yml`, lower-case names), `assets/images/*.png` or `assets/pack.yml`, holds YAML that is larger than 256 KiB, nested deeper than 16 or has more than 4000 entries, or holds a PNG larger than 1024 pixels or 512 KiB. Pictures are redrawn on import, which drops any other data in the file. `config.yml`, `variables.yml`, `stores.yml`, language files and player data can never be imported.

## Development

`node scripts/web-editor-test.js` checks the codec, the YAML reader and writer and the page's safety rules; `--fixtures` also writes the files the Java tests read with the real loaders. After changing the script or style, run `node scripts/web-editor-csp.js`.
