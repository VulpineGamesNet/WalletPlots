package net.vulpinegames.walletplots.claim;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.vulpinegames.walletplots.WalletPlots;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * FTB Chunks (ATM10). Reflection port of the script's claim layer - the call
 * shapes are identical to what runs on the server today:
 *   FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(player))
 *   chunk.getTeamData().isTeamMember(uuid) / .getTeam().isServerTeam()
 *   chunk.unclaim(source, true)
 *   manager.getOrCreateData(claimer).claim(source, pos, false)
 */
public final class FtbClaims implements ClaimProvider {
	private final Method apiMethod;
	private final Method isManagerLoaded;
	private final Method getManager;
	private final Constructor<?> chunkDimPosCtor;

	private FtbClaims(Method apiMethod, Method isManagerLoaded, Method getManager, Constructor<?> chunkDimPosCtor) {
		this.apiMethod = apiMethod;
		this.isManagerLoaded = isManagerLoaded;
		this.getManager = getManager;
		this.chunkDimPosCtor = chunkDimPosCtor;
	}

	/** null when FTB Chunks is not installed. */
	public static FtbClaims tryCreate() {
		try {
			Class<?> apiClass = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI");
			Class<?> chunkDimPos = Class.forName("dev.ftb.mods.ftblibrary.math.ChunkDimPos");
			Method api = apiClass.getMethod("api");
			Class<?> apiIface = api.getReturnType();
			FtbClaims c = new FtbClaims(
				api,
				apiIface.getMethod("isManagerLoaded"),
				apiIface.getMethod("getManager"),
				chunkDimPos.getConstructor(Class.forName("net.minecraft.world.entity.Entity")));
			WalletPlots.LOGGER.info("[WalletPlots] FTB Chunks API loaded");
			return c;
		} catch (ReflectiveOperationException | LinkageError e) {
			WalletPlots.LOGGER.info("[WalletPlots] FTB Chunks API not available: {}", e.toString());
			return null;
		}
	}

	@Override
	public String name() {
		return "ftbchunks";
	}

	private Object manager() {
		try {
			Object api = apiMethod.invoke(null);
			if (api != null && (Boolean) isManagerLoaded.invoke(api)) {
				return getManager.invoke(api);
			}
		} catch (Exception e) {
			WalletPlots.LOGGER.warn("[WalletPlots] Error getting FTB Chunks manager: {}", e.toString());
		}
		return null;
	}

	private Object chunkAt(Object manager, ServerPlayer player) throws Exception {
		Object pos = chunkDimPosCtor.newInstance(player);
		return ClaimProvider.Reflect.call(manager, "getChunk", pos);
	}

	/**
	 * Resolve by name + argument count on the public API surface, so the exact
	 * parameter types of a given FTB Chunks build never matter.
	 */

	@Override
	public ClaimState chunkClaimState(ServerPlayer player, String otherUuidStr) {
		Object manager = manager();
		if (manager == null) return ClaimState.NONE;
		try {
			Object chunk = chunkAt(manager, player);
			if (chunk == null) return ClaimState.NONE;

			Object teamData = ClaimProvider.Reflect.call(chunk, "getTeamData");
			Object team = ClaimProvider.Reflect.call(teamData, "getTeam");
			boolean mine = (Boolean) ClaimProvider.Reflect.call(teamData, "isTeamMember", player.getUUID());
			boolean server = (Boolean) ClaimProvider.Reflect.call(team, "isServerTeam");
			String teamName = String.valueOf(ClaimProvider.Reflect.call(ClaimProvider.Reflect.call(team, "getName"), "getString"));
			boolean otherMember = otherUuidStr != null
				&& (Boolean) ClaimProvider.Reflect.call(teamData, "isTeamMember", UUID.fromString(otherUuidStr));
			return new ClaimState(true, mine, server, otherMember, teamName);
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] getChunkClaimState error: {}", e.toString());
			return ClaimState.NONE;
		}
	}

	@Override
	public Result unclaimChunkAt(ServerPlayer player, CommandSourceStack source) {
		Object manager = manager();
		if (manager == null) return new Result(false, "FTB Chunks is not available");
		try {
			Object chunk = chunkAt(manager, player);
			if (chunk == null) return Result.OK;
			ClaimProvider.Reflect.call(chunk, "unclaim", source, true);
			return Result.OK;
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] unclaim failed: {}", e.toString());
			return new Result(false, e.toString());
		}
	}

	@Override
	public boolean supportsOfflineClaims() {
		return false;
	}

	@Override
	public Result claimChunkFor(ServerPlayer standingPlayer, CommandSourceStack source, String ownerUuid, ServerPlayer ownerOnline) {
		Object manager = manager();
		if (manager == null) return new Result(false, "FTB Chunks is not available");
		// FTB claims go to the owner's team, which needs the player object.
		ServerPlayer claimer = ownerOnline != null ? ownerOnline : standingPlayer;
		if (!claimer.getStringUUID().equals(ownerUuid)) {
			return new Result(false, "owner must be online for an FTB Chunks claim");
		}
		try {
			Object pos = chunkDimPosCtor.newInstance(standingPlayer);
			Object existing = ClaimProvider.Reflect.call(manager, "getChunk", pos);

			if (existing != null) {
				Object teamData = ClaimProvider.Reflect.call(existing, "getTeamData");
				if ((Boolean) ClaimProvider.Reflect.call(teamData, "isTeamMember", claimer.getUUID())) {
					return Result.OK;
				}
				Object team = ClaimProvider.Reflect.call(teamData, "getTeam");
				ClaimProvider.Reflect.call(existing, "unclaim", source, true);
			}

			Object data = ClaimProvider.Reflect.call(manager, "getOrCreateData", claimer);
			Object result = ClaimProvider.Reflect.call(data, "claim", source, pos, false);
			if (result != null && (Boolean) ClaimProvider.Reflect.call(result, "isSuccess")) return Result.OK;
			String msg = result != null ? String.valueOf(ClaimProvider.Reflect.call(ClaimProvider.Reflect.call(result, "getMessage"), "getString")) : "claim refused";
			return new Result(false, msg);
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] auto-claim failed: {}", e.toString());
			return new Result(false, e.toString());
		}
	}
}
