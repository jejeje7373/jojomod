package com.jojo.mod.cinematic;

import com.jojo.mod.JojoMod;
import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2CRaceCinematicPacket;
import com.jojo.mod.stand.StandManager;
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
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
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
      SCENE_2
   }

   private record RiderPair(UUID horseUuid, UUID riderUuid, Vec3 destPos) {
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
      @Nullable
      private final Vec3 lockedPlayerPos;
      private final Vec3 campfirePos;
      private final Vec3 yefriSpawnPos;
      private final List<RiderPair> scene1Riders = new ArrayList<>();
      private int elapsedTicks;
      private boolean yefriSpawned;
      private UUID yefriUuid;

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
         this.scene = scene;
         this.playerUuid = playerUuid;
         this.dimension = dimension;
         this.totalDurationTicks = totalDurationTicks;
         this.wasCombatMode = wasCombatMode;
         this.lockedPlayerPos = lockedPlayerPos;
         this.campfirePos = campfirePos;
         this.yefriSpawnPos = yefriSpawnPos;
      }
   }

   private static final Map<UUID, ActiveCinematic> ACTIVE_CINEMATICS = new ConcurrentHashMap<>();
   private static final Set<UUID> CINEMATIC_ACTOR_UUIDS = ConcurrentHashMap.newKeySet();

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

      if (server.getTickCount() % 5 == 0) {
         checkScene2Triggers(server);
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
         } else {
            tickScene2(level, player, active);
         }

         if (active.elapsedTicks >= active.totalDurationTicks) {
            iterator.remove();
            releaseCinematicResources(server, player, active);
         }
      }
   }

   private static void releaseCinematicResources(MinecraftServer server, @Nullable ServerPlayer player, ActiveCinematic active) {
      if (player != null) {
         removeCinematicProtection(player, active);
         ModNetwork.sendRaceCinematicStop(player);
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
      } else if (active.yefriUuid != null) {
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
   }

   // =========================================================================
   // PROTECCION DEL JUGADOR Y BLOQUEO DE COMBATE DURANTE LA CINEMATICA
   // =========================================================================

   private static boolean applyCinematicProtection(ServerPlayer player, int durationTicks) {
      boolean wasCombatMode = CombatModeData.isCombatMode(player);
      if (wasCombatMode) {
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

      if (active.wasCombatMode) {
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

   public static boolean isSceneCompleted(ServerLevel level, ServerPlayer player, SceneType scene) {
      String tag = scene == SceneType.SCENE_1 ? RaceCinematicConfig.TAG_SCENE1_DONE : RaceCinematicConfig.TAG_SCENE2_DONE;
      if (player.getTags().contains(tag)) {
         return true;
      }
      if (RaceCinematicConfig.GLOBAL_ONCE_PER_WORLD) {
         RaceCinematicSavedData data = RaceCinematicSavedData.get(level);
         return scene == SceneType.SCENE_1 ? data.isScene1GlobalDone() : data.isScene2GlobalDone();
      }
      return false;
   }

   private static void markSceneCompleted(ServerLevel level, ServerPlayer player, SceneType scene) {
      String tag = scene == SceneType.SCENE_1 ? RaceCinematicConfig.TAG_SCENE1_DONE : RaceCinematicConfig.TAG_SCENE2_DONE;
      player.addTag(tag);
      if (RaceCinematicConfig.GLOBAL_ONCE_PER_WORLD) {
         RaceCinematicSavedData data = RaceCinematicSavedData.get(level);
         if (scene == SceneType.SCENE_1) {
            data.setScene1GlobalDone(true);
         } else {
            data.setScene2GlobalDone(true);
         }
      }
   }

   // =========================================================================
   // API PUBLICA PARA COMANDOS DE ADMINISTRACION / PRUEBAS (/jojo cinematic)
   // =========================================================================

   public static void forceStartScene(ServerPlayer player, SceneType scene) {
      if (scene == SceneType.SCENE_1) {
         startScene1(player, player.blockPosition(), true);
      } else {
         BlockPos campfire = findNearestCampfire(
            player.serverLevel(), player.blockPosition(), RaceCinematicConfig.CAMPFIRE_RADIUS, false
         );
         startScene2(player, campfire, true);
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
