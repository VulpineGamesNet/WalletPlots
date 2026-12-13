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
  are protected by WalletPlots itself.
- Plot protection: only the owner, trusted players and ops with bypass may
  build, use blocks, use buckets, hurt or use entities or trample farmland in a
  plot. Everyone else may click waxed signs (shops), fight hostile mobs and use
  elevators. `config/walletplots.json` (`allowedBlocks`, `allowedEntities`)
  opens up more. Machine players only act inside the plot they stand in.
- `/wallet plot trust|untrust <player>` and `/wallet plot trusted`; the list
  is cleared when the plot changes owner.
- `/wallet admin plot bypass [on|off]` - ops no longer build in plots by
  default. `/wallet admin plot reload` re-reads the config and plots.
- Plots load as soon as Wallet's database is up, not on the first plot command.
- Environment protection: explosions, pistons, flowing water and lava, fire
  spread, lava ignition, dispensers, droppers and hoppers can't change a plot from outside it.
  Item frames, paintings and animals in plots survive explosions; mobs can't
  trample plot farmland.
- Forge 1.20.1 builds now ship a mixin refmap.
- Plots inside FTB Chunks or Open Parties and Claims claims (e.g. a server
  claim around spawn): the owner, trusted players and ops with bypass can
  build in the plot; the claim mod still applies to everyone else and outside
  the plot. Optional hooks, skipped when the claim mod is missing.

## 0.1.0

First stable release.

- Fix: on 1.21.1 every per-chunk plot command answered "You are not standing on a plot".
  The plot key used `ResourceKey[minecraft:dimension / minecraft:overworld]` instead of the raw
  dimension ID (`minecraft:overworld`) that the stored rows use. All versions now use the raw ID.

## 0.1.0-alpha.1

- Plots split out of the Wallet mod as an addon.
