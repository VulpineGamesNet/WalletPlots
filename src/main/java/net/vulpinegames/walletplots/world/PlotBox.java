package net.vulpinegames.walletplots.world;

import net.minecraft.core.BlockPos;

/**
 * An inclusive block box: a plot covers every block from min to max on each
 * axis. A box whose Y range is {@link #FULL_MIN_Y}..{@link #FULL_MAX_Y} is
 * "full height" - it covers the whole column in any dimension, whatever that
 * dimension's build limits are. Converted chunk plots are full height.
 */
public record PlotBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
	/** Beyond any dimension's build limits (vanilla caps them at -2032..2031). */
	public static final int FULL_MIN_Y = -2048;
	public static final int FULL_MAX_Y = 2047;

	public PlotBox {
		if (minX > maxX || minY > maxY || minZ > maxZ) {
			throw new IllegalArgumentException("min corner past max corner");
		}
	}

	/** The box spanned by two corners, in any order. */
	public static PlotBox of(BlockPos a, BlockPos b) {
		return new PlotBox(
			Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
			Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
	}

	/** The full-height column of one chunk - what a script-era plot covered. */
	public static PlotBox ofChunk(int cx, int cz) {
		return new PlotBox(cx * 16, FULL_MIN_Y, cz * 16, cx * 16 + 15, FULL_MAX_Y, cz * 16 + 15);
	}

	public boolean contains(int x, int y, int z) {
		return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
	}

	public boolean contains(BlockPos pos) {
		return contains(pos.getX(), pos.getY(), pos.getZ());
	}

	public boolean intersects(PlotBox o) {
		return minX <= o.maxX && maxX >= o.minX
			&& minY <= o.maxY && maxY >= o.minY
			&& minZ <= o.maxZ && maxZ >= o.minZ;
	}

	public boolean fullHeight() {
		return minY <= FULL_MIN_Y && maxY >= FULL_MAX_Y;
	}

	public int sizeX() {
		return maxX - minX + 1;
	}

	public int sizeY() {
		return maxY - minY + 1;
	}

	public int sizeZ() {
		return maxZ - minZ + 1;
	}

	/** Blocks inside; long because an uncapped box can pass 2^31. */
	public long volume() {
		return (long) sizeX() * sizeY() * sizeZ();
	}

	public int centerX() {
		return Math.floorDiv(minX + maxX, 2);
	}

	public int centerZ() {
		return Math.floorDiv(minZ + maxZ, 2);
	}

	/** Grow by n blocks towards one side; the box never turns inside out. */
	public PlotBox expand(Side side, int n) {
		return switch (side) {
			case UP -> new PlotBox(minX, minY, minZ, maxX, clampY(maxY + n), maxZ);
			case DOWN -> new PlotBox(minX, clampY(minY - n), minZ, maxX, maxY, maxZ);
			case NORTH -> new PlotBox(minX, minY, minZ - n, maxX, maxY, maxZ);
			case SOUTH -> new PlotBox(minX, minY, minZ, maxX, maxY, maxZ + n);
			case WEST -> new PlotBox(minX - n, minY, minZ, maxX, maxY, maxZ);
			case EAST -> new PlotBox(minX, minY, minZ, maxX + n, maxY, maxZ);
		};
	}

	public PlotBox withFullHeight() {
		return new PlotBox(minX, FULL_MIN_Y, minZ, maxX, FULL_MAX_Y, maxZ);
	}

	private static int clampY(int y) {
		return Math.max(FULL_MIN_Y, Math.min(FULL_MAX_Y, y));
	}

	/** "12×20×8" or "16×16, full height". */
	public String sizeLabel() {
		return fullHeight()
			? sizeX() + "×" + sizeZ() + ", full height"
			: sizeX() + "×" + sizeY() + "×" + sizeZ();
	}

	/** "(10, 64, -3) to (21, 83, 4)"; full-height boxes leave Y out. */
	public String cornersLabel() {
		return fullHeight()
			? "(" + minX + ", " + minZ + ") to (" + maxX + ", " + maxZ + ")"
			: "(" + minX + ", " + minY + ", " + minZ + ") to (" + maxX + ", " + maxY + ", " + maxZ + ")";
	}

	public enum Side {
		UP, DOWN, NORTH, SOUTH, WEST, EAST;

		public static Side parse(String s) {
			for (Side side : values()) {
				if (side.name().equalsIgnoreCase(s)) return side;
			}
			return null;
		}
	}
}
