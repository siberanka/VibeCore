# Upgrading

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

`modules.bedrock` now starts the experimental Bedrock module when Floodgate is installed; it was reported as `not-implemented` before. Leave it `false` to keep the old behaviour.

Behaviour that became stricter in 0.1.0:

- Every command that opens a shop needs `vibecore.shop.open`.
- A HUD whose condition checks a permission cannot be picked by a player it excludes.
- YAML files whose aliases expand into a very large document, and resource packs over the import limits, are refused.
- The built-in pack host closes requests that do not arrive within ten seconds.
- Command templates refuse unusual player names and server control commands written with a namespace.

Message files in `plugins/VibeCore/lang/` only override single messages, so new messages appear without any change. A file that contains a key VibeCore does not know is rejected.

Delete `plugins/PlaceholderAPI/expansions/VibeCore-PlaceholderAPI-*-SNAPSHOT.jar` before adding the 0.1.0 expansion.
