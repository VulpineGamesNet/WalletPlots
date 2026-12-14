# Changelog

## Unreleased

Plots of any size, drawn in game.

- Plots are 3D boxes of any size instead of one chunk each. Schema migration 2
  turns every existing chunk plot into the full-height box of its chunk, keeping
  its key, name, price, owner and listing.
- Plot Wand (`/wallet admin plot wand`): left/right-click two corners. Holding it
  shows the selection and nearby plots as particles and the size on the action bar.
- New admin commands: `pos1`, `pos2`, `expand`, `select`, `deselect`, `resize`,
  `price`, `setowner` (`claim_as` still works), `info`, `border`. `add` now needs
  a selection.
- `/wallet plot border` shows a player the outlines of their own plots;
  `/wallet admin plot border` shows admins every plot nearby, coloured by state.
- Plots never overlap; `add` and `resize` refuse a box that would.
- Plot lookups run from an in-memory index, never the database per action.
- Claim-mod claims are only handed out for converted chunk plots; new plots
  are protected by WalletPlots itself (next change).

## 0.1.0

First stable release.

- Fix: on 1.21.1 every per-chunk plot command answered "You are not standing on a plot".
  The plot key used `ResourceKey[minecraft:dimension / minecraft:overworld]` instead of the raw
  dimension ID (`minecraft:overworld`) that the stored rows use. All versions now use the raw ID.

## 0.1.0-alpha.1

- Plots split out of the Wallet mod as an addon.
