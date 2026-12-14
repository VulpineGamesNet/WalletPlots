# WalletPlots

Addon for the [Wallet](https://github.com/VulpineGamesNet/Wallet) economy mod:
purchasable named plots of any size, sold and resold through the wallet.
Server-side only: vanilla clients need nothing.

**Upgrading from 0.1.0?** It's automatic, but ops no longer build in other
people's plots by default and WalletPlots now protects plots itself: see
[CHANGELOG.md](CHANGELOG.md#upgrading-from-010).

## Plots

A plot is a 3D box (two corners, inclusive), any size, never overlapping
another plot. A box can also be "full height" - it then covers every Y level
of the dimension; script-era chunk plots were converted to exactly that.

Admins draw plots with the **Plot Wand** (`/wallet admin plot wand`, a tagged
blaze rod): left-click a block for corner 1, right-click a block for corner 2.
While the wand is held, the selection is outlined with particles only that
admin sees, nearby plots are outlined in their state colour, and the action
bar shows the size - in red if it overlaps a plot.

| Admin command (`/wallet admin plot ...`) | |
|---|---|
| `wand` | Get the Plot Wand |
| `pos1`, `pos2` | Set a corner at your feet |
| `expand <n> [up\|down\|north\|south\|east\|west]` | Grow the selection (default: the way you look) |
| `expand vert` | Make the selection full height |
| `select` / `deselect` | Load the plot you stand in into the selection / clear it |
| `add <price> [name]` | Create a plot from the selection |
| `resize` | Give the plot you stand in the selected box |
| `price <price>`, `rename <name>` | Change the plot you stand in |
| `setowner <player>`, `reclaim`, `remove` | Hand out, take back, delete it |
| `info`, `list` | Details of the plot you stand in / every plot |
| `border [on\|off]` | Outline every plot nearby |
| `bypass [on\|off]` | Build in plots that are not yours (until you log out) |
| `reload` | Re-read `config/walletplots.json` and the plots |

Players use `/wallet plot` (price/owner of the plot they stand in), `buy`,
`sell <price>`, `unsell`, `list`, `trust <player>` / `untrust <player>` /
`trusted` to let friends build, and `border [on|off]` to outline their own
plots. Border colours: green free, yellow for sale by its owner, blue owned,
aqua yours, white the wand selection (red when it overlaps).

## Protection

WalletPlots protects plots itself - no claim mod needed. Inside a plot, only
the owner, players they trust, and ops who turned on `bypass` may break or
place blocks, empty or fill buckets, use blocks (chests, doors, levers...),
hurt or use animals, villagers, armour stands and item frames, or trample
farmland. Ops do NOT bypass by default.

Plots are shops for everyone else: they may still right-click **waxed** signs
(Wallet shop signs are waxed; an unwaxed sign would open its text editor),
fight hostile mobs, and ride elevators (Elevator Mod teleports without using a
block). `config/walletplots.json` can open up more:

```json
{
  "allowedBlocks": ["minecraft:lever", "create:*", "#minecraft:buttons"],
  "allowedEntities": ["minecraft:villager"]
}
```

A machine player (Create deployer, turtle - any player not on the online list)
may only act inside the plot it stands in, so owners can automate their own
plot but not reach into a neighbour's. A plot's trust list is cleared whenever
it changes owner.

The world can't reach in either:

- **Explosions** (TNT, creepers, beds, end crystals...) leave plot blocks,
  item frames, paintings, armour stands and animals alone; the blast still
  breaks blocks outside plots.
- **Pistons** can't push or pull blocks across a plot's border, or between
  two plots. A piston and the blocks it moves all inside one plot work as usual.
- **Water and lava** don't flow into or out of a plot, or from one plot into
  the next.
- **Fire** next to a plot doesn't spread or burn blocks, and lava near a plot
  doesn't set things alight. Fire elsewhere follows `doFireTick` as usual.
- **Dispensers and droppers** can't fire into a plot from outside it, or out of
  one, and a hopper (or hopper minecart) outside a plot can't pull items out of
  a plot chest above it.
- **Farmland** in a plot isn't trampled by mobs or by players who can't build
  there.

These rules live in mixins shared by every loader, so they also stop modded
blocks that go through the vanilla code paths.

## Integration

- Hard dependency on `wallet` - grafts `/wallet plot` and `/wallet admin plot`
  onto its command tree (Brigadier merges same-name roots).
- Uses Wallet's database through `WalletApi`: same SQLite file or MySQL
  database, zero configuration of its own. Owns the `wallet_plots` table with
  its own `walletplots_schema` migration versioning.
- Claim integration is runtime-optional via reflection and only used for
  converted chunk plots that still cover exactly their chunk: buying one claims
  the chunk through FTB Chunks (claims to a team, owner must be online) or Open
  Parties and Claims (claims by UUID, offline owners fine). Plots drawn with the
  wand never claim chunks.
- **Plots inside claims** (typically a server claim around spawn): inside their
  own plot, the owner, players they trust and ops with `bypass` on get past
  FTB Chunks and Open Parties and Claims, and WalletPlots' own rules decide.
  Everyone else stays under the claim mod's rules, and just outside the plot the
  claim applies to the owner too. These hooks are an optional mixin config
  (`walletplots.compat.mixins.json`): without the claim mod, or with a version
  whose methods changed, they are skipped and nothing breaks. Tested with FTB
  Chunks 2101.1.25 (NeoForge 1.21.1) and Open Parties and Claims 0.25.8 (Forge
  1.20.1).
- Migrating a script-era `kubeshop_plots` table is a one-off operational step:
  see `scripts/migrate-kubeshop-to-wallet.sql` in the Wallet repo.

Build: same Stonecutter matrix as Wallet (`1.20.1-forge`, `1.20.1-fabric`,
`1.21.1-neoforge`, `1.21.1-fabric`). Building needs the Wallet jars present at
`../Wallet/versions/<target>/build/libs/` (or under `$WALLET_PROJECT_DIR`).
