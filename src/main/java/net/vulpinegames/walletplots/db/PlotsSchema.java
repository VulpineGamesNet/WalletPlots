package net.vulpinegames.walletplots.db;

import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * The addon's own versioned migration runner (walletplots_schema), same shape
 * as Wallet's but deliberately not shared code - the addon must not break
 * when core's runner evolves. Migrating a script-era kubeshop_plots table is
 * a ONE-OFF operational step (Wallet repo, scripts/migrate-kubeshop-to-wallet.sql),
 * never addon logic.
 */
public final class PlotsSchema {
	private static final int SCHEMA_VERSION = 2;

	private PlotsSchema() {}

	/** False = migration failed; plots stay unavailable, error already logged. */
	public static boolean migrate() {
		try (Connection conn = WalletApi.connection()) {
			try (Statement stmt = conn.createStatement()) {
				stmt.executeUpdate("CREATE TABLE IF NOT EXISTS walletplots_schema (version INT NOT NULL)");
			}
			int v = readVersion(conn);
			if (v > SCHEMA_VERSION) {
				throw new SQLException("wallet_plots schema is version " + v + " but this mod only knows "
					+ SCHEMA_VERSION + " - update WalletPlots instead of downgrading it");
			}
			if (v < 1) applyMigration(conn, 1, PlotsSchema::migration1);
			if (v < 2) applyMigration(conn, 2, PlotsSchema::migration2);
			return true;
		} catch (SQLException e) {
			WalletPlots.LOGGER.error("[WalletPlots] Schema migration failed: {}", e.toString());
			return false;
		}
	}

	private interface MigrationStep {
		void run(Connection conn) throws SQLException;
	}

	private static int readVersion(Connection conn) throws SQLException {
		try (Statement stmt = conn.createStatement();
		     ResultSet rs = stmt.executeQuery("SELECT MAX(version) AS v FROM walletplots_schema")) {
			return rs.next() ? rs.getInt("v") : 0;
		}
	}

	private static void applyMigration(Connection conn, int version, MigrationStep step) throws SQLException {
		WalletPlots.LOGGER.info("[WalletPlots] Applying schema migration {}", version);
		boolean auto = conn.getAutoCommit();
		conn.setAutoCommit(false);
		try {
			step.run(conn);
			try (PreparedStatement stmt = conn.prepareStatement("INSERT INTO walletplots_schema (version) VALUES (?)")) {
				stmt.setInt(1, version);
				stmt.executeUpdate();
			}
			conn.commit();
		} catch (SQLException | RuntimeException e) {
			try {
				conn.rollback();
			} catch (SQLException ignored) {
			}
			throw new SQLException("Schema migration " + version + " failed", e);
		} finally {
			conn.setAutoCommit(auto);
		}
	}

	/**
	 * Clean idempotent bootstrap - DDL is valid on both MySQL and SQLite.
	 * created_at is unread today; if it is ever surfaced, note SQLite's
	 * CURRENT_TIMESTAMP is UTC (see Wallet's wallet_history localtime fix).
	 */
	private static void migration1(Connection conn) throws SQLException {
		try (Statement stmt = conn.createStatement()) {
			stmt.executeUpdate(
				"CREATE TABLE IF NOT EXISTS wallet_plots (" +
				"  plot_key VARCHAR(160) PRIMARY KEY," +
				"  dimension VARCHAR(96) NOT NULL," +
				"  chunk_x INT NOT NULL," +
				"  chunk_z INT NOT NULL," +
				"  price INT NOT NULL," +
				"  owner_uuid VARCHAR(36) NULL," +
				"  sale_price INT NULL," +
				"  name VARCHAR(64) NULL," +
				"  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
				")");
		}
	}

	private static final String[] BOX_COLUMNS = {"min_x", "min_y", "min_z", "max_x", "max_y", "max_z"};

	/**
	 * Plots of any size: a 3D box per plot, plus the owners' trust lists.
	 * Script-era rows become the full-height column of their chunk, which is
	 * exactly what they covered before (PlotBox.ofChunk).
	 * MySQL commits DDL on the spot, so the transaction cannot undo a
	 * half-applied run - every step checks first and is safe to repeat.
	 */
	private static void migration2(Connection conn) throws SQLException {
		try (Statement stmt = conn.createStatement()) {
			for (String col : BOX_COLUMNS) {
				if (!hasColumn(conn, "wallet_plots", col)) {
					stmt.executeUpdate("ALTER TABLE wallet_plots ADD COLUMN " + col + " INT NULL");
				}
			}
			stmt.executeUpdate(
				"UPDATE wallet_plots SET" +
				"  min_x = chunk_x * 16, max_x = chunk_x * 16 + 15," +
				"  min_z = chunk_z * 16, max_z = chunk_z * 16 + 15," +
				"  min_y = " + net.vulpinegames.walletplots.world.PlotBox.FULL_MIN_Y + "," +
				"  max_y = " + net.vulpinegames.walletplots.world.PlotBox.FULL_MAX_Y +
				" WHERE min_x IS NULL");
			stmt.executeUpdate(
				"CREATE TABLE IF NOT EXISTS wallet_plot_trust (" +
				"  plot_key VARCHAR(160) NOT NULL," +
				"  uuid VARCHAR(36) NOT NULL," +
				"  PRIMARY KEY (plot_key, uuid)" +
				")");
		}
	}

	private static boolean hasColumn(Connection conn, String table, String column) throws SQLException {
		DatabaseMetaData meta = conn.getMetaData();
		// SQLite reports names as written, MySQL may upper-case them - try both.
		for (String t : new String[] {table, table.toUpperCase()}) {
			try (ResultSet rs = meta.getColumns(conn.getCatalog(), null, t, null)) {
				while (rs.next()) {
					if (column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) return true;
				}
			}
		}
		return false;
	}
}
