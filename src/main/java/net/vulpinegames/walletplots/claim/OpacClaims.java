package net.vulpinegames.walletplots.claim;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.world.Plots;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Open Parties and Claims (DeceasedCraft). Reflection port of the DC script:
 *   OpenPACServerAPI.get(server).getServerClaimsManager()
 *   manager.get(dim, cx, cz) / claim(dim, uuid, -1, cx, cz, false) / unclaim(dim, cx, cz)
 * Claims are held by UUID, so offline owners work - claim() deliberately skips
 * OPAC's own limit and permission checks, the point for a plot that was paid for.
 * Server-claim UUID: SpecialClaimOwners.SERVER on recent OPAC; 0.25.8, the build
 * DC ships, only has PlayerConfig.SERVER_CLAIM_UUID.
 */
public final class OpacClaims implements ClaimProvider {
	private final Method getApi;
	private final UUID serverClaimUuid;

	private OpacClaims(Method getApi, UUID serverClaimUuid) {
		this.getApi = getApi;
		this.serverClaimUuid = serverClaimUuid;
	}

	/** null when OPAC is not installed. */
	public static OpacClaims tryCreate() {
		Method getApi;
		try {
			Class<?> apiClass = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI");
			getApi = apiClass.getMethod("get", MinecraftServer.class);
		} catch (ReflectiveOperationException | LinkageError e) {
			WalletPlots.LOGGER.info("[WalletPlots] OPAC API not available: {}", e.toString());
			return null;
		}
		UUID serverUuid = null;
		try {
			serverUuid = (UUID) Class.forName("xaero.pac.common.claims.api.SpecialClaimOwners")
				.getField("SERVER").get(null);
		} catch (ReflectiveOperationException | LinkageError e) {
			try {
				serverUuid = (UUID) Class.forName("xaero.pac.common.server.player.config.PlayerConfig")
					.getField("SERVER_CLAIM_UUID").get(null);
			} catch (ReflectiveOperationException | LinkageError e2) {
				WalletPlots.LOGGER.warn("[WalletPlots] OPAC server-claim UUID not found: {}", e2.toString());
			}
		}
		WalletPlots.LOGGER.info("[WalletPlots] Open Parties and Claims API loaded");
		return new OpacClaims(getApi, serverUuid);
	}

	@Override
	public String name() {
		return "openpartiesandclaims";
	}

	@Override
	public boolean supportsOfflineClaims() {
		return true;
	}


	private Object manager(MinecraftServer server) {
		try {
			Object api = getApi.invoke(null, server);
			return ClaimProvider.Reflect.call(api, "getServerClaimsManager");
		} catch (Exception e) {
			WalletPlots.LOGGER.warn("[WalletPlots] OPAC claims manager unavailable: {}", e.toString());
			return null;
		}
	}

	private record ChunkRef(ResourceLocation dim, int cx, int cz) {}

	private static ChunkRef chunkOf(ServerPlayer player) {
		return new ChunkRef(ResourceLocation.tryParse(Plots.dimString(player.level())),
			player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
	}

	private static UUID ownerOf(Object claim) throws Exception {
		return (UUID) ClaimProvider.Reflect.call(claim, "getPlayerId");
	}

	@Override
	public ClaimState chunkClaimState(ServerPlayer player, String otherUuidStr) {
		Object manager = manager(player.getServer());
		if (manager == null) return ClaimState.NONE;
		try {
			ChunkRef c = chunkOf(player);
			Object claim = ClaimProvider.Reflect.call(manager, "get", c.dim(), c.cx(), c.cz());
			if (claim == null) return ClaimState.NONE;

			UUID ownerId = ownerOf(claim);
			boolean server = serverClaimUuid != null && ownerId.equals(serverClaimUuid);
			boolean mine = ownerId.equals(player.getUUID());
			String ownerName = server ? "the server" : WalletApi.playerName(player.getServer(), ownerId.toString());
			boolean otherMember = otherUuidStr != null && ownerId.equals(UUID.fromString(otherUuidStr));
			return new ClaimState(true, mine, server, otherMember, ownerName);
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] getChunkClaimState error: {}", e.toString());
			return ClaimState.NONE;
		}
	}

	@Override
	public Result unclaimChunkAt(ServerPlayer player, CommandSourceStack source) {
		Object manager = manager(player.getServer());
		if (manager == null) return new Result(false, "Open Parties and Claims is not available");
		try {
			ChunkRef c = chunkOf(player);
			ClaimProvider.Reflect.call(manager, "unclaim", c.dim(), c.cx(), c.cz());
			return Result.OK;
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] unclaim failed: {}", e.toString());
			return new Result(false, e.toString());
		}
	}

	@Override
	public Result claimChunkFor(ServerPlayer standingPlayer, CommandSourceStack source, String ownerUuid, ServerPlayer ownerOnline) {
		Object manager = manager(standingPlayer.getServer());
		if (manager == null) return new Result(false, "Open Parties and Claims is not available");
		try {
			ChunkRef c = chunkOf(standingPlayer);
			UUID owner = UUID.fromString(ownerUuid);

			Object existing = ClaimProvider.Reflect.call(manager, "get", c.dim(), c.cx(), c.cz());
			if (existing != null && ownerOf(existing).equals(owner)) return Result.OK;
			if (existing != null) ClaimProvider.Reflect.call(manager, "unclaim", c.dim(), c.cx(), c.cz());

			Object claim = ClaimProvider.Reflect.call(manager, "claim", c.dim(), owner, -1, c.cx(), c.cz(), false);
			if (claim != null) return Result.OK;
			return new Result(false, "claims are disabled in this dimension");
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] auto-claim failed: {}", e.toString());
			return new Result(false, e.toString());
		}
	}
}
