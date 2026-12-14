package net.vulpinegames.walletplots.db;

import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.world.PlotBox;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plot persistence, race guards included. Every write that changes where a
 * plot is or who owns it is followed by a {@link WalletPlots#reloadIndex()}
 * from the caller, so protection never reads the database per event.
 */
public final class PlotDao {
	/** salePrice is the owner's own asking price, null when they are not reselling. */
	public record Plot(String key, String dim, PlotBox box, int price,
	                   String owner, Integer salePrice, String name) {
		/** What players see instead of coordinates. */
		public String label() {
			return name != null ? name : "Unnamed plot";
		}

		/**
		 * A script-era chunk plot, keyed {@code <dim>_<cx>_<cz>}, still covering
		 * exactly its chunk. Its buyers got a claim-mod claim, so these plots
		 * keep the claim handling; plots made from a selection (keyed
		 * {@code <dim>@x,y,z}) or resized since never claim chunks.
		 */
		public boolean legacyChunk() {
			return key.indexOf('@') < 0
				&& box.equals(PlotBox.ofChunk(Math.floorDiv(box.minX(), 16), Math.floorDiv(box.minZ(), 16)));
		}
	}


	/**
	 * "Plot 7" for the next plot an admin puts up, continuing the highest number
	 * so far. Renumbering after a deletion is fine - names are labels, not keys.
	 */
	public String nextPlotName() {
		String sql = WalletApi.isMysql()
			? "SELECT MAX(CAST(SUBSTRING(name, 6) AS UNSIGNED)) AS n FROM wallet_plots WHERE name REGEXP '^Plot [0-9]+$'"
			// SQLite has no REGEXP by default; GLOB is built in and close enough
			// for names this code generated itself.
			: "SELECT MAX(CAST(substr(name, 6) AS INTEGER)) AS n FROM wallet_plots WHERE name GLOB 'Plot [0-9]*' AND substr(name, 6) NOT GLOB '*[^0-9]*'";
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(sql);
		     ResultSet rs = stmt.executeQuery()) {
			int highest = rs.next() ? rs.getInt("n") : 0;
			return "Plot " + (highest + 1);
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] nextPlotName error: {}", e.toString());
			return "Plot";
		}
	}

	public Plot getPlot(String plotKey) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement("SELECT * FROM wallet_plots WHERE plot_key = ?")) {
			stmt.setString(1, plotKey);
			try (ResultSet rs = stmt.executeQuery()) {
				if (rs.next()) return readPlotRow(rs);
			}
			return null;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] getPlot error: {}", e.toString());
			return null;
		}
	}

	/** A new plot from a selection. False if the key exists or the write failed. */
	public boolean insertPlot(String plotKey, String dim, PlotBox box, int price, String name) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "INSERT INTO wallet_plots (plot_key, dimension, chunk_x, chunk_z, min_x, min_y, min_z, max_x, max_y, max_z, price, name) " +
			     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
			stmt.setString(1, plotKey);
			stmt.setString(2, dim);
			// chunk_x/chunk_z are NOT NULL from schema 1; they hold the min
			// corner's chunk and nothing reads them any more.
			stmt.setInt(3, Math.floorDiv(box.minX(), 16));
			stmt.setInt(4, Math.floorDiv(box.minZ(), 16));
			setBox(stmt, 5, box);
			stmt.setInt(11, price);
			stmt.setString(12, name);
			stmt.executeUpdate();
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] insertPlot error: {}", e.toString());
			return false;
		}
	}

	public boolean updateBox(String plotKey, PlotBox box) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET min_x = ?, min_y = ?, min_z = ?, max_x = ?, max_y = ?, max_z = ? WHERE plot_key = ?")) {
			setBox(stmt, 1, box);
			stmt.setString(7, plotKey);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] updateBox error: {}", e.toString());
			return false;
		}
	}

	public boolean renamePlot(String plotKey, String name) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement("UPDATE wallet_plots SET name = ? WHERE plot_key = ?")) {
			stmt.setString(1, name);
			stmt.setString(2, plotKey);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] renamePlot error: {}", e.toString());
			return false;
		}
	}

	/** The server's price - what an unowned plot sells for. */
	public boolean setPrice(String plotKey, int price) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement("UPDATE wallet_plots SET price = ? WHERE plot_key = ?")) {
			stmt.setInt(1, price);
			stmt.setString(2, plotKey);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] setPrice error: {}", e.toString());
			return false;
		}
	}

	private static void setBox(PreparedStatement stmt, int first, PlotBox box) throws SQLException {
		stmt.setInt(first, box.minX());
		stmt.setInt(first + 1, box.minY());
		stmt.setInt(first + 2, box.minZ());
		stmt.setInt(first + 3, box.maxX());
		stmt.setInt(first + 4, box.maxY());
		stmt.setInt(first + 5, box.maxZ());
	}

	public boolean deletePlot(String plotKey) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement trust = conn.prepareStatement("DELETE FROM wallet_plot_trust WHERE plot_key = ?");
		     PreparedStatement stmt = conn.prepareStatement("DELETE FROM wallet_plots WHERE plot_key = ?")) {
			trust.setString(1, plotKey);
			trust.executeUpdate();
			stmt.setString(1, plotKey);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] deletePlot error: {}", e.toString());
			return false;
		}
	}

	/**
	 * Take ownership only while the plot is still unsold, so two buyers clicking
	 * at the same moment cannot both get it.
	 */
	public boolean takePlot(String plotKey, String uuid) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET owner_uuid = ? WHERE plot_key = ? AND owner_uuid IS NULL")) {
			stmt.setString(1, uuid);
			stmt.setString(2, plotKey);
			if (stmt.executeUpdate() == 0) return false;
			clearTrust(conn, plotKey);
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] takePlot error: {}", e.toString());
			return false;
		}
	}

	/**
	 * Owner lists their own plot for resale (price null takes it off the market).
	 * Guarded on owner so a stale command cannot list somebody else's plot.
	 */
	public boolean setPlotSalePrice(String plotKey, String ownerUuid, Integer price) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET sale_price = ? WHERE plot_key = ? AND owner_uuid = ?")) {
			if (price == null) stmt.setNull(1, Types.INTEGER);
			else stmt.setInt(1, price);
			stmt.setString(2, plotKey);
			stmt.setString(3, ownerUuid);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] setPlotSalePrice error: {}", e.toString());
			return false;
		}
	}

	/**
	 * Move a listed plot to its buyer. Guarded on seller AND asking price, so a
	 * plot relisted or sold a moment earlier cannot be bought at the stale price.
	 */
	public boolean transferPlot(String plotKey, String sellerUuid, String buyerUuid, int price) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET owner_uuid = ?, sale_price = NULL " +
			     "WHERE plot_key = ? AND owner_uuid = ? AND sale_price = ?")) {
			stmt.setString(1, buyerUuid);
			stmt.setString(2, plotKey);
			stmt.setString(3, sellerUuid);
			stmt.setInt(4, price);
			if (stmt.executeUpdate() == 0) return false;
			clearTrust(conn, plotKey);
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] transferPlot error: {}", e.toString());
			return false;
		}
	}

	/** Put a transferred plot back the way it was, when payment falls through. */
	public boolean restoreListing(String plotKey, String sellerUuid, int price) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET owner_uuid = ?, sale_price = ? WHERE plot_key = ?")) {
			stmt.setString(1, sellerUuid);
			stmt.setInt(2, price);
			stmt.setString(3, plotKey);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] restoreListing error: {}", e.toString());
			return false;
		}
	}

	public boolean releasePlot(String plotKey) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "UPDATE wallet_plots SET owner_uuid = NULL, sale_price = NULL WHERE plot_key = ?")) {
			stmt.setString(1, plotKey);
			if (stmt.executeUpdate() == 0) return false;
			clearTrust(conn, plotKey);
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] releasePlot error: {}", e.toString());
			return false;
		}
	}

	// ------------------------------------------------------------ trust
	// A plot's trust list belongs to its current owner: every ownership change
	// above (take, transfer, release) clears it, so a buyer never inherits the
	// seller's builders.

	/** False only on a database error; trusting someone twice is fine. */
	public boolean addTrust(String plotKey, String uuid) {
		String sql = WalletApi.isMysql()
			? "INSERT IGNORE INTO wallet_plot_trust (plot_key, uuid) VALUES (?, ?)"
			: "INSERT OR IGNORE INTO wallet_plot_trust (plot_key, uuid) VALUES (?, ?)";
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(sql)) {
			stmt.setString(1, plotKey);
			stmt.setString(2, uuid);
			stmt.executeUpdate();
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] addTrust error: {}", e.toString());
			return false;
		}
	}

	/** True if they were trusted. */
	public boolean removeTrust(String plotKey, String uuid) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "DELETE FROM wallet_plot_trust WHERE plot_key = ? AND uuid = ?")) {
			stmt.setString(1, plotKey);
			stmt.setString(2, uuid);
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] removeTrust error: {}", e.toString());
			return false;
		}
	}

	private static void clearTrust(Connection conn, String plotKey) throws SQLException {
		try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM wallet_plot_trust WHERE plot_key = ?")) {
			stmt.setString(1, plotKey);
			stmt.executeUpdate();
		}
	}

	/** plot_key -> trusted uuids, or null when the query fails (see loadAllPlots). */
	public Map<String, Set<String>> loadTrust() {
		Map<String, Set<String>> trust = new HashMap<>();
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement("SELECT plot_key, uuid FROM wallet_plot_trust");
		     ResultSet rs = stmt.executeQuery()) {
			while (rs.next()) {
				trust.computeIfAbsent(rs.getString("plot_key"), k -> new HashSet<>()).add(rs.getString("uuid"));
			}
			return trust;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] loadTrust error: {}", e.toString());
			return null;
		}
	}

	/** Every plot; empty when the query fails (the error is logged). */
	public List<Plot> getAllPlots() {
		List<Plot> plots = loadAllPlots();
		return plots != null ? plots : new ArrayList<>();
	}

	/**
	 * Every plot, or null when the query fails - the index must tell "no plots"
	 * from "database hiccup", or one failed reload would drop all protection.
	 */
	public List<Plot> loadAllPlots() {
		List<Plot> plots = new ArrayList<>();
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "SELECT * FROM wallet_plots ORDER BY dimension, min_x, min_z, min_y");
		     ResultSet rs = stmt.executeQuery()) {
			while (rs.next()) plots.add(readPlotRow(rs));
			return plots;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] loadAllPlots error: {}", e.toString());
			return null;
		}
	}

	private static Plot readPlotRow(ResultSet rs) throws SQLException {
		int salePriceRaw = rs.getInt("sale_price");
		Integer salePrice = rs.wasNull() ? null : salePriceRaw;
		PlotBox box = new PlotBox(
			rs.getInt("min_x"), rs.getInt("min_y"), rs.getInt("min_z"),
			rs.getInt("max_x"), rs.getInt("max_y"), rs.getInt("max_z"));
		return new Plot(
			rs.getString("plot_key"),
			rs.getString("dimension"),
			box,
			rs.getInt("price"),
			rs.getString("owner_uuid"),
			salePrice,
			rs.getString("name"));
	}
}
