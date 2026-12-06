package net.vulpinegames.walletplots.world;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plot keys are a compat contract with the rows the KubeJS scripts wrote:
 * {@code <raw dimension id>_<chunkX>_<chunkZ>}, e.g. {@code minecraft:overworld_-3_-2}.
 * Both the ATM10 and the DeceasedCraft scripts stored the raw ID, so every
 * version must too. {@code ResourceKey.toString()} gives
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

	/** The chunk the player stands in, with the plot_key the scripts used. */
	public record PlotPos(String dim, int cx, int cz, String key) {}

	public static PlotPos playerPlot(Player player) {
		String dim = dimString(player.level());
		int cx = (int) Math.floor(player.getX() / 16);
		int cz = (int) Math.floor(player.getZ() / 16);
		return new PlotPos(dim, cx, cz, dim + "_" + cx + "_" + cz);
	}
}
