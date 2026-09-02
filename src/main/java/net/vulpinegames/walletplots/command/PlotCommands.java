package net.vulpinegames.walletplots.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.chat.Msg;
import net.vulpinegames.walletplots.claim.ClaimProvider;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.world.Plots;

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

	/** Lazy-bootstrap gate: every handler goes through this first. */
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

	private static LiteralArgumentBuilder<CommandSourceStack> adminPlotTree() {
		return
			Commands.literal("plot")
				.then(Commands.literal("add")
					.then(Commands.argument("price", IntegerArgumentType.integer(0))
						.executes(ctx -> addPlot(ctx, null))
						.then(Commands.argument("name", StringArgumentType.greedyString())
							.executes(ctx -> addPlot(ctx, StringArgumentType.getString(ctx, "name"))))))
				.then(Commands.literal("rename")
					.then(Commands.argument("name", StringArgumentType.greedyString())
						.executes(PlotCommands::renamePlot)))
				.then(Commands.literal("claim_as")
					.then(Commands.argument("player", GameProfileArgument.gameProfile())
						.executes(PlotCommands::claimAs)))
				.then(Commands.literal("reclaim").executes(PlotCommands::reclaimPlot))
				.then(Commands.literal("remove").executes(PlotCommands::removePlot))
				.then(Commands.literal("list").executes(PlotCommands::listPlots));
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
			.then(Commands.literal("help").executes(PlotCommands::help));
	}

	private static int help(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack src = ctx.getSource();
		src.sendSystemMessage(Msg.gold("=== Plot Commands ==="));
		src.sendSystemMessage(Msg.yellow("/wallet plot").append(Msg.gray(" - Price/owner of the plot you stand in")));
		src.sendSystemMessage(Msg.yellow("/wallet plot buy").append(Msg.gray(" - Buy that plot, claimed for you")));
		src.sendSystemMessage(Msg.yellow("/wallet plot sell <price>").append(Msg.gray(" - List your plot for other players")));
		src.sendSystemMessage(Msg.yellow("/wallet plot unsell").append(Msg.gray(" - Take your plot off the market")));
		src.sendSystemMessage(Msg.yellow("/wallet plot list").append(Msg.gray(" - Plots for sale")));
		if (src.hasPermission(2)) {
			src.sendSystemMessage(Msg.red("/wallet admin plot ...").append(Msg.gray(" - add/rename/claim_as/reclaim/remove/list")));
		}
		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());

		if (plot == null) {
			player.sendSystemMessage(Msg.red("You are not standing on a plot"));
			player.sendSystemMessage(Msg.gray("See ").append(Msg.yellow("/wallet plot list")).append(Msg.gray(" for plots you can buy")));
			return 1;
		}

		String label = plot.label();
		String myUuid = player.getStringUUID();

		if (plot.owner() != null && plot.salePrice() == null) {
			String ownerName = plot.owner().equals(myUuid) ? "you" : WalletApi.playerName(srv, plot.owner());
			player.sendSystemMessage(Msg.empty()
				.append(Msg.gold(label + " is owned by "))
				.append(Msg.aqua(ownerName)));
			if (plot.owner().equals(myUuid)) {
				player.sendSystemMessage(Msg.gray("Sell it with ").append(Msg.yellow("/wallet plot sell <price>")));
			}
			return 1;
		}

		if (plot.owner() != null && plot.owner().equals(myUuid)) {
			player.sendSystemMessage(Msg.empty()
				.append(Msg.gold(label + " is yours, listed for "))
				.append(Msg.green(Msg.formatBalance(plot.salePrice()))));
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
		player.sendSystemMessage(msg);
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
		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());

		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
			return 0;
		}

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

		// Refuse before taking money if a team that is not part of this sale
		// holds the chunk. Only the server team (an admin holding the plot) or
		// the seller's own team gets released.
		ClaimProvider.ClaimState claimState = WalletPlots.claims().chunkClaimState(player, seller);
		if (claimState.claimed() && !claimState.mine() && !claimState.server() && !claimState.otherMember()) {
			ctx.getSource().sendFailure(Msg.empty()
				.append(Msg.red(label + " is claimed by "))
				.append(Msg.yellow(claimState.teamName()))
				.append(Msg.red(" - tell an admin")));
			return 0;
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
			? WalletPlots.plots().transferPlot(pos.key(), seller, pUuid, price)
			: WalletPlots.plots().takePlot(pos.key(), pUuid);
		if (!taken) {
			ctx.getSource().sendFailure(Msg.red("Somebody just bought " + label));
			return 0;
		}

		if (!WalletApi.removeBalance(pUuid, price)) {
			if (seller != null) {
				WalletPlots.plots().restoreListing(pos.key(), seller, price);
			} else {
				WalletPlots.plots().releasePlot(pos.key());
			}
			ctx.getSource().sendFailure(Msg.red("Could not take the money from your wallet, purchase cancelled"));
			return 0;
		}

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

		ClaimProvider.Result claimed = WalletPlots.claims().claimChunkFor(player, ctx.getSource(), pUuid, player);
		if (claimed.ok()) {
			player.sendSystemMessage(Msg.gray("The plot is now claimed for you"));
		} else {
			player.sendSystemMessage(Msg.yellow(
				"Could not claim it for you (" + claimed.msg() + ") - open the map (M) and claim this plot yourself"));
		}
		return 1;
	}

	private static int sell(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		int price = IntegerArgumentType.getInteger(ctx, "price");

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}

		if (!WalletPlots.plots().setPlotSalePrice(pos.key(), player.getStringUUID(), price)) {
			ctx.getSource().sendFailure(Msg.red("Could not list the plot, try again"));
			return 0;
		}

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

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null || !player.getStringUUID().equals(plot.owner())) {
			ctx.getSource().sendFailure(Msg.red("You do not own the plot you are standing on"));
			return 0;
		}

		if (plot.salePrice() == null) {
			ctx.getSource().sendFailure(Msg.red(plot.label() + " is not listed for sale"));
			return 0;
		}

		WalletPlots.plots().setPlotSalePrice(pos.key(), player.getStringUUID(), null);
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

		int price = IntegerArgumentType.getInteger(ctx, "price");
		if (explicitName != null) {
			explicitName = validPlotName(ctx.getSource(), explicitName);
			if (explicitName == null) return 0;
		}

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot existing = WalletPlots.plots().getPlot(pos.key());
		String name = explicitName != null ? explicitName
			: (existing != null && existing.name() != null ? existing.name() : WalletPlots.plots().nextPlotName());

		if (!WalletPlots.plots().savePlot(pos.key(), pos.dim(), pos.cx(), pos.cz(), price, name)) {
			ctx.getSource().sendFailure(Msg.red("Could not save the plot, check the server log"));
			return 0;
		}

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.gold(existing != null ? "Updated " : "Put "))
			.append(Msg.white(name))
			.append(Msg.gold(existing != null ? " to " : " up for sale at "))
			.append(Msg.green(Msg.formatBalance(price)))
			.append(Msg.gray(" (chunk " + pos.cx() + ", " + pos.cz() + " in " + Plots.dimIdOf(pos.dim()) + ")")));

		if (existing != null && existing.owner() != null) {
			ctx.getSource().sendSystemMessage(Msg.yellow("Note: this plot is already owned by ")
				.append(Msg.aqua(WalletApi.playerName(ctx.getSource().getServer(), existing.owner()))));
		}
		return 1;
	}

	private static int renamePlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
			return 0;
		}

		String name = validPlotName(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
		if (name == null) return 0;

		// Same write as "plot add" - the price and the owner stay put.
		if (!WalletPlots.plots().savePlot(pos.key(), pos.dim(), pos.cx(), pos.cz(), plot.price(), name)) {
			ctx.getSource().sendFailure(Msg.red("Could not rename the plot, check the server log"));
			return 0;
		}

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(" renamed to "))
			.append(Msg.white(name)));
		return 1;
	}

	private static int claimAs(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer admin = playerOrFail(ctx);
		if (admin == null) return 0;

		GameProfile prof = firstProfileOrFail(ctx, "player");
		if (prof == null) return 0;

		MinecraftServer srv = ctx.getSource().getServer();
		String targetUuid = prof.getId().toString();
		String targetName = prof.getName();

		Plots.PlotPos pos = Plots.playerPlot(admin);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
			return 0;
		}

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

		if (!WalletPlots.plots().takePlot(pos.key(), targetUuid)) {
			ctx.getSource().sendFailure(Msg.red("Somebody just bought " + label));
			return 0;
		}

		WalletApi.addHistory(targetUuid, "plot_buy", 0, "Admin", label);

		ctx.getSource().sendSystemMessage(Msg.empty()
			.append(Msg.gold("Gave "))
			.append(Msg.white(label))
			.append(Msg.gold(" to "))
			.append(Msg.aqua(targetName))
			.append(Msg.gray(" (chunk " + pos.cx() + ", " + pos.cz() + ")")));

		// FTB claims go to a team, which only an online player resolves to -
		// OPAC claims by UUID and handles offline owners fine.
		ServerPlayer targetPlayer = srv.getPlayerList().getPlayer(UUID.fromString(targetUuid));
		if (targetPlayer == null && !WalletPlots.claims().supportsOfflineClaims()) {
			ctx.getSource().sendSystemMessage(Msg.yellow(
				targetName + " is offline - the claim is untouched, run this again once they join"));
			return 1;
		}

		ClaimProvider.Result claimed = WalletPlots.claims().claimChunkFor(admin, ctx.getSource(), targetUuid, targetPlayer);
		if (claimed.ok()) {
			ctx.getSource().sendSystemMessage(Msg.gray("The plot is now claimed for " + targetName));
			if (targetPlayer != null) {
				targetPlayer.sendSystemMessage(Msg.empty()
					.append(Msg.gold("An admin gave you "))
					.append(Msg.white(label)));
			}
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

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
			return 0;
		}

		String previousOwner = plot.owner() != null
			? WalletApi.playerName(ctx.getSource().getServer(), plot.owner())
			: null;

		WalletPlots.plots().releasePlot(pos.key());
		ClaimProvider.Result unclaimed = WalletPlots.claims().unclaimChunkAt(player, ctx.getSource());

		MutableComponent msg = Msg.empty()
			.append(Msg.white(plot.label()))
			.append(Msg.gold(previousOwner != null ? " taken back from " : " released"));
		if (previousOwner != null) msg.append(Msg.aqua(previousOwner));
		msg.append(Msg.gold(" - back on sale for "))
			.append(Msg.green(Msg.formatBalance(plot.price())));
		ctx.getSource().sendSystemMessage(msg);

		if (!unclaimed.ok()) {
			ctx.getSource().sendSystemMessage(Msg.yellow(
				"Could not drop the claim (" + unclaimed.msg() + ") - unclaim it on the map yourself"));
		}
		return 1;
	}

	private static int removePlot(CommandContext<CommandSourceStack> ctx) {
		if (!ready(ctx)) return 0;
		ServerPlayer player = playerOrFail(ctx);
		if (player == null) return 0;

		Plots.PlotPos pos = Plots.playerPlot(player);
		PlotDao.Plot plot = WalletPlots.plots().getPlot(pos.key());
		if (plot == null) {
			ctx.getSource().sendFailure(Msg.red("You are not standing on a plot"));
			return 0;
		}

		WalletPlots.plots().deletePlot(pos.key());

		MutableComponent msg = Msg.empty()
			.append(Msg.gold("Removed "))
			.append(Msg.white(plot.label()))
			.append(Msg.gray(" (chunk " + pos.cx() + ", " + pos.cz() + ")"));
		if (plot.owner() != null) {
			msg.append(Msg.gray(" (was owned by "))
				.append(Msg.aqua(WalletApi.playerName(ctx.getSource().getServer(), plot.owner())))
				.append(Msg.gray(", their claim is untouched)"));
		}
		ctx.getSource().sendSystemMessage(msg);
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
			int x = plot.cx() * 16 + 8;
			int z = plot.cz() * 16 + 8;

			MutableComponent tpLink = Msg.clickable(Msg.lightPurple("[TP]"),
				"/execute in " + Plots.dimIdOf(plot.dim()) + " run tp @s " + x + " ~ " + z,
				Msg.gray("Click to teleport to " + x + ", " + z));

			MutableComponent status = plot.owner() != null
				? Msg.aqua(WalletApi.playerName(srv, plot.owner()))
				: Msg.green("FOR SALE");

			MutableComponent row = Msg.empty()
				.append(Msg.white(plot.label()))
				.append(Msg.gray(" (" + plot.cx() + ", " + plot.cz() + ") - "))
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
