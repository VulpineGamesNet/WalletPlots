# Wallet Plots

**Buy and sell named plots of land with the Wallet Economy mod.** Server-side only: players join
with an unmodded client. Requires Wallet Economy 0.1.0 or later on the same Minecraft version and
loader.

## Features

- **Plots are one chunk each.** Admins create and name them and set the price.
- **Players buy them with their wallet balance**, and can put their own plot back on the market at
  their own price.
- **Claim mod support (optional)**: a bought plot is claimed automatically with FTB Chunks (for
  the buyer's team) or Open Parties and Claims. Without either, plots are still sold and recorded.
- **No setup**: uses Wallet's database, SQLite or MySQL, with no config of its own.

## Commands

| Command | What it does |
|---|---|
| `/wallet plot` | Price and owner of the plot you stand in |
| `/wallet plot buy` | Buy that plot |
| `/wallet plot sell <price>` | Put your plot up for sale |
| `/wallet plot unsell` | Take your plot off the market |
| `/wallet plot list` | Plots for sale |
| `/wallet admin plot ...` | Create, rename, remove and reclaim plots (operators only) |

## Links

- Source and issues: https://github.com/VulpineGamesNet/WalletPlots
- License: MIT
