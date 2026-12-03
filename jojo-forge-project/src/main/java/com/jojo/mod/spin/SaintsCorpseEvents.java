package com.jojo.mod.spin;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.registry.ModStructures;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.tusk.TuskManager;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class SaintsCorpseEvents {
   private static final String KEY_INSIDE_PALM = "jojo.inside_devils_palm";
   private static final String KEY_FIRST_ARRIVAL_DONE = "jojo.dp_first_arrival_done";
   private static final String KEY_FIRST_PART_GRANTED = "jojo.dp_first_part_granted";
   private static final String KEY_FIRST_PALM_ID = "jojo.dp_first_palm_id";
   private static final String KEY_LAST_BOSS_PALM_ID = "jojo.dp_last_boss_palm_id";
   private static final String KEY_LAST_BOSS_TICK = "jojo.dp_last_boss_tick";
   public static final String TAG_DEVILS_PALM_BOSS = "jojo.devils_palm_boss";

   public static float FIRST_VISIT_STAND_CHANCE = 0.15F;
   public static float OTHER_PART_STAND_CHANCE = 0.22F;
   public static int FIRST_PART_ROLL_INTERVAL_TICKS = 80;
   public static float FIRST_PART_DROP_CHANCE = 0.35F;
   public static float RIGHT_ARM_WEIGHT = 0.35F;
   public static long SAME_PALM_BOSS_RESPAWN_TICKS = 3600L;

   private SaintsCorpseEvents() {
   }

   public static StructureStart getActiveDevilsPalmAt(ServerLevel level, BlockPos pos) {
      if (level == null || pos == null) {
         return null;
      } else {
         StructureStart start = level.structureManager().getStructureWithPieceAt(pos, ModStructures.DEVILS_PALM_KEY);
         if (start != null && start.isValid()) {
            return start;
         } else {
            int surfaceY = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
            BlockPos surfacePos = new BlockPos(pos.getX(), surfaceY, pos.getZ());
            StructureStart surfaceStart = level.structureManager().getStructureWithPieceAt(surfacePos, ModStructures.DEVILS_PALM_KEY);
            return surfaceStart != null && surfaceStart.isValid() ? surfaceStart : null;
         }
      }
   }

   public static boolean isInsideDevilsPalm(ServerLevel level, BlockPos pos) {
      return getActiveDevilsPalmAt(level, pos) != null;
   }

   @SubscribeEvent
   public static void onPlayerTick(PlayerTickEvent event) {
      if (event.phase == Phase.END && event.player instanceof ServerPlayer player && !player.isSpectator() && player.isAlive()) {
         if (player.tickCount % 20 == 0) {
            ServerLevel level = player.serverLevel();
            StructureStart start = getActiveDevilsPalmAt(level, player.blockPosition());
            boolean inside = start != null;
            CompoundTag data = player.getPersistentData();
            boolean wasInside = data.getBoolean(KEY_INSIDE_PALM);

            // If player walked far away from the first Devil's Palm (> 96 blocks), clear the first-palm grace marker
            // so re-encountering any Devil's Palm later will trigger a boss fight.
            if (!inside && data.getBoolean(KEY_FIRST_PART_GRANTED) && data.contains(KEY_FIRST_PALM_ID)) {
               ChunkPos firstChunk = new ChunkPos(data.getLong(KEY_FIRST_PALM_ID));
               double dx = player.getX() - (double)firstChunk.getMiddleBlockX();
               double dz = player.getZ() - (double)firstChunk.getMiddleBlockZ();
               if (dx * dx + dz * dz > 9216.0) {
                  data.remove(KEY_FIRST_PALM_ID);
               }
            }

            // Keep Right Arm + Spin resonance active whenever carried
            if (SpinData.isSpinUser(player) && !SpinData.isCorpseLeftArmBound(player)) {
               ItemStack rightArmSample = new ItemStack((Item)ModItems.SAINTS_CORPSE_RIGHT_ARM.get());
               if (player.getInventory().contains(rightArmSample)) {
                  SpinData.setCorpseLeftArmBound(player, true);
                  ModNetwork.sendSpinCorpseBinding(player);
                  ModNetwork.sendSpinSync(player);
                  player.displayClientMessage(
                     Component.translatable("message.jojo.corpse.right_arm_resonates").withStyle(ChatFormatting.GOLD), false
                  );
               }
            }

            if (!inside) {
               if (wasInside) {
                  data.putBoolean(KEY_INSIDE_PALM, false);
               }
               return;
            }

            long structureId = start.getChunkPos().toLong();
            if (!wasInside) {
               data.putBoolean(KEY_INSIDE_PALM, true);
               SpinData.setVisitedDevilsPalm(player, true);
               level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SAND_STEP, SoundSource.AMBIENT, 0.9F, 0.65F);

               if (!data.getBoolean(KEY_FIRST_ARRIVAL_DONE)) {
                  // FIRST TIME EVER ARRIVING AT DEVIL'S PALM:
                  // Low chance for the Saint's Corpse to awaken a Stand directly!
                  data.putBoolean(KEY_FIRST_ARRIVAL_DONE, true);
                  data.putLong(KEY_FIRST_PALM_ID, structureId);
                  player.displayClientMessage(
                     Component.translatable("message.jojo.devils_palm.first_arrival").withStyle(ChatFormatting.GOLD), false
                  );
                  tryLowChanceFirstVisitStand(level, player);
               } else if (!data.getBoolean(KEY_FIRST_PART_GRANTED)) {
                  player.displayClientMessage(
                     Component.translatable("message.jojo.devils_palm.entered").withStyle(ChatFormatting.GOLD), true
                  );
               }
            }

            if (!data.getBoolean(KEY_FIRST_PART_GRANTED)) {
               // Phase 1: Player hasn't received their first Saint's Corpse Part yet — roll to grant it in this first Devil's Palm
               level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.9, player.getZ(), 5, 1.4, 0.5, 1.4, 0.01);
               if (player.tickCount % Math.max(20, FIRST_PART_ROLL_INTERVAL_TICKS) == 0
                  && player.getRandom().nextFloat() < FIRST_PART_DROP_CHANCE) {
                  data.putBoolean(KEY_FIRST_PART_GRANTED, true);
                  data.putLong(KEY_FIRST_PALM_ID, structureId);
                  spawnCorpsePartDrop(level, player, player.position(), player.getLookAngle());
               }
            } else {
               // Phase 2: Player ALREADY found the structure and received a Saint's Corpse Part!
               // Every subsequent encounter with a Devil's Palm spawns a Boss to fight!
               boolean stillInInitialGracePalm = data.contains(KEY_FIRST_PALM_ID) && data.getLong(KEY_FIRST_PALM_ID) == structureId;
               if (!stillInInitialGracePalm) {
                  trySpawnDevilsPalmBoss(level, player, start, structureId, data);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onBossDeath(LivingDeathEvent event) {
      LivingEntity dying = event.getEntity();
      if (!dying.level().isClientSide()
         && dying.level() instanceof ServerLevel level
         && dying.getPersistentData().getBoolean(TAG_DEVILS_PALM_BOSS)) {
         ServerPlayer killer = null;
         Entity sourceEntity = event.getSource().getEntity();
         if (sourceEntity instanceof ServerPlayer sp) {
            killer = sp;
         } else {
            List<ServerPlayer> nearby = level.getEntitiesOfClass(
               ServerPlayer.class, dying.getBoundingBox().inflate(48.0), p -> p.isAlive() && !p.isSpectator()
            );
            if (!nearby.isEmpty()) {
               killer = nearby.get(0);
            }
         }

         Item part = rollPartForPlayer(killer, level);
         ItemStack reward = new ItemStack(part);
         ItemEntity drop = new ItemEntity(level, dying.getX(), dying.getY() + 0.4, dying.getZ(), reward.copy());
         drop.setPickUpDelay(10);
         drop.setGlowingTag(true);
         drop.setUnlimitedLifetime();
         drop.setDeltaMovement(0.0, 0.22, 0.0);
         level.addFreshEntity(drop);

         level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, dying.getX(), dying.getY() + 1.0, dying.getZ(), 50, 0.6, 0.8, 0.6, 0.16);
         level.playSound(null, dying.getX(), dying.getY(), dying.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9F, 1.15F);
         if (killer != null) {
            killer.displayClientMessage(
               Component.translatable("message.jojo.devils_palm.boss_defeated", new Object[]{reward.getHoverName()}).withStyle(ChatFormatting.GOLD),
               false
            );
         }
      }
   }

   private static void tryLowChanceFirstVisitStand(ServerLevel level, ServerPlayer player) {
      // Tusk ACT1 ONLY awakens via the Right Arm of the Saint's Corpse.
      // First-arrival judgment in the Devil's Palm can only awaken OTHER Stands at low probability.
      if (!StandManager.ownsAnyStand(player) && !StandMobSupport.hasJCraftStand(player)) {
         if (player.getRandom().nextFloat() < FIRST_VISIT_STAND_CHANCE) {
            if (grantRandomOtherStandFromCorpse(player)) {
               playCorpseStandAwakenedEffects(level, player);
            }
         }
      }
   }

   public static void playCorpseStandAwakenedEffects(ServerLevel level, ServerPlayer player) {
      level.sendParticles(
         ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1.1, player.getZ(), 55, 0.55, 0.85, 0.55, 0.18
      );
      level.playSound(
         null,
         player.getX(),
         player.getY(),
         player.getZ(),
         (SoundEvent)ModSounds.STAND_ARROW_USE.get(),
         SoundSource.PLAYERS,
         1.15F,
         1.05F
      );
      player.displayClientMessage(
         Component.translatable("message.jojo.devils_palm.stand_awakened").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
         false
      );
   }

   public static void clearNonTuskStandsForRightArm(ServerPlayer player) {
      if (player != null) {
         try {
            CommonStandComponent standComp = JComponentPlatformUtils.getStandComponent(player);
            if (standComp != null && !StandTypeUtil.isNone(standComp.getType())) {
               standComp.setTypeAndSkin((StandType)JStandTypeRegistry.NONE.get(), 0, false);
            }
            net.arna.jcraft.api.stand.StandEntity activeJStand = net.arna.jcraft.common.util.JUtils.getStand(player);
            if (activeJStand != null) {
               activeJStand.desummon();
            }
         } catch (Throwable ignored) {
         }

         if (StandManager.ownsAnyStand(player)
            && StandManager.getStandType(player).orElse(null) != com.jojo.mod.stand.StandType.TUSK) {
            StandManager.revokeStand(player);
         }
      }
   }

   public static boolean grantRandomOtherStandFromCorpse(ServerPlayer player) {
      try {
         CommonStandComponent standComp = JComponentPlatformUtils.getStandComponent(player);
         List<StandType> regularStands = StandTypeUtil.streamAllRegular()
            .filter(type -> type != null && !StandTypeUtil.isNone(type))
            .toList();
         int poolSize = regularStands.size() + 1;
         int pick = player.getRandom().nextInt(poolSize);
         if (pick < regularStands.size() && standComp != null) {
            StandType chosen = regularStands.get(pick);
            standComp.setType(chosen);
            JCraft.summon(player.level(), player);
            CombatModeData.setCombatMode(player, true);
            ModNetwork.sendVampireSync(player);
            return true;
         } else if (StandManager.grantStand(player, com.jojo.mod.stand.StandType.THE_WORLD)) {
            StandManager.summonOwnedStand(player);
            CombatModeData.setCombatMode(player, true);
            ModNetwork.sendVampireSync(player);
            return true;
         }
      } catch (Throwable ignored) {
      }

      return false;
   }

   private static void trySpawnDevilsPalmBoss(
      ServerLevel level, ServerPlayer player, StructureStart start, long structureId, CompoundTag data
   ) {
      ChunkPos centerChunk = start.getChunkPos();
      BlockPos centerBase = new BlockPos(centerChunk.getMiddleBlockX(), player.getBlockY(), centerChunk.getMiddleBlockZ());
      AABB searchArea = new AABB(centerBase).inflate(72.0, 40.0, 72.0);
      List<Mob> activeBosses = level.getEntitiesOfClass(
         Mob.class, searchArea, mob -> mob.isAlive() && mob.getPersistentData().getBoolean(TAG_DEVILS_PALM_BOSS)
      );
      if (!activeBosses.isEmpty()) {
         Mob existingBoss = activeBosses.get(0);
         if (existingBoss.getTarget() == null) {
            existingBoss.setTarget(player);
         }
         return;
      }

      long gameTime = level.getGameTime();
      long lastBossPalm = data.contains(KEY_LAST_BOSS_PALM_ID) ? data.getLong(KEY_LAST_BOSS_PALM_ID) : Long.MIN_VALUE;
      long lastBossTick = data.getLong(KEY_LAST_BOSS_TICK);
      if (lastBossPalm == structureId && gameTime - lastBossTick < SAME_PALM_BOSS_RESPAWN_TICKS) {
         return;
      }

      data.putLong(KEY_LAST_BOSS_PALM_ID, structureId);
      data.putLong(KEY_LAST_BOSS_TICK, gameTime);

      Vec3 look = player.getLookAngle();
      Vec3 horiz = new Vec3(look.x, 0.0, look.z);
      if (horiz.lengthSqr() < 1.0E-4) {
         horiz = new Vec3(0.0, 0.0, 1.0);
      } else {
         horiz = horiz.normalize();
      }

      double spawnX = player.getX() + horiz.x * 10.0;
      double spawnZ = player.getZ() + horiz.z * 10.0;
      // Pull slightly toward the Devil's Palm center basin so the boss emerges inside the arena
      spawnX = spawnX * 0.65 + (double)centerChunk.getMiddleBlockX() * 0.35;
      spawnZ = spawnZ * 0.65 + (double)centerChunk.getMiddleBlockZ() * 0.35;
      int spawnY = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(spawnX), (int)Math.floor(spawnZ));

      Mob spawnedBoss = createDevilsPalmBossEntity(level, player);
      if (spawnedBoss != null) {
         float yaw = (float)(Math.atan2(player.getZ() - spawnZ, player.getX() - spawnX) * (180.0 / Math.PI)) - 90.0F;
         spawnedBoss.moveTo(spawnX, (double)spawnY, spawnZ, yaw, 0.0F);
         spawnedBoss.getPersistentData().putBoolean(TAG_DEVILS_PALM_BOSS, true);
         spawnedBoss.setPersistenceRequired();
         spawnedBoss.setTarget(player);
         if (level.addFreshEntity(spawnedBoss)) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spawnX, (double)spawnY + 1.0, spawnZ, 2, 0.3, 0.3, 0.3, 0.0);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, spawnX, (double)spawnY + 1.2, spawnZ, 45, 0.6, 0.9, 0.6, 0.15);
            level.playSound(null, spawnX, (double)spawnY, spawnZ, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.85F, 1.15F);
            player.displayClientMessage(
               Component.translatable("message.jojo.devils_palm.boss_spawned").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
               false
            );
         }
      }
   }

   private static Mob createDevilsPalmBossEntity(ServerLevel level, ServerPlayer target) {
      if (level.random.nextFloat() < 0.18F) {
         DioBossEntity dio = (DioBossEntity)((EntityType)ModCustomMobs.DIO_BOSS.get()).create(level);
         if (dio != null) {
            dio.setCustomName(Component.translatable("entity.jojo.devils_palm_dio_boss").withStyle(ChatFormatting.GOLD));
            return dio;
         }
      }

      HumanStandUserEntity guardian = (HumanStandUserEntity)((EntityType)ModCustomMobs.STAND_USER.get()).create(level);
      if (guardian == null) {
         return null;
      } else {
         guardian.setSkinVariant(level.random.nextInt(HumanStandUserEntity.SKIN_COUNT));
         StandType[] eliteStands = new StandType[]{
            (StandType)JStandTypeRegistry.D4C.get(),
            (StandType)JStandTypeRegistry.MANDOM.get(),
            (StandType)JStandTypeRegistry.KILLER_QUEEN.get(),
            (StandType)JStandTypeRegistry.KING_CRIMSON.get(),
            (StandType)JStandTypeRegistry.WHITE_SNAKE.get(),
            (StandType)JStandTypeRegistry.THE_HAND.get()
         };
         String[] eliteNames = new String[]{"D4C", "Mandom", "Killer Queen", "King Crimson", "Whitesnake", "The Hand"};
         int idx = level.random.nextInt(eliteStands.length + 1);
         String standLabel;
         if (idx < eliteStands.length && eliteStands[idx] != null) {
            guardian.assignSpecificJCraftStand(eliteStands[idx], level.random.nextInt(3));
            standLabel = eliteNames[idx];
         } else {
            guardian.setStandType(HumanStandUserEntity.STAND_TUSK);
            guardian.setTuskAct(4);
            standLabel = "Tusk ACT4";
         }

         Component bossTitle = Component.translatable("entity.jojo.devils_palm_guardian", new Object[]{standLabel})
            .withStyle(ChatFormatting.GOLD);
         guardian.configureAsDevilsPalmBoss(bossTitle);
         return guardian;
      }
   }

   private static void spawnCorpsePartDrop(ServerLevel level, ServerPlayer player, Vec3 basePos, Vec3 lookDir) {
      Item part = rollPartForPlayer(player, level);
      ItemStack dropStack = new ItemStack(part);
      Vec3 horiz = new Vec3(lookDir.x, 0.0, lookDir.z);
      if (horiz.lengthSqr() > 1.0E-4) {
         horiz = horiz.normalize().scale(1.15);
      }

      double dropX = basePos.x + horiz.x;
      double dropZ = basePos.z + horiz.z;
      int surfaceY = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(dropX), (int)Math.floor(dropZ));
      double dropY = Math.abs((double)surfaceY - basePos.y) <= 4.0 ? (double)surfaceY + 0.25 : basePos.y + 0.25;

      ItemEntity itemEntity = new ItemEntity(level, dropX, dropY, dropZ, dropStack.copy());
      itemEntity.setPickUpDelay(10);
      itemEntity.setGlowingTag(true);
      itemEntity.setUnlimitedLifetime();
      itemEntity.setDeltaMovement(0.0, 0.18, 0.0);
      level.addFreshEntity(itemEntity);

      level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, dropX, dropY + 0.5, dropZ, 36, 0.45, 0.65, 0.45, 0.12);
      level.sendParticles(ParticleTypes.END_ROD, dropX, dropY + 0.6, dropZ, 18, 0.35, 0.55, 0.35, 0.04);
      level.playSound(null, dropX, dropY, dropZ, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.35F);
      player.displayClientMessage(
         Component.translatable("message.jojo.corpse.part_found", new Object[]{dropStack.getHoverName()}).withStyle(ChatFormatting.GOLD),
         false
      );
   }

   public static Item rollPartForPlayer(ServerPlayer player, ServerLevel level) {
      boolean hasRightArm = player != null
         && (SpinData.isCorpseRightArmAbsorbed(player)
            || player.getInventory().contains(new ItemStack((Item)ModItems.SAINTS_CORPSE_RIGHT_ARM.get())));
      net.minecraft.util.RandomSource rand = player != null ? player.getRandom() : level.random;
      if (!hasRightArm && rand.nextFloat() < RIGHT_ARM_WEIGHT) {
         return (Item)ModItems.SAINTS_CORPSE_RIGHT_ARM.get();
      } else {
         Item[] allParts = new Item[]{
            (Item)ModItems.SAINTS_CORPSE_RIGHT_ARM.get(),
            (Item)ModItems.SAINTS_CORPSE_LEFT_ARM.get(),
            (Item)ModItems.SAINTS_CORPSE_HEART.get(),
            (Item)ModItems.SAINTS_CORPSE_EYES.get(),
            (Item)ModItems.SAINTS_CORPSE_SPINE.get(),
            (Item)ModItems.SAINTS_CORPSE_RIB_CAGE.get()
         };
         return allParts[rand.nextInt(allParts.length)];
      }
   }
}
