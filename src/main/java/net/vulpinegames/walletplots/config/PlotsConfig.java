package net.vulpinegames.walletplots.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.vulpinegames.walletplots.WalletPlots;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/walletplots.json - optional. Without it plots behave as shops:
 * non-owners may only right-click waxed signs (Wallet shop signs are waxed)
 * and ride elevators. The lists here open more up, each entry an id
 * ({@code minecraft:lever}), a whole mod ({@code create:*}) or a tag
 * ({@code #minecraft:buttons}).
 */
public final class PlotsConfig {
	/** Blocks anyone may right-click inside someone else's plot. */
	public final List<String> allowedBlocks;
	/** Entities anyone may right-click inside someone else's plot. */
	public final List<String> allowedEntities;

	private final Matcher<Block> blocks;
	private final Matcher<EntityType<?>> entities;

	public static final PlotsConfig DEFAULT = new PlotsConfig(List.of(), List.of());

	private PlotsConfig(List<String> allowedBlocks, List<String> allowedEntities) {
		this.allowedBlocks = List.copyOf(allowedBlocks);
		this.allowedEntities = List.copyOf(allowedEntities);
		this.blocks = new Matcher<>(allowedBlocks);
		this.entities = new Matcher<>(allowedEntities);
	}

	public boolean blockAllowed(BlockState state) {
		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return blocks.matches(id, tag -> state.is(TagKey.create(Registries.BLOCK, tag)));
	}

	public boolean entityAllowed(Entity entity) {
		ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
		return entities.matches(id, tag -> entity.getType().is(TagKey.create(Registries.ENTITY_TYPE, tag)));
	}

	/** Read the file, writing a commented default first if there is none. Never throws. */
	public static PlotsConfig load(Path configDir) {
		Path file = configDir.resolve("walletplots.json");
		Gson gson = new GsonBuilder().setPrettyPrinting().create();
		try {
			if (!Files.exists(file)) {
				JsonObject json = new JsonObject();
				json.addProperty("_help", "Lets non-owners right-click more inside plots. Entries: an id (minecraft:lever), "
					+ "a whole mod (create:*) or a tag (#minecraft:buttons). Waxed signs and elevators always work.");
				json.add("allowedBlocks", new JsonArray());
				json.add("allowedEntities", new JsonArray());
				Files.createDirectories(configDir);
				Files.writeString(file, gson.toJson(json));
				return DEFAULT;
			}
			JsonObject json = gson.fromJson(Files.readString(file), JsonObject.class);
			return new PlotsConfig(strings(json, "allowedBlocks"), strings(json, "allowedEntities"));
		} catch (Exception e) {
			WalletPlots.LOGGER.error("[WalletPlots] Could not read {} - using defaults: {}", file, e.toString());
			return DEFAULT;
		}
	}

	private static List<String> strings(JsonObject json, String key) {
		List<String> out = new ArrayList<>();
		if (json != null && json.has(key) && json.get(key).isJsonArray()) {
			for (JsonElement e : json.getAsJsonArray(key)) {
				if (e.isJsonPrimitive()) out.add(e.getAsString().trim());
			}
		}
		return out;
	}

	/** Ids, "mod:*" and "#tag" entries, parsed once. */
	private static final class Matcher<T> {
		private final List<ResourceLocation> ids = new ArrayList<>();
		private final List<String> namespaces = new ArrayList<>();
		private final List<ResourceLocation> tags = new ArrayList<>();

		Matcher(List<String> entries) {
			for (String entry : entries) {
				if (entry.isEmpty()) continue;
				if (entry.startsWith("#")) {
					ResourceLocation tag = ResourceLocation.tryParse(entry.substring(1));
					if (tag != null) tags.add(tag);
					else WalletPlots.LOGGER.warn("[WalletPlots] Bad tag in walletplots.json: {}", entry);
				} else if (entry.endsWith(":*")) {
					namespaces.add(entry.substring(0, entry.length() - 2));
				} else {
					ResourceLocation id = ResourceLocation.tryParse(entry);
					if (id != null) ids.add(id);
					else WalletPlots.LOGGER.warn("[WalletPlots] Bad id in walletplots.json: {}", entry);
				}
			}
		}

		boolean matches(ResourceLocation id, java.util.function.Predicate<ResourceLocation> inTag) {
			if (ids.contains(id) || namespaces.contains(id.getNamespace())) return true;
			for (ResourceLocation tag : tags) {
				if (inTag.test(tag)) return true;
			}
			return false;
		}
	}
}
