# Changelog

## 0.2.0

Plots of any size, drawn in game, with their own protection.

### Upgrading from 0.1.0
- Nothing to do by hand: schema migration 2 runs on first start and turns every
  chunk plot into the full-height box of its chunk, keeping its key, name,
  price, owner, listing and its claim-mod claim.
- **Ops no longer build in other people's plots by default.** Use
  `/wallet admin plot bypass on` when you need to.
- **WalletPlots now protects plots itself.** In a plot, only the owner and
  players they `/wallet plot trust` may build, use blocks or hurt animals.
  Claim-mod team or party members of the owner need to be trusted too.
- Visitors keep using shop signs, fighting monsters and riding elevators. To
  open more to them (buttons, a mod's blocks, villagers), list them in
  `config/walletplots.json`, written on first start.

### Plots
- Plots are 3D boxes of any size instead of one chunk each. They never overlap:
  `add` and `resize` refuse a box that would.
- Plot Wand (`/wallet admin plot wand`): left/right-click two corners. Holding
  it shows the selection and nearby plots as particles and the size on the
  action bar.
- New admin commands: `pos1`, `pos2`, `expand`, `select`, `deselect`,
  `resize`, `price`, `setowner` (`claim_as` still works), `info`, `border`,
  `bypass`, `reload`. `add` now needs a selection.
- `/wallet plot border` shows a player the outlines of their own plots;
  `/wallet admin plot border` shows admins every plot nearby, coloured by state.
- `/wallet plot trust|untrust <player>` and `/wallet plot trusted`. The list is
  cleared when the plot changes owner.
- Claim-mod claims are only handed out for converted chunk plots. Plots drawn
  with the wand are protected by WalletPlots itself.

### Protection
- Only the owner, trusted players and ops with bypass may build, use blocks,
  use buckets, hurt or use entities or trample farmland in a plot. Everyone
  else may click waxed signs (shops), fight hostile mobs and use elevators.
  `config/walletplots.json` (`allowedBlocks`, `allowedEntities`) opens up more.
  Machine players (deployers and the like) only act inside the plot they stand in.
- Explosions, pistons, flowing water and lava, fire spread, lava ignition,
  dispensers, droppers and hoppers can't change a plot from outside it. Item
  frames, paintings and animals in plots survive explosions; mobs can't
  trample plot farmland.
- Plots inside FTB Chunks or Open Parties and Claims claims (e.g. a server
  claim around spawn): the owner, trusted players and ops with bypass can
  build in their plot; the claim mod still applies to everyone else and
  outside the plot. Optional hooks, skipped when the claim mod is missing.

### Under the hood
- Plot lookups run from an in-memory index, never the database per action.
- Plots load as soon as Wallet's database is up, not on the first plot command.
- Forge 1.20.1 builds now ship a mixin refmap.

## 0.1.0

First stable release.

- Fix: on 1.21.1 every per-chunk plot command answered "You are not standing on a plot".
  The plot key used `ResourceKey[minecraft:dimension / minecraft:overworld]` instead of the raw
  dimension ID (`minecraft:overworld`) that the stored rows use. All versions now use the raw ID.

## 0.1.0-alpha.1

- Plots split out of the Wallet mod as an addon.
