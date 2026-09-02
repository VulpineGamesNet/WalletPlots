# WalletPlots

Addon for the [Wallet](https://github.com/VulpineGamesNet/Wallet) economy mod:
purchasable named plots (one chunk each), sold and resold through the wallet.
Java port of the standalone plots KubeJS script; same features, same messages.

- Hard dependency on `wallet` - grafts `/wallet plot` and `/wallet admin plot`
  onto its command tree (Brigadier merges same-name roots).
- Uses Wallet's database through `WalletApi`: same SQLite file or MySQL
  database, zero configuration of its own. Owns the `wallet_plots` table with
  its own `walletplots_schema` migration versioning.
- Claim integration is runtime-optional via reflection: FTB Chunks (claims to
  a team, owner must be online) or Open Parties and Claims (claims by UUID,
  offline owners fine). Without either, plots are recorded but not
  auto-claimed.
- Migrating a script-era `kubeshop_plots` table is a one-off operational step:
  see `scripts/migrate-kubeshop-to-wallet.sql` in the Wallet repo.

Build: same Stonecutter matrix as Wallet (`1.20.1-forge`, `1.20.1-fabric`,
`1.21.1-neoforge`, `1.21.1-fabric`). Building needs the Wallet jars present at
`../Wallet/versions/<target>/build/libs/`.
