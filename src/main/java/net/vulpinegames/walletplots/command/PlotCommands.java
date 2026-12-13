package net.vulpinegames.walletplots.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.chat.Msg;
import net.vulpinegames.walletplots.claim.ClaimProvider;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.select.Selections;
import net.vulpinegames.walletplots.select.Wand;
import net.vulpinegames.walletplots.world.PlotBox;
import net.vulpinegames.walletplots.world.Plots;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * /wallet plot and /wallet admin plot, registered as this mod's own
 * literal("wallet") tree - Brigadier merges it with the Wallet mod's root, so
 * players see a single /wallet command.
 */
public final class PlotCommands {
	private PlotCommands() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("wallet")
			.then(build())
			.then(Commands.literal("admin")
				.requires(src -> src.hasPermission(2))
				.then(adminPlotTree())));
	}

	/** Lazy-bootstrap gate: every handler that needs the database goes through this first. */
	private static boolean ready(CommandContext<CommandSourceStack> ctx) {
		if (WalletPlots.ensureReady()) return true;
		ctx.getSource().sendFailure(Msg.red("The economy is offline - plots are unavailable"));
		return false;
	}

	private static ServerPlayer playerOrFail(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Msg.red("This command can only be used by players"));
		}
		return player;
	}

	private static GameProfile firstProfileOrFail(CommandContext<CommandSourceStack> ctx, String arg) {
		try {
			Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, arg);
			if (!profiles.isEmpty()) return profiles.iterator().next();
		} catch (Exception ignored) {
		}
		ctx.getSource().sendFailure(Msg.red("No player found"));
		return null;
	}

	/**
	 * The plot the player stands in, re-read from the database so money and
	 * ownership checks never act on a stale index row. Null (failure already
	 * sent) when they are not in one.
	 */
	private static PlotDao.Plot plotHereOrFail(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
		PlotDao.Plot indexed = Plots.plotAt(player);
		PlotDao.Plot plot = indexed != null ? WalletPlots.plots().getPlot(indexed.key()) : null;
		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
		}
		return plot;
	}

	/** The player's complete selection, or null with the reason sent. */
	private static Selections.Selection selectionOrFail(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
		Selections.Selection sel = Selections.get(player.getUUID());
		if (sel == null || !sel.complete()) {
			ctx.getSource().sendFailure(Msg.red("Select two corners first: ")
				.append(Msg.yellow("/wallet admin plot wand"))
				.append(Msg.red(", or pos1 and pos2")));
			return null;
		}
		return sel;
	}

	// ---------------------------------------------------------------- trees

	private static LiteralArgumentBuilder<CommandSourceStack> adminPlotTree() {
		return Commands.literal("plot")
			.then(Commands.literal("wand").executes(PlotCommands::giveWand))
			.then(Commands.literal("pos1").executes(ctx -> posHere(ctx, true)))
			.then(Commands.literal("pos2").executes(ctx -> posHere(ctx, false)))
			.then(Commands.literal("expand")
				.then(Commands.literal("vert").executes(PlotCommands::expandVert))
				.then(Commands.argument("amount", IntegerArgumentType.integer(1))
					.executes(ctx -> expand(ctx, null))
					.then(Commands.argument("side", StringArgumentType.word())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(
							Arrays.stream(PlotBox.Side.values()).map(s -> s.name().toLowerCase()), b))
						.executes(ctx -> expand(ctx, StringArgumentType.getString(ctx, "side"))))))
			.then(Commands.literal("select").executes(PlotCommands::selectPlot))
			.then(Commands.literal("deselect").executes(PlotCommands::deselect))
			.then(Commands.literal("add")
				.then(Commands.argument("price", IntegerArgumentType.integer(0))
					.executes(ctx -> addPlot(ctx, null))
					.then(Commands.argument("name", StringArgumentType.greedyString())
						.executes(ctx -> addPlot(ctx, StringArgumentType.getString(ctx, "name"))))))
			.then(Commands.literal("resize").executes(PlotCommands::resizePlot))
			.then(Commands.literal("price")
				.then(Commands.argument("price", IntegerArgumentType.integer(0))
					.executes(PlotCommands::setPrice)))
			.then(Commands.literal("rename")
				.then(Commands.argument("name", StringArgumentType.greedyString())
					.executes(PlotCommands::renamePlot)))
			.then(Commands.literal("setowner")
				.then(Commands.argument("player", GameProfileArgument.gameProfile())
					.executes(PlotCommands::setOwner)))
			// Old name, kept so existing habits and notes keep working.
			.then(Commands.literal("claim_as")
				.then(Commands.argument("player", GameProfileArgument.gameProfile())
					.executes(PlotCommands::setOwner)))
			.then(Commands.literal("reclaim").executes(PlotCommands::reclaimPlot))
			.then(Commands.literal("remove").executes(PlotCommands::removePlot))
			.then(Commands.literal("info").executes(PlotCommands::adminInfo))
			.then(Commands.literal("list").executes(PlotCommands::listPlots))
			.then(borderTree(Selections.Border.ALL))
			.then(Commands.literal("bypass")
				.executes(ctx -> bypass(ctx, null))
				.then(Commands.literal("on").executes(ctx -> bypass(ctx, true)))
				.then(Commands.literal("off").executes(ctx -> bypass(ctx, false))))
			.then(Commands.literal("reload").executes(PlotCommands::reload));
	}

	static LiteralArgumentBuilder<CommandSourceStack> build() {
		return Commands.literal("plot")
			.requires(src -> WalletApi.isAvailable() || src.hasPermission(2))
			.executes(PlotCommands::info)
			.then(Commands.literal("buy").executes(PlotCommands::buy))
			.then(Commands.literal("sell")
				.then(Commands.argument("price", IntegerArgumentType.integer(0))
					.executes(PlotCommands::sell)))
			.then(Commands.literal("unsell").executes(PlotCommands::unsell))
			.then(Commands.literal("list").executes(PlotCommands::list))
			.then(Commands.literal("trust")
				.then(Commands.argument("player", GameProfileArgument.gameProfile())
					.executes(ctx -> trust(ctx, true))))
			.then(Commands.literal("untrust")
				.then(Commands.argument("player", GameProfileArgument.gameProfile())
					.executes(ctx -> trust(ctx, false))))
			.then(Commands.literal("trusted").executes(PlotCommands::trusted))
			.then(borderTree(Selections.Border.OWN))
			.then(Commands.literal("help").executes(PlotCommands::help));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> borderTree(Selections.Border kind) {
		return Commands.literal("border")
			.executes(ctx -> border(ctx, kind, null))
			.then(Commands.literal("on").executes(ctx -> border(ctx, kind, true)))
			.then(Commands.literal("off").executes(ctx -> border(ctx, kind, false)));
	}

	// ---------------------------------------------------------------- player

	private static int help(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack src = ctx.getSource();
		src.sendSystemMessage(Msg.gold("=== Plot Commands ==="));
		src.sendSystemMessage(Msg.yellow("/wallet plot").append(Msg.gray(" - Price/owner of the plot you stand in")));
		src.sendSystemMessage(Msg.yellow("/wallet plot buy").append(Msg.gray(" - Buy that plot")));
		src.sendSystemMessage(Msg.yellow("/wallet plot sell <price>").append(Msg.gray(" - List your plot for other players")));
		src.sendSystemMessage(Msg.yellow("/wallet plot unsell").append(Msg.gray(" - Take your plot off the market")));
		src.sendSystemMessage(Msg.yellow("/wallet plot list").append(Msg.gray(" - Plots for sale")));
		src.sendSystemMessage(Msg.yellow("/wallet plot trust <player>").append(Msg.gray(" - Let a player build in your plot")));
		src.sendSystemMessage(Msg.yellow("/wallet plot untrust <player>").append(Msg.gray(" - Take that back")));
		src.sendSystemMessage(Msg.yellow("/wallet plot trusted").append(Msg.gray(" - Who may build in your plot")));
		src.sendSystemMessage(Msg.yellow("/wallet plot border [on|off]").append(Msg.gray(" - Show the borders of your plots")));
		if (src.hasPermission(2)) {
			src.sendSystemMessage(Msg.red("/wallet admin plot wand").append(Msg.gray(" - Selection tool: left/right-click two corners")));
			src.sendSystemMessage(Msg.red("/wallet admin plot ...").append(Msg.gray(
				" - pos1/pos2/expand/select/deselect, add/resize/price/rename, setowner/reclaim/remove, info/list/border, bypass/reload")));
		}
		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		PlotDao.Plot indexed = Plots.plotAt(player);
		PlotDao.Plot plot = indexed != null ? WalletPlots.plots().getPlot(indexed.key()) : null;

		if (plot == null) {
			player.sendSystemMessage(Msg.red("You are not standing on a plot"));
			player.sendSystemMessage(Msg.gray("See ").append(Msg.yellow("/wallet plot list")).append(Msg.gray(" for plots you can buy")));
			return 1;
		}

		String label = plot.label();
		String myUuid = player.getStringUUID();
		MutableComponent size = Msg.gray(" (" + plot.box().sizeLabel() + ")");

		if (plot.owner() != null && plot.salePrice() == null) {
			String ownerName = plot.owner().equals(myUuid) ? "you" : WalletApi.playerName(srv, plot.owner());
			player.sendSystemMessage(Msg.empty()
				.append(Msg.gold(label + " is owned by "))
				.append(Msg.aqua(ownerName))
				.append(size));
			if (plot.owner().equals(myUuid)) {
				player.sendSystemMessage(trustedLine(srv, plot));
				player.sendSystemMessage(Msg.gray("Sell it with ").append(Msg.yellow("/wallet plot sell <price>")));
			}
			return 1;
		}

		if (plot.owner() != null && plot.owner().equals(myUuid)) {
			player.sendSystemMessage(Msg.empty()
				.append(Msg.gold(label + " is yours, listed for "))
				.append(Msg.green(Msg.formatBalance(plot.salePrice())))
				.append(size));
			player.sendSystemMessage(Msg.gray("Take it off the market with ").append(Msg.yellow("/wallet plot unsell")));
			return 1;
		}

		int price = plot.owner() != null ? plot.salePrice() : plot.price();
		MutableComponent msg = Msg.empty()
			.append(Msg.gold(label + " is for sale for "))
			.append(Msg.green(Msg.formatBalance(price)));
		if (plot.owner() != null) {
			msg.append(Msg.gold(" by ")).append(Msg.aqua(WalletApi.playerName(srv, plot.owner())));
		}
		player.sendSystemMessage(msg.append(size));
		player.sendSystemMessage(Msg.clickable(Msg.green("[BUY]"), "/wallet plot buy",
			Msg.gray("Buy " + label + " for " + Msg.formatBalance(price))));
		return 1;
	}

	private static int buy(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		String pUuid = player.getStringUUID();
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		String key = plot.key();
		String label = plot.label();

		if (pUuid.equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You already own " + label));
			return 0;
		}

		// Owned plots are only buyable while their owner lists them for resale.
		if (plot.owner() != null && plot.salePrice() == null) {
			ctx.getSource().sendFailure(Msg.empty()
				.append(Msg.red(label + " is already owned by "))
				.append(Msg.yellow(WalletApi.playerName(srv, plot.owner()))));
			return 0;
		}

		String seller = plot.owner();
		String sellerName = seller != null ? WalletApi.playerName(srv, seller) : null;
		int price = seller != null ? plot.salePrice() : plot.price();
		boolean legacy = plot.legacyChunk();

		// Converted chunk plots still hand out a claim-mod claim. Refuse before
		// taking money if a team that is not part of this sale holds the chunk.
		// Only the server team (an admin holding the plot) or the seller's own
		// team gets released.
		if (legacy) {
			ClaimProvider.ClaimState claimState = WalletPlots.claims().chunkClaimState(player, seller);
			if (claimState.claimed() && !claimState.mine() && !claimState.server() && !claimState.otherMember()) {
				ctx.getSource().sendFailure(Msg.empty()
					.append(Msg.red(label + " is claimed by "))
					.append(Msg.yellow(claimState.teamName()))
					.append(Msg.red(" - tell an admin")));
				return 0;
			}
		}

		int balance = WalletApi.getBalance(pUuid);
		if (balance < price) {
			ctx.getSource().sendFailure(Msg.empty()
				.append(Msg.red("You need "))
				.append(Msg.yellow(Msg.formatBalance(price)))
				.append(Msg.red(" but only have "))
				.append(Msg.yellow(Msg.formatBalance(balance))));
			return 0;
		}

		boolean taken = seller != null
			? WalletPlots.plots().transferPlot(key, seller, pUuid, price)
			: WalletPlots.plots().takePlot(key, pUuid);
		if (!taken) {
			ctx.getSource().sendFailure(Msg.red("Somebody just bought " + label));
			return 0;
		}

		if (!WalletApi.removeBalance(pUuid, price)) {
			if (seller != null) {
				WalletPlots.plots().restoreListing(key, seller, price);
			} else {
				WalletPlots.plots().releasePlot(key);
			}
			WalletPlots.reloadIndex();
			ctx.getSource().sendFailure(Msg.red("Could not take the money from your wallet, purchase cancelled"));
			return 0;
		}
		WalletPlots.reloadIndex();

		WalletApi.addHistory(pUuid, "plot_buy", price, sellerName, label);

		if (seller != null) {
			WalletApi.addBalance(seller, price);
			WalletApi.addHistory(seller, "plot_sell", price, player.getName().getString(), label);

			ServerPlayer sellerPlayer = srv.getPlayerList().getPlayer(UUID.fromString(seller));
			if (sellerPlayer != null) {
				sellerPlayer.sendSystemMessage(Msg.empty()
					.append(Msg.yellow(player.getName().getString()))
					.append(Msg.gold(" bought your "))
					.append(Msg.white(label))
					.append(Msg.gold(" for "))
					.append(Msg.green(Msg.formatBalance(price))));
			}
		}

		MutableComponent bought = Msg.empty()
			.append(Msg.gold("Bought "))
			.append(Msg.white(label));
		if (sellerName != null) {
			bought.append(Msg.gold(" from ")).append(Msg.aqua(sellerName));
		}
		bought.append(Msg.gold(" for "))
			.append(Msg.green(Msg.formatBalance(price)))
			.append(Msg.gold(" | Balance: "))
			.append(Msg.green(Msg.formatBalance(WalletApi.getBalance(pUuid))));
		player.sendSystemMessage(bought);

		if (legacy) {
			ClaimProvider.Result claimed = WalletPlots.claims().claimChunkFor(player, ctx.getSource(), pUuid, player);
			if (claimed.ok()) {
				player.sendSystemMessage(Msg.gray("The plot is now claimed for you"));
			} else {
				player.sendSystemMessage(Msg.yellow(
					"Could not claim it for you (" + claimed.msg() + ") - open the map (M) and claim this plot yourself"));
			}
		} else {
			player.sendSystemMessage(Msg.gray("See its borders with ").append(Msg.yellow("/wallet plot border")));
		}
		return 1;
	}

	private static int sell(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		int price = IntegerArgumentType.getInteger(ctx, "price");

		PlotDao.Plot indexed = Plots.plotAt(player);
		PlotDao.Plot plot = indexed != null ? WalletPlots.plots().getPlot(indexed.key()) : null;
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}

		if (!WalletPlots.plots().setPlotSalePrice(plot.key(), player.getStringUUID(), price)) {
			ctx.getSource().sendFailure(Msg.red("Could not list the plot, try again"));
			return 0;
		}
		WalletPlots.reloadIndex();

		player.sendSystemMessage(Msg.empty()
			.append(Msg.gold("Listed "))
			.append(Msg.white(plot.label()))
			.append(Msg.gold(" for "))
			.append(Msg.green(Msg.formatBalance(price)))
			.append(Msg.gray(" - anyone standing on it can buy it now")));
		return 1;
	}

	private static int unsell(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		PlotDao.Plot indexed = Plots.plotAt(player);
		PlotDao.Plot plot = indexed != null ? WalletPlots.plots().getPlot(indexed.key()) : null;
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}

		if (plot.salePrice() == null) {
			ctx.getSource().sendFailure(Msg.red(plot.label() + " is not listed for sale"));
			return 0;
		}

		WalletPlots.plots().setPlotSalePrice(plot.key(), player.getStringUUID(), null);
		WalletPlots.reloadIndex();
		player.sendSystemMessage(Msg.gold("Took ").append(Msg.white(plot.label())).append(Msg.gold(" off the market")));
		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		List<PlotDao.Plot> plots = WalletPlots.plots().getAllPlots();
		ctx.getSource().sendSystemMessage(Msg.gold("=== Plots For Sale ==="));

		int count = 0;
		for (PlotDao.Plot plot : plots) {
			if (plot.owner() != null && plot.salePrice() == null) continue;
			count++;

			MutableComponent row = Msg.empty()
				.append(Msg.white(plot.label()))
				.append(Msg.gray(" - "))
				.append(Msg.green(Msg.formatBalance(plot.owner() != null ? plot.salePrice() : plot.price())));
			if (plot.owner() != null) {
				row.append(Msg.gray(" by "))
					.append(Msg.aqua(WalletApi.playerName(ctx.getSource().getServer(), plot.owner())));
			}
			row.append(Msg.gray(" · " + plot.box().sizeLabel() + " at " + plot.box().centerX() + ", " + plot.box().centerZ()));
			ctx.getSource().sendSystemMessage(row);
		}

		if (count == 0) {
			ctx.getSource().sendSystemMessage(Msg.gray("No plots for sale right now"));
		} else {
			ctx.getSource().sendSystemMessage(Msg.gray("Total: " + count + " - stand on one and run ")
				.append(Msg.yellow("/wallet plot buy")));
		}
		return 1;
	}

	/** Toggle (on == null) or set a border view. ALL is admin-only by its tree. */
	private static int border(CommandContext<CommandSourceStack> ctx, Selections.Border kind, Boolean on) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		Selections.Border current = Selections.border(player.getUUID());
		boolean enable = on != null ? on : current != kind;
		Selections.setBorder(player.getUUID(), enable ? kind : (current == kind ? null : current));

		if (!enable) {
			player.sendSystemMessage(Msg.gold("Plot borders hidden"));
		} else if (kind == Selections.Border.ALL) {
			player.sendSystemMessage(Msg.gold("Showing every plot nearby: ")
				.append(Msg.green("free")).append(Msg.gray(", "))
				.append(Msg.yellow("for sale")).append(Msg.gray(", "))
				.append(Msg.blue("owned")).append(Msg.gray(", "))
				.append(Msg.aqua("yours")));
		} else {
			player.sendSystemMessage(Msg.gold("Showing the borders of your plots nearby")
				.append(Msg.gray(" - turn off with ")).append(Msg.yellow("/wallet plot border off")));
		}
		return 1;
	}

	private static MutableComponent trustedLine(MinecraftServer srv, PlotDao.Plot plot) {
		java.util.Set<String> trusted = WalletPlots.index().trustedOf(plot.key());
		if (trusted.isEmpty()) return Msg.gray("Trusted: nobody yet - ").append(Msg.yellow("/wallet plot trust <player>"));
		MutableComponent line = Msg.gray("Trusted: ");
		boolean first = true;
		for (String uuid : trusted.stream().sorted().toList()) {
			if (!first) line.append(Msg.gray(", "));
			line.append(Msg.aqua(WalletApi.playerName(srv, uuid)));
			first = false;
		}
		return line;
	}

	private static int trust(CommandContext<CommandSourceStack> ctx, boolean add) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		GameProfile prof = firstProfileOrFail(ctx, "player");
		if (prof == null) return 0;

		PlotDao.Plot indexed = Plots.plotAt(player);
		PlotDao.Plot plot = indexed != null ? WalletPlots.plots().getPlot(indexed.key()) : null;
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}
		String uuid = prof.getId().toString();
		if (uuid.equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You own " + plot.label() + " already"));
			return 0;
		}

		if (add) {
			if (!WalletPlots.plots().addTrust(plot.key(), uuid)) {
				ctx.getSource().sendFailure(Msg.red("Could not save that, try again"));
				return 0;
			}
			WalletPlots.reloadIndex();
			player.sendSystemMessage(Msg.aqua(prof.getName()).append(Msg.gold(" may now build in ")).append(Msg.white(plot.label())));
			ServerPlayer target = ctx.getSource().getServer().getPlayerList().getPlayer(prof.getId());
			if (target != null) {
				target.sendSystemMessage(Msg.aqua(player.getName().getString())
					.append(Msg.gold(" trusts you to build in ")).append(Msg.white(plot.label())));
			}
		} else {
			if (!WalletPlots.plots().removeTrust(plot.key(), uuid)) {
				ctx.getSource().sendFailure(Msg.yellow(prof.getName()).append(Msg.red(" was not trusted in " + plot.label())));
				return 0;
			}
			WalletPlots.reloadIndex();
			player.sendSystemMessage(Msg.aqua(prof.getName()).append(Msg.gold(" may no longer build in ")).append(Msg.white(plot.label())));
		}
		return 1;
	}

	private static int trusted(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = Plots.plotAt(player);
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}
		player.sendSystemMessage(Msg.gold(plot.label() + " - ").append(trustedLine(ctx.getSource().getServer(), plot)));
		return 1;
	}

	private static int bypass(CommandContext<CommandSourceStack> ctx, Boolean on) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		boolean enable = on != null ? on : !Selections.bypass(player.getUUID());
		Selections.setBypass(player.getUUID(), enable);
		player.sendSystemMessage(enable
			? Msg.gold("Plot bypass ON").append(Msg.gray(" - you can build in every plot until you turn it off or log out"))
			: Msg.gold("Plot bypass OFF").append(Msg.gray(" - plots protect themselves from you again")));
		return 1;
	}

	private static int reload(CommandContext<CommandSourceStack> ctx) {
		var cfg = WalletPlots.reloadConfig();
		boolean plots = WalletPlots.isReady() && WalletPlots.reloadIndex();
		ctx.getSource().sendSystemMessage(Msg.gold("Reloaded walletplots.json")
			.append(Msg.gray(" (" + cfg.allowedBlocks.size() + " allowed blocks, " + cfg.allowedEntities.size() + " allowed entities)"))
			.append(plots ? Msg.gray(" and " + WalletPlots.index().all().size() + " plots") : Msg.empty()));
		return 1;
	}

	// ---------------------------------------------------------------- selection

	private static int giveWand(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		if (!player.getInventory().add(Wand.create())) {
			player.drop(Wand.create(), false);
		}
		player.sendSystemMessage(Msg.gold("Plot Wand: ")
			.append(Msg.gray("left-click a block for corner 1, right-click for corner 2, then "))
			.append(Msg.yellow("/wallet admin plot add <price> [name]")));
		return 1;
	}

	private static int posHere(CommandContext<CommandSourceStack> ctx, boolean first) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		BlockPos pos = player.blockPosition();
		Selections.Selection sel = Selections.setCorner(player.getUUID(), Plots.dimString(player.level()), pos, first);
		MutableComponent msg = Msg.gold("Corner " + (first ? 1 : 2) + " set to ")
			.append(Msg.white("(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")"));
		if (sel.complete()) msg.append(Msg.gray(" · selection " + sel.box().sizeLabel()));
		player.sendSystemMessage(msg);
		return 1;
	}

	/** Which way the player looks: up/down when steep, otherwise the compass side. */
	private static PlotBox.Side facing(ServerPlayer player) {
		if (player.getXRot() < -50) return PlotBox.Side.UP;
		if (player.getXRot() > 50) return PlotBox.Side.DOWN;
		return switch (player.getDirection()) {
			case NORTH -> PlotBox.Side.NORTH;
			case SOUTH -> PlotBox.Side.SOUTH;
			case WEST -> PlotBox.Side.WEST;
			default -> PlotBox.Side.EAST;
		};
	}

	private static int expand(CommandContext<CommandSourceStack> ctx, String sideArg) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		Selections.Selection sel = selectionOrFail(ctx, player);
		if (sel == null) return 0;

		PlotBox.Side side = sideArg != null ? PlotBox.Side.parse(sideArg) : facing(player);
		if (side == null) {
			ctx.getSource().sendFailure(Msg.red("Side must be up, down, north, south, east or west"));
			return 0;
		}
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		PlotBox box = sel.box().expand(side, amount);
		Selections.setBox(player.getUUID(), sel.dim, box);
		player.sendSystemMessage(Msg.gold("Expanded " + amount + " " + side.name().toLowerCase())
			.append(Msg.gray(" · selection " + box.sizeLabel())));
		return 1;
	}

	private static int expandVert(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		Selections.Selection sel = selectionOrFail(ctx, player);
		if (sel == null) return 0;
		PlotBox box = sel.box().withFullHeight();
		Selections.setBox(player.getUUID(), sel.dim, box);
		player.sendSystemMessage(Msg.gold("Selection now covers the full height")
			.append(Msg.gray(" · " + box.sizeLabel())));
		return 1;
	}

	private static int selectPlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;
		Selections.setBox(player.getUUID(), plot.dim(), plot.box());
		player.sendSystemMessage(Msg.gold("Selected ").append(Msg.white(plot.label()))
			.append(Msg.gray(" · change it, then ")).append(Msg.yellow("/wallet admin plot resize")));
		return 1;
	}

	private static int deselect(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		Selections.clear(player.getUUID());
		player.sendSystemMessage(Msg.gold("Selection cleared"));
		return 1;
	}

	/** False, with the reason sent, if the box would overlap another plot. */
	private static boolean freeOrFail(CommandContext<CommandSourceStack> ctx, String dim, PlotBox box, String ignoreKey) {
		List<PlotDao.Plot> hits = WalletPlots.index().overlapping(dim, box, ignoreKey);
		if (hits.isEmpty()) return true;
		MutableComponent msg = Msg.red("The selection overlaps ");
		for (int i = 0; i < hits.size() && i < 5; i++) {
			if (i > 0) msg.append(Msg.red(", "));
			msg.append(Msg.white(hits.get(i).label()));
		}
		if (hits.size() > 5) msg.append(Msg.red(" and " + (hits.size() - 5) + " more"));
		ctx.getSource().sendFailure(msg);
		return false;
	}

	// ---------------------------------------------------------------- admin

	private static String validPlotName(CommandSourceStack source, String name) {
		name = name.trim();
		if (name.isEmpty()) {
			source.sendFailure(Msg.red("Give the plot a name"));
			return null;
		}
		if (name.length() > 64) {
			source.sendFailure(Msg.red("Plot names are 64 characters at most"));
			return null;
		}
		return name;
	}

	private static int addPlot(CommandContext<CommandSourceStack> ctx, String explicitName) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		Selections.Selection sel = selectionOrFail(ctx, player);
		if (sel == null) return 0;

		int price = IntegerArgumentType.getInteger(ctx, "price");
		if (explicitName != null) {
			explicitName = validPlotName(ctx.getSource(), explicitName);
			if (explicitName == null) return 0;
		}

		PlotBox box = sel.box();
		if (!freeOrFail(ctx, sel.dim, box, null)) return 0;

		String name = explicitName != null ? explicitName : WalletPlots.plots().nextPlotName();
		String key = Plots.newKey(sel.dim, box);
		if (!WalletPlots.plots().insertPlot(key, sel.dim, box, price, name)) {
			ctx.getSource().sendFailure(Msg.red("Could not save the plot, check the server log"));
			return 0;
		}
		WalletPlots.reloadIndex();
		Selections.clear(player.getUUID());

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.gold("Put "))
			.append(Msg.white(name))
			.append(Msg.gold(" up for sale at "))
			.append(Msg.green(Msg.formatBalance(price)))
			.append(Msg.gray(" · " + box.sizeLabel() + ", " + box.cornersLabel() + " in " + Plots.dimIdOf(sel.dim))));
		return 1;
	}

	private static int resizePlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;
		Selections.Selection sel = selectionOrFail(ctx, player);
		if (sel == null) return 0;
		if (!sel.dim.equals(plot.dim())) {
			ctx.getSource().sendFailure(Msg.red("The selection is in another dimension"));
			return 0;
		}

		PlotBox box = sel.box();
		if (!freeOrFail(ctx, sel.dim, box, plot.key())) return 0;
		if (!WalletPlots.plots().updateBox(plot.key(), box)) {
			ctx.getSource().sendFailure(Msg.red("Could not resize the plot, check the server log"));
			return 0;
		}
		WalletPlots.reloadIndex();
		Selections.clear(player.getUUID());

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(" now covers "))
			.append(Msg.white(box.sizeLabel()))
			.append(Msg.gray(" · " + box.cornersLabel())));
		if (plot.legacyChunk() && plot.owner() != null) {
			ctx.getSource().sendSystemMessage(Msg.yellow(
				"This was a chunk plot - the owner's claim on the old chunk is untouched, drop it on the map if needed"));
		}
		return 1;
	}

	private static int setPrice(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		int price = IntegerArgumentType.getInteger(ctx, "price");
		if (!WalletPlots.plots().setPrice(plot.key(), price)) {
			ctx.getSource().sendFailure(Msg.red("Could not change the price, check the server log"));
			return 0;
		}
		WalletPlots.reloadIndex();

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(" now sells for "))
			.append(Msg.green(Msg.formatBalance(price))));
		if (plot.owner() != null) {
			ctx.getSource().sendSystemMessage(Msg.yellow("Note: it is owned by ")
				.append(Msg.aqua(WalletApi.playerName(ctx.getSource().getServer(), plot.owner())))
				.append(Msg.yellow(" - the price applies once it is back on sale")));
		}
		return 1;
	}

	private static int renamePlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		String name = validPlotName(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
		if (name == null) return 0;

		if (!WalletPlots.plots().renamePlot(plot.key(), name)) {
			ctx.getSource().sendFailure(Msg.red("Could not rename the plot, check the server log"));
			return 0;
		}
		WalletPlots.reloadIndex();

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(" renamed to "))
			.append(Msg.white(name)));
		return 1;
	}

	private static int setOwner(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer admin = playerOrFail(ctx);
		if (admin == null) return 0;

		GameProfile prof = firstProfileOrFail(ctx, "player");
		if (prof == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		String targetUuid = prof.getId().toString();
		String targetName = prof.getName();

		PlotDao.Plot plot = plotHereOrFail(ctx, admin);
		if (plot == null) return 0;
		String label = plot.label();

		if (targetUuid.equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.empty()
				.append(Msg.yellow(targetName))
				.append(Msg.red(" already owns " + label)));
			return 0;
		}

		// Handing a plot straight from one player to another would take
		// it away with no warning - reclaim it first, deliberately.
		if (plot.owner() != null) {
			ctx.getSource().sendFailure(Msg.empty()
				.append(Msg.red(label + " is owned by "))
				.append(Msg.yellow(WalletApi.playerName(srv, plot.owner())))
				.append(Msg.red(" - run "))
				.append(Msg.yellow("/wallet admin plot reclaim"))
				.append(Msg.red(" first")));
			return 0;
		}

		if (!WalletPlots.plots().takePlot(plot.key(), targetUuid)) {
			ctx.getSource().sendFailure(Msg.red("Somebody just bought " + label));
			return 0;
		}
		WalletPlots.reloadIndex();

		WalletApi.addHistory(targetUuid, "plot_buy", 0, "Admin", label);

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.gold("Gave "))
			.append(Msg.white(label))
			.append(Msg.gold(" to "))
			.append(Msg.aqua(targetName)));

		ServerPlayer targetPlayer = srv.getPlayerList().getPlayer(UUID.fromString(targetUuid));
		if (targetPlayer != null) {
			targetPlayer.sendSystemMessage(Msg.empty()
				.append(Msg.gold("An admin gave you "))
				.append(Msg.white(label)));
		}
		if (!plot.legacyChunk()) return 1;

		// Converted chunk plots still carry a claim. FTB claims go to a team,
		// which only an online player resolves to - OPAC claims by UUID and
		// handles offline owners fine.
		if (targetPlayer == null && !WalletPlots.claims().supportsOfflineClaims()) {
			ctx.getSource().sendSystemMessage(Msg.yellow(
				targetName + " is offline - the chunk claim is untouched, run this again once they join"));
			return 1;
		}

		ClaimProvider.Result claimed = WalletPlots.claims().claimChunkFor(admin, ctx.getSource(), targetUuid, targetPlayer);
		if (claimed.ok()) {
			ctx.getSource().sendSystemMessage(Msg.gray("The chunk is now claimed for " + targetName));
		} else {
			ctx.getSource().sendSystemMessage(Msg.yellow(
				"Could not claim it for them (" + claimed.msg() + ") - they can claim it on the map (M)"));
		}
		return 1;
	}

	private static int reclaimPlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		String previousOwner = plot.owner() != null
			? WalletApi.playerName(ctx.getSource().getServer(), plot.owner())
			: null;

		WalletPlots.plots().releasePlot(plot.key());
		WalletPlots.reloadIndex();

		MutableComponent msg = Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(previousOwner != null ? " taken back from " : " released"));
		if (previousOwner != null) msg.append(Msg.aqua(previousOwner));
		msg.append(Msg.gold(" - back on sale for "))
			.append(Msg.green(Msg.formatBalance(plot.price())));
		ctx.getSource().sendSystemMessage(msg);

		if (plot.legacyChunk()) {
			ClaimProvider.Result unclaimed = WalletPlots.claims().unclaimChunkAt(player, ctx.getSource());
			if (!unclaimed.ok()) {
				ctx.getSource().sendSystemMessage(Msg.yellow(
					"Could not drop the claim (" + unclaimed.msg() + ") - unclaim it on the map yourself"));
			}
		}
		return 1;
	}

	private static int removePlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		WalletPlots.plots().deletePlot(plot.key());
		WalletPlots.reloadIndex();

		MutableComponent msg = Msg.empty()
			.append(Msg.gold("Removed "))
			.append(Msg.white(plot.label()))
			.append(Msg.gray(" (" + plot.box().sizeLabel() + ")"));
		if (plot.owner() != null) {
			msg.append(Msg.gray(" - was owned by "))
				.append(Msg.aqua(WalletApi.playerName(ctx.getSource().getServer(), plot.owner())));
			if (plot.legacyChunk()) msg.append(Msg.gray(", their chunk claim is untouched"));
		}
		ctx.getSource().sendSystemMessage(msg);
		return 1;
	}

	private static int adminInfo(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;
		PlotDao.Plot plot = plotHereOrFail(ctx, player);
		if (plot == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		ctx.getSource().sendSystemMessage(Msg.gold("=== " + plot.label() + " ==="));
		ctx.getSource().sendSystemMessage(Msg.gray("Box: ").append(Msg.white(plot.box().sizeLabel()))
			.append(Msg.gray(" · " + plot.box().cornersLabel() + " in " + Plots.dimIdOf(plot.dim()))));
		ctx.getSource().sendSystemMessage(Msg.gray("Price: ").append(Msg.green(Msg.formatBalance(plot.price()))));
		MutableComponent owner = Msg.gray("Owner: ").append(plot.owner() != null
			? Msg.aqua(WalletApi.playerName(srv, plot.owner()))
			: Msg.green("none (for sale)"));
		if (plot.salePrice() != null) {
			owner.append(Msg.gray(", listed for ")).append(Msg.green(Msg.formatBalance(plot.salePrice())));
		}
		ctx.getSource().sendSystemMessage(owner);
		if (plot.owner() != null) ctx.getSource().sendSystemMessage(trustedLine(srv, plot));
		ctx.getSource().sendSystemMessage(Msg.gray("Key: " + plot.key() + (plot.legacyChunk() ? " (chunk plot)" : "")));
		return 1;
	}

	private static int listPlots(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		MinecraftServer srv = ctx.getSource().getServer();
		List<PlotDao.Plot> plots = WalletPlots.plots().getAllPlots();

		ctx.getSource().sendSystemMessage(Msg.gold("=== All Plots ==="));
		if (plots.isEmpty()) {
			ctx.getSource().sendSystemMessage(Msg.gray("No plots registered"));
			return 1;
		}

		for (PlotDao.Plot plot : plots) {
			PlotBox box = plot.box();
			int x = box.centerX();
			int z = box.centerZ();
			// Full-height plots keep the admin's own Y; boxes put them on the floor.
			String y = box.fullHeight() ? "~" : String.valueOf(box.minY() + 1);

			MutableComponent tpLink = Msg.clickable(Msg.lightPurple("[TP]"),
				"/execute in " + Plots.dimIdOf(plot.dim()) + " run tp @s " + x + " " + y + " " + z,
				Msg.gray("Click to teleport to " + x + ", " + y + ", " + z));

			MutableComponent status = plot.owner() != null
				? Msg.aqua(WalletApi.playerName(srv, plot.owner()))
				: Msg.green("FOR SALE");

			MutableComponent row = Msg.empty()
				.append(Msg.white(plot.label()))
				.append(Msg.gray(" (" + box.sizeLabel() + " at " + x + ", " + z + ") - "))
				.append(Msg.green(Msg.formatBalance(plot.price())))
				.append(Msg.gray(" - "))
				.append(status);
			if (plot.salePrice() != null) {
				row.append(Msg.gray(", listed for "))
					.append(Msg.green(Msg.formatBalance(plot.salePrice())));
			}
			ctx.getSource().sendSystemMessage(row.append(Msg.gray(" ")).append(tpLink));
		}

		ctx.getSource().sendSystemMessage(Msg.gray("Total: " + plots.size() + " plots"));
		return 1;
	}
}
