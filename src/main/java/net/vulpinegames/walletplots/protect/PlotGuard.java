package net.vulpinegames.walletplots.protect;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SignApplicator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.vulpinegames.wallet.api.WalletApi;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.chat.Msg;
import net.vulpinegames.walletplots.db.PlotDao;
import net.vulpinegames.walletplots.select.Selections;
import net.vulpinegames.walletplots.world.Plots;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who may do what inside a plot. Every loader routes its events here, so the
 * rules are written once:
 * <ul>
 *   <li>The owner, players they trust, and ops with bypass on may do anything.</li>
 *   <li>Everyone else: no breaking, placing, buckets or block use, no hurting or
 *       using entities. Plots are shops: waxed signs (Wallet shop signs are
 *       waxed) still click, and so does anything in walletplots.json. Elevators
 *       teleport without any block use, so they keep working.</li>
 *   <li>Hostile mobs may be fought anywhere; players are not plot property.</li>
 *   <li>A machine player (deployer, turtle - any player not on the online
 *       list) may only act inside the plot it is in, so owners can automate
 *       their own plot but not reach into a neighbour's.</li>
 * </ul>
 * Lookups go through the in-memory index only.
 */
public final class PlotGuard {
	private PlotGuard() {}

	/** What a right-click on a block may still do. */
	public enum Use {
		ALLOW,
		/** The block may react (a sign click) but the held item may not be used. */
		DENY_ITEM,
		DENY
	}

	private static final long NOTICE_MS = 1500;
	private static final Map<UUID, Long> LAST_NOTICE = new ConcurrentHashMap<>();

	// ---------------------------------------------------------------- core

	/** Whether this player may build in this plot. */
	public static boolean canBuild(ServerPlayer player, PlotDao.Plot plot) {
		if (!isRealPlayer(player)) {
			PlotDao.Plot home = WalletPlots.index().at(Plots.dimString(player.level()), player.blockPosition());
			return home != null && home.key().equals(plot.key());
		}
		String uuid = player.getStringUUID();
		if (uuid.equals(plot.owner())) return true;
		if (WalletPlots.index().trusted(plot.key(), uuid)) return true;
		return Selections.bypass(player.getUUID()) && player.hasPermissions(2);
	}

	/** The plot at pos that this player may not build in, or null. */
	public static PlotDao.Plot forbidden(ServerPlayer player, Level level, BlockPos pos) {
		PlotDao.Plot plot = WalletPlots.index().at(Plots.dimString(level), pos);
		return plot != null && !canBuild(player, plot) ? plot : null;
	}

	/** Real players are on the server's player list; fake ones never are. */
	private static boolean isRealPlayer(ServerPlayer player) {
		return player.getServer() != null && player.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
	}

	// ---------------------------------------------------------------- blocks

	/** Breaking (and starting to mine) a block. True = deny. */
	public static boolean onBreak(ServerPlayer player, Level level, BlockPos pos) {
		return deny(player, forbidden(player, level, pos));
	}

	/** A block placed at pos. True = deny. */
	public static boolean onPlace(ServerPlayer player, Level level, BlockPos pos) {
		return deny(player, forbidden(player, level, pos));
	}

	/**
	 * Right-click on a block. The clicked block decides whether the block may
	 * react; the face it was clicked on also guards the held item, since that
	 * is where a placed block or emptied bucket would land.
	 */
	public static Use onUseBlock(ServerPlayer player, Level level, BlockPos pos, Direction face, ItemStack held) {
		PlotDao.Plot here = forbidden(player, level, pos);
		if (here != null) {
			BlockState state = level.getBlockState(pos);
			if (usableByAnyone(level, pos, state)) {
				if (held.isEmpty()) return Use.ALLOW;
				// Dye, ink and honeycomb act through the sign itself, not the item.
				if (held.getItem() instanceof SignApplicator) {
					notify(player, here);
					return Use.DENY;
				}
				return Use.DENY_ITEM;
			}
			notify(player, here);
			return Use.DENY;
		}
		if (face != null && !held.isEmpty()) {
			PlotDao.Plot next = forbidden(player, level, pos.relative(face));
			if (next != null) {
				notify(player, next);
				return Use.DENY_ITEM;
			}
		}
		return Use.ALLOW;
	}

	private static boolean usableByAnyone(Level level, BlockPos pos, BlockState state) {
		BlockEntity be = level.getBlockEntity(pos);
		// An unwaxed sign would open its text editor - only waxed ones just "click".
		if (be instanceof SignBlockEntity sign && sign.isWaxed()) return true;
		return WalletPlots.config().blockAllowed(state);
	}

	/**
	 * Right-click with an item in the air. Only buckets reach into the world
	 * from there: trace like the bucket does and guard both the block hit and
	 * the one in front of it. True = deny.
	 */
	public static boolean onUseItem(ServerPlayer player, Level level, ItemStack held) {
		if (!(held.getItem() instanceof BucketItem)) return false;
		for (boolean fluids : new boolean[] {false, true}) {
			HitResult hit = player.pick(6.0, 1.0f, fluids);
			if (hit.getType() != HitResult.Type.BLOCK) continue;
			BlockHitResult bhit = (BlockHitResult) hit;
			BlockPos at = bhit.getBlockPos();
			BlockPos front = at.relative(bhit.getDirection());
			PlotDao.Plot plot = forbidden(player, level, at);
			if (plot == null) plot = forbidden(player, level, front);
			if (deny(player, plot)) {
				// The client already predicted the bucket: put both blocks and
				// the bucket back the way the server has them.
				if (isRealPlayer(player)) {
					player.connection.send(new ClientboundBlockUpdatePacket(level, at));
					player.connection.send(new ClientboundBlockUpdatePacket(level, front));
					player.containerMenu.sendAllDataToRemote();
				}
				return true;
			}
		}
		return false;
	}

	/**
	 * Something turning farmland back to dirt by landing on it. Only players
	 * who may build there may; mobs never trample plot farmland. True = deny.
	 */
	public static boolean onTrample(Entity entity, Level level, BlockPos pos) {
		if (entity == null) return false;
		if (entity instanceof ServerPlayer player) return forbidden(player, level, pos) != null;
		return WalletPlots.index().at(Plots.dimString(level), pos) != null;
	}

	// ---------------------------------------------------------------- claim mods

	/**
	 * Owner override for claim mods (FTB Chunks, Open Parties and Claims):
	 * true when the actor is a player who may build in the plot at pos, so the
	 * claim mod should stand aside and let WalletPlots' own rules decide.
	 * Everyone else stays subject to the claim mod as before.
	 */
	public static boolean claimOverride(Entity actor, Level level, BlockPos pos) {
		if (!(actor instanceof ServerPlayer player) || level == null || pos == null) return false;
		if (!WalletPlots.isReady()) return false;
		PlotDao.Plot plot = plotAt(level, pos);
		return plot != null && canBuild(player, plot);
	}

	/** Same, for an action touching two blocks (a bucket: the clicked block and the one in front). */
	public static boolean claimOverride(Entity actor, Level level, BlockPos a, BlockPos b) {
		if (!claimOverride(actor, level, a)) return false;
		return samePlot(level, a, b);
	}

	// ---------------------------------------------------------------- environment
	// Called from the mixins, on hot paths (fluid flow, fire ticks): every
	// check starts with the cheapest possible "no plots here" exit.

	private static PlotDao.Plot plotAt(Level level, BlockPos pos) {
		String dim = Plots.dimString(level);
		var index = WalletPlots.index();
		return index.hasDim(dim) ? index.at(dim, pos) : null;
	}

	/** Whether two blocks belong to the same plot, or are both outside any plot. */
	public static boolean samePlot(Level level, BlockPos a, BlockPos b) {
		if (!WalletPlots.index().hasDim(Plots.dimString(level))) return true;
		PlotDao.Plot pa = plotAt(level, a);
		PlotDao.Plot pb = plotAt(level, b);
		return pa == null ? pb == null : pb != null && pa.key().equals(pb.key());
	}

	/** A hopper (or hopper minecart) may only pull from a plot it sits in: no draining a plot chest from below. */
	public static boolean hopperMayPull(Level level, BlockPos hopper, BlockPos source) {
		if (!WalletPlots.index().hasDim(Plots.dimString(level))) return true;
		PlotDao.Plot from = plotAt(level, source);
		if (from == null) return true;
		PlotDao.Plot at = plotAt(level, hopper);
		return at != null && at.key().equals(from.key());
	}

	/** Explosions never destroy blocks inside a plot. */
	public static boolean explosionSpares(Level level, BlockPos pos) {
		return plotAt(level, pos) != null;
	}

	/**
	 * Fire and lava spread and burn only well away from plots: true when any
	 * plot is within the box around pos they can reach in one tick.
	 */
	public static boolean nearPlot(Level level, BlockPos pos, int sideways, int down, int up) {
		String dim = Plots.dimString(level);
		var index = WalletPlots.index();
		if (!index.hasDim(dim)) return false;
		return index.anyIn(dim, new net.vulpinegames.walletplots.world.PlotBox(
			pos.getX() - sideways, pos.getY() - down, pos.getZ() - sideways,
			pos.getX() + sideways, pos.getY() + up, pos.getZ() + sideways));
	}

	/**
	 * A piston's push: every block it moves (both where it was and where it
	 * goes), every block it breaks and its head must be in the piston's own
	 * plot, or all outside plots. True = refuse the move.
	 */
	public static boolean pistonCrossesPlot(Level level, BlockPos piston, java.util.List<BlockPos> touched) {
		if (!WalletPlots.index().hasDim(Plots.dimString(level))) return false;
		for (BlockPos pos : touched) {
			if (!samePlot(level, piston, pos)) return true;
		}
		return false;
	}

	/**
	 * Item frames, paintings and leash knots in a plot: only a player who may
	 * build there can break them - not explosions, other players, mobs or
	 * their projectiles. True = cancel the damage.
	 */
	public static boolean hangingHurt(Entity hanging, DamageSource source) {
		if (hanging.level().isClientSide()) return false;
		PlotDao.Plot plot = plotAt(hanging.level(), hanging.blockPosition());
		if (plot == null) return false;
		if (source.getEntity() instanceof ServerPlayer player) return deny(player, canBuild(player, plot) ? null : plot);
		// Creative-mode /kill and the void still work.
		return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	// ---------------------------------------------------------------- entities

	private static boolean protectedEntity(Entity target) {
		return !(target instanceof Player) && !(target instanceof Enemy);
	}

	/** A player punching an entity. True = deny. */
	public static boolean onAttackEntity(ServerPlayer player, Entity target) {
		if (!protectedEntity(target)) return false;
		return deny(player, forbidden(player, target.level(), target.blockPosition()));
	}

	/** A player right-clicking an entity: trading, item frames, armour stands... True = deny. */
	public static boolean onInteractEntity(ServerPlayer player, Entity target) {
		if (target instanceof Player) return false;
		if (WalletPlots.config().entityAllowed(target)) return false;
		return deny(player, forbidden(player, target.level(), target.blockPosition()));
	}

	/**
	 * Damage to a living entity (animals, villagers, armour stands) in a plot:
	 * by a player who may not build there - by hand or by projectile - or by
	 * any explosion. True = cancel the damage.
	 */
	public static boolean onDamage(LivingEntity target, DamageSource source) {
		if (!protectedEntity(target)) return false;
		if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
			// Nobody blows up a plot's animals, villagers or armour stands.
			return plotAt(target.level(), target.blockPosition()) != null;
		}
		if (!(source.getEntity() instanceof ServerPlayer player)) return false;
		return deny(player, forbidden(player, target.level(), target.blockPosition()));
	}

	// ---------------------------------------------------------------- feedback

	private static boolean deny(ServerPlayer player, PlotDao.Plot plot) {
		if (plot == null) return false;
		notify(player, plot);
		return true;
	}

	/** Why they were stopped, on the action bar, at most once per NOTICE_MS. */
	private static void notify(ServerPlayer player, PlotDao.Plot plot) {
		if (!isRealPlayer(player)) return;
		long now = System.currentTimeMillis();
		Long last = LAST_NOTICE.get(player.getUUID());
		if (last != null && now - last < NOTICE_MS) return;
		LAST_NOTICE.put(player.getUUID(), now);

		MutableComponent msg = plot.owner() != null
			? Msg.red(plot.label() + " belongs to ").append(Msg.yellow(WalletApi.playerName(player.getServer(), plot.owner())))
			: Msg.red(plot.label() + " is for sale - ").append(Msg.yellow("/wallet plot buy"));
		if (player.hasPermissions(2)) {
			msg.append(Msg.gray(" · ")).append(Msg.yellow("/wallet admin plot bypass"));
		}
		player.displayClientMessage(msg, true);
	}

	public static void forget(UUID player) {
		LAST_NOTICE.remove(player);
	}
}
