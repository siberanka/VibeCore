# VibeCore PlaceholderAPI expansion

Adds `%vibecore_...%` placeholders to [PlaceholderAPI](https://github.com/PlaceholderAPI/PlaceholderAPI), so scoreboards, tab lists, chat formats and other plugins can show VibeCore values.

## Install

1. Install PlaceholderAPI and VibeCore.
2. Put `VibeCore-PlaceholderAPI-<version>.jar` in `plugins/PlaceholderAPI/expansions/`.
3. Run `/papi reload` (or restart). `/papi list` now shows `vibecore`.

## Placeholders

| Placeholder | Value |
| --- | --- |
| `%vibecore_var_<variable>%` | The player's value of a VibeCore variable, or the server value of a `persistent-global` variable. Session variables are never exposed. Example: `%vibecore_var_example/clicks%` |
| `%vibecore_glyph_<glyph>%` | The character of a glyph from the built resource pack |
| `%vibecore_badge_<badge>%` | The glyph of a badge, for chat or tab prefixes |
| `%vibecore_badgename_<badge>%` | The display name of a badge |

Unknown placeholders are left unchanged. The expansion only reads values; it cannot change anything.

## Build

```
mvn -B verify
```

The JAR is written to `target/`.

## License

This expansion is a separate work licensed under the GNU General Public License v3.0 or later (see [LICENSE](LICENSE)), because it extends PlaceholderAPI, which is GPL-3.0. It does not include or link against VibeCore code: it calls VibeCore's public `placeholder(OfflinePlayer, String)` method at run time. VibeCore itself remains under its own license.
