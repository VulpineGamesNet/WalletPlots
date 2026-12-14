package net.vulpinegames.walletplots.select;

import net.minecraft.core.BlockPos;
import net.vulpinegames.walletplots.world.PlotBox;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player tool state that only lives while they are online: the wand
 * selection, which border views they turned on, and admin bypass. Nothing
 * here is saved - bypass in particular ends when the admin logs out.
 */
public final class Selections {
	private Selections() {}

	/** Two corners in one dimension; either may still be unset. */
	public static final class Selection {
		public String dim;
		public BlockPos pos1;
		public BlockPos pos2;

		public boolean complete() {
			return pos1 != null && pos2 != null;
		}

		/** The box spanned by the corners, or null until both are set. */
		public PlotBox box() {
			return complete() ? PlotBox.of(pos1, pos2) : null;
		}
	}

	public enum Border {
		/** An owner looking at the plots they own. */
		OWN,
		/** An admin looking at every plot, coloured by state. */
		ALL
	}

	private static final Map<UUID, Selection> SELECTIONS = new ConcurrentHashMap<>();
	private static final Map<UUID, Border> BORDERS = new ConcurrentHashMap<>();
	private static final Set<UUID> BYPASS = ConcurrentHashMap.newKeySet();

	public static Selection get(UUID player) {
		return SELECTIONS.get(player);
	}

	/**
	 * Set one corner. A corner in another dimension starts a new selection,
	 * since a box cannot span two dimensions.
	 */
	public static Selection setCorner(UUID player, String dim, BlockPos pos, boolean first) {
		Selection sel = SELECTIONS.computeIfAbsent(player, k -> new Selection());
		if (sel.dim != null && !sel.dim.equals(dim)) {
			sel.pos1 = null;
			sel.pos2 = null;
		}
		sel.dim = dim;
		if (first) sel.pos1 = pos.immutable();
		else sel.pos2 = pos.immutable();
		return sel;
	}

	/** Replace the selection with a whole box, e.g. an existing plot. */
	public static Selection setBox(UUID player, String dim, PlotBox box) {
		Selection sel = SELECTIONS.computeIfAbsent(player, k -> new Selection());
		sel.dim = dim;
		sel.pos1 = new BlockPos(box.minX(), box.minY(), box.minZ());
		sel.pos2 = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
		return sel;
	}

	public static void clear(UUID player) {
		SELECTIONS.remove(player);
	}

	public static Border border(UUID player) {
		return BORDERS.get(player);
	}

	public static void setBorder(UUID player, Border border) {
		if (border == null) BORDERS.remove(player);
		else BORDERS.put(player, border);
	}

	/** An admin building in plots that are not theirs; checked with their op level too. */
	public static boolean bypass(UUID player) {
		return BYPASS.contains(player);
	}

	public static void setBypass(UUID player, boolean on) {
		if (on) BYPASS.add(player);
		else BYPASS.remove(player);
	}

	public static void forget(UUID player) {
		SELECTIONS.remove(player);
		BORDERS.remove(player);
		BYPASS.remove(player);
	}

	public static void clearAll() {
		SELECTIONS.clear();
		BORDERS.clear();
		BYPASS.clear();
	}
}
