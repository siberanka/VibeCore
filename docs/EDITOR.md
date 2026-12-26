# Editor (experimental)

The editor changes your menus and other design files without touching the live ones until you say so. You work in a **draft**, look at what it changes, apply it, and undo it if you do not like the result.

It is off by default. Turn it on with `modules.editor: true` in `config.yml` and run `/vibecore reload`. It opens no network port.

## What a draft holds

A draft is a copy of `menus/`, `shops/`, `huds/`, `popups/`, `screens/`, `holograms/`, `badges/`, `variables.yml`, `assets/pack.yml` and `assets/images/`. It lives in `plugins/VibeCore/data/editor/drafts/<name>/files/`. `config.yml`, language files and stored player data are never part of it.

## Steps

1. `/vibecore editor new summer` makes the draft.
2. Change it: edit the files in the draft folder with your panel's file manager or SFTP, or arrange a menu in game (below).
3. `/vibecore editor diff summer` shows what changes. The full diff is written to `data/editor/diff-summer.txt`. Lines that run commands, gate access, move money or items, or send players elsewhere are marked.
4. `/vibecore editor validate summer` checks the files with the same loaders a reload uses. Files of modules that are switched off are checked too.
5. `/vibecore editor apply summer` applies and reloads. If the changes touch commands, permissions or prices, or remove files, you are asked to confirm that exact content. The draft is removed afterwards.

Nothing is applied when a file is invalid. When the reload refuses a file anyway, the previous files are put back. If the server stops in the middle of an apply, the previous files are put back at the next start.

If someone edits a live file after the draft was made, applying reports a **conflict** and changes nothing. `/vibecore editor rebase summer` moves the draft onto the live files; your versions of the files you changed stay, so look at the diff again before applying. Or discard the draft with `/vibecore editor discard summer`.

## Arranging a menu in game

`/vibecore editor menu summer shop` opens `menus/shop.yml` of the draft `summer` as a chest (the draft is created if needed; add a number of rows, as in `menu summer new 3`, to create a new menu).

- Click an item, then another slot: move it. An item already there swaps places.
- Right-click an item, then empty slots: make copies.
- Press the drop key (Q) on an item: remove it from that slot. Shift-clicks, number keys and double clicks do nothing.
- Click something in your own inventory, then empty slots: add an item of that material. Only the material is used.
- `/vibecore editor title <text>` and `rows <1-6>` change the menu you opened last.

No real item moves, and every change is saved in the draft at once. Comments and formatting of the file are kept. Names are shown as written, formatting tags included. Slots filled by `pages` are locked, menus generated from `shops/` files cannot be opened this way, and files that use YAML anchors or write `items` on one line are refused; edit those by hand.

## Item properties, shops and holograms in game

In the menu layout editor, **shift + left click** an item to set its name, lore (lines separated with `|`), material (click something in your inventory), glow, and one action for the left and right click: a message, open a menu, close, or (with `vibecore.editor.admin`) a console command. Choosing an action replaces the whole chain of that click.

- `/vibecore editor shop <draft> <shop>` lists the entries of `shops/<shop>.yml`: left click sets the buy price, right click the sell price, the drop key removes the entry, and clicking an item of your inventory adds it. A missing shop is created with one example entry.
- `/vibecore editor hologram <draft> <design>` edits the text lines of the first slide of `holograms/<design>.yml`, and creates the design when missing. Item and block lines can only be removed here.

The same pages are in `/vibecore admin` under Editor drafts. Nothing is live until the draft is applied, and the command rules below apply.

## Designing in a browser

The offline [web editor](WEB-EDITOR.md) makes design codes and files. `/vibecore editor import <code>`, `import part 1/3 <chunk>` or `import file <name>` (from `web-editor/inbox/`) turns them into a draft, which you review and apply like any other.

## History

Every apply is recorded. `/vibecore editor history` lists the revisions, `undo`, `redo` and `revert <number>` restore them, with the same checks as an apply. This history is separate from `/vibecore pack history`. A restore only removes files of the kinds its revision covered.

## Command effects

Menus can run console commands, so the editor treats anything that bears on them with extra care. A change needs **both** `editor.allow-command-effects: true` in `config.yml` and the permission `vibecore.editor.admin` when it:

- touches `variables.yml`;
- touches any file that runs a command, even only to move an item or change its look;
- changes what any other file does while some design file runs a command: the action chains, conditions, permissions or open commands of a menu, or anything in a shop, screen, HUD, popup or hologram file. Such a change could set a variable or open a menu that a command depends on.

With the setting off, which is the default, such changes are refused for everyone, including `undo`, `redo` and `revert`; edit those files by hand. Arranging items in menus that run no command, changing how they look, badges and pack files stay available to people without the admin permission.

The rule does not follow each path to a command; it is wide on purpose. It also cannot see what is decided outside the design files, such as permission groups or economy balances.

## Permissions

All default to operators. None includes another.

| Permission | Allows |
| --- | --- |
| `vibecore.editor.use` | `drafts`, `status`, `diff`, `validate`, `history` |
| `vibecore.editor.edit` | `new`, `rebase`, `discard` and the in-game menu editor, for your own drafts |
| `vibecore.editor.apply` | `apply`, `undo`, `redo`, `revert` |
| `vibecore.editor.admin` | `rebase`, `discard`, `apply` and editing on other people's drafts; changes that bear on command effects |

Every action needs `vibecore.editor.use` as well. Actions are logged to `data/editor-audit.log`.
