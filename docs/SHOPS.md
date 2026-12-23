# Shop currencies

Define named currencies under `shop.currencies` in `config.yml`.

```yaml
shop:
  currencies:
    tokens:
      name: Tokens
      format: {symbol: "T ", decimals: 0}
      backing: "variable:vibecore:tokens"
    gems:
      name: Gems
      format: {symbol: "Gem ", decimals: 0}
      backing: item:emerald
      exact-name: Trade Gem
```

- `vault` uses the default server economy. The id `vault` is reserved for this backing.
- `variable:<namespace:key>` uses a `number` variable with `persistent-player` scope. Use 0 decimals for whole balances or 1 or 2 for fractional balances.
- `item:<material>` uses whole items from inventory storage. Without `exact-name`, it uses plain stacks. With `exact-name`, it uses only stacks matching the plain item with that literal display name. Payments create the same item.

Append the token variable to the `variables` list in `variables.yml`.

```yaml
- key: vibecore:tokens
  type: number
  scope: persistent-player
  default: 0
  min: 0
  max: 1000000
```

Copy the [bundled token shop](../src/main/resources/examples/shops/tokens.yml) to `shops/tokens.yml` and reload. Players can sell apples to earn their first tokens. An entry's `currency` overrides the shop default. Prices must fit the currency's decimal precision.

Use `{currency}` for the display name, `{price:3}` for a fixed amount and `{cost:3}` for an amount multiplied by the selector quantity. In the shop title they follow the shop default. In entry lore they follow that entry's currency. The log records each price with its currency id.

A shift-right sale uses the entry currency. A chain with multiple `sell-all` effects pools payouts by currency after rounding each sale down to its currency's precision. The transaction checks inventory space and balances together and rolls back on failure.
