package net.vulpinegames.walletplots;

import net.minecraft.server.MinecraftServer;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.claim.ClaimProvider;
import net.vulpinegames.walletplots.claim.FtbClaims;
import net.vulpinegames.walletplots.claim.OpacClaims;
import net.vulpinegames.walletplots.config.PlotsConfig;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.db.PlotsSchema;
import net.vulpinegames.walletplots.select.Selections;
import net.vulpinegames.walletplots.world.PlotIndex;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plots addon for the Wallet mod. Storage rides Wallet's pool through
 * WalletApi, so SQLite and MySQL both work with no configuration here.
 * Cross-mod ServerStarted ordering is not guaranteed, so bootstrap is lazy:
 * attempted at server start, retried on first command if Wallet was not
 * ready yet.
 */
public class WalletPlots {
	public static final String MOD_ID = /*$ mod_id*/ "walletplots";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final PlotDao PLOTS = new PlotDao();
	private static volatile ClaimProvider claims = new ClaimProvider.Noop();
	private static volatile boolean ready = false;
	private static volatile PlotIndex index = PlotIndex.EMPTY;
	private static volatile PlotsConfig config = PlotsConfig.DEFAULT;
	private static Path configDir;

	/** Each loader passes its config folder. */
	public static void onInitialize(Path loaderConfigDir) {
		configDir = loaderConfigDir;
		LOGGER.info("[WalletPlots] Initializing");
	}

	public static PlotsConfig config() {
		return config;
	}

	public static PlotsConfig reloadConfig() {
		config = configDir != null ? PlotsConfig.load(configDir) : PlotsConfig.DEFAULT;
		return config;
	}

	/** True once the database is migrated and the index loaded. */
	public static boolean isReady() {
		return ready;
	}

	public static PlotDao plots() {
		return PLOTS;
	}

	public static ClaimProvider claims() {
		return claims;
	}

	/** Every plot, from memory. Empty until the first successful load. */
	public static PlotIndex index() {
		return index;
	}

	/**
	 * Re-read every plot after a change. On a failed query the previous index
	 * stays, so a database hiccup never lifts protection.
	 */
	public static boolean reloadIndex() {
		List<PlotDao.Plot> plots = PLOTS.loadAllPlots();
		if (plots == null) return false;
		Map<String, Set<String>> trust = PLOTS.loadTrust();
		if (trust == null) return false;
		index = new PlotIndex(plots, trust);
		return true;
	}

	/** True once migrations ran against Wallet's database. Safe to call often. */
	public static synchronized boolean ensureReady() {
		// Re-test availability every call: a mid-session DB outage must report
		// "economy offline", not leave `ready` stuck true so getPlot swallows
		// the error and every plot reads as "not a plot".
		if (ready) return WalletApi.isAvailable();
		if (!WalletApi.isAvailable()) return false;
		if (!PlotsSchema.migrate()) return false;
		ClaimProvider provider = FtbClaims.tryCreate();
		if (provider == null) provider = OpacClaims.tryCreate();
		claims = provider != null ? provider : new ClaimProvider.Noop();
		if (!reloadIndex()) return false;
		ready = true;
		LOGGER.info("[WalletPlots] Ready: {} plots (claims: {})", index.all().size(), claims.name());
		return true;
	}

	public static void onServerStarted(MinecraftServer server) {
		reloadConfig();
		if (!ensureReady()) {
			LOGGER.info("[WalletPlots] Wallet economy not ready yet - plots will bootstrap as soon as it is");
		}
	}

	public static void onServerStopping(MinecraftServer server) {
		ready = false;
		claims = new ClaimProvider.Noop();
		index = PlotIndex.EMPTY;
		Selections.clearAll();
	}
}
