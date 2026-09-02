package net.vulpinegames.walletplots;

import net.minecraft.server.MinecraftServer;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.claim.ClaimProvider;
import net.vulpinegames.walletplots.claim.FtbClaims;
import net.vulpinegames.walletplots.claim.OpacClaims;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.db.PlotsSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

	public static void onInitialize() {
		LOGGER.info("[WalletPlots] Initializing");
	}

	public static PlotDao plots() {
		return PLOTS;
	}

	public static ClaimProvider claims() {
		return claims;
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
		ready = true;
		LOGGER.info("[WalletPlots] Ready (claims: {})", claims.name());
		return true;
	}

	public static void onServerStarted(MinecraftServer server) {
		if (!ensureReady()) {
			LOGGER.info("[WalletPlots] Wallet economy not ready yet - plots will bootstrap on first use");
		}
	}

	public static void onServerStopping(MinecraftServer server) {
		ready = false;
		claims = new ClaimProvider.Noop();
	}
}
