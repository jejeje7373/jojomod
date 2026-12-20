package com.jojo.mod.cinematic;

import com.jojo.mod.JojoMod;
import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantDialogueBank;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.SbrRaceManager;
import com.jojo.mod.mob.SbrStableMasterEntity;
import com.jojo.mod.mob.StevenSteelEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2CRaceCinematicPacket;
import com.jojo.mod.network.S2CRaceFinaleStartPacket;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.race.RaceManager;
import com.jojo.mod.race.RaceType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskManager;
import com.jojo.mod.stand.tusk.TuskRuntime;
import com.jojo.mod.stand.tusk.TuskSoundManager;
import com.jojo.mod.worldgen.SbrVillageRuntimeUpgrader;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Orquestador server-side de las cinemáticas nativas de la carrera Steel Ball Run
 * (sin dependencia de CMDCam ni mods externos).
 *
 * <p>Gestiona triggers, idempotencia, proteccion del jugador, spawneo/movimiento
 * de entidades y sincronizacion con el motor de camara cliente
 * ({@link com.jojo.mod.client.camera.RaceCutsceneCamera}).
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class RaceCinematicManager {
   public enum SceneType {
      SCENE_1,
      SCENE_2,
      RACE_START,
      VILLAGE_ARRIVAL,
      GYRO_MEET,
      SILAS_BETRAYAL,
      START_VILLAGE_DISCOVERY,
      TUSK_ACT2_EVOLUTION,
      TUSK_ACT3_EVOLUTION,
      TUSK_ACT1_EVOLUTION,
      RACE_FINISH
   }

   private record RiderPair(UUID horseUuid, UUID riderUuid, Vec3 destPos) {
   }

   private static final class LingeringRacerGroup {
      private final ResourceKey<Level> dimension;
      private final List<RiderPair> pairs;
      private int ticksLeft;

      private LingeringRacerGroup(ResourceKey<Level> dimension, List<RiderPair> pairs, int ticksLeft) {
         this.dimension = dimension;
         this.pairs = pairs;
         this.ticksLeft = ticksLeft;
      }
   }

   private record Scene1Layout(Vec3 villageAnchor, Vec3 destCenter, Vec3 spawnCenter) {
   }

   private record Scene2Layout(Vec3 campfirePos, Vec3 yefriSpawnPos) {
   }

   private static final class ActiveCinematic {
      private final SceneType scene;
      private final UUID playerUuid;
      private final ResourceKey<Level> dimension;
      private final int totalDurationTicks;
      private final boolean wasCombatMode;
      private final boolean pausedCombatMode;
      @Nullable
      private final Vec3 lockedPlayerPos;
      private final Vec3 campfirePos;
      private final Vec3 yefriSpawnPos;
      private final List<RiderPair> scene1Riders = new ArrayList<>();
      private final List<UUID> cheeringHabitants = new ArrayList<>();
      @Nullable
      private BlockPos startGatePos;
      @Nullable
      private UUID focusNpcUuid;
      @Nullable
      private Vec3 travelDir;
      private float lockedYaw;
      @Nullable
      private UUID cinematicHorseUuid;
      private boolean temporaryCinematicHorse;
      @Nullable
      private UUID cinematicHoleUuid;
      private boolean tuskPhaseTriggered;
      private boolean tuskEmergeTriggered;
      private boolean firingRight = true;
      private int elapsedTicks;
      private boolean yefriSpawned;
      private UUID yefriUuid;
      private final List<UUID> finaleHorseUuids = new ArrayList<>();
      private final List<UUID> finaleRiderUuids = new ArrayList<>();
      private final double[] finaleLaneY = new double[6];
      private int finalWinnerSlot = 0;
      private String finalWinnerName = "Johnny";
      private float finaleStartSeconds = 0.0F;
      private boolean forcedByCommand = false;
      private RaceFinaleSpline finaleSpline;

      private ActiveCinematic(
         SceneType scene,
         UUID playerUuid,
         ResourceKey<Level> dimension,
         int totalDurationTicks,
         boolean wasCombatMode,
         @Nullable Vec3 lockedPlayerPos,
         Vec3 campfirePos,
         Vec3 yefriSpawnPos
      ) {
         this(scene, playerUuid, dimension, totalDurationTicks, wasCombatMode, true, lockedPlayerPos, campfirePos, yefriSpawnPos);
      }

      private ActiveCinematic(
         SceneType scene,
         UUID playerUuid,
         ResourceKey<Level> dimension,
         int totalDurationTicks,
         boolean wasCombatMode,
         boolean pausedCombatMode,
         @Nullable Vec3 lockedPlayerPos,
         Vec3 campfirePos,
         Vec3 yefriSpawnPos
      ) {
         this.scene = scene;
         this.playerUuid = playerUuid;
         this.dimension = dimension;
         this.totalDurationTicks = totalDurationTicks;
         this.wasCombatMode = wasCombatMode;
         this.pausedCombatMode = pausedCombatMode;
         this.lockedPlayerPos = lockedPlayerPos;
         this.campfirePos = campfirePos;
         this.yefriSpawnPos = yefriSpawnPos;
      }
   }

   private static final Map<UUID, ActiveCinematic> ACTIVE_CINEMATICS = new ConcurrentHashMap<>();
   private static final Set<UUID> CINEMATIC_ACTOR_UUIDS = ConcurrentHashMap.newKeySet();
   private static final List<LingeringRacerGroup> LINGERING_RACERS = new ArrayList<>();

   private RaceCinematicManager() {
   }

   public static boolean isInCinematic(Player player) {
      return player != null && ACTIVE_CINEMATICS.containsKey(player.getUUID());
   }

   public static boolean isCinematicActor(Entity entity) {
      return entity != null && CINEMATIC_ACTOR_UUIDS.contains(entity.getUUID());
   }

   // =========================================================================
   // TRIGGERS DE ESCENA 1: INTERCEPCION DE CAMA DE NOCHE
   // =========================================================================

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onBedRightClick(RightClickBlock event) {
      if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) {
         return;
      }
      if (!(event.getEntity() instanceof ServerPlayer player)) {
         return;
      }

      ServerLevel level = player.serverLevel();
      if (!level.dimension().equals(RaceCinematicConfig.TARGET_DIMENSION)) {
         return;
      }

      BlockState state = level.getBlockState(event.getPos());
      if (!state.is(BlockTags.BEDS)) {
         return;
      }

      if (isInCinematic(player)) {
         event.setCanceled(true);
         event.setCancellationResult(InteractionResult.SUCCESS);
         return;
      }

      if (!isWithinScene1Time(level)) {
         return;
      }

      if (RaceCinematicConfig.USE_FIXED_MAP_COORDINATES
         && !isWithinVillageArea(player.position(), Vec3.atCenterOf(event.getPos()))) {
         return;
      }

      if (isSceneCompleted(level, player, SceneType.SCENE_1)) {
         return;
      }

      // Interceptar y cancelar el sueno para no acostarse ni pasar al dia
      event.setCanceled(true);
      event.setCancellationResult(InteractionResult.SUCCESS);
      startScene1(player, event.getPos(), false);
   }

   @SubscribeEvent(
      priority = EventPriority.HIGH
   )
   public static void onPlayerSleepInBed(PlayerSleepInBedEvent event) {
      if (!(event.getEntity() instanceof ServerPlayer player)) {
         return;
      }

      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
         return;
      }

      if (!level.dimension().equals(RaceCinematicConfig.TARGET_DIMENSION)) {
         return;
      }

      if (!isWithinScene1Time(level)) {
         return;
      }

      if (RaceCinematicConfig.USE_FIXED_MAP_COORDINATES
         && !isWithinVillageArea(player.position(), Vec3.atCenterOf(event.getPos()))) {
         return;
      }

      if (isSceneCompleted(level, player, SceneType.SCENE_1)) {
         return;
      }

      event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
      startScene1(player, event.getPos(), false);
   }

   // =========================================================================
   // TICK GLOBAL: CINEMATICAS ACTIVAS + TRIGGER DE ESCENA 2 (HOGUERA)
   // =========================================================================

   @SubscribeEvent
   public static void onServerTick(ServerTickEvent event) {
      if (event.phase != Phase.END || event.getServer() == null) {
         return;
      }

      MinecraftServer server = event.getServer();
      tickActiveCinematics(server);
      tickLingeringRacers(server);

      if (server.getTickCount() % 5 == 0) {
         checkScene2Triggers(server);
      }
      if (server.getTickCount() % 10 == 0) {
         checkGyroMeetTriggers(server);
         checkStartVillageDiscoveryTriggers(server);
      }
   }

   private static void checkStartVillageDiscoveryTriggers(MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!player.isAlive() || isInCinematic(player)) {
            continue;
         }
         ServerLevel level = player.serverLevel();
         if (!level.dimension().equals(RaceCinematicConfig.TARGET_DIMENSION)) {
            continue;
         }
         if (isSceneCompleted(level, player, SceneType.START_VILLAGE_DISCOVERY)) {
            continue;
         }
         List<StevenSteelEntity> stevens = level.getEntitiesOfClass(StevenSteelEntity.class, player.getBoundingBox().inflate(54.0));
         if (!stevens.isEmpty()) {
            startStartVillageDiscoveryCinematic(player, stevens.get(0).position());
            continue;
         }
         List<SbrStableMasterEntity> masters = level.getEntitiesOfClass(SbrStableMasterEntity.class, player.getBoundingBox().inflate(48.0));
         if (!masters.isEmpty()) {
            startStartVillageDiscoveryCinematic(player, masters.get(0).position());
         }
      }
   }

   private static void checkGyroMeetTriggers(MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!player.isAlive() || isInCinematic(player)) {
            continue;
         }
         ServerLevel level = player.serverLevel();
         if (!level.dimension().equals(RaceCinematicConfig.TARGET_DIMENSION)) {
            continue;
         }
         if (isSceneCompleted(level, player, SceneType.GYRO_MEET)) {
            continue;
         }
         List<GyroZeppeliEntity> gyros = level.getEntitiesOfClass(GyroZeppeliEntity.class, player.getBoundingBox().inflate(7.5));
         if (!gyros.isEmpty()) {
            startGyroMeetCinematic(player, gyros.get(0));
         }
      }
   }

   private static void checkScene2Triggers(MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         if (!player.isAlive() || isInCinematic(player)) {
            continue;
         }

         ServerLevel level = player.serverLevel();
         if (!level.dimension().equals(RaceCinematicConfig.TARGET_DIMENSION)) {
            continue;
         }

         if (!isWithinScene2Time(level)) {
            continue;
         }

         if (!isPlayerSitting(player)) {
            continue;
         }

         if (isSceneCompleted(level, player, SceneType.SCENE_2)) {
            continue;
         }

         if (RaceCinematicConfig.USE_FIXED_MAP_COORDINATES) {
            if (!isWithinCampfireArea(player.position())) {
               continue;
            }
            startScene2(player, null, false);
         } else {
            BlockPos nearestCampfire = findNearestCampfire(
               level,
               player.blockPosition(),
               RaceCinematicConfig.CAMPFIRE_RADIUS,
               RaceCinematicConfig.REQUIRE_LIT_CAMPFIRE
            );
            if (nearestCampfire != null) {
               startScene2(player, nearestCampfire, false);
            }
         }
      }
   }

   // =========================================================================
   // INICIO Y EJECUCION DE ESCENA 1
   // =========================================================================

   private static void startScene1(ServerPlayer player, @Nullable BlockPos bedPos, boolean forcedByCommand) {
      ServerLevel level = player.serverLevel();
      if (!forcedByCommand && isSceneCompleted(level, player, SceneType.SCENE_1)) {
         return;
      }

      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.SCENE_1);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE1_DURATION_TICKS);
      Scene1Layout layout = resolveScene1Layout(level, player, bedPos);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.SCENE_1,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE1_DURATION_TICKS,
         wasCombatMode,
         player.isPassenger() ? null : player.position(),
         Vec3.ZERO,
         Vec3.ZERO
      );

      int[] horseIds = spawnScene1Riders(level, active, layout.spawnCenter(), layout.destCenter());
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)1,
            RaceCinematicConfig.SCENE1_DURATION_TICKS,
            layout.villageAnchor(),
            layout.destCenter(),
            layout.spawnCenter(),
            horseIds[0],
            horseIds[1],
            horseIds[2]
         )
      );

      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.85F, 0.9F);
      level.playSound(
         null,
         layout.spawnCenter().x,
         layout.spawnCenter().y,
         layout.spawnCenter().z,
         SoundEvents.HORSE_ANGRY,
         SoundSource.HOSTILE,
         1.2F,
         0.95F
      );

      JojoMod.LOGGER.info(
         "[RaceCinematic] Escena 1 nativa iniciada para {} ({} ticks, {} jinetes)",
         player.getScoreboardName(),
         RaceCinematicConfig.SCENE1_DURATION_TICKS,
         active.scene1Riders.size()
      );
   }

   private static Scene1Layout resolveScene1Layout(ServerLevel level, ServerPlayer player, @Nullable BlockPos bedPos) {
      if (RaceCinematicConfig.USE_FIXED_MAP_COORDINATES) {
         return new Scene1Layout(
            new Vec3(RaceCinematicConfig.VILLAGE_CENTER_X, RaceCinematicConfig.VILLAGE_CENTER_Y, RaceCinematicConfig.VILLAGE_CENTER_Z),
            new Vec3(RaceCinematicConfig.RIDERS_DEST_X, RaceCinematicConfig.RIDERS_DEST_Y, RaceCinematicConfig.RIDERS_DEST_Z),
            new Vec3(RaceCinematicConfig.RIDERS_SPAWN_X, RaceCinematicConfig.RIDERS_SPAWN_Y, RaceCinematicConfig.RIDERS_SPAWN_Z)
         );
      }

      Vec3 origin = bedPos != null ? Vec3.atCenterOf(bedPos) : player.position();
      double groundY = findSafeSurfaceY(level, Mth.floor(origin.x), Mth.floor(origin.z), Mth.floor(origin.y));
      double aerialBaseY = Math.max(
         groundY,
         (double)level.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(origin)).getY()
      );
      Vec3 villageAnchor = new Vec3(origin.x, aerialBaseY, origin.z);

      Vec3 bestDest = null;
      Vec3 bestSpawn = null;
      double bestScore = -1.0E9;

      for (int i = 0; i < 8; i++) {
         double angle = (Math.PI * 2.0 * i) / 8.0;
         double cos = Math.cos(angle);
         double sin = Math.sin(angle);

         int destX = Mth.floor(origin.x + cos * 13.0);
         int destZ = Mth.floor(origin.z + sin * 13.0);
         double destY = findSafeSurfaceY(level, destX, destZ, Mth.floor(groundY));
         Vec3 candDest = new Vec3(destX + 0.5, destY, destZ + 0.5);

         int spawnX = Mth.floor(origin.x + cos * 32.0);
         int spawnZ = Mth.floor(origin.z + sin * 32.0);
         double spawnY = findSafeSurfaceY(level, spawnX, spawnZ, Mth.floor(destY));
         Vec3 candSpawn = new Vec3(spawnX + 0.5, spawnY, spawnZ + 0.5);

         double score = scoreGroundCandidate(level, candDest, groundY) + scoreGroundCandidate(level, candSpawn, destY);
         if (Math.abs(spawnY - destY) > 6.0) {
            score -= 50.0;
         }

         if (score > bestScore) {
            bestScore = score;
            bestDest = candDest;
            bestSpawn = candSpawn;
         }
      }

      if (bestDest == null || bestSpawn == null) {
         bestDest = new Vec3(origin.x + 13.0, groundY, origin.z);
         bestSpawn = new Vec3(origin.x + 32.0, groundY, origin.z);
      }
      return new Scene1Layout(villageAnchor, bestDest, bestSpawn);
   }

   private static int[] spawnScene1Riders(ServerLevel level, ActiveCinematic active, Vec3 spawnCenter, Vec3 destCenter) {
      int[] horseIds = new int[]{-1, -1, -1};

      double dx = destCenter.x - spawnCenter.x;
      double dz = destCenter.z - spawnCenter.z;
      double horizLen = Math.sqrt(dx * dx + dz * dz);
      double dirX = horizLen > 1.0E-4 ? dx / horizLen : 1.0;
      double dirZ = horizLen > 1.0E-4 ? dz / horizLen : 0.0;
      double sideX = -dirZ;
      double sideZ = dirX;
      float yaw = computeYawTowards(spawnCenter.x, spawnCenter.z, destCenter.x, destCenter.z);

      int count = Math.max(1, RaceCinematicConfig.RIDER_COUNT);
      double centerOffset = (count - 1) * 0.5;

      for (int i = 0; i < count; i++) {
         double lateral = (i - centerOffset) * RaceCinematicConfig.RIDER_FORMATION_SPACING;
         double sx = spawnCenter.x + sideX * lateral;
         double sz = spawnCenter.z + sideZ * lateral;
         double sy = RaceCinematicConfig.USE_FIXED_MAP_COORDINATES
            ? spawnCenter.y
            : findSafeSurfaceY(level, Mth.floor(sx), Mth.floor(sz), Mth.floor(spawnCenter.y));

         double tx = destCenter.x + sideX * lateral;
         double tz = destCenter.z + sideZ * lateral;
         double ty = RaceCinematicConfig.USE_FIXED_MAP_COORDINATES
            ? destCenter.y
            : findSafeSurfaceY(level, Mth.floor(tx), Mth.floor(tz), Mth.floor(destCenter.y));

         ensureChunkLoaded(level, sx, sz);

         Horse horse = EntityType.HORSE.create(level);
         HumanStandUserEntity rider = ModCustomMobs.STAND_USER.get().create(level);
         if (horse == null || rider == null) {
            continue;
         }

         horse.moveTo(sx, sy, sz, yaw, 0.0F);
         horse.setYHeadRot(yaw);
         horse.setYBodyRot(yaw);
         horse.yRotO = yaw;
         horse.yHeadRotO = yaw;
         horse.yBodyRotO = yaw;
         horse.setTamed(true);
         horse.equipSaddle((SoundSource)null);
         horse.setPersistenceRequired();
         horse.setInvulnerable(true);

         if (horse.getAttribute(Attributes.FOLLOW_RANGE) != null) {
            horse.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(128.0);
         }
         if (horse.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(RaceCinematicConfig.HORSE_BASE_SPEED);
         }

         rider.moveTo(sx, sy + 0.5, sz, yaw, 0.0F);
         rider.setYHeadRot(yaw);
         rider.setYBodyRot(yaw);
         rider.assignSpecificJCraftStand(JStandTypeRegistry.KILLER_QUEEN.get(), RaceCinematicConfig.KILLER_QUEEN_SKIN);
         rider.setPersistenceRequired();
         rider.setSbrHunter(false);
         rider.setTarget(null);
         rider.setNoAi(true);
         rider.setInvulnerable(true);

         level.addFreshEntity(horse);
         level.addFreshEntity(rider);
         rider.startRiding(horse, true);

         if (i < horseIds.length) {
            horseIds[i] = horse.getId();
         }

         CINEMATIC_ACTOR_UUIDS.add(horse.getUUID());
         CINEMATIC_ACTOR_UUIDS.add(rider.getUUID());
         active.scene1Riders.add(new RiderPair(horse.getUUID(), rider.getUUID(), new Vec3(tx, ty, tz)));

         issueHorseMoveStep(horse, new Vec3(tx, ty, tz));
      }

      return horseIds;
   }

   private static void tickScene1(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);

      if (active.lockedPlayerPos != null && !player.isPassenger()) {
         player.setDeltaMovement(Vec3.ZERO);
         if (player.position().distanceToSqr(active.lockedPlayerPos) > 0.25) {
            player.teleportTo(active.lockedPlayerPos.x, active.lockedPlayerPos.y, active.lockedPlayerPos.z);
         }
      }

      for (RiderPair pair : active.scene1Riders) {
         Entity horseEntity = level.getEntity(pair.horseUuid());
         Entity riderEntity = level.getEntity(pair.riderUuid());

         if (horseEntity instanceof Horse horse && horse.isAlive()) {
            double dx = pair.destPos().x - horse.getX();
            double dz = pair.destPos().z - horse.getZ();
            double distSqr = dx * dx + dz * dz;

            if (distSqr > 3.0625) {
               if (active.elapsedTicks % 5 == 0 || horse.getNavigation().isDone() || !horse.getNavigation().isInProgress()) {
                  issueHorseMoveStep(horse, pair.destPos());
               }

               if (horse.onGround() && horse.getDeltaMovement().horizontalDistanceSqr() < 0.0004) {
                  double dist = Math.sqrt(distSqr);
                  double stepX = (dx / dist) * 0.24;
                  double stepZ = (dz / dist) * 0.24;
                  horse.setDeltaMovement(stepX, horse.getDeltaMovement().y, stepZ);
                  float yaw = computeYawTowards(horse.getX(), horse.getZ(), pair.destPos().x, pair.destPos().z);
                  horse.setYRot(yaw);
                  horse.setYBodyRot(yaw);
                  horse.setYHeadRot(yaw);
               }
            } else {
               horse.getNavigation().stop();
               horse.setDeltaMovement(0.0, horse.getDeltaMovement().y, 0.0);
            }

            if (riderEntity instanceof HumanStandUserEntity rider && rider.isAlive()) {
               rider.setNoAi(true);
               rider.setTarget(null);
               rider.setYRot(horse.getYRot());
               rider.setYHeadRot(horse.getYRot());
               rider.setYBodyRot(horse.getYRot());
            }
         }
      }
   }

   private static void issueHorseMoveStep(Horse horse, Vec3 finalDest) {
      Vec3 current = horse.position();
      Vec3 delta = finalDest.subtract(current);
      double horizDist = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      if (horizDist <= 1.25) {
         return;
      }

      double stepDist = Math.min(14.0, horizDist);
      double ratio = stepDist / horizDist;
      double wpX = current.x + delta.x * ratio;
      double wpY = current.y + delta.y * ratio;
      double wpZ = current.z + delta.z * ratio;

      horse.getNavigation().moveTo(wpX, wpY, wpZ, RaceCinematicConfig.HORSE_CINEMATIC_SPEED);
   }

   // =========================================================================
   // INICIO Y EJECUCION DE ESCENA 2 (HOGUERA + YEFRI FUERA DE PLANO)
   // =========================================================================

   private static void startScene2(ServerPlayer player, @Nullable BlockPos detectedCampfire, boolean forcedByCommand) {
      ServerLevel level = player.serverLevel();
      if (!forcedByCommand && isSceneCompleted(level, player, SceneType.SCENE_2)) {
         return;
      }

      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.SCENE_2);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE2_DURATION_TICKS);
      Scene2Layout layout = resolveScene2Layout(level, player, detectedCampfire);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.SCENE_2,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE2_DURATION_TICKS,
         wasCombatMode,
         null,
         layout.campfirePos(),
         layout.yefriSpawnPos()
      );
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)2,
            RaceCinematicConfig.SCENE2_DURATION_TICKS,
            layout.campfirePos(),
            player.position(),
            layout.yefriSpawnPos(),
            -1,
            -1,
            -1
         )
      );

      if (RaceCinematicConfig.YEFRI_SPAWN_DELAY_TICKS <= 0) {
         spawnYefriOffCamera(level, active);
      }

      JojoMod.LOGGER.info(
         "[RaceCinematic] Escena 2 nativa iniciada para {} ({} ticks, delay spawn Yefri: {}t)",
         player.getScoreboardName(),
         RaceCinematicConfig.SCENE2_DURATION_TICKS,
         RaceCinematicConfig.YEFRI_SPAWN_DELAY_TICKS
      );
   }

   private static Scene2Layout resolveScene2Layout(
      ServerLevel level, ServerPlayer player, @Nullable BlockPos detectedCampfire
   ) {
      if (RaceCinematicConfig.USE_FIXED_MAP_COORDINATES) {
         return new Scene2Layout(
            new Vec3(RaceCinematicConfig.CAMPFIRE_X, RaceCinematicConfig.CAMPFIRE_Y, RaceCinematicConfig.CAMPFIRE_Z),
            new Vec3(RaceCinematicConfig.YEFRI_SPAWN_X, RaceCinematicConfig.YEFRI_SPAWN_Y, RaceCinematicConfig.YEFRI_SPAWN_Z)
         );
      }

      Vec3 campfirePos;
      if (detectedCampfire != null) {
         campfirePos = Vec3.atBottomCenterOf(detectedCampfire);
      } else {
         Vec3 look = player.getLookAngle();
         campfirePos = player.position().add(look.x * 2.5, 0.0, look.z * 2.5);
      }

      Vec3 playerPos = player.position();
      Vec3 lookXZ = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
      if (lookXZ.lengthSqr() > 1.0E-5) {
         lookXZ = lookXZ.normalize();
      } else {
         lookXZ = new Vec3(1.0, 0.0, 0.0);
      }

      Vec3 bestSpawn = null;
      double bestScore = -1.0E9;
      double[] distances = new double[]{11.5, 9.5};

      for (double dist : distances) {
         for (int i = 0; i < 12; i++) {
            double angle = (Math.PI * 2.0 * i) / 12.0;
            double dirX = Math.cos(angle);
            double dirZ = Math.sin(angle);
            int sx = Mth.floor(playerPos.x + dirX * dist);
            int sz = Mth.floor(playerPos.z + dirZ * dist);
            double sy = findSafeSurfaceY(level, sx, sz, Mth.floor(playerPos.y));
            Vec3 cand = new Vec3(sx + 0.5, sy, sz + 0.5);

            double score = scoreGroundCandidate(level, cand, playerPos.y);
            // Preferir aparicion detras de la orientacion inicial del jugador
            double frontDot = dirX * lookXZ.x + dirZ * lookXZ.z;
            if (frontDot < 0.0) {
               score += 12.0;
            }

            HitResult los = level.clip(
               new ClipContext(player.getEyePosition(), cand.add(0.0, 1.5, 0.0), Block.COLLIDER, Fluid.NONE, player)
            );
            if (los.getType() == HitResult.Type.MISS) {
               score += 30.0;
            } else {
               score -= 25.0;
            }

            if (score > bestScore) {
               bestScore = score;
               bestSpawn = cand;
            }
         }
      }

      if (bestSpawn == null) {
         double fallbackY = findSafeSurfaceY(
            level, Mth.floor(playerPos.x - lookXZ.x * 10.0), Mth.floor(playerPos.z - lookXZ.z * 10.0), Mth.floor(playerPos.y)
         );
         bestSpawn = new Vec3(playerPos.x - lookXZ.x * 10.0, fallbackY, playerPos.z - lookXZ.z * 10.0);
      }

      return new Scene2Layout(campfirePos, bestSpawn);
   }

   private static void spawnYefriOffCamera(ServerLevel level, ActiveCinematic active) {
      if (active.yefriSpawned) {
         return;
      }
      active.yefriSpawned = true;

      Vec3 spawnPos = active.yefriSpawnPos;
      Vec3 targetPos = active.campfirePos;
      ensureChunkLoaded(level, spawnPos.x, spawnPos.z);

      YefriEntity yefri = ModCustomMobs.YEFRI.get().create(level);
      if (yefri == null) {
         return;
      }

      float yaw = computeYawTowards(spawnPos.x, spawnPos.z, targetPos.x, targetPos.z);
      double dx = targetPos.x - spawnPos.x;
      double dy = (targetPos.y + 1.0) - (spawnPos.y + yefri.getEyeHeight());
      double dz = targetPos.z - spawnPos.z;
      double horizDist = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, horizDist)));

      yefri.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, yaw, pitch);
      yefri.setYHeadRot(yaw);
      yefri.setYBodyRot(yaw);
      yefri.yRotO = yaw;
      yefri.yHeadRotO = yaw;
      yefri.yBodyRotO = yaw;
      yefri.setPersistenceRequired();
      yefri.setCustomName(Component.literal("Yefri — Soft & Wet").withStyle(ChatFormatting.AQUA));
      yefri.setCustomNameVisible(true);
      yefri.assignSoftAndWet();
      yefri.setViolent(false);
      yefri.setBossBarVisible(false);
      yefri.setTarget(null);
      yefri.setNoAi(true);
      yefri.setInvulnerable(true);

      level.addFreshEntity(yefri);
      active.yefriUuid = yefri.getUUID();
      CINEMATIC_ACTOR_UUIDS.add(yefri.getUUID());
   }

   private static void tickScene2(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);

      if (!active.yefriSpawned && active.elapsedTicks >= RaceCinematicConfig.YEFRI_SPAWN_DELAY_TICKS) {
         spawnYefriOffCamera(level, active);
      }

      if (active.elapsedTicks == active.totalDurationTicks / 2 + 10) {
         level.playSound(
            null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.2F, 0.9F
         );
      }

      if (active.yefriUuid != null && level.getEntity(active.yefriUuid) instanceof YefriEntity yefri && yefri.isAlive()) {
         float yaw = computeYawTowards(yefri.getX(), yefri.getZ(), active.campfirePos.x, active.campfirePos.z);
         yefri.setNoAi(true);
         yefri.setTarget(null);
         yefri.setYRot(yaw);
         yefri.setYHeadRot(yaw);
         yefri.setYBodyRot(yaw);
      }
   }

   // =========================================================================
   // BUCLE DE PROGRESO Y FINALIZACION DE CINEMATICAS
   // =========================================================================

   private static void tickActiveCinematics(MinecraftServer server) {
      if (ACTIVE_CINEMATICS.isEmpty()) {
         return;
      }

      Iterator<Map.Entry<UUID, ActiveCinematic>> iterator = ACTIVE_CINEMATICS.entrySet().iterator();
      while (iterator.hasNext()) {
         Map.Entry<UUID, ActiveCinematic> entry = iterator.next();
         ActiveCinematic active = entry.getValue();
         ServerPlayer player = server.getPlayerList().getPlayer(active.playerUuid);
         if (player == null || !player.isAlive()) {
            iterator.remove();
            releaseCinematicResources(server, null, active);
            continue;
         }

         ServerLevel level = player.serverLevel();
         if (!level.dimension().equals(active.dimension)) {
            iterator.remove();
            releaseCinematicResources(server, player, active);
            continue;
         }

         protectPlayerFrame(player);
         active.elapsedTicks++;

         if (active.scene == SceneType.SCENE_1) {
            tickScene1(level, player, active);
         } else if (active.scene == SceneType.SCENE_2) {
            tickScene2(level, player, active);
         } else if (active.scene == SceneType.RACE_START) {
            tickRaceStart(level, player, active);
         } else if (active.scene == SceneType.VILLAGE_ARRIVAL) {
            tickVillageArrival(level, player, active);
         } else if (active.scene == SceneType.GYRO_MEET) {
            tickGyroMeet(level, player, active);
         } else if (active.scene == SceneType.SILAS_BETRAYAL) {
            tickSilasBetrayal(level, player, active);
         } else if (active.scene == SceneType.START_VILLAGE_DISCOVERY) {
            tickStartVillageDiscovery(level, player, active);
         } else if (active.scene == SceneType.TUSK_ACT2_EVOLUTION) {
            tickTuskAct2Evolution(level, player, active);
         } else if (active.scene == SceneType.TUSK_ACT3_EVOLUTION) {
            tickTuskAct3Evolution(level, player, active);
         } else if (active.scene == SceneType.TUSK_ACT1_EVOLUTION) {
            tickTuskAct1Evolution(level, player, active);
         } else if (active.scene == SceneType.RACE_FINISH) {
            tickRaceFinish(level, player, active);
         }

         if (active.elapsedTicks >= active.totalDurationTicks) {
            iterator.remove();
            releaseCinematicResources(server, player, active);
         }
      }
   }

   // =========================================================================
   // ESCENA 3: INICIO DE LA CARRERA STEEL BALL RUN (PRESENTACIONES JOJO + 3-2-1)
   // =========================================================================

   public static void startRaceStartCinematic(
      ServerPlayer player, @Nullable StevenSteelEntity steven, BlockPos startPos, @Nullable BlockPos cp0
   ) {
      startRaceStartCinematic(player, steven, startPos, cp0, false);
   }

   private static void startRaceStartCinematic(
      ServerPlayer player, @Nullable StevenSteelEntity steven, BlockPos startPos, @Nullable BlockPos cp0, boolean forcedByCommand
   ) {
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.RACE_START);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_RACE_START_DURATION_TICKS);

      Vec3 startVec = Vec3.atBottomCenterOf(startPos);
      Vec3 dir;
      if (cp0 != null && cp0.distSqr(startPos) > 25.0) {
         Vec3 d = Vec3.atBottomCenterOf(cp0).subtract(startVec);
         dir = new Vec3(d.x, 0.0, d.z).normalize();
      } else if (steven != null) {
         Vec3 l = steven.getLookAngle();
         Vec3 horiz = new Vec3(l.x, 0.0, l.z);
         dir = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
      } else {
         dir = new Vec3(0.0, 0.0, 1.0);
      }
      Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
      Vec3 lineCenter = startVec.subtract(dir.scale(2.5));
      Vec3 goalCenter = startVec.add(dir.scale(60.0));
      Vec3 stevenVec = steven != null ? steven.position() : startVec.add(side.scale(5.5));
      float raceYaw = computeYawTowards(lineCenter.x, lineCenter.z, goalCenter.x, goalCenter.z);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.RACE_START,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_RACE_START_DURATION_TICKS,
         wasCombatMode,
         player.isPassenger() ? null : player.position(),
         lineCenter,
         goalCenter
      );
      active.startGatePos = startPos;
      active.travelDir = dir;
      active.lockedYaw = raceYaw;

      // Posicionar al jugador en el carril 0 (sobre su caballo o uno temporal)
      double[] lanes = new double[]{-5.0, -3.0, -1.0, 1.0, 3.0, 5.0};
      Horse playerHorse = null;
      if (player.getVehicle() instanceof Horse existing) {
         playerHorse = existing;
         active.temporaryCinematicHorse = false;
      } else {
         playerHorse = spawnCinematicRaceHorse(level, lineCenter, goalCenter, side, lanes[0], raceYaw);
         active.temporaryCinematicHorse = true;
         if (playerHorse != null) {
            player.startRiding(playerHorse, true);
         }
      }
      if (playerHorse != null) {
         double px = lineCenter.x + side.x * lanes[0];
         double pz = lineCenter.z + side.z * lanes[0];
         double py = findSafeSurfaceY(level, Mth.floor(px), Mth.floor(pz), Mth.floor(lineCenter.y));
         playerHorse.moveTo(px, py, pz, raceYaw, 0.0F);
         playerHorse.setYHeadRot(raceYaw);
         playerHorse.setYBodyRot(raceYaw);
         playerHorse.setInvulnerable(true);
         active.cinematicHorseUuid = playerHorse.getUUID();
         CINEMATIC_ACTOR_UUIDS.add(playerHorse.getUUID());
      }
      player.setYRot(raceYaw);
      player.yBodyRot = raceYaw;
      player.setYHeadRot(raceYaw);

      int[] npcRiderIds = new int[]{-1, -1, -1, -1, -1};
      for (int slot = 1; slot <= 5; slot++) {
         double sx = lineCenter.x + side.x * lanes[slot];
         double sz = lineCenter.z + side.z * lanes[slot];
         double sy = findSafeSurfaceY(level, Mth.floor(sx), Mth.floor(sz), Mth.floor(lineCenter.y));
         double tx = goalCenter.x + side.x * lanes[slot];
         double tz = goalCenter.z + side.z * lanes[slot];
         double ty = findSafeSurfaceY(level, Mth.floor(tx), Mth.floor(tz), Mth.floor(goalCenter.y));

         Horse horse = spawnCinematicRaceHorse(level, lineCenter, goalCenter, side, lanes[slot], raceYaw);
         Mob rider = createNamedSpotlightRider(level, slot, sx, sy, sz, raceYaw);
         if (horse != null && rider != null) {
            styleSpotlightHorse(horse, slot);
            rider.startRiding(horse, true);
            npcRiderIds[slot - 1] = rider.getId();
            CINEMATIC_ACTOR_UUIDS.add(horse.getUUID());
            CINEMATIC_ACTOR_UUIDS.add(rider.getUUID());
            active.scene1Riders.add(new RiderPair(horse.getUUID(), rider.getUUID(), new Vec3(tx, ty, tz)));
         }
      }

      // 2 corredores extra en los flancos externos
      spawnHabitantRacers(level, active, lineCenter.add(side.scale(8.5)), goalCenter.add(side.scale(8.5)), dir, side, 2, 17.0);
      markHabitantsCheering(level, active, startVec, 36.0, RaceCinematicConfig.SCENE_RACE_START_DURATION_TICKS + 10, 12);
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)3,
            RaceCinematicConfig.SCENE_RACE_START_DURATION_TICKS,
            lineCenter,
            goalCenter,
            stevenVec,
            player.getId(),
            npcRiderIds[0],
            npcRiderIds[1],
            npcRiderIds[2],
            npcRiderIds[3],
            npcRiderIds[4],
            steven != null ? steven.getId() : -1,
            0
         )
      );

      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.2F, 1.05F);
   }

   private static void tickRaceStart(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);

      float raceYaw = active.lockedYaw;
      if (active.elapsedTicks < 414) {
         if (active.cinematicHorseUuid != null && level.getEntity(active.cinematicHorseUuid) instanceof Horse ph && ph.isAlive()) {
            ph.getNavigation().stop();
            ph.setDeltaMovement(0.0, ph.getDeltaMovement().y, 0.0);
            ph.setYRot(raceYaw);
            ph.setYHeadRot(raceYaw);
            ph.setYBodyRot(raceYaw);
         } else if (active.lockedPlayerPos != null && !player.isPassenger()) {
            player.setDeltaMovement(Vec3.ZERO);
         }
         player.setYRot(raceYaw);
         player.yBodyRot = raceYaw;
         player.setYHeadRot(raceYaw);
      }

      // Stings sonoros para cada tarjeta de presentacion JoJo (ticks 30, 84, 138, 192, 246, 300)
      if (active.elapsedTicks == 30 || active.elapsedTicks == 84 || active.elapsedTicks == 138
         || active.elapsedTicks == 192 || active.elapsedTicks == 246 || active.elapsedTicks == 300) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.1F, 1.35F);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.7F, 0.9F);
      }

      if (active.elapsedTicks == 354) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.4F, 0.85F);
      } else if (active.elapsedTicks == 374) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.4F, 1.0F);
      } else if (active.elapsedTicks == 394) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.4F, 1.2F);
      } else if (active.elapsedTicks == 414) {
         if (active.startGatePos != null) {
            SbrRaceManager.openStartingGates(level, active.startGatePos);
         }
         SbrRaceManager.activateStage1Race(player);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.4F, 1.0F);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.HORSE_GALLOP, SoundSource.NEUTRAL, 1.2F, 1.0F);
         for (RiderPair pair : active.scene1Riders) {
            Entity h = level.getEntity(pair.horseUuid());
            if (h instanceof Horse horse && horse.isAlive()) {
               level.sendParticles(ParticleTypes.CLOUD, horse.getX(), horse.getY() + 0.2, horse.getZ(), 8, 0.4, 0.2, 0.4, 0.04);
               issueHorseMoveStep(horse, pair.destPos());
            }
         }
      }

      if (active.elapsedTicks >= 414) {
         driveRidersTowardDest(level, active, 0.56);
         if (active.cinematicHorseUuid != null && level.getEntity(active.cinematicHorseUuid) instanceof Horse ph && ph.isAlive() && active.travelDir != null) {
            Vec3 d = active.travelDir;
            ph.setDeltaMovement(d.x * 0.52, ph.getDeltaMovement().y, d.z * 0.52);
            ph.hurtMarked = true;
            player.connection.send(new ClientboundMoveVehiclePacket(ph));
         }
      } else {
         for (RiderPair pair : active.scene1Riders) {
            Entity h = level.getEntity(pair.horseUuid());
            if (h instanceof Horse horse && horse.isAlive()) {
               horse.getNavigation().stop();
               horse.setDeltaMovement(0.0, horse.getDeltaMovement().y, 0.0);
               horse.setYRot(raceYaw);
               horse.setYHeadRot(raceYaw);
               horse.setYBodyRot(raceYaw);
            }
            Entity r = level.getEntity(pair.riderUuid());
            if (r instanceof Mob rider && rider.isAlive()) {
               rider.setNoAi(true);
               rider.setYRot(raceYaw);
               rider.setYHeadRot(raceYaw);
               rider.setYBodyRot(raceYaw);
            }
         }
      }
   }

   // =========================================================================
   // ESCENA 4: LLEGADA ALA ALDEA DEL TRAYECTO (HABITANTES ANIMANDO + SILAS)
   // =========================================================================

   public static void startVillageArrivalCinematic(ServerPlayer player, BlockPos villageCenter) {
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.VILLAGE_ARRIVAL);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_VILLAGE_ARRIVAL_DURATION_TICKS);

      HabitantEntity silas = SbrVillageRuntimeUpgrader.ensureRouteVillageReady(level, villageCenter);
      Vec3 villageVec = Vec3.atBottomCenterOf(villageCenter);
      Vec3 fromPlayer = player.position().subtract(villageVec);
      Vec3 horiz = new Vec3(fromPlayer.x, 0.0, fromPlayer.z);
      Vec3 approachDir = horiz.lengthSqr() > 4.0 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
      Vec3 spawnCenter = new Vec3(
         villageVec.x + approachDir.x * 26.0,
         findSafeSurfaceY(level, Mth.floor(villageVec.x + approachDir.x * 26.0), Mth.floor(villageVec.z + approachDir.z * 26.0), villageCenter.getY()),
         villageVec.z + approachDir.z * 26.0
      );
      Vec3 rideDir = approachDir.scale(-1.0);
      Vec3 side = new Vec3(-rideDir.z, 0.0, rideDir.x);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.VILLAGE_ARRIVAL,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_VILLAGE_ARRIVAL_DURATION_TICKS,
         wasCombatMode,
         player.isPassenger() ? null : player.position(),
         villageVec,
         silas != null ? silas.position() : villageVec
      );

      if (silas != null) {
         silas.setNoAi(true);
         silas.setInvulnerable(true);
         silas.setTarget(null);
         active.focusNpcUuid = silas.getUUID();
         CINEMATIC_ACTOR_UUIDS.add(silas.getUUID());
      }

      int[] horseIds = spawnHabitantRacers(level, active, spawnCenter, villageVec, rideDir, side, 3, 2.3);
      markHabitantsCheering(level, active, villageVec, 46.0, RaceCinematicConfig.SCENE_VILLAGE_ARRIVAL_DURATION_TICKS, 12);
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)4,
            RaceCinematicConfig.SCENE_VILLAGE_ARRIVAL_DURATION_TICKS,
            villageVec,
            spawnCenter,
            silas != null ? silas.position() : villageVec,
            horseIds[0],
            horseIds[1],
            horseIds[2],
            silas != null ? silas.getId() : -1
         )
      );

      level.playSound(null, villageVec.x, villageVec.y, villageVec.z, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1.2F, 1.0F);
   }

   private static void tickVillageArrival(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      driveRidersTowardDest(level, active, 0.25);

      if (active.focusNpcUuid != null && level.getEntity(active.focusNpcUuid) instanceof HabitantEntity silas && silas.isAlive()) {
         float yaw = computeYawTowards(silas.getX(), silas.getZ(), player.getX(), player.getZ());
         silas.setNoAi(true);
         silas.setYRot(yaw);
         silas.setYHeadRot(yaw);
         silas.setYBodyRot(yaw);
         if (active.elapsedTicks == 175) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.1F, 0.9F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.7F, 0.85F);
         }
      }
   }

   // =========================================================================
   // ESCENA 5: ENCUENTRO CON GYRO ZEPPELI
   // =========================================================================

   public static void startGyroMeetCinematic(ServerPlayer player, GyroZeppeliEntity gyro) {
      if (player == null || gyro == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.GYRO_MEET);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_GYRO_MEET_DURATION_TICKS);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.GYRO_MEET,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_GYRO_MEET_DURATION_TICKS,
         wasCombatMode,
         player.isPassenger() ? null : player.position(),
         gyro.position(),
         player.position()
      );
      active.focusNpcUuid = gyro.getUUID();
      gyro.setNoAi(true);
      gyro.setInvulnerable(true);
      CINEMATIC_ACTOR_UUIDS.add(gyro.getUUID());
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)5,
            RaceCinematicConfig.SCENE_GYRO_MEET_DURATION_TICKS,
            gyro.position(),
            player.position(),
            gyro.position(),
            gyro.getId(),
            -1,
            -1,
            -1
         )
      );

      level.playSound(null, gyro.getX(), gyro.getY(), gyro.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 1.0F, 1.15F);
   }

   private static void tickGyroMeet(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      if (active.focusNpcUuid != null && level.getEntity(active.focusNpcUuid) instanceof GyroZeppeliEntity gyro && gyro.isAlive()) {
         float yaw = computeYawTowards(gyro.getX(), gyro.getZ(), player.getX(), player.getZ());
         gyro.setNoAi(true);
         gyro.setYRot(yaw);
         gyro.setYHeadRot(yaw);
         gyro.setYBodyRot(yaw);
         if (active.elapsedTicks >= 35 && active.elapsedTicks <= 140 && active.elapsedTicks % 4 == 0) {
            double angle = active.elapsedTicks * 0.35;
            double px = gyro.getX() + Math.cos(angle) * 0.85;
            double py = gyro.getY() + 1.15 + Math.sin(angle * 2.0) * 0.2;
            double pz = gyro.getZ() + Math.sin(angle) * 0.85;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, py, pz, 2, 0.05, 0.05, 0.05, 0.01);
            if (active.elapsedTicks % 12 == 0) {
               level.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.02, 0.02, 0.02, 0.01);
            }
         }
         if (active.elapsedTicks == 45) {
            level.playSound(null, gyro.getX(), gyro.getY(), gyro.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.NEUTRAL, 0.9F, 1.25F);
         }
      }
   }

   // =========================================================================
   // ESCENA 6: TRAICION DE SILAS VANCE (JOJO POSE + KANJIS)
   // =========================================================================

   public static void startSilasBetrayalCinematic(ServerPlayer player, HabitantEntity silas) {
      if (player == null || silas == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.SILAS_BETRAYAL);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_SILAS_BETRAYAL_DURATION_TICKS, true);

      if (silas.isSleeping()) {
         silas.stopSleeping();
      }
      silas.setNoAi(true);
      silas.setInvulnerable(true);
      silas.setTarget(null);
      silas.setDeltaMovement(Vec3.ZERO);

      float silasYaw = computeYawTowards(silas.getX(), silas.getZ(), player.getX(), player.getZ());
      silas.setYRot(silasYaw);
      silas.setYHeadRot(silasYaw);
      silas.setYBodyRot(silasYaw);

      float playerYaw = computeYawTowards(player.getX(), player.getZ(), silas.getX(), silas.getZ());
      player.setYRot(playerYaw);
      player.setYHeadRot(playerYaw);
      player.setYBodyRot(playerYaw);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.SILAS_BETRAYAL,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_SILAS_BETRAYAL_DURATION_TICKS,
         wasCombatMode,
         true,
         player.isPassenger() ? null : player.position(),
         silas.position(),
         player.position()
      );
      active.focusNpcUuid = silas.getUUID();
      active.lockedYaw = silasYaw;
      CINEMATIC_ACTOR_UUIDS.add(silas.getUUID());
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)6,
            RaceCinematicConfig.SCENE_SILAS_BETRAYAL_DURATION_TICKS,
            silas.position(),
            player.position(),
            silas.position(),
            silas.getId(),
            player.getId(),
            -1,
            -1
         )
      );

      level.playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 0.9F, 0.78F);
   }

   private static void tickSilasBetrayal(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      if (active.lockedPlayerPos != null && !player.isPassenger()) {
         player.setDeltaMovement(Vec3.ZERO);
         if (player.position().distanceToSqr(active.lockedPlayerPos) > 0.25) {
            player.teleportTo(active.lockedPlayerPos.x, active.lockedPlayerPos.y, active.lockedPlayerPos.z);
         }
      }

      if (active.focusNpcUuid == null || !(level.getEntity(active.focusNpcUuid) instanceof HabitantEntity silas) || !silas.isAlive()) {
         return;
      }

      silas.setNoAi(true);
      silas.setTarget(null);
      silas.setDeltaMovement(0.0, silas.getDeltaMovement().y, 0.0);
      silas.setYRot(active.lockedYaw);
      silas.setYHeadRot(active.lockedYaw);
      silas.setYBodyRot(active.lockedYaw);

      if (active.elapsedTicks == 55) {
         silas.prepareBetrayalVisuals();
         silas.setJojoPosing(true);
      }

      if (active.elapsedTicks == 80) {
         level.playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.65F, 1.2F);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.2F, 0.9F);
         DustParticleOptions villainDust = new DustParticleOptions(new Vector3f(0.86F, 0.14F, 0.42F), 1.35F);
         level.sendParticles(villainDust, silas.getX(), silas.getY() + 1.15, silas.getZ(), 26, 0.7, 0.75, 0.7, 0.04);
         level.sendParticles(ParticleTypes.WITCH, silas.getX(), silas.getY() + 1.1, silas.getZ(), 28, 0.65, 0.75, 0.65, 0.06);
         level.sendParticles(ParticleTypes.PORTAL, silas.getX(), silas.getY() + 1.0, silas.getZ(), 24, 0.55, 0.65, 0.55, 0.12);
      }

      if (active.elapsedTicks >= 80 && active.elapsedTicks % 3 == 0) {
         double angle = active.elapsedTicks * 0.35;
         double px = silas.getX() + Math.cos(angle) * 0.95;
         double py = silas.getY() + 0.6 + ((active.elapsedTicks % 20) / 20.0) * 1.4;
         double pz = silas.getZ() + Math.sin(angle) * 0.95;
         level.sendParticles(ParticleTypes.WITCH, px, py, pz, 2, 0.06, 0.08, 0.06, 0.01);
      }

      if (active.elapsedTicks == 110) {
         silas.summonBetrayalStandNow();
         level.playSound(null, silas.getX(), silas.getY(), silas.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.95F, 0.75F);
         level.sendParticles(ParticleTypes.SMOKE, silas.getX(), silas.getY() + 1.1, silas.getZ(), 22, 0.6, 0.7, 0.6, 0.04);
      }
   }

   // =========================================================================
   // ESCENA 7: DESCUBRIMIENTO DE LA ALDEA SBR (KANJIS MORADOS DE MISTERIO)
   // =========================================================================

   public static void startStartVillageDiscoveryCinematic(ServerPlayer player, Vec3 villageCenter) {
      if (player == null || villageCenter == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.START_VILLAGE_DISCOVERY);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_START_VILLAGE_DISCOVERY_DURATION_TICKS, true);

      ActiveCinematic active = new ActiveCinematic(
         SceneType.START_VILLAGE_DISCOVERY,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_START_VILLAGE_DISCOVERY_DURATION_TICKS,
         wasCombatMode,
         true,
         player.isPassenger() ? null : player.position(),
         villageCenter,
         player.position()
      );
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)7,
            RaceCinematicConfig.SCENE_START_VILLAGE_DISCOVERY_DURATION_TICKS,
            villageCenter,
            player.position(),
            villageCenter,
            player.getId(),
            -1,
            -1,
            -1
         )
      );

      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.95F, 0.78F);
      level.playSound(null, villageCenter.x, villageCenter.y, villageCenter.z, SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, 1.0F, 0.72F);
   }

   private static void tickStartVillageDiscovery(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      if (active.lockedPlayerPos != null && !player.isPassenger()) {
         player.setDeltaMovement(Vec3.ZERO);
         if (player.position().distanceToSqr(active.lockedPlayerPos) > 0.35) {
            player.teleportTo(active.lockedPlayerPos.x, active.lockedPlayerPos.y, active.lockedPlayerPos.z);
         }
      }
      if (active.elapsedTicks % 4 == 0) {
         double angle = active.elapsedTicks * 0.42;
         double radius = 5.5 + (active.elapsedTicks % 11);
         double px = active.campfirePos.x + Math.cos(angle) * radius;
         double pz = active.campfirePos.z + Math.sin(angle) * radius;
         double py = active.campfirePos.y + 2.2 + (active.elapsedTicks % 7) * 0.55;
         level.sendParticles(ParticleTypes.WITCH, px, py, pz, 2, 0.35, 0.35, 0.35, 0.01);
         if (active.elapsedTicks % 12 == 0) {
            level.sendParticles(ParticleTypes.DRAGON_BREATH, px, py + 0.5, pz, 1, 0.25, 0.25, 0.25, 0.01);
         }
      }
      if (active.elapsedTicks == 65) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PORTAL_AMBIENT, SoundSource.AMBIENT, 0.65F, 0.85F);
      }
   }

   // =========================================================================
   // ESCENA 8: EVOLUCION A TUSK ACT 2 (A CABALLO, LATERAL -> DISPARO FRONTAL)
   // =========================================================================

   public static void startTuskAct2EvolutionCinematic(ServerPlayer player, boolean forcedByCommand) {
      if (player == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      boolean tempHorse = false;
      Horse horse = player.getVehicle() instanceof Horse ridden && ridden.getControllingPassenger() == player ? ridden : null;
      if (horse == null) {
         if (!forcedByCommand) {
            return;
         }
         horse = EntityType.HORSE.create(level);
         if (horse == null) {
            return;
         }
         horse.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
         horse.setTamed(true);
         horse.equipSaddle((SoundSource)null);
         horse.setPersistenceRequired();
         horse.setInvulnerable(true);
         if (horse.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.30);
         }
         level.addFreshEntity(horse);
         player.startRiding(horse, true);
         tempHorse = true;
      }

      if (StandManager.getStandType(player).orElse(null) != StandType.TUSK) {
         RaceManager.grantRace(player, RaceType.SPIN);
         SpinManager.configureFullyUnlockedForCommand(player);
         StandManager.grantStand(player, StandType.TUSK);
         TuskData.setUnlockedAct(player, 1);
         TuskData.setCurrentAct(player, 1);
         TuskData.restoreAllNails(player);
      } else if (TuskData.getTotalNails(player) <= 0) {
         TuskData.restoreAllNails(player);
      }

      float yawDeg = horse.yBodyRot;
      double yawRad = yawDeg * 0.017453292519943295;
      Vec3 travelDir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
      if (travelDir.lengthSqr() < 1.0E-5) {
         travelDir = new Vec3(0.0, 0.0, 1.0);
      } else {
         travelDir = travelDir.normalize();
      }

      markSceneCompleted(level, player, SceneType.TUSK_ACT2_EVOLUTION);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_TUSK_ACT2_DURATION_TICKS, false);
      CombatModeData.setCombatMode(player, true);
      StandManager.syncClientPowerState(player);

      AbstractStandEntity stand = StandManager.summonOwnedStand(player);
      if (stand instanceof TuskStandEntity tusk) {
         tusk.setActImmediately(1);
         tusk.setVisuallyHidden(true);
      }
      horse.setInvulnerable(true);
      CINEMATIC_ACTOR_UUIDS.add(horse.getUUID());

      ActiveCinematic active = new ActiveCinematic(
         SceneType.TUSK_ACT2_EVOLUTION,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_TUSK_ACT2_DURATION_TICKS,
         wasCombatMode,
         false,
         null,
         horse.position(),
         travelDir
      );
      active.travelDir = travelDir;
      active.lockedYaw = yawDeg;
      active.cinematicHorseUuid = horse.getUUID();
      active.temporaryCinematicHorse = tempHorse;
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)8,
            RaceCinematicConfig.SCENE_TUSK_ACT2_DURATION_TICKS,
            horse.position(),
            travelDir,
            player.position(),
            player.getId(),
            horse.getId(),
            -1,
            -1
         )
      );
      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.9F, 1.25F);
   }

   private static void tickTuskAct2Evolution(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      CombatModeData.setCombatMode(player, true);

      Vec3 travelDir = active.travelDir != null ? active.travelDir : new Vec3(0.0, 0.0, 1.0);
      Vec3 right = new Vec3(-travelDir.z, 0.0, travelDir.x);

      Entity hEntity = active.cinematicHorseUuid != null ? level.getEntity(active.cinematicHorseUuid) : null;
      if (hEntity instanceof Horse horse && horse.isAlive()) {
         boolean pathClear = canHorseStepForward(level, horse, travelDir);
         double targetSpeed;
         float spinInput;
         if (active.elapsedTicks >= TuskAct2CinematicTiming.CLIMAX_TICK && active.elapsedTicks < TuskAct2CinematicTiming.HIT_STOP_END_TICK) {
            // Hit-stop breve de 4 ticks al detonar el climax (6.80s - 7.00s)
            targetSpeed = 0.03;
            spinInput = 0.0F;
         } else if (active.elapsedTicks >= TuskAct2CinematicTiming.HIT_STOP_END_TICK
            && active.elapsedTicks <= TuskAct2CinematicTiming.TOTAL_DURATION_TICKS - 12) {
            // Camara lenta visual mientras emerge Tusk ACT 2 tras el disparo
            targetSpeed = 0.08;
            spinInput = 0.25F;
         } else {
            // Galope fluido en Fases 1-3 y retorno final
            targetSpeed = 0.26;
            spinInput = 1.0F;
         }

         if (SpinData.isSpinUser(player) && SpinHorseController.isControlledHorse(horse, player)) {
            SpinRuntime.state(player).setHorseSteeringYaw(active.lockedYaw);
            if (active.elapsedTicks >= TuskAct2CinematicTiming.CLIMAX_TICK
               && active.elapsedTicks <= TuskAct2CinematicTiming.TOTAL_DURATION_TICKS - 12
               && pathClear) {
               SpinHorseController.acceptInput(player, 0.0F, 0.0F, false, false);
               horse.setDeltaMovement(travelDir.x * targetSpeed, horse.getDeltaMovement().y, travelDir.z * targetSpeed);
               horse.hurtMarked = true;
            } else {
               SpinHorseController.acceptInput(player, pathClear ? spinInput : 0.0F, 0.0F, pathClear, false);
            }
         } else if (pathClear) {
            horse.setDeltaMovement(travelDir.x * targetSpeed, horse.getDeltaMovement().y, travelDir.z * targetSpeed);
            horse.hurtMarked = true;
         } else {
            horse.setDeltaMovement(0.0, horse.getDeltaMovement().y, 0.0);
         }
         horse.setYRot(active.lockedYaw);
         horse.yBodyRot = active.lockedYaw;
         horse.setYHeadRot(active.lockedYaw);
         player.setYRot(active.lockedYaw);
         player.yBodyRot = active.lockedYaw;
         player.setYHeadRot(active.lockedYaw);
         player.setXRot(-2.0F);
      }

      if (active.elapsedTicks == TuskAct2CinematicTiming.STAND_ACTIVATE_TICK) {
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.2F);
      }
      if (active.elapsedTicks == TuskAct2CinematicTiming.STAND_NAILS_IGNITE_TICK) {
         TuskSoundManager.playAct2NailCue(player);
      }

      if (active.elapsedTicks >= TuskAct2CinematicTiming.STAND_NAILS_IGNITE_TICK
         && active.elapsedTicks < TuskAct2CinematicTiming.CLIMAX_TICK
         && active.elapsedTicks % 2 == 0) {
         boolean aimingPhase = active.elapsedTicks >= TuskAct2CinematicTiming.AIM_START_TICK;
         Vec3 handPos = aimingPhase
            ? player.position().add(0.0, 1.48, 0.0).add(travelDir.scale(0.76)).add(right.scale(0.29))
            : player.position().add(0.0, 1.34, 0.0).add(travelDir.scale(0.46)).add(right.scale(0.32));
         DustParticleOptions chargeDust = aimingPhase
            ? new DustParticleOptions(new Vector3f(1.0F, 0.86F, 0.22F), 0.92F)
            : new DustParticleOptions(new Vector3f(0.35F, 0.92F, 1.0F), 0.78F);
         double angle = active.elapsedTicks * 0.72;
         int span = Math.max(1, TuskAct2CinematicTiming.CLIMAX_TICK - TuskAct2CinematicTiming.STAND_NAILS_IGNITE_TICK);
         double r = 0.22 * (1.0 - ((double)(active.elapsedTicks - TuskAct2CinematicTiming.STAND_NAILS_IGNITE_TICK) / (double)(span + 6)));
         level.sendParticles(
            chargeDust,
            handPos.x + right.x * Math.cos(angle) * r,
            handPos.y + Math.sin(angle) * r,
            handPos.z + right.z * Math.cos(angle) * r,
            1,
            0.02,
            0.02,
            0.02,
            0.008
         );
         if (aimingPhase && active.elapsedTicks % 6 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, handPos.x, handPos.y, handPos.z, 1, 0.02, 0.02, 0.02, 0.015);
            int aimSpan = Math.max(1, TuskAct2CinematicTiming.CLIMAX_TICK - TuskAct2CinematicTiming.AIM_START_TICK);
            float pitch = 0.95F + ((float)(active.elapsedTicks - TuskAct2CinematicTiming.AIM_START_TICK) / (float)aimSpan) * 0.65F;
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.55F, pitch);
         }
      }

      if (active.elapsedTicks == TuskAct2CinematicTiming.CLIMAX_TICK && !active.tuskPhaseTriggered) {
         active.tuskPhaseTriggered = true;
         TuskCombatHandler.fireCinematicAct2EvolutionNail(player, travelDir);
         SpinManager.consumePreparedSpin(player);
         if (!SpinData.hasCompletedLesson(player, 4)) {
            SpinManager.completeLesson(player, 4);
         }
      }

      if (active.elapsedTicks == TuskAct2CinematicTiming.HIT_STOP_END_TICK && !active.tuskEmergeTriggered) {
         active.tuskEmergeTriggered = true;
         boolean alreadyAct2 = StandManager.findOwnedStand(player) instanceof TuskStandEntity existing && existing.getAct() == 2;
         TuskManager.unlockAndSelectAct2(player);
         if (StandManager.summonOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setVisuallyHidden(false);
            if (alreadyAct2) {
               tusk.restartSummonPresentation();
            }
         }
         Vec3 standEmergence = player.position().add(travelDir.scale(0.25)).subtract(right.scale(0.32)).add(0.0, 1.38, 0.0);
         DustParticleOptions burstGold = new DustParticleOptions(new Vector3f(1.0F, 0.90F, 0.30F), 1.25F);
         level.sendParticles(burstGold, standEmergence.x, standEmergence.y, standEmergence.z, 18, 0.45, 0.55, 0.45, 0.05);
         level.sendParticles(ParticleTypes.END_ROD, standEmergence.x, standEmergence.y, standEmergence.z, 14, 0.35, 0.45, 0.35, 0.09);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.25F);
      }

      if (active.elapsedTicks >= TuskAct2CinematicTiming.HIT_STOP_END_TICK + 2
         && active.elapsedTicks <= TuskAct2CinematicTiming.TOTAL_DURATION_TICKS - 14
         && active.elapsedTicks % 4 == 0) {
         Vec3 standAura = player.position().add(travelDir.scale(0.25)).subtract(right.scale(0.32)).add(0.0, 1.38, 0.0);
         DustParticleOptions goldAura = new DustParticleOptions(new Vector3f(1.0F, 0.84F, 0.24F), 0.92F);
         level.sendParticles(goldAura, standAura.x, standAura.y, standAura.z, 2, 0.35, 0.38, 0.35, 0.015);
      }
   }

   // =========================================================================
   // ESCENA 9: EVOLUCION A TUSK ACT 3 (DISPARO A SI MISMO + AGUJERO + ACT 3)
   // =========================================================================

   public static void startTuskAct3EvolutionCinematic(ServerPlayer player, boolean firingRight, boolean forcedByCommand) {
      if (player == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      if (player.isPassenger()) {
         player.stopRiding();
      }

      if (forcedByCommand && StandManager.getStandType(player).orElse(null) != StandType.TUSK) {
         RaceManager.grantRace(player, RaceType.SPIN);
         SpinManager.configureFullyUnlockedForCommand(player);
         StandManager.grantStand(player, StandType.TUSK);
         TuskData.setUnlockedAct(player, 2);
         TuskData.setCurrentAct(player, 2);
         TuskData.restoreAllNails(player);
      } else if (TuskData.getTotalNails(player) <= 0) {
         TuskData.restoreAllNails(player);
      }

      float yawDeg = player.getYRot();
      double yawRad = yawDeg * 0.017453292519943295;
      Vec3 forwardDir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
      if (forwardDir.lengthSqr() < 1.0E-5) {
         forwardDir = new Vec3(0.0, 0.0, 1.0);
      } else {
         forwardDir = forwardDir.normalize();
      }

      markSceneCompleted(level, player, SceneType.TUSK_ACT3_EVOLUTION);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_TUSK_ACT3_DURATION_TICKS, false);
      CombatModeData.setCombatMode(player, true);
      StandManager.syncClientPowerState(player);

      AbstractStandEntity stand = StandManager.summonOwnedStand(player);
      if (stand instanceof TuskStandEntity tusk) {
         tusk.setVisuallyHidden(true);
      }

      Vec3 lockedPos = player.position();
      ActiveCinematic active = new ActiveCinematic(
         SceneType.TUSK_ACT3_EVOLUTION,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_TUSK_ACT3_DURATION_TICKS,
         wasCombatMode,
         false,
         lockedPos,
         lockedPos,
         forwardDir
      );
      active.travelDir = forwardDir;
      active.lockedYaw = yawDeg;
      active.firingRight = firingRight;
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)9,
            RaceCinematicConfig.SCENE_TUSK_ACT3_DURATION_TICKS,
            lockedPos,
            forwardDir,
            lockedPos,
            player.getId(),
            firingRight ? 1 : 0,
            -1,
            -1
         )
      );
      ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act3Evo(firingRight));
      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.9F, 0.85F);
   }

   private static void tickTuskAct3Evolution(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      CombatModeData.setCombatMode(player, true);

      if (active.lockedPlayerPos != null) {
         player.setDeltaMovement(Vec3.ZERO);
         if (player.position().distanceToSqr(active.lockedPlayerPos) > 0.08) {
            player.teleportTo(active.lockedPlayerPos.x, active.lockedPlayerPos.y, active.lockedPlayerPos.z);
         }
         player.setYRot(active.lockedYaw);
         player.yBodyRot = active.lockedYaw;
         player.setYHeadRot(active.lockedYaw);
      }

      Vec3 center = active.lockedPlayerPos != null ? active.lockedPlayerPos : player.position();
      DustParticleOptions purpleSpin = new DustParticleOptions(new Vector3f(0.68F, 0.22F, 0.98F), 1.15F);

      if (active.elapsedTicks == 1) {
         ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act3Evo(active.firingRight));
      }

      if (active.elapsedTicks < 158) {
         if (active.elapsedTicks == 20 || active.elapsedTicks == 58 || active.elapsedTicks == 132) {
            float pitch = 0.85F + (active.elapsedTicks / 160.0F) * 0.22F;
            level.playSound(null, center.x, center.y, center.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.1F, pitch);
         }
         if (active.elapsedTicks == 84) {
            level.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.35F);
            level.playSound(null, center.x, center.y, center.z, SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.1F, 0.85F);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y + 1.15, center.z, 10, 0.18, 0.18, 0.18, 0.03);
         }
         if (active.elapsedTicks >= 46 && active.elapsedTicks % 3 == 0) {
            double angle = active.elapsedTicks * 0.35;
            level.sendParticles(
               purpleSpin,
               center.x + Math.cos(angle) * 0.85,
               center.y + 0.9 + Math.sin(angle * 2.0) * 0.35,
               center.z + Math.sin(angle) * 0.85,
               2,
               0.08,
               0.08,
               0.08,
               0.02
            );
            level.sendParticles(ParticleTypes.WITCH, center.x, center.y + 1.45, center.z, 1, 0.45, 0.45, 0.45, 0.01);
         }
         if (active.elapsedTicks >= 86 && active.elapsedTicks <= 156 && active.elapsedTicks % 5 == 0) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y + 1.18, center.z, 1, 0.15, 0.12, 0.15, 0.015);
         }
      }

      if (active.elapsedTicks == 158 && !active.tuskPhaseTriggered) {
         active.tuskPhaseTriggered = true;
         TuskSoundManager.playNailShot(player, 1);
         TuskSoundManager.playWormholeOpen(player, center);

         Vec3 forwardDir = active.travelDir != null ? active.travelDir : new Vec3(0.0, 0.0, 1.0);
         Vec3 rightDir = new Vec3(-forwardDir.z, 0.0, forwardDir.x);
         double sideSign = active.firingRight ? 1.0 : -1.0;
         Vec3 templePos = center.add(rightDir.scale(0.28 * sideSign)).add(0.0, 1.12, 0.0);
         level.sendParticles(ParticleTypes.FLASH, templePos.x, templePos.y, templePos.z, 1, 0.0, 0.0, 0.0, 0.0);
         level.sendParticles(ParticleTypes.END_ROD, templePos.x, templePos.y, templePos.z, 12, 0.14, 0.14, 0.14, 0.08);
         level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, templePos.x, templePos.y, templePos.z, 10, 0.12, 0.12, 0.12, 0.05);
         level.sendParticles(ParticleTypes.CRIT, templePos.x, templePos.y, templePos.z, 14, 0.16, 0.16, 0.16, 0.12);

         BlockPos below = BlockPos.containing(center.x, center.y - 0.15, center.z);
         int surfaceColor = level.getBlockState(below).getMapColor(level, below).col & 0xFFFFFF;
         if (surfaceColor == 0) {
            surfaceColor = 7892834;
         }
         TuskRotationHoleEntity hole = new TuskRotationHoleEntity(
            level, player, center, null, new Vec3(0.0, 1.0, 0.0), TuskRotationHoleEntity.ROLE_ACT3_TRAVEL, surfaceColor
         );
         level.addFreshEntity(hole);
         active.cinematicHoleUuid = hole.getUUID();

         ModNetwork.sendTuskWormholeStateToTracking(player, true, new Vec3(0.0, 1.0, 0.0), -1);
         level.sendParticles(ParticleTypes.WITCH, center.x, center.y + 1.2, center.z, 26, 0.4, 0.6, 0.4, 0.08);
         level.sendParticles(ParticleTypes.PORTAL, center.x, center.y + 0.3, center.z, 32, 0.55, 0.25, 0.55, 0.18);
      }

      if (active.elapsedTicks >= 159 && active.elapsedTicks < 200) {
         ModNetwork.sendTuskWormholeStateToTracking(player, true, new Vec3(0.0, 1.0, 0.0), -1);
         if (active.elapsedTicks >= 192) {
            player.setInvisible(true);
         }
         if (active.elapsedTicks % 2 == 0) {
            level.sendParticles(purpleSpin, center.x, center.y + 0.35, center.z, 4, 0.55, 0.2, 0.55, 0.05);
            level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 0.25, center.z, 2, 0.35, 0.15, 0.35, 0.03);
         }
      }

      if (active.elapsedTicks == 200 && !active.tuskEmergeTriggered) {
         active.tuskEmergeTriggered = true;
         player.setInvisible(false);
         TuskManager.unlockAndSelectAct3(player);
         if (StandManager.summonOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setVisuallyHidden(false);
            tusk.setAct(3);
            tusk.restartSummonPresentation();
         }
         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act3_x_done");
         ModNetwork.sendTuskWormholeStateToTracking(player, true, new Vec3(0.0, 1.0, 0.0), -1);
         TuskSoundManager.playWormholeOpen(player, center);
         level.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1F, 1.15F);
         level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, center.x, center.y + 1.0, center.z, 26, 0.5, 0.65, 0.5, 0.14);
         level.sendParticles(ParticleTypes.WITCH, center.x, center.y + 0.9, center.z, 24, 0.55, 0.55, 0.55, 0.08);
      }

      if (active.elapsedTicks >= 201 && active.elapsedTicks <= 225) {
         ModNetwork.sendTuskWormholeStateToTracking(player, true, new Vec3(0.0, 1.0, 0.0), -1);
      } else if (active.elapsedTicks == 226) {
         ModNetwork.sendTuskWormholeStateToTracking(player, false, Vec3.ZERO, -1);
         ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.IDLE);
      }

      if (active.elapsedTicks >= 200 && active.elapsedTicks % 3 == 0) {
         level.sendParticles(purpleSpin, center.x, center.y + 1.25, center.z, 3, 0.5, 0.5, 0.5, 0.02);
      }
   }

   // =========================================================================
   // ESCENA 10: DESPERTAR DE TUSK ACT 1 (BRAZO DERECHO DEL CADAVER)
   // =========================================================================

   public static void startTuskAct1AwakeningCinematic(ServerPlayer player) {
      if (player == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      float yawDeg = player.getYRot();
      double yawRad = yawDeg * 0.017453292519943295;
      Vec3 forwardDir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
      if (forwardDir.lengthSqr() < 1.0E-5) {
         forwardDir = new Vec3(0.0, 0.0, 1.0);
      } else {
         forwardDir = forwardDir.normalize();
      }

      markSceneCompleted(level, player, SceneType.TUSK_ACT1_EVOLUTION);
      boolean wasCombatMode = applyCinematicProtection(player, RaceCinematicConfig.SCENE_TUSK_ACT1_DURATION_TICKS, false);
      CombatModeData.setCombatMode(player, true);
      StandManager.syncClientPowerState(player);

      if (StandManager.summonOwnedStand(player) instanceof TuskStandEntity tusk) {
         tusk.setVisuallyHidden(true);
      }

      Vec3 lockedPos = player.position();
      ActiveCinematic active = new ActiveCinematic(
         SceneType.TUSK_ACT1_EVOLUTION,
         player.getUUID(),
         level.dimension(),
         RaceCinematicConfig.SCENE_TUSK_ACT1_DURATION_TICKS,
         wasCombatMode,
         false,
         lockedPos,
         lockedPos,
         forwardDir
      );
      active.travelDir = forwardDir;
      active.lockedYaw = yawDeg;
      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      ModNetwork.sendRaceCinematicStart(
         player,
         S2CRaceCinematicPacket.start(
            (byte)10,
            RaceCinematicConfig.SCENE_TUSK_ACT1_DURATION_TICKS,
            lockedPos,
            forwardDir,
            lockedPos,
            player.getId(),
            -1,
            -1,
            -1
         )
      );
      level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.75F, 1.25F);
   }

   private static void tickTuskAct1Evolution(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      CombatModeData.setCombatMode(player, true);
      if (active.lockedPlayerPos != null && !player.isPassenger()) {
         player.setDeltaMovement(Vec3.ZERO);
         if (player.position().distanceToSqr(active.lockedPlayerPos) > 0.15) {
            player.teleportTo(active.lockedPlayerPos.x, active.lockedPlayerPos.y, active.lockedPlayerPos.z);
         }
         player.setYRot(active.lockedYaw);
         player.yBodyRot = active.lockedYaw;
         player.setYHeadRot(active.lockedYaw);
      }
      if (active.elapsedTicks < 42 && active.elapsedTicks % 3 == 0) {
         DustParticleOptions pinkGold = new DustParticleOptions(new Vector3f(1.0F, 0.62F, 0.85F), 1.0F);
         level.sendParticles(pinkGold, player.getX(), player.getY() + 1.3, player.getZ(), 3, 0.35, 0.35, 0.35, 0.02);
      }
      if (active.elapsedTicks == 42 && !active.tuskPhaseTriggered) {
         active.tuskPhaseTriggered = true;
         if (StandManager.summonOwnedStand(player) instanceof TuskStandEntity tusk) {
            tusk.setVisuallyHidden(false);
            tusk.setAct(1);
            tusk.restartSummonPresentation();
         }
         level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.15, player.getZ(), 24, 0.45, 0.55, 0.45, 0.12);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.35F);
      }
   }

   // =========================================================================
   // ESCENA 11: TRAMO FINAL Y LLEGADA A LA META (35MM + MINUTO 1:00 JOJO)
   // =========================================================================

   public static void startRaceFinishCinematic(
      ServerPlayer player, BlockPos finishBlockPos, int leaderSlot, boolean forcedByCommand
   ) {
      String defaultName = switch (Mth.clamp(leaderSlot, 0, 5)) {
         case 1 -> "Gyro Zeppeli";
         case 2 -> "Diego Brando";
         case 3 -> "Fuko";
         case 4 -> "Yefri";
         case 5 -> "Silas Vance";
         default -> player != null ? player.getScoreboardName() : "Johnny";
      };
      startRaceFinishCinematic(player, finishBlockPos, defaultName, leaderSlot, 0.0F, forcedByCommand);
   }

   public static void startRaceFinishCinematic(
      ServerPlayer player, BlockPos finishBlockPos, String winnerName, int leaderSlot, float startSeconds, boolean forcedByCommand
   ) {
      startRaceFinishCinematic(player, finishBlockPos, winnerName, leaderSlot, startSeconds, forcedByCommand, false);
   }

   public static void startRaceFinishCinematic(
      ServerPlayer player, BlockPos finishBlockPos, String winnerName, int leaderSlot, float startSeconds, boolean forcedByCommand, boolean debugMode
   ) {
      if (player == null) {
         return;
      }
      ServerLevel level = player.serverLevel();
      if (isInCinematic(player)) {
         abortCinematic(player);
      }

      markSceneCompleted(level, player, SceneType.RACE_FINISH);
      float clampedStart = Mth.clamp(startSeconds, 0.0F, RaceFinaleTimeline.TOTAL_DURATION_SEC - 2.0F);
      int remainingTicks = Math.max(40, Math.round((RaceFinaleTimeline.TOTAL_DURATION_SEC - clampedStart) * 20.0F));
      boolean wasCombatMode = applyCinematicProtection(player, remainingTicks);

      if (player.isPassenger()) {
         player.stopRiding();
      }

      Vec3 playerPos = player.position();
      Vec3 rawFinishVec = Vec3.atBottomCenterOf(finishBlockPos);
      Vec3 diff = rawFinishVec.subtract(playerPos).multiply(1.0, 0.0, 1.0);
      Vec3 roughDir;
      if (diff.lengthSqr() >= 64.0) {
         roughDir = diff.normalize();
      } else {
         Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0);
         roughDir = look.lengthSqr() > 1.0E-5 ? look.normalize() : new Vec3(0.0, 0.0, 1.0);
      }

      Vec3 rawGoal = diff.lengthSqr() >= 24.0 * 24.0
         ? rawFinishVec
         : playerPos.add(roughDir.scale(180.0));

      RaceFinalePathfinder.PathResult path = RaceFinalePathfinder.findOptimalRoute(level, playerPos, rawGoal);
      RaceFinaleSpline spline = path.spline();
      Vec3 trackStart = spline.getStartPos();
      Vec3 finishVec = spline.getFinishPos();
      Vec3 raceDir = spline.sampleByProgress(0.0).forwardDir();

      BlockPos finishBp = BlockPos.containing(finishVec);
      if (RaceFinaleTerrainSampler.isLoaded(level, finishBp.getX(), finishBp.getZ())) {
         SbrRaceManager.placeFinishLineMarker(level, finishBp);
      }

      float raceYaw = computeYawTowards(trackStart.x, trackStart.z, finishVec.x, finishVec.z);
      ActiveCinematic active = new ActiveCinematic(
         SceneType.RACE_FINISH,
         player.getUUID(),
         level.dimension(),
         remainingTicks,
         wasCombatMode,
         trackStart,
         trackStart,
         finishVec
      );
      active.travelDir = raceDir;
      active.lockedYaw = raceYaw;
      active.finalWinnerSlot = Mth.clamp(leaderSlot, 0, 5);
      active.finalWinnerName = (winnerName == null || winnerName.isBlank()) ? player.getScoreboardName() : winnerName;
      active.finaleStartSeconds = clampedStart;
      active.forcedByCommand = forcedByCommand;
      active.finaleSpline = spline;

      double initialDist = RaceFinaleTimeline.computeSplineDistance(active.finalWinnerSlot, active.finalWinnerSlot, clampedStart, spline.getTotalLength());
      Vec3 anchorPt = spline.sampleByDistance(initialDist).pos();
      double anchorY = RaceFinaleTerrainSampler.snapGroundY(level, anchorPt.x, anchorPt.z, anchorPt.y, 4);
      player.setNoGravity(true);
      player.setDeltaMovement(Vec3.ZERO);
      player.teleportTo(anchorPt.x, anchorY + 2.5, anchorPt.z);
      player.setYRot(raceYaw);
      player.yBodyRot = raceYaw;
      player.setYHeadRot(raceYaw);

      ACTIVE_CINEMATICS.put(player.getUUID(), active);

      if (debugMode) {
         RaceFinaleRouteDebug.show(player, spline, remainingTicks);
      }

      ModNetwork.sendRaceFinale(
         player,
         S2CRaceFinaleStartPacket.start(
            active.finalWinnerName,
            active.finalWinnerSlot,
            active.finaleStartSeconds,
            trackStart,
            raceDir,
            finishVec,
            spline.getControlPoints(),
            debugMode
         )
      );
   }

   private static void styleSpotlightHorse(Horse horse, int slot) {
      if (horse == null) {
         return;
      }
      switch (slot) {
         case 0 -> {
            horse.setVariant(Variant.CREAMY);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
         }
         case 1 -> {
            horse.setVariant(Variant.BROWN);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
         }
         case 2 -> {
            horse.setVariant(Variant.WHITE);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.IRON_HORSE_ARMOR));
         }
         case 3 -> {
            horse.setVariant(Variant.CHESTNUT);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.LEATHER_HORSE_ARMOR));
         }
         case 4 -> {
            horse.setVariant(Variant.BLACK);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
         }
         default -> {
            horse.setVariant(Variant.DARK_BROWN);
         }
      }
   }

   private static void tickRaceFinish(ServerLevel level, ServerPlayer player, ActiveCinematic active) {
      clearNearbyAggro(level, player);
      RaceFinaleSpline spline = active.finaleSpline;
      float currentSec = Math.min(RaceFinaleTimeline.TOTAL_DURATION_SEC, active.finaleStartSeconds + (float)active.elapsedTicks / 20.0F);
      double totalLen = spline != null ? spline.getTotalLength() : RaceFinaleTimeline.TRACK_LENGTH;
      double leadDist = RaceFinaleTimeline.computeSplineDistance(active.finalWinnerSlot, active.finalWinnerSlot, currentSec, totalLen);

      if (active.elapsedTicks % 10 == 0 || active.elapsedTicks <= 2) {
         Vec3 anchorPt = spline != null
            ? spline.sampleByDistance(leadDist).pos()
            : active.campfirePos.add((active.travelDir != null ? active.travelDir : new Vec3(0.0, 0.0, 1.0)).scale(leadDist));
         double ay = RaceFinaleTerrainSampler.snapGroundY(level, anchorPt.x, anchorPt.z, anchorPt.y, 4);
         player.setNoGravity(true);
         player.setDeltaMovement(Vec3.ZERO);
         player.teleportTo(anchorPt.x, ay + 2.5, anchorPt.z);
      } else {
         player.setNoGravity(true);
         player.setDeltaMovement(Vec3.ZERO);
      }
   }

   @Nullable
   private static Horse spawnCinematicRaceHorse(
      ServerLevel level, Vec3 lineCenter, Vec3 goalCenter, Vec3 side, double lateral, float yaw
   ) {
      double sx = lineCenter.x + side.x * lateral;
      double sz = lineCenter.z + side.z * lateral;
      double sy = findSafeSurfaceY(level, Mth.floor(sx), Mth.floor(sz), Mth.floor(lineCenter.y));
      ensureChunkLoaded(level, sx, sz);
      Horse horse = EntityType.HORSE.create(level);
      if (horse == null) {
         return null;
      }
      horse.moveTo(sx, sy, sz, yaw, 0.0F);
      horse.setYHeadRot(yaw);
      horse.setYBodyRot(yaw);
      horse.setTamed(true);
      horse.equipSaddle((SoundSource)null);
      horse.setPersistenceRequired();
      horse.setInvulnerable(true);
      if (horse.getAttribute(Attributes.FOLLOW_RANGE) != null) {
         horse.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(128.0);
      }
      if (horse.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
         horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32);
      }
      level.addFreshEntity(horse);
      return horse;
   }

   @Nullable
   private static Mob createNamedSpotlightRider(ServerLevel level, int slot, double x, double y, double z, float yaw) {
      Mob rider;
      switch (slot) {
         case 1 -> {
            @SuppressWarnings("unchecked")
            EntityType<GyroZeppeliEntity> gyroType = (EntityType<GyroZeppeliEntity>)ModCustomMobs.GYRO_ZEPPELI.get();
            GyroZeppeliEntity gyro = gyroType.create(level);
            if (gyro != null) {
               gyro.setCustomName(Component.literal("Gyro Zeppeli").withStyle(ChatFormatting.GREEN));
               gyro.setCustomNameVisible(true);
            }
            rider = gyro;
         }
         case 2 -> {
            HabitantEntity diego = ModCustomMobs.HABITANT.get().create(level);
            if (diego != null) {
               diego.setDiegoRacer(true);
               diego.setHasStand(false);
               diego.setCustomName(Component.literal("Diego Brando").withStyle(ChatFormatting.GOLD));
               diego.setCustomNameVisible(true);
            }
            rider = diego;
         }
         case 3 -> {
            @SuppressWarnings("unchecked")
            EntityType<FukoEntity> fukoType = (EntityType<FukoEntity>)ModCustomMobs.FUKO.get();
            FukoEntity fuko = fukoType.create(level);
            if (fuko != null) {
               fuko.setCustomName(Component.literal("Fuko").withStyle(ChatFormatting.LIGHT_PURPLE));
               fuko.setCustomNameVisible(true);
            }
            rider = fuko;
         }
         case 4 -> {
            YefriEntity yefri = ModCustomMobs.YEFRI.get().create(level);
            if (yefri != null) {
               yefri.setViolent(false);
               yefri.setBossBarVisible(false);
               yefri.setCustomName(Component.literal("Yefri").withStyle(ChatFormatting.AQUA));
               yefri.setCustomNameVisible(true);
            }
            rider = yefri;
         }
         default -> {
            HabitantEntity silas = ModCustomMobs.HABITANT.get().create(level);
            if (silas != null) {
               silas.configureAsSilas(BlockPos.containing(x, y, z));
               silas.setHasStand(false);
               silas.setCustomName(Component.literal("Silas Vance").withStyle(ChatFormatting.GOLD));
               silas.setCustomNameVisible(true);
            }
            rider = silas;
         }
      }
      if (rider != null) {
         rider.moveTo(x, y, z, yaw, 0.0F);
         rider.setYHeadRot(yaw);
         rider.setYBodyRot(yaw);
         rider.setPersistenceRequired();
         rider.setNoAi(true);
         rider.setInvulnerable(true);
         level.addFreshEntity(rider);
      }
      return rider;
   }

   private static boolean canHorseStepForward(ServerLevel level, Horse horse, Vec3 dir) {
      Vec3 ahead = horse.position().add(dir.scale(2.1));
      BlockPos aheadFeet = BlockPos.containing(ahead.x, horse.getY() + 0.4, ahead.z);
      BlockPos aheadHead = aheadFeet.above();
      BlockPos aheadBelow = aheadFeet.below(2);
      return !level.getBlockState(aheadFeet).blocksMotion()
         && !level.getBlockState(aheadHead).blocksMotion()
         && !level.getBlockState(aheadBelow).isAir();
   }

   private static int[] spawnHabitantRacers(
      ServerLevel level, ActiveCinematic active, Vec3 spawnCenter, Vec3 destCenter, Vec3 dir, Vec3 side, int count, double spacing
   ) {
      int[] horseIds = new int[]{-1, -1, -1};
      float yaw = computeYawTowards(spawnCenter.x, spawnCenter.z, destCenter.x, destCenter.z);
      double centerOffset = (count - 1) * 0.5;
      for (int i = 0; i < count; i++) {
         double lateral = (i - centerOffset) * spacing;
         double back = (i % 2) * 1.4;
         double sx = spawnCenter.x + side.x * lateral - dir.x * back;
         double sz = spawnCenter.z + side.z * lateral - dir.z * back;
         double sy = findSafeSurfaceY(level, Mth.floor(sx), Mth.floor(sz), Mth.floor(spawnCenter.y));

         double tx = destCenter.x + side.x * lateral;
         double tz = destCenter.z + side.z * lateral;
         double ty = findSafeSurfaceY(level, Mth.floor(tx), Mth.floor(tz), Mth.floor(destCenter.y));

         ensureChunkLoaded(level, sx, sz);
         Horse horse = EntityType.HORSE.create(level);
         HabitantEntity rider = ModCustomMobs.HABITANT.get().create(level);
         if (horse == null || rider == null) {
            continue;
         }
         horse.moveTo(sx, sy, sz, yaw, 0.0F);
         horse.setYHeadRot(yaw);
         horse.setYBodyRot(yaw);
         horse.setTamed(true);
         horse.equipSaddle((SoundSource)null);
         horse.setPersistenceRequired();
         horse.setInvulnerable(true);
         if (horse.getAttribute(Attributes.FOLLOW_RANGE) != null) {
            horse.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(128.0);
         }
         if (horse.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32);
         }

         rider.moveTo(sx, sy + 0.5, sz, yaw, 0.0F);
         rider.setYHeadRot(yaw);
         rider.setYBodyRot(yaw);
         rider.setHasStand(false);
         rider.setPersistenceRequired();
         rider.setNoAi(true);
         rider.setInvulnerable(true);
         if (i == 0) {
            rider.setDiegoRacer(true);
         }

         level.addFreshEntity(horse);
         level.addFreshEntity(rider);
         rider.startRiding(horse, true);

         if (i < horseIds.length) {
            horseIds[i] = horse.getId();
         }
         CINEMATIC_ACTOR_UUIDS.add(horse.getUUID());
         CINEMATIC_ACTOR_UUIDS.add(rider.getUUID());
         active.scene1Riders.add(new RiderPair(horse.getUUID(), rider.getUUID(), new Vec3(tx, ty, tz)));
      }
      return horseIds;
   }

   private static void markHabitantsCheering(
      ServerLevel level, ActiveCinematic active, Vec3 center, double radius, int ticks, int maxCount
   ) {
      AABB box = new AABB(center, center).inflate(radius);
      List<HabitantEntity> habitants = level.getEntitiesOfClass(
         HabitantEntity.class, box, h -> h.isAlive() && !h.isSecretEnemy()
      );
      int count = 0;
      for (HabitantEntity h : habitants) {
         if (count >= maxCount) {
            break;
         }
         h.setCheering(true, ticks);
         if (count < 4) {
            h.sayReaction(HabitantDialogueBank.ReactionCategory.CHEER_RACERS, false);
         }
         active.cheeringHabitants.add(h.getUUID());
         count++;
      }
   }

   private static void driveRidersTowardDest(ServerLevel level, ActiveCinematic active, double fallbackStepSpeed) {
      for (RiderPair pair : active.scene1Riders) {
         Entity horseEntity = level.getEntity(pair.horseUuid());
         Entity riderEntity = level.getEntity(pair.riderUuid());
         if (horseEntity instanceof Horse horse && horse.isAlive()) {
            double dx = pair.destPos().x - horse.getX();
            double dz = pair.destPos().z - horse.getZ();
            double distSqr = dx * dx + dz * dz;
            if (distSqr > 4.0) {
               if (active.elapsedTicks % 5 == 0 || horse.getNavigation().isDone()) {
                  issueHorseMoveStep(horse, pair.destPos());
               }
               if (horse.onGround() && horse.getDeltaMovement().horizontalDistanceSqr() < 0.0008) {
                  double dist = Math.sqrt(distSqr);
                  horse.setDeltaMovement((dx / dist) * fallbackStepSpeed, horse.getDeltaMovement().y, (dz / dist) * fallbackStepSpeed);
                  float yaw = computeYawTowards(horse.getX(), horse.getZ(), pair.destPos().x, pair.destPos().z);
                  horse.setYRot(yaw);
                  horse.setYBodyRot(yaw);
                  horse.setYHeadRot(yaw);
               }
            } else {
               horse.getNavigation().stop();
               horse.setDeltaMovement(0.0, horse.getDeltaMovement().y, 0.0);
            }
            if (riderEntity instanceof Mob rider && rider.isAlive()) {
               rider.setNoAi(true);
               rider.setYRot(horse.getYRot());
               rider.setYHeadRot(horse.getYRot());
               rider.setYBodyRot(horse.getYRot());
            }
         }
      }
   }

   private static void tickLingeringRacers(MinecraftServer server) {
      if (LINGERING_RACERS.isEmpty()) {
         return;
      }
      Iterator<LingeringRacerGroup> it = LINGERING_RACERS.iterator();
      while (it.hasNext()) {
         LingeringRacerGroup group = it.next();
         group.ticksLeft--;
         ServerLevel level = server.getLevel(group.dimension);
         if (level == null || group.ticksLeft <= 0) {
            if (level != null) {
               for (RiderPair p : group.pairs) {
                  Entity r = level.getEntity(p.riderUuid());
                  if (r != null) {
                     r.discard();
                  }
                  Entity h = level.getEntity(p.horseUuid());
                  if (h != null) {
                     h.discard();
                  }
               }
            }
            it.remove();
         } else if (group.ticksLeft % 5 == 0) {
            for (RiderPair p : group.pairs) {
               Entity h = level.getEntity(p.horseUuid());
               if (h instanceof Horse horse && horse.isAlive()) {
                  issueHorseMoveStep(horse, p.destPos());
               }
            }
         }
      }
   }

   private static void releaseCinematicResources(MinecraftServer server, @Nullable ServerPlayer player, ActiveCinematic active) {
      if (player != null) {
         removeCinematicProtection(player, active);
         if (active.scene == SceneType.RACE_FINISH) {
            player.setNoGravity(false);
            ModNetwork.sendRaceFinale(player, S2CRaceFinaleStartPacket.stop());
         } else {
            ModNetwork.sendRaceCinematicStop(player);
         }
      }

      ServerLevel level = server.getLevel(active.dimension);
      if (level == null) {
         cleanupActorUuids(active);
         return;
      }

      if (active.scene == SceneType.SCENE_1) {
         boolean announced = false;
         for (RiderPair pair : active.scene1Riders) {
            CINEMATIC_ACTOR_UUIDS.remove(pair.horseUuid());
            CINEMATIC_ACTOR_UUIDS.remove(pair.riderUuid());

            Entity horseEntity = level.getEntity(pair.horseUuid());
            if (horseEntity instanceof Horse horse) {
               horse.setInvulnerable(false);
               horse.getNavigation().stop();
            }

            Entity riderEntity = level.getEntity(pair.riderUuid());
            if (riderEntity instanceof HumanStandUserEntity rider && rider.isAlive()) {
               if (RaceCinematicConfig.DISMOUNT_RIDERS_ON_SCENE1_END && rider.isPassenger()) {
                  rider.stopRiding();
               }

               rider.setInvulnerable(false);
               rider.setNoAi(false);
               rider.setSbrHunter(true);
               if (!JEnemies.contains(rider)) {
                  JEnemies.add(rider);
               }

               if (player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
                  rider.setTarget(player);
                  if (JUtils.getStand(rider) == null) {
                     JCraft.summon(level, rider);
                  }
                  if (!announced) {
                     announced = true;
                     player.sendSystemMessage(
                        Component.literal("¡Tres usuarios de Killer Queen te han emboscado en la aldea!")
                           .withStyle(ChatFormatting.RED)
                     );
                  }
               }
            }
         }
      } else if (active.scene == SceneType.SCENE_2 && active.yefriUuid != null) {
         CINEMATIC_ACTOR_UUIDS.remove(active.yefriUuid);
         Entity yefriEntity = level.getEntity(active.yefriUuid);
         if (yefriEntity instanceof YefriEntity yefri && yefri.isAlive()) {
            yefri.setInvulnerable(false);
            yefri.setNoAi(false);
            yefri.assignSoftAndWet();
            yefri.setViolent(true);
            yefri.setViolentTicks(RaceCinematicConfig.YEFRI_COMBAT_VIOLENT_TICKS);
            yefri.setBossBarVisible(true);

            if (player != null && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
               yefri.setTarget(player);
               if (JUtils.getStand(yefri) == null) {
                  JCraft.summon(level, yefri);
               }
               level.playSound(null, yefri.getX(), yefri.getY(), yefri.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.0F);
               player.sendSystemMessage(
                  Component.literal("¡JEFE YEFRI (Soft & Wet): ¡¿KE HACÉS ACÁ DE NOCHE?! ¡VAS A PROBAR MI SOFT & WET!")
                     .withStyle(ChatFormatting.RED)
               );
            }
         }
      } else if (active.scene == SceneType.RACE_START) {
         if (active.cinematicHorseUuid != null) {
            CINEMATIC_ACTOR_UUIDS.remove(active.cinematicHorseUuid);
            Entity h = level.getEntity(active.cinematicHorseUuid);
            if (h instanceof Horse horse) {
               horse.setInvulnerable(false);
               if (active.temporaryCinematicHorse) {
                  if (player != null && player.getVehicle() == horse) {
                     player.stopRiding();
                  }
                  horse.discard();
               }
            }
         }
         if (player != null) {
            SbrRaceManager.activateStage1Race(player);
         }
         stopCheeringHabitants(level, active);
         for (RiderPair p : active.scene1Riders) {
            CINEMATIC_ACTOR_UUIDS.remove(p.horseUuid());
            CINEMATIC_ACTOR_UUIDS.remove(p.riderUuid());
         }
         if (!active.scene1Riders.isEmpty()) {
            LINGERING_RACERS.add(new LingeringRacerGroup(active.dimension, new ArrayList<>(active.scene1Riders), 120));
         }
      } else if (active.scene == SceneType.RACE_FINISH) {
         if (player != null) {
            player.setNoGravity(false);
            player.setDeltaMovement(Vec3.ZERO);
            if (!active.forcedByCommand) {
               Vec3 fin = active.yefriSpawnPos;
               double fy = findSafeSurfaceY(level, Mth.floor(fin.x), Mth.floor(fin.z), Mth.floor(fin.y));
               player.teleportTo(fin.x, fy, fin.z);
               SbrRaceManager.completeStage1FromFinale(player, active.finalWinnerSlot);
            } else {
               Vec3 restore = active.lockedPlayerPos != null ? active.lockedPlayerPos : active.campfirePos;
               double ry = findSafeSurfaceY(level, Mth.floor(restore.x), Mth.floor(restore.z), Mth.floor(restore.y));
               player.teleportTo(restore.x, ry, restore.z);
            }
         }
      } else if (active.scene == SceneType.VILLAGE_ARRIVAL) {
         stopCheeringHabitants(level, active);
         discardTemporaryRiders(level, active);
         if (active.focusNpcUuid != null) {
            CINEMATIC_ACTOR_UUIDS.remove(active.focusNpcUuid);
            if (level.getEntity(active.focusNpcUuid) instanceof HabitantEntity silas && silas.isAlive()) {
               silas.setNoAi(false);
               silas.setInvulnerable(false);
            }
         }
         if (player != null) {
            player.sendSystemMessage(
               Component.literal("¡Llegaste a la Aldea del Trayecto! Busca una cama para descansar, habla con los habitantes o acércate a Silas Vance.")
                  .withStyle(ChatFormatting.AQUA)
            );
         }
      } else if (active.scene == SceneType.GYRO_MEET) {
         if (active.focusNpcUuid != null) {
            CINEMATIC_ACTOR_UUIDS.remove(active.focusNpcUuid);
            if (level.getEntity(active.focusNpcUuid) instanceof GyroZeppeliEntity gyro && gyro.isAlive()) {
               gyro.setNoAi(false);
               gyro.setInvulnerable(false);
               ModNetwork.sendNpcSpeech(gyro, "Gyro Zeppeli", "¡Nyo-ho! Habla conmigo cuando estés listo para aprender el Spin.", 90);
            }
         }
      } else if (active.scene == SceneType.SILAS_BETRAYAL) {
         if (active.focusNpcUuid != null) {
            CINEMATIC_ACTOR_UUIDS.remove(active.focusNpcUuid);
            if (level.getEntity(active.focusNpcUuid) instanceof HabitantEntity silas && silas.isAlive()) {
               silas.setJojoPosing(false);
               silas.setNoAi(false);
               silas.setInvulnerable(false);
               silas.activateBetrayalCombat(player);
            }
         }
      } else if (active.scene == SceneType.TUSK_ACT2_EVOLUTION) {
         if (active.cinematicHorseUuid != null) {
            CINEMATIC_ACTOR_UUIDS.remove(active.cinematicHorseUuid);
            Entity h = level.getEntity(active.cinematicHorseUuid);
            if (h instanceof Horse horse) {
               horse.setInvulnerable(false);
               if (active.temporaryCinematicHorse) {
                  if (player != null && player.getVehicle() == horse) {
                     player.stopRiding();
                  }
                  horse.discard();
               }
            }
         }
         if (player != null) {
            ModNetwork.sendPlayerAnimationToTracking(player, "__jojo_stop_player_animation__");
            if (!active.tuskPhaseTriggered) {
               SpinManager.consumePreparedSpin(player);
               if (!SpinData.hasCompletedLesson(player, 4)) {
                  SpinManager.completeLesson(player, 4);
               }
            }
            if (!active.tuskEmergeTriggered) {
               TuskManager.unlockAndSelectAct2(player);
            }
            if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
               tusk.setVisuallyHidden(false);
               tusk.setAct(2);
            }
            TuskRuntime.State tuskRuntime = TuskRuntime.state(player);
            tuskRuntime.act2PrimaryCooldownEndTick = level.getGameTime() + 20L;
            tuskRuntime.act2PrimaryCooldownTicks = 20;
            TuskManager.sendSync(player);
         }
      } else if (active.scene == SceneType.TUSK_ACT3_EVOLUTION) {
         if (active.cinematicHoleUuid != null) {
            Entity hole = level.getEntity(active.cinematicHoleUuid);
            if (hole != null) {
               hole.discard();
            }
         }
         if (player != null) {
            player.setInvisible(false);
            ModNetwork.sendTuskWormholeStateToTracking(player, false, Vec3.ZERO, -1);
            ModNetwork.sendPlayerAnimationToTracking(player, "__jojo_stop_player_animation__");
            if (!active.tuskEmergeTriggered) {
               TuskManager.unlockAndSelectAct3(player);
            }
            if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
               tusk.setVisuallyHidden(false);
               tusk.setAct(3);
            }
            TuskManager.sendSync(player);
         }
      } else if (active.scene == SceneType.TUSK_ACT1_EVOLUTION) {
         if (player != null) {
            if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk) {
               tusk.setVisuallyHidden(false);
               tusk.setAct(1);
            }
            TuskManager.sendSync(player);
         }
      }
   }

   private static void stopCheeringHabitants(ServerLevel level, ActiveCinematic active) {
      for (UUID id : active.cheeringHabitants) {
         if (level.getEntity(id) instanceof HabitantEntity hab && hab.isAlive()) {
            hab.setCheering(false, 0);
         }
      }
   }

   private static void discardTemporaryRiders(ServerLevel level, ActiveCinematic active) {
      for (RiderPair p : active.scene1Riders) {
         CINEMATIC_ACTOR_UUIDS.remove(p.horseUuid());
         CINEMATIC_ACTOR_UUIDS.remove(p.riderUuid());
         Entity r = level.getEntity(p.riderUuid());
         if (r != null) {
            r.discard();
         }
         Entity h = level.getEntity(p.horseUuid());
         if (h != null) {
            h.discard();
         }
      }
   }

   private static void cleanupActorUuids(ActiveCinematic active) {
      for (RiderPair pair : active.scene1Riders) {
         CINEMATIC_ACTOR_UUIDS.remove(pair.horseUuid());
         CINEMATIC_ACTOR_UUIDS.remove(pair.riderUuid());
      }
      if (active.yefriUuid != null) {
         CINEMATIC_ACTOR_UUIDS.remove(active.yefriUuid);
      }
      if (active.focusNpcUuid != null) {
         CINEMATIC_ACTOR_UUIDS.remove(active.focusNpcUuid);
      }
      if (active.cinematicHorseUuid != null) {
         CINEMATIC_ACTOR_UUIDS.remove(active.cinematicHorseUuid);
      }
      for (UUID rid : active.finaleRiderUuids) {
         CINEMATIC_ACTOR_UUIDS.remove(rid);
      }
      for (UUID hid : active.finaleHorseUuids) {
         CINEMATIC_ACTOR_UUIDS.remove(hid);
      }
   }

   // =========================================================================
   // PROTECCION DEL JUGADOR Y BLOQUEO DE COMBATE DURANTE LA CINEMATICA
   // =========================================================================

   private static boolean applyCinematicProtection(ServerPlayer player, int durationTicks) {
      return applyCinematicProtection(player, durationTicks, true);
   }

   private static boolean applyCinematicProtection(ServerPlayer player, int durationTicks, boolean pauseCombatMode) {
      boolean wasCombatMode = CombatModeData.isCombatMode(player);
      if (pauseCombatMode && wasCombatMode) {
         CombatModeData.setCombatMode(player, false);
         StandManager.syncClientPowerState(player);
      }

      int effectTicks = Math.max(20, durationTicks + 10);
      player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, effectTicks, 4, false, false, false));
      player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, effectTicks, 0, false, false, false));

      protectPlayerFrame(player);
      clearNearbyAggro(player.serverLevel(), player);
      return wasCombatMode;
   }

   private static void removeCinematicProtection(ServerPlayer player, ActiveCinematic active) {
      player.removeEffect(MobEffects.DAMAGE_RESISTANCE);
      player.removeEffect(MobEffects.FIRE_RESISTANCE);

      if (active.pausedCombatMode && active.wasCombatMode) {
         CombatModeData.setCombatMode(player, true);
         StandManager.syncClientPowerState(player);
      }
   }

   private static void protectPlayerFrame(ServerPlayer player) {
      player.setRemainingFireTicks(0);
      player.fallDistance = 0.0F;
      player.setAirSupply(player.getMaxAirSupply());
      player.hurtTime = 0;
      player.hurtDuration = 0;
   }

   private static void clearNearbyAggro(ServerLevel level, ServerPlayer player) {
      AABB area = player.getBoundingBox().inflate(48.0);
      for (Mob mob : level.getEntitiesOfClass(Mob.class, area)) {
         if (mob.getTarget() == player || isCinematicActor(mob)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingAttack(LivingAttackEvent event) {
      LivingEntity entity = event.getEntity();
      if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         return;
      }
      if ((entity instanceof ServerPlayer player && isInCinematic(player)) || isCinematicActor(entity)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingHurt(LivingHurtEvent event) {
      LivingEntity entity = event.getEntity();
      if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         return;
      }
      if ((entity instanceof ServerPlayer player && isInCinematic(player)) || isCinematicActor(entity)) {
         event.setAmount(0.0F);
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
      if (isCinematicActor(event.getEntity())) {
         event.setNewTarget(null);
         event.setCanceled(true);
         return;
      }
      if (event.getNewTarget() instanceof ServerPlayer player && isInCinematic(player)) {
         event.setNewTarget(null);
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         abortCinematic(player);
      }
   }

   @SubscribeEvent
   public static void onPlayerDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         abortCinematic(player);
      }
   }

   // =========================================================================
   // CONSULTAS DE ESTADO, IDEMPOTENCIA Y DETECCION DE SENTADO / HOGUERA
   // =========================================================================

   public static boolean isWithinScene1Time(ServerLevel level) {
      long dayTime = level.getDayTime() % 24000L;
      return dayTime >= RaceCinematicConfig.SCENE1_MIN_DAYTIME && dayTime <= RaceCinematicConfig.SCENE1_MAX_DAYTIME;
   }

   public static boolean isWithinScene2Time(ServerLevel level) {
      long dayTime = level.getDayTime() % 24000L;
      return dayTime >= RaceCinematicConfig.SCENE2_MIN_DAYTIME && dayTime <= RaceCinematicConfig.SCENE2_MAX_DAYTIME;
   }

   public static boolean isWithinVillageArea(Vec3 playerPos, @Nullable Vec3 bedPos) {
      double radiusSqr = RaceCinematicConfig.VILLAGE_RADIUS * RaceCinematicConfig.VILLAGE_RADIUS;
      return distSqr(playerPos, RaceCinematicConfig.VILLAGE_CENTER_X, RaceCinematicConfig.VILLAGE_CENTER_Y, RaceCinematicConfig.VILLAGE_CENTER_Z) <= radiusSqr
         || (bedPos != null
            && distSqr(bedPos, RaceCinematicConfig.VILLAGE_CENTER_X, RaceCinematicConfig.VILLAGE_CENTER_Y, RaceCinematicConfig.VILLAGE_CENTER_Z) <= radiusSqr);
   }

   public static boolean isWithinCampfireArea(Vec3 playerPos) {
      double radiusSqr = RaceCinematicConfig.CAMPFIRE_RADIUS * RaceCinematicConfig.CAMPFIRE_RADIUS;
      return distSqr(playerPos, RaceCinematicConfig.CAMPFIRE_X, RaceCinematicConfig.CAMPFIRE_Y, RaceCinematicConfig.CAMPFIRE_Z) <= radiusSqr;
   }

   @Nullable
   public static BlockPos findNearestCampfire(ServerLevel level, BlockPos center, double radius, boolean requireLit) {
      int r = Mth.ceil(radius);
      double radiusSqr = radius * radius;
      BlockPos best = null;
      double bestDistSqr = Double.MAX_VALUE;
      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

      for (int dx = -r; dx <= r; dx++) {
         for (int dz = -r; dz <= r; dz++) {
            for (int dy = -3; dy <= 3; dy++) {
               cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
               BlockState state = level.getBlockState(cursor);
               if (!state.is(BlockTags.CAMPFIRES)) {
                  continue;
               }
               if (requireLit && state.hasProperty(CampfireBlock.LIT) && !state.getValue(CampfireBlock.LIT)) {
                  continue;
               }
               double d2 = cursor.distSqr(center);
               if (d2 <= radiusSqr && d2 < bestDistSqr) {
                  bestDistSqr = d2;
                  best = cursor.immutable();
               }
            }
         }
      }
      return best;
   }

   public static boolean isPlayerSitting(ServerPlayer player) {
      if (player.getTags().contains(RaceCinematicConfig.SITTING_SCOREBOARD_TAG)) {
         return true;
      }

      if (player.isPassenger() && player.getVehicle() != null) {
         Entity vehicle = player.getVehicle();
         ResourceLocation vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
         String configuredId = RaceCinematicConfig.SEAT_ENTITY_ID == null ? "" : RaceCinematicConfig.SEAT_ENTITY_ID.trim();
         if (!configuredId.isEmpty() && !"auto".equalsIgnoreCase(configuredId)) {
            return vehicleId != null && vehicleId.toString().equalsIgnoreCase(configuredId);
         }

         if (vehicle instanceof AbstractHorse
            || vehicle instanceof AbstractMinecart
            || vehicle instanceof Boat
            || vehicle instanceof Pig
            || vehicle instanceof Strider
            || vehicle instanceof Camel
            || vehicle instanceof Llama) {
            return false;
         }

         if (vehicleId != null) {
            String path = vehicleId.getPath().toLowerCase(Locale.ROOT);
            if (path.contains("sit")
               || path.contains("seat")
               || path.contains("chair")
               || path.contains("bench")
               || path.contains("stool")
               || path.contains("cushion")) {
               return true;
            }
         }

         return !(vehicle instanceof LivingEntity);
      }

      return RaceCinematicConfig.ALLOW_CROUCH_FALLBACK && player.isCrouching();
   }

   private static String tagForScene(SceneType scene) {
      return switch (scene) {
         case SCENE_1 -> RaceCinematicConfig.TAG_SCENE1_DONE;
         case SCENE_2 -> RaceCinematicConfig.TAG_SCENE2_DONE;
         case RACE_START -> RaceCinematicConfig.TAG_RACE_START_DONE;
         case VILLAGE_ARRIVAL -> RaceCinematicConfig.TAG_VILLAGE_ARRIVAL_DONE;
         case GYRO_MEET -> RaceCinematicConfig.TAG_GYRO_MEET_DONE;
         case SILAS_BETRAYAL -> RaceCinematicConfig.TAG_SILAS_BETRAYAL_DONE;
         case START_VILLAGE_DISCOVERY -> RaceCinematicConfig.TAG_START_VILLAGE_DISCOVERY_DONE;
         case TUSK_ACT2_EVOLUTION -> RaceCinematicConfig.TAG_TUSK_ACT2_EVO_DONE;
         case TUSK_ACT3_EVOLUTION -> RaceCinematicConfig.TAG_TUSK_ACT3_EVO_DONE;
         case TUSK_ACT1_EVOLUTION -> RaceCinematicConfig.TAG_TUSK_ACT1_EVO_DONE;
         case RACE_FINISH -> RaceCinematicConfig.TAG_RACE_FINISH_DONE;
      };
   }

   public static boolean isSceneCompleted(ServerLevel level, ServerPlayer player, SceneType scene) {
      String tag = tagForScene(scene);
      if (player.getTags().contains(tag)) {
         return true;
      }
      if (RaceCinematicConfig.GLOBAL_ONCE_PER_WORLD) {
         RaceCinematicSavedData data = RaceCinematicSavedData.get(level);
         return switch (scene) {
            case SCENE_1 -> data.isScene1GlobalDone();
            case SCENE_2 -> data.isScene2GlobalDone();
            case RACE_START -> data.isRaceStartGlobalDone();
            case VILLAGE_ARRIVAL -> data.isVillageArrivalGlobalDone();
            case GYRO_MEET -> data.isGyroMeetGlobalDone();
            case SILAS_BETRAYAL -> data.isSilasBetrayalGlobalDone();
            case START_VILLAGE_DISCOVERY -> data.isStartVillageDiscoveryGlobalDone();
            case TUSK_ACT2_EVOLUTION -> data.isTuskAct2EvoGlobalDone();
            case TUSK_ACT3_EVOLUTION -> data.isTuskAct3EvoGlobalDone();
            case TUSK_ACT1_EVOLUTION -> data.isTuskAct1EvoGlobalDone();
            case RACE_FINISH -> data.isRaceFinishGlobalDone();
         };
      }
      return false;
   }

   private static void markSceneCompleted(ServerLevel level, ServerPlayer player, SceneType scene) {
      String tag = tagForScene(scene);
      player.addTag(tag);
      if (RaceCinematicConfig.GLOBAL_ONCE_PER_WORLD) {
         RaceCinematicSavedData data = RaceCinematicSavedData.get(level);
         switch (scene) {
            case SCENE_1 -> data.setScene1GlobalDone(true);
            case SCENE_2 -> data.setScene2GlobalDone(true);
            case RACE_START -> data.setRaceStartGlobalDone(true);
            case VILLAGE_ARRIVAL -> data.setVillageArrivalGlobalDone(true);
            case GYRO_MEET -> data.setGyroMeetGlobalDone(true);
            case SILAS_BETRAYAL -> data.setSilasBetrayalGlobalDone(true);
            case START_VILLAGE_DISCOVERY -> data.setStartVillageDiscoveryGlobalDone(true);
            case TUSK_ACT2_EVOLUTION -> data.setTuskAct2EvoGlobalDone(true);
            case TUSK_ACT3_EVOLUTION -> data.setTuskAct3EvoGlobalDone(true);
            case TUSK_ACT1_EVOLUTION -> data.setTuskAct1EvoGlobalDone(true);
            case RACE_FINISH -> data.setRaceFinishGlobalDone(true);
         }
      }
   }

   // =========================================================================
   // API PUBLICA PARA COMANDOS DE ADMINISTRACION / PRUEBAS (/jojo cinematic)
   // =========================================================================

   public static void forceStartScene(ServerPlayer player, SceneType scene) {
      switch (scene) {
         case SCENE_1 -> startScene1(player, player.blockPosition(), true);
         case SCENE_2 -> {
            BlockPos campfire = findNearestCampfire(
               player.serverLevel(), player.blockPosition(), RaceCinematicConfig.CAMPFIRE_RADIUS, false
            );
            startScene2(player, campfire, true);
         }
         case RACE_START -> {
            List<StevenSteelEntity> stevens = player.serverLevel().getEntitiesOfClass(
               StevenSteelEntity.class, player.getBoundingBox().inflate(48.0)
            );
            startRaceStartCinematic(player, stevens.isEmpty() ? null : stevens.get(0), player.blockPosition(), null, true);
         }
         case VILLAGE_ARRIVAL -> startVillageArrivalCinematic(player, player.blockPosition());
         case GYRO_MEET -> {
            List<GyroZeppeliEntity> gyros = player.serverLevel().getEntitiesOfClass(
               GyroZeppeliEntity.class, player.getBoundingBox().inflate(48.0)
            );
            if (!gyros.isEmpty()) {
               startGyroMeetCinematic(player, gyros.get(0));
            } else {
               player.sendSystemMessage(Component.literal("No hay ningún Gyro Zeppeli cercano (48 bloques).").withStyle(ChatFormatting.YELLOW));
            }
         }
         case SILAS_BETRAYAL -> {
            ServerLevel lvl = player.serverLevel();
            List<HabitantEntity> silasList = lvl.getEntitiesOfClass(
               HabitantEntity.class, player.getBoundingBox().inflate(48.0), HabitantEntity::isSecretEnemy
            );
            HabitantEntity silas;
            if (!silasList.isEmpty()) {
               silas = silasList.get(0);
            } else {
               Vec3 look = player.getLookAngle();
               Vec3 flat = new Vec3(look.x, 0.0, look.z);
               flat = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : new Vec3(0.0, 0.0, 1.0);
               double sx = player.getX() + flat.x * 4.5;
               double sz = player.getZ() + flat.z * 4.5;
               double sy = findSafeSurfaceY(lvl, Mth.floor(sx), Mth.floor(sz), Mth.floor(player.getY()));
               silas = ModCustomMobs.HABITANT.get().create(lvl);
               if (silas == null) {
                  return;
               }
               silas.moveTo(sx, sy, sz, computeYawTowards(sx, sz, player.getX(), player.getZ()), 0.0F);
               silas.configureAsSilas(BlockPos.containing(sx, sy, sz));
               lvl.addFreshEntity(silas);
            }
            startSilasBetrayalCinematic(player, silas);
         }
         case START_VILLAGE_DISCOVERY -> {
            List<StevenSteelEntity> stevens = player.serverLevel().getEntitiesOfClass(
               StevenSteelEntity.class, player.getBoundingBox().inflate(96.0)
            );
            Vec3 center = !stevens.isEmpty() ? stevens.get(0).position() : player.position();
            startStartVillageDiscoveryCinematic(player, center);
         }
         case TUSK_ACT1_EVOLUTION -> {
            if (StandManager.getStandType(player).orElse(null) != StandType.TUSK) {
               RaceManager.grantRace(player, RaceType.SPIN);
               SpinManager.configureFullyUnlockedForCommand(player);
               StandManager.grantStand(player, StandType.TUSK);
               TuskData.setUnlockedAct(player, 1);
               TuskData.setCurrentAct(player, 1);
               TuskData.restoreAllNails(player);
            }
            startTuskAct1AwakeningCinematic(player);
         }
         case TUSK_ACT2_EVOLUTION -> startTuskAct2EvolutionCinematic(player, true);
         case TUSK_ACT3_EVOLUTION -> startTuskAct3EvolutionCinematic(player, true, true);
         case RACE_FINISH -> {
            CompoundTag sbr = NpcQuestManager.getSbrData(player);
            int leader = sbr.getInt("leader_slot");
            Vec3 forward = player.getLookAngle().multiply(1.0, 0.0, 1.0);
            forward = forward.lengthSqr() > 1.0E-5 ? forward.normalize() : new Vec3(0.0, 0.0, 1.0);
            BlockPos finishBp = BlockPos.containing(
               player.getX() + forward.x * RaceFinaleTimeline.TRACK_LENGTH,
               player.getY(),
               player.getZ() + forward.z * RaceFinaleTimeline.TRACK_LENGTH
            );
            startRaceFinishCinematic(player, finishBp, leader, true);
         }
      }
   }

   public static void resetPlayerScenes(ServerPlayer player, String target) {
      String normalized = target == null ? "all" : target.toLowerCase(Locale.ROOT);
      ServerLevel level = player.serverLevel();
      RaceCinematicSavedData data = RaceCinematicConfig.GLOBAL_ONCE_PER_WORLD ? RaceCinematicSavedData.get(level) : null;

      if ("scene1".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_SCENE1_DONE);
         if (data != null) {
            data.setScene1GlobalDone(false);
         }
      }

      if ("scene2".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_SCENE2_DONE);
         if (data != null) {
            data.setScene2GlobalDone(false);
         }
      }

      if ("race_start".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_RACE_START_DONE);
         if (data != null) {
            data.setRaceStartGlobalDone(false);
         }
      }

      if ("village_arrival".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_VILLAGE_ARRIVAL_DONE);
         if (data != null) {
            data.setVillageArrivalGlobalDone(false);
         }
      }

      if ("gyro_meet".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_GYRO_MEET_DONE);
         if (data != null) {
            data.setGyroMeetGlobalDone(false);
         }
      }

      if ("silas_betrayal".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_SILAS_BETRAYAL_DONE);
         if (data != null) {
            data.setSilasBetrayalGlobalDone(false);
         }
      }

      if ("start_village".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_START_VILLAGE_DISCOVERY_DONE);
         if (data != null) {
            data.setStartVillageDiscoveryGlobalDone(false);
         }
      }

      if ("tusk_act1".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_TUSK_ACT1_EVO_DONE);
         if (data != null) {
            data.setTuskAct1EvoGlobalDone(false);
         }
      }

      if ("tusk_act2".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_TUSK_ACT2_EVO_DONE);
         if (data != null) {
            data.setTuskAct2EvoGlobalDone(false);
         }
      }

      if ("tusk_act3".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_TUSK_ACT3_EVO_DONE);
         if (data != null) {
            data.setTuskAct3EvoGlobalDone(false);
         }
      }

      if ("race_finish".equals(normalized) || "all".equals(normalized)) {
         player.removeTag(RaceCinematicConfig.TAG_RACE_FINISH_DONE);
         if (data != null) {
            data.setRaceFinishGlobalDone(false);
         }
      }
   }

   public static boolean abortCinematic(ServerPlayer player) {
      if (player == null) {
         return false;
      }
      ActiveCinematic active = ACTIVE_CINEMATICS.remove(player.getUUID());
      if (active == null) {
         ModNetwork.sendRaceCinematicStop(player);
         return false;
      }
      releaseCinematicResources(player.getServer(), player, active);
      return true;
   }

   public static Component buildStatusMessage(ServerPlayer player) {
      ServerLevel level = player.serverLevel();
      long dayTime = level.getDayTime() % 24000L;
      boolean scene1Done = isSceneCompleted(level, player, SceneType.SCENE_1);
      boolean scene2Done = isSceneCompleted(level, player, SceneType.SCENE_2);
      boolean sitting = isPlayerSitting(player);
      BlockPos nearCampfire = findNearestCampfire(
         level, player.blockPosition(), RaceCinematicConfig.CAMPFIRE_RADIUS, RaceCinematicConfig.REQUIRE_LIT_CAMPFIRE
      );

      String vehicleStr = "ninguno";
      if (player.isPassenger() && player.getVehicle() != null) {
         ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(player.getVehicle().getType());
         vehicleStr = key != null ? key.toString() : player.getVehicle().getType().toString();
      }

      String modeStr = RaceCinematicConfig.USE_FIXED_MAP_COORDINATES ? "FIJO" : "DINAMICO";
      String campfireStr = nearCampfire != null ? nearCampfire.toShortString() : "ninguna";

      return Component.literal(
         "[RaceCinematic] Jugador=" + player.getScoreboardName()
            + " | Camara=NATIVA_JOJO | Modo=" + modeStr
            + " | Activa=" + isInCinematic(player)
            + " | DayTime=" + dayTime
            + " | Scene1Done=" + scene1Done
            + " | Scene2Done=" + scene2Done + " (Hoguera=" + campfireStr + ", Sentado=" + sitting + ", Vehiculo=" + vehicleStr + ")"
      );
   }

   // =========================================================================
   // UTILIDADES DE TERRENO, CHUNKS Y GEOMETRIA
   // =========================================================================

   private static double findSafeSurfaceY(ServerLevel level, int x, int z, int referenceY) {
      ensureChunkLoaded(level, x, z);
      // Buscar primero en los desplazamientos mas cercanos a referenceY para evitar subir a techos
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      for (int radius = 0; radius <= 6; radius++) {
         int[] offsets = radius == 0 ? new int[]{0} : new int[]{-radius, radius};
         for (int dy : offsets) {
            int y = Mth.clamp(referenceY + dy, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 3);
            pos.set(x, y, z);
            if (isStandableClear(level, pos)) {
               return (double)y;
            }
         }
      }

      int hmY = level.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).getY();
      if (hmY > level.getMinBuildHeight() + 1) {
         return (double)hmY;
      }
      return (double)referenceY;
   }

   private static boolean isStandableClear(ServerLevel level, BlockPos feetPos) {
      BlockState below = level.getBlockState(feetPos.below());
      BlockState feet = level.getBlockState(feetPos);
      BlockState head = level.getBlockState(feetPos.above());
      return below.blocksMotion()
         && below.getFluidState().isEmpty()
         && !feet.blocksMotion()
         && feet.getFluidState().isEmpty()
         && !head.blocksMotion()
         && head.getFluidState().isEmpty();
   }

   private static double scoreGroundCandidate(ServerLevel level, Vec3 pos, double referenceY) {
      BlockPos feetPos = BlockPos.containing(pos);
      BlockState below = level.getBlockState(feetPos.below());
      double score = 0.0;
      if (isStandableClear(level, feetPos)) {
         score += 25.0;
      } else {
         score -= 40.0;
      }
      if (!below.getFluidState().isEmpty()) {
         score -= 80.0;
      }
      if (level.canSeeSky(feetPos)) {
         score += 15.0;
      }
      score -= Math.abs(pos.y - referenceY) * 3.0;
      return score;
   }

   private static void ensureChunkLoaded(ServerLevel level, double x, double z) {
      int chunkX = SectionPos.blockToSectionCoord(Mth.floor(x));
      int chunkZ = SectionPos.blockToSectionCoord(Mth.floor(z));
      level.getChunk(chunkX, chunkZ);
   }

   private static float computeYawTowards(double fromX, double fromZ, double toX, double toZ) {
      double dx = toX - fromX;
      double dz = toZ - fromZ;
      if (dx * dx + dz * dz < 1.0E-6) {
         return 0.0F;
      }
      return Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
   }

   private static double distSqr(Vec3 pos, double x, double y, double z) {
      double dx = pos.x - x;
      double dy = pos.y - y;
      double dz = pos.z - z;
      return dx * dx + dy * dy + dz * dz;
   }
}
