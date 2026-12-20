package com.jojo.mod.mob;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.SbrCorpseMysteryManager;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.mojang.datafixers.util.Pair;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.extensions.IForgeEntity;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class SbrRaceManager {
   private static final String NBT_ROOT = "jojo_sbr";
   private static final String KEY_ENROLLED = "enrolled";
   private static final String KEY_RACING = "racing";
   private static final String KEY_STAGE1_DONE = "stage1_done";
   private static final String KEY_CP_INDEX = "cp_index";
   private static final String KEY_CP0 = "cp0";
   private static final String KEY_CP1 = "cp1";
   private static final String KEY_CP2 = "cp2";
   private static final String KEY_CP3 = "cp3";
   private static final String KEY_VILLAGE_ARRIVED = "village_arrived";
   private static final String KEY_START_POS = "start_pos";
   private static final String KEY_HUNTER_CD = "hunter_cd";
   private static final String KEY_DIO_BOSS_SPAWNED = "dio_boss_spawned";
   private static final String KEY_DIO_BOSS_DEFEATED = "dio_boss_defeated";
   private static final String KEY_DIO_BOSS_UUID = "dio_boss_uuid";
   private static final TagKey<Structure> SBR_ROUTE_VILLAGES = TagKey.create(
      Registries.STRUCTURE, new ResourceLocation("jojo", "sbr_route_villages")
   );
   private static final TagKey<Structure> SBR_STAGE1_GREEN_VILLAGES = TagKey.create(
      Registries.STRUCTURE, new ResourceLocation("wild_west_structure", "sbr_stage1_green_villages")
   );
   private static final TagKey<Structure> SBR_STAGE1_CAMPS = TagKey.create(
      Registries.STRUCTURE, new ResourceLocation("wild_west_structure", "sbr_stage1_camps")
   );
   private static final ResourceKey<Biome> DEVILS_PALM_BIOME = ResourceKey.create(Registries.BIOME, new ResourceLocation("jcraft", "devils_palm"));
   private static final int REGISTRATION_COST = 32;
   private static final Map<UUID, ServerBossEvent> BOSS_BARS = new ConcurrentHashMap<>();
   private static final String KEY_GYRO_QUEST_STARTED = "gyro_quest_started";
   private static final String KEY_GYRO_BOW_HITS = "gyro_bow_hits";
   private static final String KEY_GYRO_NOTE_GIVEN = "gyro_note_given";

   private SbrRaceManager() {
   }

   private static CompoundTag getSbrData(ServerPlayer var0) {
      CompoundTag var1 = ((IForgeEntity)var0).getPersistentData();
      if (!var1.contains("jojo_sbr")) {
         var1.put("jojo_sbr", new CompoundTag());
      }

      return var1.getCompound("jojo_sbr");
   }

   public static boolean isPlayerEnrolled(ServerPlayer player) {
      return player != null && getSbrData(player).getBoolean("enrolled");
   }

   public static ItemStack createSbrTicket() {
      ItemStack var0 = new ItemStack(Items.FILLED_MAP, 1);
      var0.setHoverName(Component.literal("Ticket Steel Ball Run").withStyle(ChatFormatting.GOLD));
      CompoundTag var1 = var0.getOrCreateTag();
      var1.putBoolean("sbr_ticket", true);
      CompoundTag var2 = var1.getCompound("display");
      ListTag var3 = new ListTag();
      var3.add(
         StringTag.valueOf(
            Serializer.toJson(Component.literal("Entrega este ticket al aldeano del establo para recibir tu caballo.").withStyle(ChatFormatting.GRAY))
         )
      );
      var2.put("Lore", var3);
      var1.put("display", var2);
      return var0;
   }

   public static void onTicketPurchased(ServerPlayer var0) {
      CompoundTag var1 = getSbrData(var0);
      var1.putBoolean("enrolled", true);
      var0.sendSystemMessage(
         Component.literal("Oficial SBR: ¡Recibiste tu Ticket Steel Ball Run! Llévalo al aldeano del establo para obtener tu caballo.")
            .withStyle(ChatFormatting.GREEN)
      );
   }

   public static void handleStableMasterInteract(ServerPlayer var0, SbrStableMasterEntity var1) {
      ensureGyroNearNpc(var1);
      if (!consumeSbrTicket(var0.getInventory())) {
         var0.sendSystemMessage(
            Component.literal("Encargado del Establo: Necesitas un Ticket Steel Ball Run. Compra uno en el Saloon SBR por 32 esmeraldas.")
               .withStyle(ChatFormatting.YELLOW)
         );
         var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
      } else {
         CompoundTag var2 = getSbrData(var0);
         var2.putBoolean("enrolled", true);
         if (hasLivingPlayerHorse(var0)) {
            var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.15F);
            var0.sendSystemMessage(
               Component.literal(
                     "Encargado del Establo: ¡Veo que ya tienes tu propio caballo vivo! Me quedo con tu Ticket Steel Ball Run para registrar tu entrada. ¡Mucha buena suerte en la carrera, ve al Partidor con Steven Steel!"
                  )
                  .withStyle(ChatFormatting.GOLD)
            );
         } else {
            ServerLevel var3 = var0.serverLevel();
            Horse var4 = (Horse)EntityType.HORSE.create(var3);
            if (var4 != null) {
               var4.moveTo(var1.getX(), var1.getY(), var1.getZ(), var0.getYRot(), 0.0F);
               var4.tameWithName(var0);
               var4.equipSaddle(SoundSource.NEUTRAL);
               if (var4.getAttribute(Attributes.MAX_HEALTH) != null) {
                  var4.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30.0);
                  var4.setHealth(30.0F);
               }

               if (var4.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
                  var4.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.31);
               }

               var4.setCustomName(Component.literal("Caballo SBR de " + var0.getName().getString()));
               var3.addFreshEntity(var4);
            }

            var3.playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.15F);
            var0.sendSystemMessage(
               Component.literal("Encargado del Establo: ¡Aquí tienes tu caballo con montura! Dirígete al Partidor con Steven Steel.")
                  .withStyle(ChatFormatting.GOLD)
            );
         }
      }
   }

   private static boolean consumeSbrTicket(Inventory var0) {
      for (int var1 = 0; var1 < var0.getContainerSize(); var1++) {
         ItemStack var2 = var0.getItem(var1);
         if (!var2.isEmpty() && var2.hasTag() && var2.getTag().getBoolean("sbr_ticket")) {
            var2.shrink(1);
            return true;
         }
      }

      return false;
   }

   public static void handleRegistrarInteract(ServerPlayer var0, SbrRegistrarEntity var1) {
      ensureGyroNearNpc(var1);
      CompoundTag var2 = getSbrData(var0);
      if (var2.getBoolean("enrolled")) {
         var0.sendSystemMessage(
            Component.literal("Oficial SBR: Ya estás inscrito en la Steel Ball Run. ¡Dirígete al Partidor con Steven Steel!").withStyle(ChatFormatting.GOLD)
         );
      } else {
         int var3 = countEmeralds(var0.getInventory());
         if (var3 < 32) {
            var0.sendSystemMessage(
               Component.literal(
                     "Oficial SBR: ¿Tienes 32 esmeraldas para inscribirte en la Steel Ball Run? Tienes " + var3 + "/32. Vuelve con 32 esmeraldas."
                  )
                  .withStyle(ChatFormatting.YELLOW)
            );
            var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
         } else {
            consumeEmeralds(var0.getInventory(), 32);
            var2.putBoolean("enrolled", true);
            var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.15F);
            var0.sendSystemMessage(
               Component.literal("Oficial SBR: ¡Pagaste 32 esmeraldas! Estás inscrito en la Steel Ball Run. Habla con Steven Steel en el Partidor.")
                  .withStyle(ChatFormatting.GREEN)
            );
         }
      }
   }

   public static void handleStevenSteelInteract(ServerPlayer var0, StevenSteelEntity var1) {
      ensureGyroNearNpc(var1);
      CompoundTag var2 = getSbrData(var0);
      if (!var2.getBoolean("enrolled")) {
         var0.sendSystemMessage(
            Component.literal("Steven Steel: ¡Bienvenido! Primero inscríbete en el Saloon de Inscripción con 32 esmeraldas.")
               .withStyle(ChatFormatting.YELLOW)
         );
         var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
      } else if (var2.getBoolean("racing")) {
         int var9 = var2.getInt("cp_index");
         BlockPos var10 = readBlockPos(var2, keyForIndex(var9));
         int var11 = var10 != null ? (int)Math.sqrt(var0.blockPosition().distSqr(var10)) : 0;
         var0.sendSystemMessage(
            Component.literal("Steven Steel: ¡Ya estás corriendo la Stage 1! Siguiente punto: " + checkpointLabel(var9) + " (" + var11 + "m).")
               .withStyle(ChatFormatting.GOLD)
         );
      } else {
         ServerLevel var3 = var0.serverLevel();
         BlockPos var4 = var1.blockPosition();
         BlockPos var5 = findGreenVillage(var3, var4);
         BlockPos var6 = findWildWestCamp(var3, var5);
         BlockPos var7 = findPuntaDelDiablo(var3, var6);
         BlockPos var8 = findStage1Finish(var3, var6, var7);
         prepareStage1Race(var2, var4, var5, var6, var7, var8);
         if (!RaceCinematicManager.isInCinematic(var0)) {
            RaceCinematicManager.startRaceStartCinematic(var0, var1, var4, var5);
         } else {
            openStartingGates(var3, var4);
            activateStage1Race(var0);
         }
      }
   }

   private static void prepareStage1Race(CompoundTag var2, BlockPos var4, BlockPos var5, BlockPos var6, BlockPos var7, BlockPos var8) {
      var2.putBoolean("racing", false);
      var2.putInt("cp_index", 0);
      var2.putBoolean("village_arrived", false);
      var2.putInt("hunter_cd", 300);
      var2.putBoolean("dio_boss_spawned", false);
      var2.putBoolean("dio_boss_defeated", false);
      var2.remove("dio_boss_uuid");
      var2.putInt("race_ticks", 0);
      var2.putInt("leader_slot", 0);
      var2.putBoolean("finish_cinematic_played", false);
      writeBlockPos(var2, "start_pos", var4);
      writeBlockPos(var2, "cp0", var5);
      writeBlockPos(var2, "cp1", var6);
      writeBlockPos(var2, "cp2", var7);
      writeBlockPos(var2, "cp3", var8);
   }

   public static void activateStage1Race(ServerPlayer var0) {
      if (var0 == null) {
         return;
      }
      CompoundTag var2 = getSbrData(var0);
      if (var2.getBoolean("racing")) {
         return;
      }
      ServerLevel var3 = var0.serverLevel();
      BlockPos startPos = readBlockPos(var2, "start_pos");
      if (startPos == null) {
         startPos = var0.blockPosition();
         BlockPos var5 = findGreenVillage(var3, startPos);
         BlockPos var6 = findWildWestCamp(var3, var5);
         BlockPos var7 = findPuntaDelDiablo(var3, var6);
         BlockPos var8 = findStage1Finish(var3, var6, var7);
         prepareStage1Race(var2, startPos, var5, var6, var7, var8);
      }
      openStartingGates(var3, startPos);
      var2.putBoolean("racing", true);
      var3.playSound(null, var0.getX(), var0.getY(), var0.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.4F, 0.9F);
      var0.sendSystemMessage(Component.literal("Steven Steel: ¡3... 2... 1... COMIENZA LA STEEL BALL RUN — STAGE 1!").withStyle(ChatFormatting.GOLD));
      var0.sendSystemMessage(
         Component.literal(
               "Ruta Stage 1: [1] Aldea con Vegetación (Descansa en una cama) -> [2] Campfire Wild West -> [3] Punta del Diablo -> [4] Meta Stage 1."
            )
            .withStyle(ChatFormatting.AQUA)
      );
      updateBossBar(var0, var2);
   }

   @SubscribeEvent
   public static void onBedRightClick(RightClickBlock var0) {
      if (!var0.getLevel().isClientSide() && var0.getEntity() instanceof ServerPlayer var1) {
         BlockState var10 = var0.getLevel().getBlockState(var0.getPos());
         if (var10.getBlock() instanceof BedBlock) {
            CompoundTag var3 = getSbrData(var1);
            if (var3.getBoolean("racing") && var3.getInt("cp_index") == 0) {
               BlockPos var4 = readBlockPos(var3, "cp0");
               if (var4 != null) {
                  double var5 = (double)var4.getX() + 0.5 - var1.getX();
                  double var7 = (double)var4.getZ() + 0.5 - var1.getZ();
                  if (!(var5 * var5 + var7 * var7 > 12100.0)) {
                     var0.setCanceled(true);
                     var1.setHealth(var1.getMaxHealth());
                     var1.getFoodData().eat(20, 1.0F);
                     var3.putInt("cp_index", 1);
                     var3.putBoolean("cp_reached_aldea", true);
                     ServerLevel var9 = var1.serverLevel();
                     var9.playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.2F, 1.1F);
                     var1.sendSystemMessage(
                        Component.literal("¡Descansaste en la aldea y recuperaste energías! Siguiente destino: Campfire Wild West.")
                           .withStyle(ChatFormatting.GOLD)
                     );
                     SbrCorpseMysteryManager.onCheckpointReached(var1, 1);
                     CompanionAffinityManager.tickCompanionRaceCommentary(var1, 1, var3.getInt("leader_slot") == 0 ? 1 : 2, true);
                     updateBossBar(var1, var3);
                  }
               }
            }
         }
      }
   }

   public static void openStartingGates(ServerLevel var0, BlockPos var1) {
      for (int var2 = -12; var2 <= 12; var2++) {
         for (int var3 = -2; var3 <= 5; var3++) {
            for (int var4 = -12; var4 <= 12; var4++) {
               BlockPos var5 = var1.offset(var2, var3, var4);
               BlockState var6 = var0.getBlockState(var5);
               if (var6.getBlock() instanceof FenceGateBlock && var6.hasProperty(FenceGateBlock.OPEN) && !(Boolean)var6.getValue(FenceGateBlock.OPEN)) {
                  var0.setBlock(var5, (BlockState)var6.setValue(FenceGateBlock.OPEN, true), 3);
               }
            }
         }
      }
   }

   private static BlockPos findGreenVillage(ServerLevel var0, BlockPos var1) {
      BlockPos routeVillage = var0.findNearestMapStructure(SBR_ROUTE_VILLAGES, var1, 100, false);
      if (routeVillage != null && routeVillage.distSqr(var1) >= 10000.0) {
         return surfaceAt(var0, routeVillage.getX(), routeVillage.getZ());
      }
      BlockPos var2 = var0.findNearestMapStructure(SBR_STAGE1_GREEN_VILLAGES, var1, 80, false);
      if (var2 != null && var2.distSqr(var1) >= 10000.0) {
         return surfaceAt(var0, var2.getX(), var2.getZ());
      } else {
         Pair var3 = var0.findClosestBiome3d(var0x -> var0x.is(Biomes.PLAINS), var1, 1600, 64, 64);
         if (var3 != null && var3.getFirst() != null) {
            BlockPos var4 = (BlockPos)var3.getFirst();
            return surfaceAt(var0, var4.getX(), var4.getZ());
         } else {
            return surfaceAt(var0, var1.getX() + 200, var1.getZ() + 160);
         }
      }
   }

   private static BlockPos findWildWestCamp(ServerLevel var0, BlockPos var1) {
      BlockPos var2 = var0.findNearestMapStructure(SBR_STAGE1_CAMPS, var1, 48, false);
      if (var2 != null && var2.distSqr(var1) >= 14400.0 && var2.distSqr(var1) <= 1000000.0) {
         return surfaceAt(var0, var2.getX(), var2.getZ());
      } else {
         BlockPos var3 = surfaceAt(var0, var1.getX() + 180, var1.getZ() + 220);
         placeCampfireCheckpointMarker(var0, var3);
         return var3;
      }
   }

   private static BlockPos findPuntaDelDiablo(ServerLevel var0, BlockPos var1) {
      Pair var2 = var0.findClosestBiome3d(var0x -> var0x.is(DEVILS_PALM_BIOME), var1, 4000, 64, 64);
      if (var2 != null && var2.getFirst() != null && ((BlockPos)var2.getFirst()).distSqr(var1) >= 14400.0) {
         BlockPos var3 = (BlockPos)var2.getFirst();
         return surfaceAt(var0, var3.getX(), var3.getZ());
      } else {
         return surfaceAt(var0, var1.getX() + 260, var1.getZ() + 280);
      }
   }

   private static BlockPos findStage1Finish(ServerLevel var0, BlockPos var1, BlockPos var2) {
      int var3 = var2.getX() - var1.getX();
      int var4 = var2.getZ() - var1.getZ();
      double var5 = Math.max(1.0, Math.sqrt((double)var3 * (double)var3 + (double)var4 * (double)var4));
      int var7 = var2.getX() + (int)Math.round((double)var3 / var5 * 380.0);
      int var8 = var2.getZ() + (int)Math.round((double)var4 / var5 * 380.0);
      BlockPos var9 = surfaceAt(var0, var7, var8);
      placeFinishLineMarker(var0, var9);
      return var9;
   }

   private static BlockPos surfaceAt(ServerLevel var0, int var1, int var2) {
      int var3 = var0.getHeightmapPos(Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(var1, 0, var2)).getY();
      if (var3 < var0.getMinBuildHeight() + 5) {
         var3 = 65;
      }

      return new BlockPos(var1, var3, var2);
   }

   private static void placeCampfireCheckpointMarker(ServerLevel var0, BlockPos var1) {
      if (var0.isLoaded(var1)) {
         if (var0.getBlockState(var1.below()).isAir()) {
            var0.setBlockAndUpdate(var1.below(), Blocks.COARSE_DIRT.defaultBlockState());
         }

         var0.setBlockAndUpdate(var1, Blocks.JIGSAW.defaultBlockState());
         var0.setBlockAndUpdate(var1.offset(2, 0, 0), Blocks.BRICKS.defaultBlockState());
         var0.setBlockAndUpdate(var1.offset(-2, 0, 0), Blocks.BRICKS.defaultBlockState());
      }
   }

   public static void placeFinishLineMarker(ServerLevel var0, BlockPos var1) {
      if (var0.isLoaded(var1)) {
         for (int var2 = -3; var2 <= 3; var2++) {
            var0.setBlockAndUpdate(var1.offset(var2, -1, 0), (Math.abs(var2) % 2 == 0 ? Blocks.PURPLE_SHULKER_BOX : Blocks.CYAN_GLAZED_TERRACOTTA).defaultBlockState());
         }

         for (int var3 = 0; var3 < 4; var3++) {
            var0.setBlockAndUpdate(var1.offset(-3, var3, 0), Blocks.NETHERRACK.defaultBlockState());
            var0.setBlockAndUpdate(var1.offset(3, var3, 0), Blocks.NETHERRACK.defaultBlockState());
         }

         for (int var4 = -3; var4 <= 3; var4++) {
            var0.setBlockAndUpdate(var1.offset(var4, 4, 0), Blocks.OAK_STAIRS.defaultBlockState());
         }
      }
   }

   @SubscribeEvent
   public static void onServerTick(ServerTickEvent var0) {
      if (var0.phase == Phase.END && var0.getServer() != null) {
         if (var0.getServer().getTickCount() % 10 == 0) {
            for (ServerPlayer var2 : var0.getServer().getPlayerList().getPlayers()) {
               CompoundTag var3 = getSbrData(var2);
               if (!var3.getBoolean("racing")) {
                  removeBossBar(var2);
               } else if (var2.isAlive()) {
                  tickPlayerRace(var2, var3);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void onPlayerLoggedOut(PlayerLoggedOutEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         removeBossBar(var1);
      }
   }

   private static void tickPlayerRace(ServerPlayer var0, CompoundTag var1) {
      ServerLevel var2 = var0.serverLevel();
      int var3 = var1.getInt("cp_index");
      BlockPos var4 = readBlockPos(var1, keyForIndex(var3));
      if (var4 == null) {
         var1.putBoolean("racing", false);
         removeBossBar(var0);
      } else {
         double var5 = (double)var4.getX() + 0.5 - var0.getX();
         double var7 = (double)var4.getZ() + 0.5 - var0.getZ();
         double var9 = Math.sqrt(var5 * var5 + var7 * var7);

         int raceTicks = var1.getInt("race_ticks") + 10;
         var1.putInt("race_ticks", raceTicks);
         double cpFrac = Math.min(0.95, Math.max(0.0, 1.0 - var9 / 450.0));
         double playerProgress = Math.min(1.0, (var3 + cpFrac) / 4.0);
         double rivalProgress = Math.min(0.96, (double)raceTicks / 5600.0);
         int leaderSlot = playerProgress >= rivalProgress ? 0 : (((raceTicks / 400) % 2 == 0) ? 2 : 1);
         var1.putInt("leader_slot", leaderSlot);
         int playerRank = leaderSlot == 0 ? 1 : 2;

         updateBossBar(var0, var1);
         spawnDirectionGuide(var2, var0, var5, var7, var9);
         CompanionAffinityManager.tickCompanionRaceCommentary(var0, var3, playerRank, false);

         if (var3 == 0) {
            if (var9 <= 68.0 && !var1.getBoolean("village_arrived")) {
               var1.putBoolean("village_arrived", true);
               var1.putBoolean("cp_reached_aldea", true);
               RaceCinematicManager.startVillageArrivalCinematic(var0, var4);
            }
         } else if (var3 >= 3) {
            if (var9 <= 90.0 && !var1.getBoolean("finish_cinematic_played") && !RaceCinematicManager.isInCinematic(var0)) {
               var1.putBoolean("finish_cinematic_played", true);
               RaceCinematicManager.startRaceFinishCinematic(var0, var4, leaderSlot, false);
               return;
            }
            if (var1.getBoolean("dio_boss_spawned") && !var1.getBoolean("dio_boss_defeated")) {
               if (var1.hasUUID("dio_boss_uuid")) {
                  Entity trackedDio = var2.getEntity(var1.getUUID("dio_boss_uuid"));
                  if (trackedDio instanceof DioBossEntity dioBoss) {
                     if (!dioBoss.isAlive() || dioBoss.isDeadOrDying()) {
                        var1.putBoolean("dio_boss_defeated", true);
                     } else if (dioBoss.getTarget() == null && !var0.isCreative() && !var0.isSpectator()) {
                        dioBoss.setTarget(var0);
                     }
                  } else if (var2.isLoaded(var4) && var9 <= 28.0) {
                     spawnStageFinalDioBoss(var2, var0, var1, var4);
                  }
               } else if (var9 <= 28.0) {
                  spawnStageFinalDioBoss(var2, var0, var1, var4);
               }
            } else if (var9 <= 28.0 && !var1.getBoolean("dio_boss_spawned") && !var1.getBoolean("dio_boss_defeated")) {
               spawnStageFinalDioBoss(var2, var0, var1, var4);
            }

            if (var1.getBoolean("dio_boss_defeated") && var9 <= 36.0) {
               completeStage1Race(var2, var0, var1);
               return;
            }
         } else if (var9 <= 26.0) {
            int var11 = var3 + 1;
            var1.putInt("cp_index", var11);
            if (var3 == 1) {
               var1.putBoolean("cp_reached_campfire", true);
            } else if (var3 == 2) {
               var1.putBoolean("cp_reached_punta", true);
            }
            BlockPos var12 = readBlockPos(var1, keyForIndex(var11));
            if (var11 == 3 && var12 != null) {
               placeFinishLineMarker(var2, var12);
            }

            var2.playSound(null, var0.getX(), var0.getY(), var0.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.2F, 1.2F);
            var0.sendSystemMessage(
               Component.literal("¡Punto alcanzado: " + checkpointLabel(var3) + "! Siguiente destino: " + checkpointLabel(var11) + ".")
                  .withStyle(ChatFormatting.GOLD)
            );
            SbrCorpseMysteryManager.onCheckpointReached(var0, var11);
            CompanionAffinityManager.tickCompanionRaceCommentary(var0, var11, playerRank, true);
            updateBossBar(var0, var1);
         }

         if (hasAnyStand(var0)) {
            int var13 = var1.getInt("hunter_cd") - 10;
            if (var13 <= 0) {
               spawnRaceStandAttacker(var2, var0);
               var13 = 500 + var2.random.nextInt(240);
            }

            var1.putInt("hunter_cd", var13);
         }
      }
   }

   private static boolean hasAnyStand(ServerPlayer var0) {
      return StandManager.getStandType(var0).isPresent() ? true : StandMobSupport.hasJCraftStand(var0);
   }

   private static void spawnRaceStandAttacker(ServerLevel var0, ServerPlayer var1) {
      AABB var2 = var1.getBoundingBox().inflate(48.0);
      List var3 = var0.getEntitiesOfClass(HumanStandUserEntity.class, var2, HumanStandUserEntity::isSbrHunter);
      if (var3.size() < 2) {
         double var4 = var0.random.nextDouble() * 3.141592653589793 * 2.0;
         double var6 = 16.0 + var0.random.nextDouble() * 8.0;
         int var8 = (int)Math.round(var1.getX() + Math.cos(var4) * var6);
         int var9 = (int)Math.round(var1.getZ() + Math.sin(var4) * var6);
         BlockPos var10 = surfaceAt(var0, var8, var9);
         HumanStandUserEntity var11 = (HumanStandUserEntity)((EntityType)ModCustomMobs.STAND_USER.get()).create(var0);
         if (var11 != null) {
            var11.moveTo(
               (double)var10.getX() + 0.5, (double)var10.getY() + 0.1, (double)var10.getZ() + 0.5, var0.random.nextFloat() * 360.0F, 0.0F
            );
            var11.finalizeSpawn(var0, var0.getCurrentDifficultyAt(var10), MobSpawnType.EVENT, null, null);
            var11.setSbrHunter(true);
            var11.setTarget(var1);
            var0.addFreshEntity(var11);
            var1.sendSystemMessage(Component.literal("¡Un usuario de Stand competidor te embosca por participar en la Steel Ball Run!").withStyle(ChatFormatting.RED));
         }
      }
   }

   private static void spawnStageFinalDioBoss(ServerLevel var0, ServerPlayer var1, CompoundTag var2, BlockPos var3) {
      BlockPos spawnPos = surfaceAt(var0, var3.getX() + 2, var3.getZ() + 2);
      DioBossEntity dio = (DioBossEntity)((EntityType)ModCustomMobs.DIO_BOSS.get()).create(var0);
      if (dio != null) {
         dio.moveTo((double)spawnPos.getX() + 0.5, (double)spawnPos.getY(), (double)spawnPos.getZ() + 0.5, var1.getYRot() + 180.0F, 0.0F);
         dio.finalizeSpawn(var0, var0.getCurrentDifficultyAt(spawnPos), MobSpawnType.EVENT, null, null);
         dio.setPersistenceRequired();
         dio.setCustomName(Component.literal("DIO — Jefe Final Stage 1").withStyle(ChatFormatting.LIGHT_PURPLE));
         dio.setCustomNameVisible(true);
         if (!var1.isCreative() && !var1.isSpectator()) {
            dio.setTarget(var1);
         }

         var0.addFreshEntity(dio);
         var2.putBoolean("dio_boss_spawned", true);
         var2.putBoolean("dio_boss_defeated", false);
         var2.putUUID("dio_boss_uuid", dio.getUUID());
         var0.playSound(null, dio.getX(), dio.getY(), dio.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.3F, 0.95F);
         var1.sendSystemMessage(
            Component.literal("¡JEFE FINAL DE STAGE 1: DIO (The World) ha aparecido en la Meta! ¡Derrótalo para ganar el Stage!")
               .withStyle(ChatFormatting.RED)
         );
         updateBossBar(var1, var2);
      }
   }

   private static void completeStage1Race(ServerLevel var0, ServerPlayer var1, CompoundTag var2) {
      var2.putBoolean("racing", false);
      var2.putBoolean("stage1_done", true);
      var2.putBoolean("cp_reached_aldea", true);
      var2.putBoolean("cp_reached_campfire", true);
      var2.putBoolean("cp_reached_punta", true);
      var2.putBoolean("cp_reached_meta", true);
      removeBossBar(var1);
      var0.playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.4F, 1.0F);
      var1.sendSystemMessage(
         Component.literal("¡STAGE 1 COMPLETADA! Has derrotado al jefe final DIO y completado el primer tramo de la Steel Ball Run.")
            .withStyle(ChatFormatting.GOLD)
      );
      var1.giveExperiencePoints(250);
      ItemStack var3 = new ItemStack(Items.EMERALD, 16);
      if (!var1.getInventory().add(var3)) {
         var1.drop(var3, false);
      }
      if (SbrCorpseMysteryManager.getStage(var1) >= 6) {
         SbrCorpseMysteryManager.revealTrueIdentity(var1, true);
      }
   }

   public static void completeStage1FromFinale(ServerPlayer player, int winnerSlot) {
      if (player == null) {
         return;
      }
      CompoundTag data = getSbrData(player);
      ServerLevel level = player.serverLevel();
      if (!data.getBoolean("stage1_done")) {
         data.putBoolean("racing", false);
         data.putBoolean("stage1_done", true);
         data.putBoolean("dio_boss_defeated", true);
         data.putBoolean("cp_reached_aldea", true);
         data.putBoolean("cp_reached_campfire", true);
         data.putBoolean("cp_reached_punta", true);
         data.putBoolean("cp_reached_meta", true);
         removeBossBar(player);
         level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.4F, 1.0F);
         if (winnerSlot == 0) {
            player.sendSystemMessage(
               Component.literal("★ ¡CAMPEÓN DE LA STAGE 1! Superaste a todos en el tramo final y cruzaste la Meta en 1° lugar.")
                  .withStyle(ChatFormatting.GOLD)
            );
            player.giveExperiencePoints(350);
            ItemStack em = new ItemStack(Items.EMERALD, 24);
            if (!player.getInventory().add(em)) {
               player.drop(em, false);
            }
            ItemStack tea = new ItemStack(ModItems.HERBAL_TEA.get(), 1);
            if (!player.getInventory().add(tea)) {
               player.drop(tea, false);
            }
         } else {
            player.sendSystemMessage(
               Component.literal("★ ¡STAGE 1 COMPLETADA! Gran llegada en el tramo final de la Steel Ball Run.")
                  .withStyle(ChatFormatting.AQUA)
            );
            player.giveExperiencePoints(220);
            ItemStack em = new ItemStack(Items.EMERALD, 14);
            if (!player.getInventory().add(em)) {
               player.drop(em, false);
            }
         }
         if (SbrCorpseMysteryManager.getStage(player) >= 6) {
            SbrCorpseMysteryManager.revealTrueIdentity(player, true);
         }
      }
   }

   @SubscribeEvent
   public static void onDioBossDeath(LivingDeathEvent var0) {
      if (!var0.getEntity().level().isClientSide() && var0.getEntity() instanceof DioBossEntity dio && dio.level() instanceof ServerLevel level) {
         for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            CompoundTag data = getSbrData(player);
            if (data.getBoolean("racing") && data.getInt("cp_index") >= 3) {
               boolean matchedUuid = data.hasUUID("dio_boss_uuid") && dio.getUUID().equals(data.getUUID("dio_boss_uuid"));
               boolean nearPlayer = player.level() == level && player.distanceToSqr(dio) <= 9216.0;
               if (matchedUuid || nearPlayer) {
                  data.putBoolean("dio_boss_defeated", true);
                  completeStage1Race(level, player, data);
               }
            }
         }
      }
   }

   private static void spawnDirectionGuide(ServerLevel var0, ServerPlayer var1, double var2, double var4, double var6) {
      if (!(var6 < 4.0)) {
         String var8 = compassDirection(var2, var4);
         CompoundTag sbrData = getSbrData(var1);
         int var9 = sbrData.getInt("cp_index");
         String var10;
         if (var9 == 0 && var6 <= 64.0) {
            var10 = " — Descansa en una cama";
         } else if (var9 >= 3 && sbrData.getBoolean("dio_boss_spawned") && !sbrData.getBoolean("dio_boss_defeated")) {
            var10 = " — ¡Derrota al Jefe Final DIO!";
         } else {
            var10 = " — " + (int)var6 + "m (" + var8 + ")";
         }
         var1.displayClientMessage(Component.literal("SBR Stage 1 [" + (var9 + 1) + "/4] " + checkpointLabel(var9) + var10).withStyle(ChatFormatting.GOLD), true);
      }
   }

   private static void updateBossBar(ServerPlayer var0, CompoundTag var1) {
      int var2 = var1.getInt("cp_index");
      BlockPos var3 = readBlockPos(var1, keyForIndex(var2));
      int var4 = var3 != null
         ? (int)Math.sqrt(Math.pow((double)var3.getX() + 0.5 - var0.getX(), 2.0) + Math.pow((double)var3.getZ() + 0.5 - var0.getZ(), 2.0))
         : 0;
      ServerBossEvent var5 = BOSS_BARS.computeIfAbsent(var0.getUUID(), var1x -> {
         ServerBossEvent var2x = new ServerBossEvent(Component.literal("Steel Ball Run — Stage 1"), BossBarColor.YELLOW, BossBarOverlay.PROGRESS);
         var2x.addPlayer(var0);
         return var2x;
      });
      if (var2 >= 3 && var1.getBoolean("dio_boss_spawned") && !var1.getBoolean("dio_boss_defeated")) {
         var5.setName(Component.literal("SBR Stage 1 [4/4]: ¡Jefe Final DIO en la Meta! (" + var4 + "m)"));
         var5.setProgress(1.0F);
      } else {
         String rankTag = var1.getInt("leader_slot") == 0 ? " [#1]" : " [#2]";
         var5.setName(Component.literal("SBR Stage 1 [" + (var2 + 1) + "/4]" + rankTag + ": " + checkpointLabel(var2) + " (" + var4 + "m)"));
         var5.setProgress(Math.min(1.0F, ((float)var2 + 0.25F) / 4.0F));
      }
   }

   private static void removeBossBar(ServerPlayer var0) {
      ServerBossEvent var1 = BOSS_BARS.remove(var0.getUUID());
      if (var1 != null) {
         var1.removePlayer(var0);
      }
   }

   private static String keyForIndex(int var0) {
      return switch (var0) {
         case 0 -> "cp0";
         case 1 -> "cp1";
         case 2 -> "cp2";
         default -> "cp3";
      };
   }

   private static String checkpointLabel(int var0) {
      return switch (var0) {
         case 0 -> "Aldea (Descansar en cama)";
         case 1 -> "Campfire Wild West";
         case 2 -> "Punta del Diablo";
         default -> "Meta Stage 1";
      };
   }

   private static String compassDirection(double var0, double var2) {
      double var4 = Math.toDegrees(Math.atan2(var2, var0));
      if (var4 >= -22.5 && var4 < 22.5) {
         return "E";
      } else if (var4 >= 22.5 && var4 < 67.5) {
         return "SE";
      } else if (var4 >= 67.5 && var4 < 112.5) {
         return "S";
      } else if (var4 >= 112.5 && var4 < 157.5) {
         return "SO";
      } else if (var4 >= 157.5 || var4 < -157.5) {
         return "O";
      } else if (var4 >= -157.5 && var4 < -112.5) {
         return "NO";
      } else {
         return var4 >= -112.5 && var4 < -67.5 ? "N" : "NE";
      }
   }

   private static int countEmeralds(Inventory var0) {
      int var1 = 0;

      for (int var2 = 0; var2 < var0.getContainerSize(); var2++) {
         ItemStack var3 = var0.getItem(var2);
         if (!var3.isEmpty() && var3.is(Items.EMERALD)) {
            var1 += var3.getCount();
         }
      }

      return var1;
   }

   private static void consumeEmeralds(Inventory var0, int var1) {
      int var2 = var1;

      for (int var3 = 0; var3 < var0.getContainerSize() && var2 > 0; var3++) {
         ItemStack var4 = var0.getItem(var3);
         if (!var4.isEmpty() && var4.is(Items.EMERALD)) {
            int var5 = Math.min(var2, var4.getCount());
            var4.shrink(var5);
            var2 -= var5;
         }
      }
   }

   private static void writeBlockPos(CompoundTag var0, String var1, BlockPos var2) {
      CompoundTag var3 = new CompoundTag();
      var3.putInt("x", var2.getX());
      var3.putInt("y", var2.getY());
      var3.putInt("z", var2.getZ());
      var0.put(var1, var3);
   }

   private static BlockPos readBlockPos(CompoundTag var0, String var1) {
      if (!var0.contains(var1, 10)) {
         return null;
      } else {
         CompoundTag var2 = var0.getCompound(var1);
         return new BlockPos(var2.getInt("x"), var2.getInt("y"), var2.getInt("z"));
      }
   }

   @SubscribeEvent
   public static void onMobHitByArrow(LivingHurtEvent var0) {
      LivingEntity var1 = var0.getEntity();
      if (!var1.level().isClientSide()
         && var1 instanceof Mob
         && !(var1 instanceof GyroZeppeliEntity)
         && !(var1 instanceof StevenSteelEntity)
         && !(var1 instanceof SbrRegistrarEntity)
         && !(var1 instanceof SbrStableMasterEntity)
         && !(var1 instanceof HabitantEntity hab && !hab.isBetrayed())
         && !(var1 instanceof AbstractStandEntity)
         && !(var1 instanceof StandEntity)) {
         Entity var2 = var0.getSource().getDirectEntity();
         Entity var3 = var0.getSource().getEntity();
         if (var3 instanceof ServerPlayer && var2 instanceof AbstractArrow) {
            ServerPlayer var4 = (ServerPlayer)var3;
            CompoundTag var5 = getSbrData(var4);
            if (var5.getBoolean("gyro_quest_started") && !var5.getBoolean("gyro_note_given")) {
               int var6 = Math.min(10, var5.getInt("gyro_bow_hits") + 1);
               var5.putInt("gyro_bow_hits", var6);
               if (var6 < 10) {
                  var4.displayClientMessage(Component.literal("Prueba de Gyro: " + var6 + "/10 mobs acertados con arco y flecha.").withStyle(ChatFormatting.AQUA), true);
               } else if (var6 == 10) {
                  var4.sendSystemMessage(
                     Component.literal(
                           "Gyro Zeppeli: ¡Nyo-ho! Has acertado a 10 mobs con arco y flecha. ¡Regresa a hablar conmigo para entregarte mi Gyro's Lesson Note!"
                        )
                        .withStyle(ChatFormatting.GOLD)
                  );
                  var4.serverLevel().playSound(null, var4.getX(), var4.getY(), var4.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
               }
            }
         }
      }
   }

   public static void handleGyroInteract(ServerPlayer var0, GyroZeppeliEntity var1) {
      CompoundTag var2 = getSbrData(var0);
      if (!var2.getBoolean("gyro_note_given") && !SpinData.isSpinUser(var0)) {
         if (!var2.getBoolean("gyro_quest_started")) {
            var2.putBoolean("gyro_quest_started", true);
            var2.putInt("gyro_bow_hits", 0);
            var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.0F, 1.0F);
            var0.sendSystemMessage(
               Component.literal(
                     "Gyro Zeppeli: ¿Quieres aprender el Spin para despertar a Tusk? Primero demuéstrame tu puntería: dispara con un arco y flecha a 10 mobs y vuelve a verme."
                  )
                  .withStyle(ChatFormatting.GOLD)
            );
         } else {
            int var5 = var2.getInt("gyro_bow_hits");
            if (var5 < 10) {
               var0.sendSystemMessage(
                  Component.literal("Gyro Zeppeli: Aún no terminas mi prueba. Llevas " + var5 + "/10 mobs acertados con arco y flecha.")
                     .withStyle(ChatFormatting.YELLOW)
               );
            } else {
               var2.putBoolean("gyro_note_given", true);
               ItemStack var4 = new ItemStack((ItemLike)ModItems.SPIN_LESSON_NOTE.get());
               if (!var0.getInventory().add(var4)) {
                  var0.drop(var4, false);
               }

               var0.serverLevel().playSound(null, var1.getX(), var1.getY(), var1.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.0F);
               var0.sendSystemMessage(
                  Component.literal(
                        "Gyro Zeppeli: ¡Nyo-ho-ho! Excelente puntería. Aquí tienes mi Gyro's Lesson Note: ábrela para aprender el Spin, recibir tu caballo compañero y despertar a Tusk."
                     )
                     .withStyle(ChatFormatting.GOLD)
               );
            }
         }
      } else {
         if (!SpinData.isSpinUser(var0) || !hasItemInInventory(var0.getInventory(), (Item)ModItems.SPIN_LESSON_NOTE.get())) {
            ItemStack var3 = new ItemStack((ItemLike)ModItems.SPIN_LESSON_NOTE.get());
            if (!var0.getInventory().add(var3)) {
               var0.drop(var3, false);
            }
         }

         if (SpinData.hasStartedBook(var0) || SpinData.isSpinUser(var0)) {
            SpinManager.ensureCompanionHorse(var0);
         }

         var0.sendSystemMessage(
            Component.literal("Gyro Zeppeli: Sigue las lecciones de mi Gyro's Lesson Note para dominar el Spin junto a tu caballo y despertar a Tusk.")
               .withStyle(ChatFormatting.GREEN)
         );
      }
   }

   private static boolean hasLivingPlayerHorse(ServerPlayer var0) {
      Horse var1 = SpinManager.findCompanionHorse(var0);
      if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
         return true;
      } else {
         if (var0.getVehicle() instanceof AbstractHorse var3 && var3.isAlive() && !var3.isRemoved()) {
            return true;
         }

         if (var0.getServer() != null) {
            Iterator var4 = var0.getServer().getAllLevels().iterator();

            while (var4.hasNext()) {
               for (Object var6 : ((ServerLevel)var4.next()).getAllEntities()) {
                  if (var6 instanceof AbstractHorse var7
                     && var7.isAlive()
                     && !var7.isRemoved()
                     && (var0.getUUID().equals(var7.getOwnerUUID()) || SpinManager.isCompanionHorse(var0, var7))) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   public static void ensureGyroNearNpc(Mob var0) {
      if (var0 != null && var0.level() instanceof ServerLevel) {
         CompoundTag var1 = var0.getPersistentData();
         if (!var1.getBoolean("gyro_spawned")) {
            var1.putBoolean("gyro_spawned", true);
            ServerLevel var2 = (ServerLevel)var0.level();
            if (var2.getEntitiesOfClass(GyroZeppeliEntity.class, var0.getBoundingBox().inflate(64.0)).isEmpty()) {
               GyroZeppeliEntity var3 = (GyroZeppeliEntity)((EntityType)ModCustomMobs.GYRO_ZEPPELI.get()).create(var2);
               if (var3 != null) {
                  var3.moveTo(var0.getX() + 2.0, var0.getY(), var0.getZ() + 2.0, var0.getYRot(), 0.0F);
                  var2.addFreshEntity(var3);
               }
            }
         }
      }
   }

   private static boolean hasItemInInventory(Inventory var0, Item var1) {
      for (int var2 = 0; var2 < var0.getContainerSize(); var2++) {
         ItemStack var3 = var0.getItem(var2);
         if (!var3.isEmpty() && var3.is(var1)) {
            return true;
         }
      }

      return false;
   }

   public static boolean isPlayerRacing(Player player) {
      return player instanceof ServerPlayer sp && getSbrData(sp).getBoolean("racing");
   }

   public static boolean isPlayerRaceLeader(Player player) {
      if (player instanceof ServerPlayer sp) {
         CompoundTag data = getSbrData(sp);
         return data.getBoolean("racing") && data.getInt("leader_slot") == 0;
      }
      return false;
   }

   public static int getPlayerCheckpointIndex(Player player) {
      if (player instanceof ServerPlayer sp) {
         CompoundTag data = getSbrData(sp);
         return data.getBoolean("racing") ? data.getInt("cp_index") : -1;
      }
      return -1;
   }

   public static boolean isAnyRaceActiveNearby(ServerLevel level, Vec3 pos, double radius) {
      if (level == null || pos == null) {
         return false;
      }
      double rSq = radius * radius;
      for (ServerPlayer sp : level.players()) {
         if (sp.isAlive() && isPlayerRacing(sp) && sp.position().distanceToSqr(pos) <= rSq) {
            return true;
         }
      }
      return false;
   }

   public static String getActiveRaceLeaderNameNearby(ServerLevel level, Vec3 pos, double radius) {
      if (level == null || pos == null) {
         return "";
      }
      double rSq = radius * radius;
      for (ServerPlayer sp : level.players()) {
         if (sp.isAlive() && isPlayerRacing(sp) && sp.position().distanceToSqr(pos) <= rSq) {
            return getRaceLeaderDisplayName(sp);
         }
      }
      return "";
   }

   public static String getRaceLeaderDisplayName(ServerPlayer player) {
      if (player == null) {
         return "";
      }
      ServerPlayer racer = isPlayerRacing(player) ? player : null;
      if (racer == null) {
         for (ServerPlayer sp : player.serverLevel().players()) {
            if (sp.isAlive() && isPlayerRacing(sp)) {
               racer = sp;
               break;
            }
         }
      }
      if (racer == null) {
         return "";
      }
      int slot = getSbrData(racer).getInt("leader_slot");
      if (slot == 0) {
         return racer.getName().getString();
      }
      return slot == 1 ? "Gyro Zeppeli" : "Diego Brando";
   }

   public static String getPlayerCheckpointName(ServerPlayer player) {
      if (!isPlayerRacing(player)) {
         return "";
      }
      return checkpointLabel(getSbrData(player).getInt("cp_index"));
   }

   public static String getNextCheckpointReport(ServerPlayer player) {
      if (player == null) {
         return "La ruta principal de la Steel Ball Run sigue abierta.";
      }
      if (isPlayerRacing(player)) {
         CompoundTag data = getSbrData(player);
         int cp = data.getInt("cp_index");
         BlockPos target = readBlockPos(data, keyForIndex(cp));
         String label = checkpointLabel(cp);
         String leader = getRaceLeaderDisplayName(player);
         String leaderText = leader.isEmpty() ? "" : " Líder actual: " + leader + ".";
         if (target != null) {
            double dx = (double)target.getX() + 0.5 - player.getX();
            double dz = (double)target.getZ() + 0.5 - player.getZ();
            int dist = (int)Math.round(Math.sqrt(dx * dx + dz * dz));
            String dir = cardinalDirection(dx, dz);
            return "Siguiente punto (" + (cp + 1) + "/4): " + label + " a " + dist + "m hacia el " + dir + "." + leaderText;
         }
         return "Tu siguiente tramo es " + label + "." + leaderText;
      }
      String nearbyLeader = getActiveRaceLeaderNameNearby(player.serverLevel(), player.position(), 512.0);
      if (!nearbyLeader.isEmpty()) {
         return "La Stage 1 está activa por esta zona; " + nearbyLeader + " encabeza la carrera ahora mismo.";
      }
      return "Aún no estás en carrera; inscríbete con el Oficial SBR y habla con Steven Steel para abrir la Stage 1.";
   }

   private static String cardinalDirection(double dx, double dz) {
      double angle = Math.toDegrees(Math.atan2(dz, dx));
      if (angle < 0.0) {
         angle += 360.0;
      }
      if (angle >= 337.5 || angle < 22.5) {
         return "Este";
      } else if (angle < 67.5) {
         return "Sureste";
      } else if (angle < 112.5) {
         return "Sur";
      } else if (angle < 157.5) {
         return "Suroeste";
      } else if (angle < 202.5) {
         return "Oeste";
      } else if (angle < 247.5) {
         return "Noroeste";
      } else if (angle < 292.5) {
         return "Norte";
      }
      return "Noreste";
   }

   /**
    * Server-side check for whether the player has reached (or unlocked) a named Steel Ball Run checkpoint.
    */
   public static boolean hasReachedCheckpoint(ServerPlayer player, String checkpointId) {
      if (player == null || checkpointId == null || checkpointId.isBlank()) {
         return false;
      }
      CompoundTag data = getSbrData(player);
      boolean stage1Done = data.getBoolean("stage1_done");
      int cp = data.getInt("cp_index");
      boolean racing = data.getBoolean("racing");
      String norm = checkpointId.trim().toLowerCase(java.util.Locale.ROOT);
      return switch (norm) {
         case "stage_1_aldea", "aldea", "checkpoint_1", "cp0", "0" ->
            stage1Done
               || data.getBoolean("cp_reached_aldea")
               || data.getBoolean("village_arrived")
               || (racing && cp >= 1)
               || isWithinCheckpoint(player, data, "cp0", 72.0);
         case "stage_1_aldea_rest", "aldea_descanso" ->
            stage1Done || (racing && cp >= 1) || data.getInt("cp_index") >= 1;
         case "campfire_wild_west", "campfire", "checkpoint_2", "cp1", "1" ->
            stage1Done
               || data.getBoolean("cp_reached_campfire")
               || (racing && cp >= 2)
               || isWithinCheckpoint(player, data, "cp1", 72.0);
         case "punta_del_diablo", "devils_palm", "checkpoint_3", "cp2", "2" ->
            stage1Done
               || data.getBoolean("cp_reached_punta")
               || (racing && cp >= 3)
               || isWithinCheckpoint(player, data, "cp2", 72.0);
         case "meta_stage_1", "stage1_finish", "checkpoint_4", "cp3", "3" ->
            stage1Done
               || data.getBoolean("cp_reached_meta")
               || (racing && cp >= 3 && data.getBoolean("finish_cinematic_played"))
               || isWithinCheckpoint(player, data, "cp3", 72.0);
         default -> false;
      };
   }

   /**
    * Server-side check for whether the player is physically within radius of the named checkpoint.
    */
   public static boolean isAtCheckpoint(ServerPlayer player, String checkpointId) {
      if (player == null || checkpointId == null || checkpointId.isBlank()) {
         return false;
      }
      CompoundTag data = getSbrData(player);
      String norm = checkpointId.trim().toLowerCase(java.util.Locale.ROOT);
      return switch (norm) {
         case "stage_1_aldea", "aldea", "checkpoint_1", "cp0", "0" ->
            isWithinCheckpoint(player, data, "cp0", 72.0) || (data.getBoolean("village_arrived") && data.getInt("cp_index") == 0);
         case "campfire_wild_west", "campfire", "checkpoint_2", "cp1", "1" ->
            isWithinCheckpoint(player, data, "cp1", 72.0);
         case "punta_del_diablo", "devils_palm", "checkpoint_3", "cp2", "2" ->
            isWithinCheckpoint(player, data, "cp2", 72.0);
         case "meta_stage_1", "stage1_finish", "checkpoint_4", "cp3", "3" ->
            isWithinCheckpoint(player, data, "cp3", 72.0);
         default -> false;
      };
   }

   private static boolean isWithinCheckpoint(ServerPlayer player, CompoundTag data, String cpKey, double radius) {
      if (!data.getBoolean("racing")) {
         return false;
      }
      BlockPos pos = readBlockPos(data, cpKey);
      if (pos == null) {
         return false;
      }
      double dx = (double)pos.getX() + 0.5 - player.getX();
      double dz = (double)pos.getZ() + 0.5 - player.getZ();
      return dx * dx + dz * dz <= radius * radius;
   }
}
