# Upgrading

## From 0.1.0 to 0.2.0

1. Back up `plugins/VibeCore/`.
2. Replace `vibecore-0.1.0.jar` with `vibecore-0.2.0.jar` (do not keep both) and restart.
3. If you use the PlaceholderAPI expansion, delete `VibeCore-PlaceholderAPI-0.1.0.jar` from `plugins/PlaceholderAPI/expansions/`, add the 0.2.0 one and run `/papi reload`.
4. If you set `pack.url`, upload the new `packs/vibecore-java.zip`.

No file of yours is rewritten and no key was renamed or removed. Missing example and data files, such as `stores.yml`, `web-editor/index.html` and the Bedrock pack id, are added. The 0.2.0 release JAR was checked on Paper 1.21.4 on a data folder created by 0.1.0: the modules started without errors, placements, variables and glyph characters were kept, no existing file outside `packs/` changed, the pack hash stayed the same across restarts, and the editor and Bedrock modules stayed off.

**Rebuild the pack; its hash changes once.** The pack is rebuilt when the module starts (or with `/vibecore pack build`). Players download it again, and if you set `pack.url` yourself, upload the new `packs/vibecore-java.zip`. With an external `pack.url`, players keep the old art, without the light label plate, until you upload it. Two things change in a pack you have not edited:

- The `panel3` and `panel6` backgrounds (dark panel art) now have a light plate behind the "Inventory" label.
- The pack is now written in a fixed order. In 0.1.0 the order of the font list, and so the hash, could differ from one server start to the next.

Nothing else is added to the pack until you use a new feature.

Everything new is off or unused until you turn it on:

| New key or file | Default on an upgraded server | Meaning |
| --- | --- | --- |
| `modules.editor` | your value (`false` if unchanged) | The editor, implemented now; it opens no port |
| `editor.allow-command-effects` in `config.yml` | `false` | Whether the editor may change anything that affects commands |
| `modules.bedrock` | your value | Now also opens cursor screens and the admin hub as forms (experimental, not tried live) |
| `bedrock.copy-to-geyser`, `bedrock.pack-applied`, `bedrock.item-bases` | `false`, `auto`, `[paper]` | The Bedrock pack in `packs/bedrock/`, written with every pack build |
| `hub-theme` in `assets/pack.yml` | `none` | The look of `/vibecore admin`. Add `hub-theme: dark` or `light` to use the pack's own look; new installs write `dark`. Changing it changes the pack hash |
| `hud` in `assets/pack.yml`, `elements` in `huds/` | unused | HUD elements, anchoring, hidden vanilla parts, crosshair |
| `stores.yml` | written with no packages | Rewards for `/vibecore deliver`; nothing is delivered until you define a package |
| `holograms/media.yml` | written once | An example design; nothing is placed |

New permissions:

| Permission | Default |
| --- | --- |
| `vibecore.hud.element`, `vibecore.hud.animation` | everyone |
| `vibecore.variables` | operators |
| `vibecore.deliver`, `vibecore.deliver.view` | operators (`deliver` also refuses everyone but the console) |
| `vibecore.editor.use`, `vibecore.editor.edit`, `vibecore.editor.apply`, `vibecore.editor.admin` | operators |

`vibecore.admin` now also includes the HUD element, animation, variables and delivery view permissions, but not the editor ones. `/vibecore admin` is a new chest hub; `/vibecore panel` works as before.

## From a development build to 0.1.0

0.1.0 is the first release. `config-version` and the schema version of definition files stay at 1, and no key was renamed or removed. Back up `plugins/VibeCore/`, replace the JAR and restart.

An existing `config.yml` is not rewritten. Keys it does not have use these defaults; copy them from the bundled file if you want to change them.

| Key | Default | Meaning |
| --- | --- | --- |
| `actions.allowed-commands` | empty | Commands a menu may run |
| `pack.url`, `pack.send-on-join`, `pack.required`, `pack.on-decline` | empty, `false`, `false`, `keep` | Pack delivery |
| `pack.host.*` | disabled | Built-in pack host |
| `shop.timezone`, `shop.currencies` | `system`, none | Limit windows and extra currencies |
| `chat-input.grace-millis` | `1500` | Chat held back after a private answer |

An optional `bedrock` section in `config.yml` controls the Bedrock pack; without it the defaults apply (nothing is copied to Geyser). See [BEDROCK.md](BEDROCK.md).

`modules.bedrock` now starts the experimental Bedrock module when Floodgate is installed; it was reported as `not-implemented` before. Leave it `false` to keep the old behaviour.

Behaviour that became stricter in 0.1.0:

- Opening a shop by any path, including a menu's `open` effect, needs `vibecore.shop.open`.
- A HUD with a condition cannot be picked by a player it excludes.
- YAML files whose aliases expand into a very large document, and resource packs over the import limits, are refused.
- The built-in pack host closes requests that do not arrive within ten seconds.
- Command templates refuse unusual player names and server control commands written with a namespace.

### Glyph characters move to U+E200 and above

Bedrock shows its own symbols at U+E000 to U+E1FF, so glyphs, backgrounds and badges now use U+E200 to U+F8FF. On the first start, an install that has characters below that range is converted automatically and one line in the log says how many characters and files changed:

- Ids stay the same, released ids keep their reservation, and characters already at U+E200 or above do not change.
- The characters are also replaced in VibeCore's YAML files (typed directly, as `\uE000`, or in a `codepoint` pin), in text variables and in the design history.
- The old registry is kept as `data/glyphs.txt.before-e200`, changed files under `data/backup-e200/`, and `data/glyph-migration-e200.txt` lists every old and new character with its id.
- The pack changes, so it is rebuilt; players need the new pack. Upload it again if you host it yourself.

VibeCore cannot change what other plugins stored. If a character from `%vibecore_glyph_...%`, `%vibecore_badge_...%` or click-to-copy was pasted into a chat, tab, scoreboard or permission configuration, replace it using the mapping file, or better, use the placeholder. A `codepoint` that `assets/pack.yml` or a badge file fixes but that was never built is planned for too: at U+E200 or above nothing is moved onto it, and below U+E200 it gets a new character, listed in the mapping file. A pin below U+E200 written after the conversion is refused with a message.

If the conversion fails, the log says why, the old registry stays and the pack module does not start; fix the cause and restart. To go back to a development build, restore the whole `plugins/VibeCore/` backup.

Message files in `plugins/VibeCore/lang/` only override single messages, so new messages appear without any change. A file that contains a key VibeCore does not know is rejected.

Delete `plugins/PlaceholderAPI/expansions/VibeCore-PlaceholderAPI-*-SNAPSHOT.jar` before adding the 0.1.0 expansion.
