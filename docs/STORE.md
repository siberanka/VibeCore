# Store delivery

A web store's own plugin can deliver purchases by running a console command. VibeCore contains no HTTP listener, holds no store secret and sees no payment data.

```
vibecore deliver <txid> <player> <package>
vibecore deliver refund <txid>
```

Both work from the server console (and RCON) only; players (also through `/execute`) and command blocks are refused. A store plugin has to dispatch the command as the server console; a sender the plugin creates itself is refused. A data pack function acts with the server's own authority, so install only data packs you trust. In your store's command field, use its placeholders for the transaction id and the player name. With Tebex, for example:

```
vibecore deliver {transaction} {username} vip_rank
```

## Packages

`plugins/VibeCore/stores.yml`, applied on `/vibecore reload`:

```yaml
schema-version: 1
packages:
  vip_rank:
    rewards:
      - {permission: myserver.vip, reversible: true}
      - {badge: vip, reversible: true}
      - {variable: example/clicks, add: 100, reversible: true}
      - {item: diamond, amount: 5}
      - {message: "<green>Thank you, <player>!"}
      - {sound: entity.player.levelup}
      - {open: example}
```

| Reward | Gives | Refund with `reversible: true` |
| --- | --- | --- |
| `permission` | the node, through Vault's permission service, or LuckPerms' console command when Vault offers none | removed, if the delivery added it |
| `badge` | the node `vibecore.badge.owned.<namespace>.<name>`. A badge is only a picture; use the node in conditions or other plugins | removed, if the delivery added it |
| `variable` with `add` | adds to a number variable | subtracted (kept when the bounds do not allow it, and logged) |
| `variable` with `set` | sets a variable | the previous value is restored |
| `item` | plain items | never taken back |
| `message`, `sound`, `open` | a chat message, a sound, a menu (menu module) | nothing |

Variables must be declared with a persistent scope. `stores.yml` is not a design file, so no editor draft or design code can change it.

## What happens to a purchase

1. The purchase is written to `data/deliveries.jsonl` and flushed to disk before anything else.
2. If the player is offline, the inventory is too full, no permission plugin is available, a variable is missing or the package is not defined yet, it waits. It is tried again when the player joins, every 30 seconds and after a reload. An unknown package is kept, not lost.
3. Before the first reward, `delivering` is written. A crash from then on leaves the purchase marked **interrupted** at the next start; it is never given again automatically. Check the player and give what is missing by hand.
4. `delivered` is written. Every step also appears in `data/transactions.log`.

A transaction id and package is delivered **once**, so a command repeated by the store changes nothing. Several packages of one transaction are accepted; a second player for the same transaction is refused. If a customer can buy the same package twice in one transaction, define a larger package or make the id differ (for example by appending a number).

`refund <txid>` cancels what still waits and takes back the reversible rewards of what was given (when the player is next online). Deliveries that arrive for a refunded transaction are refused, also when the refund came first.

If `data/deliveries.jsonl` is damaged (other than a last half-written line, which is dropped), delivery stays off and every command is refused and logged in the console, so that no purchase is given twice. Keep the file in backups and do not edit it while the server runs.

## Seeing deliveries

`/vibecore admin` → Store deliveries lists the recent purchases and their state (permission `vibecore.deliver.view`, operators). It is read only.
