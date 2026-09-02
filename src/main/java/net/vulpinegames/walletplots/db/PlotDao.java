package net.vulpinegames.walletplots.db;

import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/** Straight port of the script's plot persistence, race guards included. */
public final class PlotDao {
	/** salePrice is the owner's own asking price, null when they are not reselling. */
	public record Plot(String key, String dim, int cx, int cz, int price,
	                   String owner, Integer salePrice, String name) {
		/** What players see instead of chunk coordinates. */
		public String label() {
			return name != null ? name : "Unnamed plot";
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

	public boolean savePlot(String plotKey, String dim, int cx, int cz, int price, String name) {
		String sql = WalletApi.isMysql()
			? "INSERT INTO wallet_plots (plot_key, dimension, chunk_x, chunk_z, price, name) VALUES (?, ?, ?, ?, ?, ?) " +
			  "ON DUPLICATE KEY UPDATE price = ?, name = ?"
			: "INSERT INTO wallet_plots (plot_key, dimension, chunk_x, chunk_z, price, name) VALUES (?, ?, ?, ?, ?, ?) " +
			  "ON CONFLICT(plot_key) DO UPDATE SET price = excluded.price, name = excluded.name";
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(sql)) {
			stmt.setString(1, plotKey);
			stmt.setString(2, dim);
			stmt.setInt(3, cx);
			stmt.setInt(4, cz);
			stmt.setInt(5, price);
			stmt.setString(6, name);
			if (WalletApi.isMysql()) {
				stmt.setInt(7, price);
				stmt.setString(8, name);
			}
			stmt.executeUpdate();
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] savePlot error: {}", e.toString());
			return false;
		}
	}

	public boolean deletePlot(String plotKey) {
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement("DELETE FROM wallet_plots WHERE plot_key = ?")) {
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
			return stmt.executeUpdate() > 0;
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
			return stmt.executeUpdate() > 0;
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
			return stmt.executeUpdate() > 0;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] releasePlot error: {}", e.toString());
			return false;
		}
	}

	public List<Plot> getAllPlots() {
		List<Plot> plots = new ArrayList<>();
		try (Connection conn = WalletApi.connection();
		     PreparedStatement stmt = conn.prepareStatement(
			     "SELECT * FROM wallet_plots ORDER BY dimension, chunk_x, chunk_z");
		     ResultSet rs = stmt.executeQuery()) {
			while (rs.next()) plots.add(readPlotRow(rs));
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] getAllPlots error: {}", e.toString());
		}
		return plots;
	}

	private static Plot readPlotRow(ResultSet rs) throws SQLException {
		int salePriceRaw = rs.getInt("sale_price");
		Integer salePrice = rs.wasNull() ? null : salePriceRaw;
		return new Plot(
			rs.getString("plot_key"),
			rs.getString("dimension"),
			rs.getInt("chunk_x"),
			rs.getInt("chunk_z"),
			rs.getInt("price"),
			rs.getString("owner_uuid"),
			salePrice,
			rs.getString("name"));
	}
}
