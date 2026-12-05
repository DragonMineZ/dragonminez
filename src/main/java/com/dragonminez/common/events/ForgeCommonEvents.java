package com.dragonminez.common.events;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.Reference;
import com.dragonminez.client.util.ColorUtils;
import com.dragonminez.common.alignment.NpcAlignmentRules;
import com.dragonminez.common.combat.logic.player.PlayerAttackHelper;
import com.dragonminez.common.combat.logic.player.TargetHelper;
import com.dragonminez.common.combat.logic.weapon.WeaponRegistry;
import com.dragonminez.common.combat.util.Player_DMZ;
import com.dragonminez.common.combat.weapon.WeaponAttributes;
import com.dragonminez.common.compat.WorldGuardCompat;
import com.dragonminez.common.config.ConfigManager;
import com.dragonminez.common.dragonball.DragonBallDefinitions;
import com.dragonminez.common.init.CapsuleCorpMapTrade;
import com.dragonminez.common.init.MainAttributes;
import com.dragonminez.common.init.MainEffects;
import com.dragonminez.common.init.MainEnchants;
import com.dragonminez.common.init.MainEntities;
import com.dragonminez.common.init.MainItems;
import com.dragonminez.common.init.MainVillagers;
import com.dragonminez.common.init.MainParticles;
import com.dragonminez.common.init.MainSounds;
import com.dragonminez.common.init.armor.DbzArmorTextured;
import com.dragonminez.common.init.entities.MastersEntity;
import com.dragonminez.common.init.entities.PunchMachineEntity;
import com.dragonminez.common.init.entities.ki.KiBarrierEntity;
import com.dragonminez.common.init.entities.sagas.DBSagasEntity;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.PacketRateLimiter;
import com.dragonminez.common.network.S2C.AppearanceSyncS2C;
import com.dragonminez.common.network.S2C.SyncWeaponRegistryS2C;
import com.dragonminez.common.spacepod.SpacePodDestinationRegistry;
import com.dragonminez.common.network.S2C.SyncWishesS2C;
import com.dragonminez.common.dragonball.DragonDefinitionReloadListener;
import com.dragonminez.common.wish.DragonWishRegistry;
import com.dragonminez.common.dialogue.DialogueRegistry;
import com.dragonminez.common.quest.QuestRegistry;
import com.dragonminez.common.stats.character.Cooldowns;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.util.BetaWhitelist;
import com.dragonminez.common.wish.WishManager;
import com.dragonminez.server.DMZServer;
import com.dragonminez.server.commands.DMZPermissions;
import com.dragonminez.server.commands.LocateCommand;
import com.dragonminez.server.events.DragonBallsHandler;
import com.dragonminez.server.storage.StorageManager;
import com.dragonminez.server.world.raid.RaidTypes;
import com.dragonminez.server.util.FusionLogic;
import com.dragonminez.server.world.data.DragonBallSavedData;
import com.dragonminez.server.world.dimension.*;
import com.dragonminez.server.world.npc.NPCPlacementManager;
import com.dragonminez.server.world.structure.helper.DMZStructures;
import com.dragonminez.server.world.structure.helper.StructureLocator;
import com.mojang.brigadier.ParseResults;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.*;
import net.minecraftforge.event.village.VillagerTradesEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.*;

import static com.dragonminez.common.diagnostics.JsonLoadReport.logConsoleReport;

@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ForgeCommonEvents {

	@SubscribeEvent
	public static void onVillagerTrades(VillagerTradesEvent event) {
		if (!event.getType().equals(MainVillagers.CAPSULE_CORP_ASSISTANT.get())) {
			return;
		}

		Int2ObjectMap<List<VillagerTrades.ItemListing>> trades = event.getTrades();

		trades.get(1).add(mapTrade(DMZStructures.GOKU_HOUSE, "dragonminez.goku_house",
				new ItemStack(MainItems.DINO_MEAT_COOKED.get(), 10)));
		trades.get(1).add(mapTrade(DMZStructures.ROSHI_HOUSE, "dragonminez.roshi_house",
				new ItemStack(Items.COD, 8)));

		trades.get(2).add(mapTrade(DMZStructures.PICCOLO_HOUSE, "dragonminez.piccolo_house",
				new ItemStack(Items.WATER_BUCKET, 1)));
		trades.get(2).add(mapTrade(DMZStructures.YAMCHA_HOUSE, "dragonminez.yamcha_house",
				new ItemStack(Items.BONE, 1)));

		trades.get(3).add(mapTrade(DMZStructures.KAMILOOKOUT, "dragonminez.kamilookout",
				new ItemStack(Items.SPRUCE_SAPLING, 1)));
		trades.get(3).add(mapTrade(DMZStructures.CELL_ARENA, "dragonminez.cell_arena",
				new ItemStack(MainItems.T1_RADAR_CHIP.get(), 1)));

		trades.get(4).add(mapTrade(DMZStructures.GERO_LAB, "dragonminez.gero_lab",
				new ItemStack(Items.IRON_INGOT, 16)));
		trades.get(4).add(mapTrade(DMZStructures.TRUNKS_SHIP, "dragonminez.trunks_ship",
				new ItemStack(Items.IRON_SWORD, 1)));

		trades.get(5).add(mapTrade(DMZStructures.VEGETA_POD, "dragonminez.vegeta_pod",
				new ItemStack(MainItems.RED_SCOUTER.get(), 1)));
		trades.get(5).add(mapTrade(DMZStructures.BABIDI, "dragonminez.babidi",
				new ItemStack(Items.ENDER_PEARL, 4)));
	}

	@SubscribeEvent
	public static void onMerchantInteract(PlayerInteractEvent.EntityInteract event) {
		if (event.getLevel().isClientSide()) return;
		if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
		if (!(event.getTarget() instanceof net.minecraft.world.entity.npc.AbstractVillager merchant)) return;
		try {
			if (merchant instanceof net.minecraft.world.entity.npc.Villager villager
					&& villager.getVillagerData().getProfession().equals(MainVillagers.CAPSULE_CORP_ASSISTANT.get())) {
				int level = villager.getVillagerData().getLevel();
				if (level >= 3) BABA_PALACE_MAP.ensureOffered(serverLevel, villager);
				if (level >= 3) BUDOKAI_TENKAICHI_MAP.ensureOffered(serverLevel, villager);
				if (level >= 5) BUU_HOUSE_MAP.ensureOffered(serverLevel, villager);
			}
			CapsuleCorpMapTrade.refreshStaleMapOffers(serverLevel, merchant);
		} catch (Exception ignored) {}
	}

	private static final int MAP_XP = 40;

	private static final int MAP_MAX_USES = 8;
	private static final CapsuleCorpMapTrade BABA_PALACE_MAP = mapTrade(DMZStructures.BABA_PALACE,
			"dragonminez.baba_palace", new ItemStack(Items.GLASS_BOTTLE, 6));
	private static final CapsuleCorpMapTrade BUU_HOUSE_MAP = mapTrade(DMZStructures.BUU_HOUSE,
			"dragonminez.buu_house", new ItemStack(Items.CAKE, 1));
	private static final CapsuleCorpMapTrade BUDOKAI_TENKAICHI_MAP = mapTrade(DMZStructures.BUDOKAI_TENKAICHI,
			"dragonminez.budokai_tenkaichi", new ItemStack(Items.GOLD_INGOT, 4));
	private static final float MEDI_SHELL_DAMAGE_TAKEN = 0.7F;

	private static ItemStack emptyMap() {
		return new ItemStack(Items.MAP, 1);
	}

	private static CapsuleCorpMapTrade mapTrade(ResourceKey<Structure> destination, String displayName,
			ItemStack cost) {
		return new CapsuleCorpMapTrade(emptyMap(), cost, destination, displayName,
				MapDecoration.Type.RED_X, MAP_MAX_USES, MAP_XP);
	}

	@SubscribeEvent
	public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
		String version = Reference.VERSION;
		if (version.contains("-beta") || version.contains("-alpha")) {
			Player player = event.getEntity();
			String username = player.getGameProfile().getName();

			if (!BetaWhitelist.isAllowed(username)) {
				LogUtil.error(Env.SERVER, "User {} tried to join but is not in the beta whitelist.", username);
				if (player instanceof ServerPlayer serverPlayer) {
					serverPlayer.connection.disconnect(Component.literal("""
							§c[DragonMine Z]
							
							§7You are not allowed to play this Beta/Alpha version.
							§fAre you a §cPatreon§f? Use the §cVerify here§f button to connect Discord and request access automatically.
							
							§7If you have been recently whitelisted, restart Minecraft to apply the changes!
							§7Your Minecraft nickname is: §f""" + username + """
							
							
							§eAn active internet connection is required to play, even in singleplayer, since your access is checked online.
							§8We only check your Minecraft username. No other data is collected."""));
				} else {
					throw new IllegalStateException("DMZ: User not allowed.");
				}
			}
		}

		if (event.getEntity() instanceof ServerPlayer player) {
			NetworkHandler.sendToPlayer(new SyncWishesS2C(WishManager.getAllWishes()), player);
			DragonBallsHandler.syncRadar(player.serverLevel());

			StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
				if (ConfigManager.getCombatConfig().getKillPlayersOnCombatLogout()) {
					if (data.getCooldowns().hasCooldown(Cooldowns.COMBAT)) player.kill();
				}
				endFusionIfNeeded(player);
			});

			Map<String, WeaponAttributes> stringMap = new java.util.HashMap<>();
			WeaponRegistry.registrations.forEach((k, v) -> stringMap.put(k.toString(), v));

			String jsonRegistry = new com.google.gson.Gson().toJson(stringMap);
			NetworkHandler.sendToPlayer(new SyncWeaponRegistryS2C(jsonRegistry), player);
			SpacePodDestinationRegistry.syncToPlayer(player);
		}
	}

	@SubscribeEvent
	public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			PacketRateLimiter.clear(player.getUUID());
			com.dragonminez.common.dialogue.DialogueService.clear(player.getUUID());
			com.dragonminez.common.network.C2S.CombatAttackRequestC2S.clearCombo(player.getUUID());
			com.dragonminez.common.combat.logic.player.MeleeWindupTracker.clear(player.getUUID());
			com.dragonminez.common.wish.wishes.ReCustomizeWish.clear(player.getUUID());
			com.dragonminez.server.util.BeetleFusionTracker.clear(player.getUUID());
			com.dragonminez.server.world.worldboss.WorldBossManager.onPlayerLogout(player);
			StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
				if (ConfigManager.getCombatConfig().getKillPlayersOnCombatLogout()) {
					if (data.getCooldowns().hasCooldown(Cooldowns.COMBAT)) player.kill();
				}
				endFusionIfNeeded(player);
				com.dragonminez.common.racial.RacialRegistry.forPlayer(data).ifPresent(ability ->
						ability.onLogout(new com.dragonminez.common.racial.RacialContext(player, data)));
			});
		}
	}

	@SubscribeEvent
	public static void onPlayerDeath(LivingDeathEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			DragonBallsHandler.syncRadar(player.serverLevel());
			StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
				endFusionIfNeeded(player);

				data.getStatus().setDeathCount(data.getStatus().getDeathCount() + 1);
				if (ConfigManager.getServerConfig().getWorldGen().getOtherworldActive()) {
					if (data.getStatus().getTempReturnTimer() > 0) {
						com.dragonminez.server.util.BabaReviveService.markRetryAfterDay(player, data);
					} else if (data.getStatus().isAlive()) {
						int cooldownSeconds = ConfigManager.getServerConfig().getGameplay().getReviveCooldownSeconds();
						if (ConfigManager.getServerConfig().getGameplay().getBabaHardcoreEnabled()) {
							double growth = ConfigManager.getServerConfig().getGameplay().getBabaHardcoreCooldownGrowth();
							cooldownSeconds = (int) Math.round(cooldownSeconds * (1.0 + growth * Math.max(0, data.getStatus().getDeathCount() - 1)));
						}
						data.getCooldowns().addCooldown(Cooldowns.REVIVE_BABA, cooldownSeconds * 20);
					}
					com.dragonminez.server.util.BabaReviveService.requestSpiritArrival(player);
					data.getStatus().setTempReturnTimer(0);
					data.getCooldowns().removeCooldown(Cooldowns.BABA_KNOCKOUT);
					data.getCooldowns().removeCooldown(Cooldowns.BABA_AGGRO_GRACE);
					if (data.getStatus().isHasCreatedCharacter()) data.getStatus().setAlive(false);
					if (!data.getStatus().isInKaioPlanet()) data.getStatus().setInKaioPlanet(true);
				}

				if (data.getSkills().hasSkill("kaioken") && data.getSkills().isSkillActive("kaioken"))
					data.getSkills().setSkillActive("kaioken", false);
				data.getCooldowns().removeCooldown(Cooldowns.COMBAT);
				data.getCharacter().clearActiveForm(player);
				data.getCharacter().clearActiveStackForm(player);
				data.getEffects().removeAllEffects();
				data.getSecondaryStatEffects().clear();
				player.refreshDimensions();
			});
		}
	}

	@SubscribeEvent
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			player.refreshDimensions();
		}
	}

	@SubscribeEvent
	public static void onGamemodeChange(PlayerEvent.PlayerChangeGameModeEvent event) {
		if (event.getEntity() instanceof ServerPlayer player && event.getNewGameMode() != GameType.SPECTATOR) {
			StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> endFusionIfNeeded(player));
		}
	}

	@SubscribeEvent
	public static void onBlockBreak(BlockEvent.BreakEvent event) {
		if (event.getPlayer() instanceof ServerPlayer player) {
			StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
				if (data.getStatus().isBlocking()) event.setCanceled(true);
			});
		}
	}

	public static double getCriticalChance(Player player) {
		double chance = player.getAttributeValue(MainAttributes.CRIT_CHANCE.get());
		int chanceLevel = player.getMainHandItem().getEnchantmentLevel(MainEnchants.CRIT_CHANCE.get());
		if (chanceLevel > 0) chance += (chanceLevel * 0.05D);
		DMZEvent.CritChanceEvent event = new DMZEvent.CritChanceEvent(player, chance);
		MinecraftForge.EVENT_BUS.post(event);
		return event.getChance();
	}

	public static double getCriticalDamage(Player player) {
		double multiplier = player.getAttributeValue(MainAttributes.CRIT_DAMAGE.get());
		int damageLevel = player.getMainHandItem().getEnchantmentLevel(MainEnchants.CRIT_DAMAGE.get());
		if (damageLevel > 0) multiplier += (damageLevel * 0.05D);
		return multiplier;
	}

	@SubscribeEvent
	public static void onPlayerAttack(AttackEntityEvent event) {
		Entity target = event.getTarget();
		Player attacker = event.getEntity();
		Level level = attacker.level();

		if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
			TargetHelper.Relation relation = TargetHelper.getRelation(attacker, target);
			boolean approved = TargetHelper.isApprovedMeleeTarget(target);
			Entity hittable = TargetHelper.resolveHittable(target);
			if (!approved && hittable instanceof LivingEntity && !(hittable instanceof ArmorStand)
					&& PlayerAttackHelper.getCurrentAttack(attacker, 0) != null) {
				event.setCanceled(true);
				return;
			}
			if (!approved && !TargetHelper.canAttack(attacker, target, attacker.distanceTo(target) + 1.0D)) {
				event.setCanceled(true);
				return;
			}
			TargetHelper.onSuccessfulAttack(attacker, target, relation);

			double chance = getCriticalChance(attacker);
			boolean isCrit = ((Player_DMZ) attacker).rollAndGetCriticalStatus(chance);

			boolean isValidTarget = false;
			if (target instanceof ServerPlayer targetPlayer) {
				isValidTarget = StatsProvider.get(StatsCapability.INSTANCE, targetPlayer)
						.map(targetData -> !targetData.getStatus().isBlocking() && !targetPlayer.isCreative())
						.orElse(false);
			} else if (!(target instanceof MastersEntity) && !target.isInvulnerable() && !(target instanceof PunchMachineEntity)) {
				isValidTarget = true;
			}

			if (isValidTarget) {
				double x = target.getX();
				double y = target.getY() + (target.getBbHeight() * 0.65);
				double z = target.getZ();
				float[] rgb = ColorUtils.rgbIntToFloat(0xFFFFFF);

				if (isCrit) {
				}
				else serverLevel.sendParticles(MainParticles.PUNCH_PARTICLE.get(), x, y, z, 0, rgb[0], rgb[1], rgb[2], 1.0);
			}

			if (isCrit) {
				RegistryObject<SoundEvent>[] sonidosCritico = new RegistryObject[]{
						MainSounds.CRITICO1, MainSounds.CRITICO2
				};
				int indiceRandom = level.random.nextInt(sonidosCritico.length);
				SoundEvent sonidoCritico = sonidosCritico[indiceRandom].get();
				attacker.playNotifySound(sonidoCritico, SoundSource.PLAYERS, 1.0F, 1.0F);
			} else if (attacker.getMainHandItem() == ItemStack.EMPTY || attacker.getMainHandItem().is(Items.AIR)) {
				RegistryObject<SoundEvent>[] sonidosGolpe = new RegistryObject[]{
						MainSounds.GOLPE1,
						MainSounds.GOLPE2,
						MainSounds.GOLPE3,
						MainSounds.GOLPE4,
						MainSounds.GOLPE5,
						MainSounds.GOLPE6
				};

				int indiceRandom = level.random.nextInt(sonidosGolpe.length);
				SoundEvent sonidoElegido = sonidosGolpe[indiceRandom].get();
				attacker.playNotifySound(sonidoElegido, SoundSource.PLAYERS, 1.0F, 1.0F);
			}
		}
	}

	@SubscribeEvent
	public static void onMeleeCriticalHit(CriticalHitEvent event) {
		Player player = event.getEntity();
		if (player == null || player.level().isClientSide) return;

		double chance = getCriticalChance(player);
		boolean isCrit = ((Player_DMZ) player).rollAndGetCriticalStatus(chance);

		if (isCrit) {
			event.setDamageModifier((float) getCriticalDamage(player));
			event.setResult(Event.Result.ALLOW);
		} else event.setResult(Event.Result.DENY);
	}

	@SubscribeEvent
	public static void onRangedCriticalHit(LivingHurtEvent event) {
		if (event.getSource().getDirectEntity() instanceof AbstractArrow && event.getSource().getEntity() instanceof Player player) {
			if (player.level().isClientSide) return;

			double chance = getCriticalChance(player);
			boolean isCrit = ((Player_DMZ) player).rollAndGetCriticalStatus(chance);

			if (isCrit) event.setAmount((float) (event.getAmount() * getCriticalDamage(player)));
		}
	}

	@SubscribeEvent
	public static void suppressVanillaCritSounds(PlayLevelSoundEvent.AtPosition event) {
		if (event.getSound() == SoundEvents.PLAYER_ATTACK_CRIT) event.setCanceled(true);
	}

	private static final UUID WEAPON_CRIT_CHANCE_UUID = UUID.fromString("c37e2055-7783-4559-b18a-1b3e6f5a0410");
	private static final UUID WEAPON_CRIT_DAMAGE_UUID = UUID.fromString("496f2714-a61f-41e2-aed5-265e7fa0e0fa");

	@SubscribeEvent
	public static void attachDynamicWeaponAttributes(ItemAttributeModifierEvent event) {
		if (event.getSlotType() == EquipmentSlot.MAINHAND) {
			ItemStack stack = event.getItemStack();

			WeaponAttributes attributes = WeaponRegistry.getAttributes(stack);

			if (attributes != null) {
				double weaponCritChance = attributes.getSafeCritChance();
				double weaponCritDamage = attributes.getSafeCritDamage();

				if (weaponCritChance > 0.0D) {
					event.addModifier(MainAttributes.CRIT_CHANCE.get(), new AttributeModifier(
							WEAPON_CRIT_CHANCE_UUID,
							"Weapon innate crit chance",
							weaponCritChance,
							AttributeModifier.Operation.ADDITION
					));
				}

				if (weaponCritDamage > 0.0D) {
					event.addModifier(MainAttributes.CRIT_DAMAGE.get(), new AttributeModifier(
							WEAPON_CRIT_DAMAGE_UUID,
							"Weapon innate crit damage",
							weaponCritDamage,
							AttributeModifier.Operation.ADDITION
					));
				}
			}
		}
	}

	private static String fusionDisplayName(Player player) {
		return StatsProvider.get(StatsCapability.INSTANCE, player)
				.map(data -> data.getStatus().isFused() ? data.getStatus().getFusionName() : "")
				.filter(name -> name != null && !name.isEmpty())
				.orElse(null);
	}

	@SubscribeEvent
	public static void onPlayerNameFormat(PlayerEvent.NameFormat event) {
		String fusionName = fusionDisplayName(event.getEntity());
		if (fusionName != null) event.setDisplayname(Component.literal(fusionName));
	}

	@SubscribeEvent
	public static void onPlayerTabListNameFormat(PlayerEvent.TabListNameFormat event) {
		String fusionName = fusionDisplayName(event.getEntity());
		if (fusionName != null) event.setDisplayName(Component.literal(fusionName));
	}

	@SubscribeEvent
	public static void onPlayerChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) DragonBallsHandler.syncRadarForPlayer(player);
	}

	@SubscribeEvent
	public static void onServerAboutToStart(net.minecraftforge.event.server.ServerAboutToStartEvent event) {
		if (!event.getServer().isDedicatedServer()) ConfigManager.reload();
		com.dragonminez.server.world.worldboss.WorldBossManager.detectWipedDimensions(event.getServer());
		if (ConfigManager.getServerConfig().getWorldGen().getOtherworldActive()) {
			OtherworldRegionLoader.loadPreGeneratedRegions(event.getServer());
		}

		com.dragonminez.server.world.structure.helper.VillagePoolInjector.injectAll(event.getServer());
	}

	@SubscribeEvent
	public static void onServerStarting(ServerStartingEvent event) {
		StorageManager.init();
		BetaWhitelist.reload();
		RaidTypes.reload(ConfigManager.getRaids());
		WishManager.loadWishes(event.getServer());
		DMZPermissions.init();
		QuestRegistry.loadAll(event.getServer());
		DialogueRegistry.loadAll(event.getServer());
		NpcAlignmentRules.load(event.getServer());
		NPCPlacementManager.load(event.getServer());
		com.dragonminez.server.world.worldboss.WorldBossManager.resetLairsInWipedDimensions(event.getServer());

		WorldGuardCompat.init();

		if (ConfigManager.getServerConfig().getWorldGen().getGenerateDragonBalls()) {
			for (var definition : DragonBallDefinitions.getBallSets()) {
				if (!definition.isNaturalSpawn()) continue;
				ServerLevel targetLevel = DragonBallsHandler.getHomeLevel(event.getServer(), definition);
				if (targetLevel == null) continue;
				DragonBallSavedData data = DragonBallSavedData.get(targetLevel);
				if (!data.isFirstSpawnComplete(definition.getId())) {
					DragonBallsHandler.scatterDragonBalls(targetLevel, definition.getId());
					LogUtil.info(Env.COMMON, "First DragonBalls Spawn setup for set: " + definition.getId());
				} else {
					DragonBallsHandler.topUpCopies(targetLevel, definition.getId());
				}
			}
		} else {
			LogUtil.info(Env.COMMON, "DragonBalls generation is disabled in the config.");
		}
		logConsoleReport();
	}

	@SubscribeEvent
	public static void onServerStarted(ServerStartedEvent event) {
		com.dragonminez.server.world.structure.placement.StructureSpawnPlanner.precomputeAndWait(event.getServer());

		ServerLevel otherworld = event.getServer().getLevel(OtherworldDimension.OTHERWORLD_KEY);

		if (otherworld != null) {
			LogUtil.info(Env.SERVER, "ServerStartedEvent: Attempting to load Otherworld regions, double-checking dimension presence.");
			OtherworldRegionLoader.loadPreGeneratedRegions(event.getServer());
		}
		NPCPlacementManager.spawnForLoadedLevels(event.getServer());
	}

	@SubscribeEvent
	public static void onLevelTick(TickEvent.LevelTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		if (!(event.level instanceof ServerLevel serverLevel)) return;
		try {
			com.dragonminez.server.world.npc.StructureNpcs.tick(serverLevel);
		} catch (RuntimeException e) {
			LogUtil.error(Env.SERVER, "StructureNpcs tick failed in {}", serverLevel.dimension().location(), e);
		}
		try {
			com.dragonminez.server.world.structure.placement.StructureRepairManager.tick(serverLevel);
			com.dragonminez.server.world.tournament.Tournament.Manager.tick(serverLevel);
			com.dragonminez.server.world.worldboss.WorldBossManager.tick(serverLevel);
			com.dragonminez.server.world.dimension.OtherworldTournamentGrounds.tick(serverLevel);
		} catch (Throwable ignored) {
		}
	}

	@SubscribeEvent
	public static void onLevelUnload(LevelEvent.Unload event) {
		if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
		com.dragonminez.server.world.npc.StructureNpcs.onLevelUnload(serverLevel);
		try {
			com.dragonminez.server.world.structure.placement.StructureRepairManager.onLevelUnload(serverLevel);
		} catch (Throwable ignored) {
		}
	}

	@SubscribeEvent
	public static void onStructureEntityJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel level
				&& com.dragonminez.server.world.structure.fitted.FittedTemplatePiece.hasTwin(level, event.getEntity())) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent
	public static void onChunkLoad(ChunkEvent.Load event) {
		if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
		if (!(event.getChunk() instanceof LevelChunk chunk)) return;
		try {
			com.dragonminez.server.world.structure.placement.StructureRepairManager.onChunkLoad(serverLevel, chunk);
		} catch (Throwable ignored) {
		}
		try {
			com.dragonminez.server.world.npc.StructureNpcs.onChunkLoad(serverLevel, chunk);
		} catch (RuntimeException e) {
			LogUtil.error(Env.SERVER, "StructureNpcs chunk hook failed at {}", chunk.getPos(), e);
		}
	}

	@SubscribeEvent
	public static void onLevelLoad(LevelEvent.Load event) {
		if (event.getLevel() instanceof ServerLevel serverLevel) {
			try {
				com.dragonminez.server.world.structure.placement.StructureSpawnPlanner.onLevelLoad(serverLevel);
			} catch (Throwable ignored) {
			}

			if (serverLevel.dimension().equals(OtherworldDimension.OTHERWORLD_KEY)) {
				LogUtil.info(Env.SERVER, "LevelEvent.Load: Detected Otherworld dimension load, attempting to load regions.");
				OtherworldRegionLoader.loadPreGeneratedRegions(serverLevel.getServer());
			}
		}
	}

	@SubscribeEvent
	public void onServerStopping(ServerStoppingEvent event) {
		StorageManager.shutdown();
		com.dragonminez.server.world.structure.placement.StructureSpawnPlanner.reset();
		com.dragonminez.server.world.tournament.Tournament.Manager.reset();
		com.dragonminez.server.world.structure.placement.StructureRepairManager.reset();
	}

	@SubscribeEvent
	public static void onRegisterCommands(RegisterCommandsEvent event) {
		DMZServer.registerCommands(event.getDispatcher());
	}

	@SubscribeEvent
	public static void onLocateCommand(CommandEvent event) {
		try {
			ParseResults<CommandSourceStack> parse = event.getParseResults();
			var nodes = parse.getContext().getNodes();
			if (nodes.size() < 3) return;
			if (!nodes.get(0).getNode().getName().equals("locate")) return;
			if (!nodes.get(1).getNode().getName().equals("structure")) return;

			String argument = nodes.get(2).getRange().get(parse.getReader().getString());
			if (argument.isEmpty() || argument.charAt(0) == '#') return;

			ResourceLocation id = ResourceLocation.tryParse(argument);
			if (id == null || !id.getNamespace().equals(Reference.MOD_ID)) return;

			CommandSourceStack source = parse.getContext().getSource();
			ResourceKey<Structure> key = ResourceKey.create(Registries.STRUCTURE, id);

			if (!StructureLocator.usesCustomPlacement(source.getLevel(), key)) return;

			event.setCanceled(true);
			LocateCommand.locate(source, key);
		} catch (Exception ignored) {}
	}

	@SubscribeEvent
	public static void onMobSpawn(MobSpawnEvent.FinalizeSpawn event) {
		Mob mob = event.getEntity();
		MobCategory category = mob.getType().getCategory();
		if (category != MobCategory.MONSTER && category != MainEntities.WILD_ENEMY) return;
		if (mob.level().dimension().equals(HTCDimension.HTC_KEY)) return;

		List<MastersEntity> masters = mob.level().getEntitiesOfClass(MastersEntity.class, new AABB(mob.blockPosition()).inflate(80));
		if (masters.isEmpty()) return;

		try {
			event.setSpawnCancelled(true);
		} catch (Throwable ignored) {}
		event.setResult(Event.Result.DENY);
	}

	@SubscribeEvent
	public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}

		if (event.getSlot() != EquipmentSlot.CHEST) {
			return;
		}

		ItemStack newStack = event.getTo();

		StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(stats -> {

			boolean shouldBeArmored = false;

			if (!newStack.isEmpty() && newStack.getItem() instanceof ArmorItem) {
				boolean isVanilla = ForgeRegistries.ITEMS.getKey(newStack.getItem()).getNamespace().equals("minecraft");
				boolean isDbzArmor = newStack.getItem() instanceof DbzArmorTextured;

				if (!isVanilla && !isDbzArmor) {
					shouldBeArmored = true;
				}
			}
			if (stats.getCharacter().getArmored() != shouldBeArmored) {
				stats.getCharacter().setArmored(shouldBeArmored);
				NetworkHandler.sendToTrackingEntityAndSelf(new AppearanceSyncS2C(player), player);
			}
		});
	}

	@SubscribeEvent
	public static void onLivingAttack(LivingAttackEvent event) {
		LivingEntity victim = event.getEntity();
		if (isCharacterCreationProtected(victim)) {
			event.setCanceled(true);
			return;
		}
		if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
		if (!(victim instanceof Player) && !(victim instanceof DBSagasEntity)) return;

		AABB searchArea = victim.getBoundingBox().inflate(3.0D);
		List<KiBarrierEntity> barriers = victim.level().getEntitiesOfClass(KiBarrierEntity.class, searchArea);

		for (KiBarrierEntity barrier : barriers) {
			if (barrier.isActive() && barrier.protects(victim)) {
				event.setCanceled(true);
				barrier.absorbDamage(event.getAmount(), event.getSource().getEntity());
				MinecraftForge.EVENT_BUS.post(new DMZEvent.BarrierAbsorbEvent(barrier.getOwner(), victim,
						event.getSource().getEntity(), event.getAmount()));
				return;
			}
		}
	}

	@SubscribeEvent
	public static void onLivingDamage(LivingDamageEvent event) {
		if (isCharacterCreationProtected(event.getEntity())) {
			event.setCanceled(true);
			return;
		}
		if (event.getEntity().hasEffect(MainEffects.MEDI_SHELL.get())) {
			event.setAmount(event.getAmount() * MEDI_SHELL_DAMAGE_TAKEN);
		}
	}

	private static boolean isCharacterCreationProtected(LivingEntity entity) {
		if (!ConfigManager.getServerConfig().getGameplay().getForceCharacterCreation()) return false;
		if (!(entity instanceof ServerPlayer player)) return false;
		final boolean[] protectedPlayer = {false};
		StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
			if (!data.getStatus().isHasCreatedCharacter()) protectedPlayer[0] = true;
		});
		return protectedPlayer[0];
	}

	public static void endFusionIfNeeded(ServerPlayer player) {
		StatsProvider.get(StatsCapability.INSTANCE, player).ifPresent(data -> {
			if (data.getStatus().isFused() || data.getStatus().getFusionPartnerUUID() != null) {
				UUID partnerUUID = data.getStatus().getFusionPartnerUUID();
				if (partnerUUID != null) {
					ServerPlayer partner = player.getServer().getPlayerList().getPlayer(partnerUUID);
					StatsData partnerData = partner != null ? StatsProvider.get(StatsCapability.INSTANCE, partner).orElse(null) : null;
					boolean linked = partnerData != null && player.getUUID().equals(partnerData.getStatus().getFusionPartnerUUID());
					if (linked) {
						if (!partner.isDeadOrDying()) partner.kill();
						FusionLogic.endFusion(partner, partnerData, true);
					}
				}
				FusionLogic.endFusion(player, data, true);
			}
		});
	}

	@SubscribeEvent
	public static void onAddReloadListeners(AddReloadListenerEvent event) {
		event.addListener(SpacePodDestinationRegistry.INSTANCE);
		event.addListener(DragonDefinitionReloadListener.INSTANCE);
		event.addListener(DragonWishRegistry.INSTANCE);
		event.addListener(com.dragonminez.common.training.RhythmChartRegistry.INSTANCE);
		event.addListener(com.dragonminez.server.world.npc.StructureNpcs.INSTANCE);
		event.addListener(new SimplePreparableReloadListener<Void>() {
			@Override
			protected Void prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
				return null;
			}

			@Override
			protected void apply(Void dummy, ResourceManager resourceManager, ProfilerFiller profiler) {
				WeaponRegistry.loadAttributes(resourceManager);
			}
		});
		// Raids and tournaments are data like any other: a pack shipping
		// data/<namespace>/raids/<id>.json is picked up by /reload and layered over the config
		// folder (ConfigManager.applyDatapackDefinitions).
		event.addListener(new SimplePreparableReloadListener<Void>() {
			@Override
			protected Void prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
				return null;
			}

			@Override
			protected void apply(Void dummy, ResourceManager resourceManager, ProfilerFiller profiler) {
				ConfigManager.applyDatapackDefinitions(resourceManager);
				// RaidTypes only refreshes on ServerStarting and via /dmzreload, so a raid the
				// pack just added would otherwise show up in getRaids() yet never spawn.
				RaidTypes.reload(ConfigManager.getRaids());
			}
		});
	}

	@SubscribeEvent
	public static void onHandSwap(LivingSwapItemsEvent.Hands event) {
		if (event.getEntity() instanceof Player player) {
			var offHandStack = player.getOffhandItem();
			event.setItemSwappedToOffHand(player.getMainHandItem());
			event.setItemSwappedToMainHand(offHandStack);
		}
	}
}
