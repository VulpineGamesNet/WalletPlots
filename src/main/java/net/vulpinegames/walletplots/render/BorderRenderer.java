package net.vulpinegames.walletplots.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.chat.Msg;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.select.Selections;
import net.vulpinegames.walletplots.select.Wand;
import net.vulpinegames.walletplots.world.PlotBox;
import net.vulpinegames.walletplots.world.PlotIndex;
import net.vulpinegames.walletplots.world.Plots;
import org.joml.Vector3f;

import java.util.List;

/**
 * Draws plot outlines with dust particles sent to one player at a time, so
 * nobody else sees them and clients need no mod. Runs every
 * {@link #PERIOD} ticks; dust lives about that long, so lines look steady.
 * Only edge stretches within {@link #RADIUS} blocks are drawn and each player
 * gets at most {@link #BUDGET} particles a refresh, however large the plots.
 */
public final class BorderRenderer {
	private BorderRenderer() {}

	public static final int PERIOD = 10;
	private static final double RADIUS = 48;
	private static final int BUDGET = 1200;

	private static final DustParticleOptions FREE = dust(0.25f, 0.95f, 0.25f, 1.0f);
	private static final DustParticleOptions FOR_SALE = dust(1.0f, 0.85f, 0.1f, 1.0f);
	private static final DustParticleOptions OWNED = dust(0.3f, 0.5f, 1.0f, 1.0f);
	private static final DustParticleOptions YOURS = dust(0.2f, 1.0f, 1.0f, 1.0f);
	private static final DustParticleOptions SELECTION = dust(1.0f, 1.0f, 1.0f, 1.3f);
	private static final DustParticleOptions SELECTION_BAD = dust(1.0f, 0.15f, 0.15f, 1.3f);
	private static final DustParticleOptions CORNER_1 = dust(1.0f, 0.5f, 0.0f, 2.0f);
	private static final DustParticleOptions CORNER_2 = dust(0.7f, 0.3f, 1.0f, 2.0f);

	private static int tick;

	private static DustParticleOptions dust(float r, float g, float b, float scale) {
		return new DustParticleOptions(new Vector3f(r, g, b), scale);
	}

	public static void onServerTick(MinecraftServer server) {
		if (++tick < PERIOD) return;
		tick = 0;
		PlotIndex index = WalletPlots.index();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			try {
				render(player, index);
			} catch (RuntimeException e) {
				// Drawing is cosmetic - never let it take the tick down.
				WalletPlots.LOGGER.warn("[WalletPlots] border render failed for {}: {}", player.getName().getString(), e.toString());
			}
		}
	}

	public static boolean holdsWand(ServerPlayer player) {
		return Wand.is(player.getMainHandItem()) || Wand.is(player.getOffhandItem());
	}

	private static void render(ServerPlayer player, PlotIndex index) {
		boolean admin = player.hasPermissions(2);
		boolean wand = admin && holdsWand(player);
		Selections.Border border = Selections.border(player.getUUID());
		if (border == Selections.Border.ALL && !admin) border = null;
		if (!wand && border == null) return;

		ServerLevel level = player.serverLevel();
		String dim = Plots.dimString(level);
		String me = player.getStringUUID();
		Budget budget = new Budget();

		Selections.Selection sel = wand ? Selections.get(player.getUUID()) : null;
		if (sel != null && !dim.equals(sel.dim)) sel = null;
		PlotBox selBox = sel != null ? sel.box() : null;
		List<PlotDao.Plot> overlaps = selBox != null ? index.overlapping(dim, selBox, null) : List.of();

		// The selection first, so it always fits the budget.
		if (selBox != null) {
			drawBox(player, level, selBox, overlaps.isEmpty() ? SELECTION : SELECTION_BAD, budget);
		}
		if (sel != null && sel.pos1 != null) marker(player, sel.pos1, CORNER_1, budget);
		if (sel != null && sel.pos2 != null) marker(player, sel.pos2, CORNER_2, budget);

		boolean showAll = wand || border == Selections.Border.ALL;
		for (PlotDao.Plot plot : index.inDim(dim)) {
			boolean mine = me.equals(plot.owner());
			if (!showAll && !mine) continue;
			if (distanceTo(player, plot.box()) > RADIUS) continue;
			drawBox(player, level, plot.box(), colourOf(plot, mine), budget);
		}

		if (wand) player.displayClientMessage(wandStatus(sel, selBox, overlaps), true);
	}

	private static DustParticleOptions colourOf(PlotDao.Plot plot, boolean mine) {
		if (mine) return YOURS;
		if (plot.owner() == null) return FREE;
		return plot.salePrice() != null ? FOR_SALE : OWNED;
	}

	private static MutableComponent wandStatus(Selections.Selection sel, PlotBox box, List<PlotDao.Plot> overlaps) {
		if (sel == null || (sel.pos1 == null && sel.pos2 == null)) {
			return Msg.gray("Left-click a block: corner 1 · Right-click a block: corner 2");
		}
		if (box == null) {
			return sel.pos1 != null
				? Msg.gold("Corner 1 set").append(Msg.gray(" · right-click a block for corner 2"))
				: Msg.gold("Corner 2 set").append(Msg.gray(" · left-click a block for corner 1"));
		}
		MutableComponent msg = Msg.white("Selection " + box.sizeLabel())
			.append(Msg.gray(" · " + String.format("%,d", box.volume()) + " blocks"));
		if (!overlaps.isEmpty()) {
			msg.append(Msg.red(" · overlaps " + overlaps.get(0).label()
				+ (overlaps.size() > 1 ? " and " + (overlaps.size() - 1) + " more" : "")));
		}
		return msg;
	}

	/** Straight-line distance from the player's eyes to the nearest point of the box. */
	private static double distanceTo(ServerPlayer player, PlotBox b) {
		double x = player.getX(), y = player.getEyeY(), z = player.getZ();
		double dx = Math.max(Math.max(b.minX() - x, 0), x - (b.maxX() + 1));
		double dy = Math.max(Math.max(b.minY() - y, 0), y - (b.maxY() + 1));
		double dz = Math.max(Math.max(b.minZ() - z, 0), z - (b.maxZ() + 1));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static final class Budget {
		int left = BUDGET;
	}

	private static void marker(ServerPlayer player, BlockPos pos, DustParticleOptions dust, Budget budget) {
		if (budget.left <= 0) return;
		// A small burst in the middle of the block, a corner is easy to lose.
		budget.left--;
		player.serverLevel().sendParticles(player, dust, true,
			pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.15, 0.15, 0.15, 0);
	}

	/**
	 * The 12 edges of the box's outer faces; full-height boxes are cut to the
	 * dimension's build limits so their verticals do not run off into the void.
	 */
	private static void drawBox(ServerPlayer player, ServerLevel level, PlotBox b, DustParticleOptions dust, Budget budget) {
		double x0 = b.minX(), x1 = b.maxX() + 1;
		double z0 = b.minZ(), z1 = b.maxZ() + 1;
		double y0 = Math.max(b.minY(), level.getMinBuildHeight());
		double y1 = Math.min(b.maxY() + 1, level.getMaxBuildHeight());
		if (y0 >= y1) return;

		double px = player.getX(), py = player.getEyeY(), pz = player.getZ();
		double[] ys = {y0, y1};
		double[] zs = {z0, z1};
		double[] xs = {x0, x1};
		for (double y : ys) for (double z : zs) edge(player, dust, budget, 0, x0, x1, px, y, z, py, pz);
		for (double y : ys) for (double x : xs) edge(player, dust, budget, 2, z0, z1, pz, x, y, px, py);
		for (double x : xs) for (double z : zs) edge(player, dust, budget, 1, y0, y1, py, x, z, px, pz);
	}

	/**
	 * One axis-aligned edge from lo to hi along `axis` (0=x, 1=y, 2=z), at the
	 * fixed coordinates a/b on the other two axes. Only the stretch within
	 * RADIUS of the player is drawn.
	 */
	private static void edge(ServerPlayer player, DustParticleOptions dust, Budget budget,
	                         int axis, double lo, double hi, double p, double a, double b, double pa, double pb) {
		if (budget.left <= 0) return;
		double perp2 = (a - pa) * (a - pa) + (b - pb) * (b - pb);
		if (perp2 > RADIUS * RADIUS) return;
		double reach = Math.sqrt(RADIUS * RADIUS - perp2);
		double from = Math.max(lo, p - reach);
		double to = Math.min(hi, p + reach);
		if (from > to) return;
		// Spacing from the whole edge and points on a fixed grid, so the dots
		// stay put as the player walks along.
		double step = (hi - lo) <= 24 ? 0.5 : 1.0;
		double t = lo + Math.ceil((from - lo) / step) * step;
		for (; t <= to && budget.left > 0; t += step) {
			budget.left--;
			double x, y, z;
			switch (axis) {
				case 0 -> { x = t; y = a; z = b; }
				case 1 -> { x = a; y = t; z = b; }
				default -> { x = a; y = b; z = t; }
			}
			player.serverLevel().sendParticles(player, dust, true, x, y, z, 1, 0, 0, 0, 0);
		}
	}
}
