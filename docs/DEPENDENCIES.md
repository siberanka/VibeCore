# Dependency and asset policy

## Current dependencies

| Dependency | Version | Scope | Distributed in JAR | License |
| --- | --- | --- | --- | --- |
| Paper API (`io.papermc.paper:paper-api`), including Adventure and MiniMessage | `1.21.4-R0.1-SNAPSHOT` | Provided by the server | No | Own licenses |
| VaultAPI (`com.github.MilkBowl:VaultAPI`), optional economy, permission and chat bridge | `1.7.1` | Provided by the Vault plugin when installed | No | LGPL-3.0 |
| PlaceholderAPI, optional text placeholders | any version providing `PlaceholderAPI.setPlaceholders(OfflinePlayer, String)` | Looked up at run time when installed; not a build dependency | No | GPL-3.0 (not linked or bundled) |
| Geyser, optional Bedrock pack delivery | written against Geyser 2.12.2 build 1333 | Looked up at run time when installed (pack folder and loaded packs); not a build dependency | No | MIT (not linked or bundled) |
| Floodgate and its Cumulus form library, optional Bedrock players | checked with Floodgate 2.2.5 build 141 | Looked up at run time when installed; not a build dependency | No | MIT (not linked or bundled) |
| PlaceholderAPI (`me.clip:placeholderapi`), for the separate expansion only | `2.11.6` | Build dependency of `extensions/placeholderapi` only, provided by PlaceholderAPI at runtime | No | GPL-3.0; the expansion is GPL-3.0-or-later |
| JUnit Jupiter | `5.11.4` | Tests only | No | EPL-2.0 |

The QR code encoder (`pack/QrCode.java`, byte mode, level M, versions 1 to 10) is VibeCore's own implementation of ISO/IEC 18004; no third-party QR library or code is used. "QR Code" is a registered trademark of DENSO WAVE INCORPORATED. PNG and GIF are decoded with the Java platform's own readers.

The build uses Apache Maven plugins (Apache License 2.0); they are not part of the plugin JAR. The JAR bundles no third-party code or assets. The PlaceholderAPI expansion in `extensions/placeholderapi` is a separate GPL-3.0-or-later work with its own build and JAR; it calls VibeCore only through the public `placeholder(OfflinePlayer, String)` method and is never bundled into the plugin JAR. See [NOTICE](../NOTICE).

The Bedrock pack layout (manifest, `font/glyph_XX.png` pages, `textures/item_texture.json`, `texts/*.lang`) and the Geyser custom item mapping format follow the public Geyser wiki (custom items page, read 2026-12-26) and community Bedrock documentation of glyph pages. Only format knowledge was used: no code, textures or other files of Geyser, Floodgate or Mojang's samples are included.

## Adding a dependency or asset

Placeholder, economy, protocol, Bedrock, renderer, decoder or editor dependencies each require a separate compatibility and license decision. Before accepting a dependency or asset, record its exact version, origin, author, license, notices, intended use and redistribution obligations. Review transitive dependencies and generated assets too. Preserve required copyright and license texts in distributed artifacts. Server-provided APIs, build-only tools and bundled libraries must be distinguished.

The VibeCore License covers siberanka's work only. It does not relicense other people's software, fonts, icons, images or content derived from their assets. Do not import material without the rights required for its intended use.
