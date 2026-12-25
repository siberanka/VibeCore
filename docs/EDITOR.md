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

## History

Every apply is recorded. `/vibecore editor history` lists the revisions, `undo`, `redo` and `revert <number>` restore them, with the same checks as an apply. This history is separate from `/vibecore pack history`. A restore only removes files of the kinds its revision covered.

## Command effects

With `editor.allow-command-effects: false` (the default) the editor refuses a change that adds a command effect or changes what an existing one does, including its conditions and the menu's permission. You can still move such an item, change its look, or remove it. Edit command effects by hand, or turn the setting on and give `vibecore.editor.apply` only to people you would let run those commands.

## Permissions

All default to operators. None includes another.

| Permission | Allows |
| --- | --- |
| `vibecore.editor.use` | `drafts`, `status`, `diff`, `validate`, `history` |
| `vibecore.editor.edit` | `new`, `rebase`, `discard` and the in-game menu editor, for your own drafts |
| `vibecore.editor.apply` | `apply`, `undo`, `redo`, `revert` |
| `vibecore.editor.admin` | `rebase`, `discard`, `apply` and editing on other people's drafts |

Every action needs `vibecore.editor.use` as well. Actions are logged to `data/editor-audit.log`.
