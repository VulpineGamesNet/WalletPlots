# Wallet Plots

**Buy and sell named plots of land with the Wallet Economy mod.** Server-side only: players join
with an unmodded client. Requires Wallet Economy 0.1.0 or later on the same Minecraft version and
loader.

## Features

- **Plots of any size.** A plot is a 3D box, not tied to chunks. Admins draw it with the Plot Wand
  (a blaze rod: left-click one corner, right-click the other), name it and set the price.
- **See what you're doing.** While the wand is held, the selection and nearby plots are outlined
  with particles and the size shows on the action bar. Owners can turn on the outlines of their own
  plots; admins can see every plot, coloured by state.
- **Players buy them with their wallet balance**, and can put their own plot back on the market at
  their own price.
- **Built-in protection.** Only the owner and players they trust can build, open containers or
  hurt animals in a plot. Everyone else may use shop signs, fight monsters and ride elevators.
  Explosions, pistons, water, lava, fire, dispensers and hoppers can't reach in from outside.
- **Works inside claims (optional)**: in a server claim from FTB Chunks or Open Parties and Claims,
  owners and trusted players can still build in their own plot.
- **No setup**: uses Wallet's database, SQLite or MySQL. One optional config file opens extra
  blocks or entities to visitors.

## Commands

| Command | What it does |
|---|---|
| `/wallet plot` | Price and owner of the plot you stand in |
| `/wallet plot buy` | Buy that plot |
| `/wallet plot sell <price>` | Put your plot up for sale |
| `/wallet plot unsell` | Take your plot off the market |
| `/wallet plot list` | Plots for sale |
| `/wallet plot trust <player>` / `untrust` / `trusted` | Let friends build in your plot |
| `/wallet plot border [on\|off]` | Show the outlines of your plots |
| `/wallet admin plot ...` | Wand, create, resize, price, rename, hand out, reclaim and remove plots; see every border; bypass protection (operators only) |

## Links

- Source and issues: https://github.com/VulpineGamesNet/WalletPlots
- License: MIT
