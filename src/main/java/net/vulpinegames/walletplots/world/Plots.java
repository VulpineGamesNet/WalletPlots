package net.vulpinegames.walletplots.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.db.PlotDao;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dimension strings and "which plot is this" lookups.
 * <p>
 * The dimension is always the raw id ({@code minecraft:overworld}): script-era
 * rows are keyed {@code <raw dimension id>_<chunkX>_<chunkZ>} and both the
 * ATM10 and the DeceasedCraft scripts stored the raw ID, so every version must
 * too. {@code ResourceKey.toString()} gives
 * {@code ResourceKey[minecraft:dimension / minecraft:overworld]}, which matches
 * no stored row.
 */
public final class Plots {
	private Plots() {}

	private static final Pattern DIM_ID = Pattern.compile("([a-z0-9_.-]+:[a-z0-9_./-]+)\\s*\\]?$");

	public static String dimString(Level level) {
		return level.dimension().location().toString();
	}

	/** "ResourceKey[minecraft:dimension / minecraft:overworld]" -> "minecraft:overworld". */
	public static String dimIdOf(String dimString) {
		Matcher m = DIM_ID.matcher(dimString);
		return m.find() ? m.group(1) : "minecraft:overworld";
	}

	/** Key of a plot made from a selection: unique, since plots never overlap. */
	public static String newKey(String dim, PlotBox box) {
		return dim + "@" + box.minX() + "," + box.minY() + "," + box.minZ();
	}

	/**
	 * The plot the player is in: the block at their feet, or failing that the
	 * block they stand on - a plot whose box is just the floor still counts.
	 */
	public static PlotDao.Plot plotAt(Player player) {
		String dim = dimString(player.level());
		BlockPos feet = player.blockPosition();
		PlotIndex index = WalletPlots.index();
		PlotDao.Plot plot = index.at(dim, feet);
		return plot != null ? plot : index.at(dim, feet.below());
	}
}
