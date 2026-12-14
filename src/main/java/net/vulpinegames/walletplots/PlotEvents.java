package net.vulpinegames.walletplots;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.walletplots.chat.Msg;
import net.vulpinegames.walletplots.protect.PlotGuard;
import net.vulpinegames.walletplots.render.BorderRenderer;
import net.vulpinegames.walletplots.select.Selections;
import net.vulpinegames.walletplots.select.Wand;
import net.vulpinegames.walletplots.world.PlotBox;
import net.vulpinegames.walletplots.world.Plots;

/**
 * Loader-neutral event handlers; the platform subscribers only translate
 * their loader's events into these calls. "True" means: cancel the event.
 */
public final class PlotEvents {
	private PlotEvents() {}

	/** Wand left-click: corner 1. Cancelled so the block is not mined. */
	public static boolean onLeftClickBlock(ServerPlayer player, BlockPos pos) {
		if (!player.hasPermissions(2) || !Wand.is(player.getMainHandItem())) return false;
		setCorner(player, pos, true);
		return true;
	}

	/** Wand right-click: corner 2. Cancelled so the block is not used. */
	public static boolean onRightClickBlock(ServerPlayer player, BlockPos pos) {
		if (!player.hasPermissions(2) || !Wand.is(player.getMainHandItem())) return false;
		setCorner(player, pos, false);
		return true;
	}

	private static void setCorner(ServerPlayer player, BlockPos pos, boolean first) {
		Selections.Selection sel = Selections.setCorner(player.getUUID(), Plots.dimString(player.level()), pos, first);
		var msg = Msg.gold("Corner " + (first ? 1 : 2) + " set to ")
			.append(Msg.white("(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")"));
		PlotBox box = sel.box();
		if (box != null) {
			msg.append(Msg.gray(" · selection " + box.sizeLabel() + ", " + String.format("%,d", box.volume()) + " blocks"));
		}
		player.sendSystemMessage(msg);
		// The client predicted its own outcome for the click (a mod may "consume" the blaze rod
		// client-side) and cancelling server-side never corrects it: resend the inventory.
		player.containerMenu.sendAllDataToRemote();
	}

	private static int bootstrapTicks;

	public static void onServerTick(MinecraftServer server) {
		// Protection needs the index loaded, and Wallet may come up after us: keep trying every
		// second for the first minute (plots are unprotected until then), then every 5 seconds.
		if (!WalletPlots.isReady()) {
			bootstrapTicks++;
			if (bootstrapTicks % (bootstrapTicks <= 1200 ? 20 : 100) == 0) WalletPlots.ensureReady();
		} else {
			bootstrapTicks = 0;
		}
		BorderRenderer.onServerTick(server);
	}

	public static void onPlayerLogout(ServerPlayer player) {
		Selections.forget(player.getUUID());
		PlotGuard.forget(player.getUUID());
	}
}
