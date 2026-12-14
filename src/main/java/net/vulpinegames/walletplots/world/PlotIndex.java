package net.vulpinegames.walletplots.world;

import net.minecraft.core.BlockPos;
import net.vulpinegames.walletplots.db.PlotDao;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable snapshot of every plot, built from the database and swapped in
 * whole after each change. Lookups run on every protected action, so they
 * must never touch the database: plots are bucketed by the chunk columns they
 * cover, and the rare huge plot (more than {@link #MAX_BUCKETED_CHUNKS}
 * chunks) sits in a short per-dimension list that every lookup also scans.
 */
public final class PlotIndex {
	public static final PlotIndex EMPTY = new PlotIndex(List.of(), Map.of());

	private static final int MAX_BUCKETED_CHUNKS = 4096;

	private final List<PlotDao.Plot> all;
	private final Map<String, Set<String>> trust;
	private final Map<String, Dim> byDim = new HashMap<>();

	private static final class Dim {
		final Map<Long, List<PlotDao.Plot>> byChunk = new HashMap<>();
		final List<PlotDao.Plot> huge = new ArrayList<>();
		final List<PlotDao.Plot> all = new ArrayList<>();
	}

	public PlotIndex(List<PlotDao.Plot> plots, Map<String, Set<String>> trust) {
		this.all = List.copyOf(plots);
		this.trust = Map.copyOf(trust);
		for (PlotDao.Plot plot : plots) {
			Dim dim = byDim.computeIfAbsent(plot.dim(), d -> new Dim());
			dim.all.add(plot);
			PlotBox b = plot.box();
			int cx0 = b.minX() >> 4, cx1 = b.maxX() >> 4, cz0 = b.minZ() >> 4, cz1 = b.maxZ() >> 4;
			long chunks = (long) (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
			if (chunks > MAX_BUCKETED_CHUNKS) {
				dim.huge.add(plot);
				continue;
			}
			for (int cx = cx0; cx <= cx1; cx++) {
				for (int cz = cz0; cz <= cz1; cz++) {
					dim.byChunk.computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>(2)).add(plot);
				}
			}
		}
	}

	private static long chunkKey(int cx, int cz) {
		return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
	}

	public List<PlotDao.Plot> all() {
		return all;
	}

	public List<PlotDao.Plot> inDim(String dim) {
		Dim d = byDim.get(dim);
		return d != null ? d.all : List.of();
	}

	/** The plot covering this block, or null. Plots never overlap, so at most one. */
	public PlotDao.Plot at(String dim, int x, int y, int z) {
		Dim d = byDim.get(dim);
		if (d == null) return null;
		List<PlotDao.Plot> bucket = d.byChunk.get(chunkKey(x >> 4, z >> 4));
		if (bucket != null) {
			for (PlotDao.Plot p : bucket) {
				if (p.box().contains(x, y, z)) return p;
			}
		}
		for (PlotDao.Plot p : d.huge) {
			if (p.box().contains(x, y, z)) return p;
		}
		return null;
	}

	/** Whether any plot meets the box - for fire and lava, which act a few blocks out. */
	public boolean anyIn(String dim, PlotBox box) {
		Dim d = byDim.get(dim);
		if (d == null) return false;
		for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
			for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
				List<PlotDao.Plot> bucket = d.byChunk.get(chunkKey(cx, cz));
				if (bucket == null) continue;
				for (PlotDao.Plot p : bucket) {
					if (p.box().intersects(box)) return true;
				}
			}
		}
		for (PlotDao.Plot p : d.huge) {
			if (p.box().intersects(box)) return true;
		}
		return false;
	}

	public boolean hasDim(String dim) {
		return byDim.containsKey(dim);
	}

	public PlotDao.Plot at(String dim, BlockPos pos) {
		return at(dim, pos.getX(), pos.getY(), pos.getZ());
	}

	/** Whether the plot's owner trusts this player to build. */
	public boolean trusted(String plotKey, String uuid) {
		Set<String> set = trust.get(plotKey);
		return set != null && set.contains(uuid);
	}

	public Set<String> trustedOf(String plotKey) {
		Set<String> set = trust.get(plotKey);
		return set != null ? set : Set.of();
	}

	public PlotDao.Plot byKey(String key) {
		for (PlotDao.Plot p : all) {
			if (p.key().equals(key)) return p;
		}
		return null;
	}

	/** Plots in this dimension whose box meets the given one, except `ignoreKey`. */
	public List<PlotDao.Plot> overlapping(String dim, PlotBox box, String ignoreKey) {
		List<PlotDao.Plot> hits = new ArrayList<>();
		for (PlotDao.Plot p : inDim(dim)) {
			if (p.key().equals(ignoreKey)) continue;
			if (p.box().intersects(box)) hits.add(p);
		}
		return hits;
	}
}
