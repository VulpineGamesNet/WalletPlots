package net.vulpinegames.walletplots.claim;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * Claim-mod integration, used ONLY by plots - shop usability needs none of it.
 * Implementations use reflection exactly like the scripts' Java.loadClass
 * guards, so no claim mod is ever a build or runtime requirement.
 * ponytail: swap to compile-time optional deps if reflection ever bites.
 */
public interface ClaimProvider {
	/** Who owns the chunk the player stands in. */
	record ClaimState(boolean claimed, boolean mine, boolean server, boolean otherMember, String teamName) {
		public static final ClaimState NONE = new ClaimState(false, false, false, false, null);
	}

	record Result(boolean ok, String msg) {
		public static final Result OK = new Result(true, null);
	}

	String name();

	/**
	 * Pass a seller's uuid to also learn whether the claim belongs to that
	 * player (a plot being resold). NONE when no claim mod is present.
	 */
	ClaimState chunkClaimState(ServerPlayer player, String otherUuidStr);

	/** Drop whatever claim sits on the chunk the player stands in. */
	Result unclaimChunkAt(ServerPlayer player, CommandSourceStack source);

	/**
	 * OPAC claims by UUID (works offline); FTB claims to a team, which only an
	 * online player resolves to. claim_as adapts its offline behavior to this.
	 */
	boolean supportsOfflineClaims();

	/**
	 * Claim the chunk standingPlayer stands in for ownerUuid. takeOver releases
	 * an existing claim first - the buy path, after it has checked the claim
	 * belongs to the server or to the seller. ownerOnline is the owner's player
	 * when they are online; FTB requires it, OPAC ignores it.
	 */
	Result claimChunkFor(ServerPlayer standingPlayer, CommandSourceStack source, String ownerUuid, ServerPlayer ownerOnline);

	/** Type-aware reflective dispatch shared by the claim providers. */
	final class Reflect {
		private Reflect() {}

		public static Object call(Object target, String method, Object... args) throws Exception {
			for (java.lang.reflect.Method m : target.getClass().getMethods()) {
				if (!m.getName().equals(method) || m.getParameterCount() != args.length) continue;
				Class<?>[] types = m.getParameterTypes();
				boolean ok = true;
				for (int i = 0; i < args.length; i++) {
					if (args[i] != null && !boxed(types[i]).isInstance(args[i])) { ok = false; break; }
				}
				if (!ok) continue;
				m.setAccessible(true);
				return m.invoke(target, args);
			}
			throw new NoSuchMethodException(target.getClass().getName() + "." + method + "/" + args.length);
		}

		private static Class<?> boxed(Class<?> c) {
			if (!c.isPrimitive()) return c;
			if (c == int.class) return Integer.class;
			if (c == boolean.class) return Boolean.class;
			if (c == long.class) return Long.class;
			if (c == double.class) return Double.class;
			if (c == float.class) return Float.class;
			if (c == short.class) return Short.class;
			if (c == byte.class) return Byte.class;
			if (c == char.class) return Character.class;
			return c;
		}
	}

	final class Noop implements ClaimProvider {
		@Override
		public String name() {
			return "none";
		}

		@Override
		public ClaimState chunkClaimState(ServerPlayer player, String otherUuidStr) {
			return ClaimState.NONE;
		}

		@Override
		public Result unclaimChunkAt(ServerPlayer player, CommandSourceStack source) {
			return new Result(false, "no claim mod is available");
		}

		@Override
		public boolean supportsOfflineClaims() {
			return false;
		}

		@Override
		public Result claimChunkFor(ServerPlayer standingPlayer, CommandSourceStack source, String ownerUuid, ServerPlayer ownerOnline) {
			return new Result(false, "no claim mod is available");
		}
	}
}
