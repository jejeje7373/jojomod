package com.blockclover.quest.site;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestService;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import org.jspecify.annotations.Nullable;

public final class PreludePickups {
   private static final double SPAWN_RANGE_SQR = 2304.0;
   private static final double REACH_SQR = 36.0;
   private static final double BLOCK_CLICK_RANGE_SQR = 6.25;
   private static final List<PreludePickups.Spec> SPECS = List.of(
      new PreludePickups.Spec("bell_tower_key", "prelude/apr_bell_key", "s1", "bell_tower", "key", new Vec3(88.5, 90.0, 38.5), "bell_tower_key"),
      new PreludePickups.Spec("skull_clue_notes", "prelude/jun_whisper", "cache", "skull_clue_cache", "clue_cache", new Vec3(-451.5, 55.0, 34.5), null),
      new PreludePickups.Spec("drouot_stash", "prelude/aug_stash", "s1", "tower_cellar", "stash", new Vec3(260.5, 98.0, -183.5), null),
      new PreludePickups.Spec("crypt_relic", "prelude/aug_skull_crypt", "relic", "skull_crypt", "relic_coffer", new Vec3(-465.5, 40.0, 56.5), null),
      new PreludePickups.Spec("stronghold_orders", "prelude/aug_stronghold", "aftermath", "hill_stronghold", "loot", new Vec3(-187.5, 91.0, 266.5), null)
   );
   private static final Map<String, PreludePickups.Spec> BY_ITEM = buildByItem();
   private static final Map<UUID, Map<String, DrillProp>> PROPS = new HashMap<>();
   private static boolean registered;

   private PreludePickups() {
   }

   private static Map<String, PreludePickups.Spec> buildByItem() {
      Map<String, PreludePickups.Spec> map = new LinkedHashMap<>();

      for (PreludePickups.Spec spec : SPECS) {
         map.put(spec.item(), spec);
      }

      return Map.copyOf(map);
   }

   static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(PreludePickups::onRightClickBlock);
      }
   }

   static void tick(ServerPlayer player) {
      if (player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()) {
         ServerLevel level = player.level();
         UUID owner = player.getUUID();

         for (PreludePickups.Spec spec : SPECS) {
            Vec3 at = targetPos(spec);
            if (isActive(player, spec) && !(player.distanceToSqr(at) > 2304.0)) {
               BlockPos blockPos = BlockPos.containing(at);
               if (level.isPositionEntityTicking(blockPos)) {
                  if (hasPlacedBlock(level, blockPos, spec.blockHint())) {
                     removeProp(owner, spec.item());
                  } else {
                     Map<String, DrillProp> map = PROPS.computeIfAbsent(owner, id -> new HashMap<>());
                     DrillProp existing = map.get(spec.item());
                     if (existing == null || existing.isRemoved()) {
                        Vec3 near = SiteGround.near(level, at, 2);
                        Vec3 spawnAt = near != null && Math.hypot(near.x - at.x, near.z - at.z) <= 1.5 && Math.abs(near.y - at.y) <= 1.5 ? near : at;
                        DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(DrillProp.Kind.POUCH).get(), level);
                        prop.setOwner(owner);
                        prop.snapTo(spawnAt.x, spawnAt.y, spawnAt.z, 0.0F, 0.0F);
                        if (level.addFreshEntity(prop)) {
                           map.put(spec.item(), prop);
                        }
                     }
                  }
               }
            } else {
               removeProp(owner, spec.item());
            }
         }

         Map<String, DrillProp> map = PROPS.get(owner);
         if (map != null && map.isEmpty()) {
            PROPS.remove(owner);
         }
      } else {
         clear(player);
      }
   }

   static void clear(ServerPlayer player) {
      Map<String, DrillProp> map = PROPS.remove(player.getUUID());
      if (map != null) {
         map.values().forEach(Entity::discard);
         map.clear();
      }
   }

   static void stop() {
      for (Map<String, DrillProp> map : PROPS.values()) {
         map.values().forEach(Entity::discard);
      }

      PROPS.clear();
   }

   public static boolean useProp(ServerPlayer player, DrillProp prop) {
      if (player.isAlive() && !player.isSpectator() && !prop.isRemoved()) {
         Map<String, DrillProp> map = PROPS.get(player.getUUID());
         if (map != null && !map.isEmpty()) {
            for (Entry<String, DrillProp> entry : List.copyOf(map.entrySet())) {
               if (entry.getValue() == prop) {
                  PreludePickups.Spec spec = BY_ITEM.get(entry.getKey());
                  if (spec == null) {
                     return false;
                  }

                  if (player.distanceToSqr(prop) > 36.0) {
                     return true;
                  }

                  if (QuestService.targetedEvent(player, "recover", spec.item(), spec.quest(), spec.step(), spec.place())) {
                     removeProp(player.getUUID(), spec.item());
                     player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                  }

                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean withinReach(ServerPlayer player, String item) {
      PreludePickups.Spec spec = BY_ITEM.get(item);
      if (spec != null && player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()) {
         Map<String, DrillProp> map = PROPS.get(player.getUUID());
         DrillProp prop = map == null ? null : map.get(item);
         return prop != null && !prop.isRemoved() && prop.level() == player.level() && player.distanceToSqr(prop) <= 36.0
            ? true
            : player.position().distanceToSqr(targetPos(spec)) <= 36.0;
      } else {
         return false;
      }
   }

   public static boolean handles(@Nullable String item) {
      return item != null && BY_ITEM.containsKey(item);
   }

   @Nullable
   public static DrillProp activeProp(ServerPlayer player, String item) {
      Map<String, DrillProp> map = PROPS.get(player.getUUID());
      if (map == null) {
         return null;
      } else {
         DrillProp prop = map.get(item);
         return prop != null && !prop.isRemoved() ? prop : null;
      }
   }

   @Nullable
   public static Vec3 guide(ServerPlayer player, String item) {
      PreludePickups.Spec spec = BY_ITEM.get(item);
      if (spec == null) {
         return null;
      } else {
         Map<String, DrillProp> map = PROPS.get(player.getUUID());
         DrillProp prop = map == null ? null : map.get(item);
         return prop != null && !prop.isRemoved() ? prop.position() : targetPos(spec);
      }
   }

   private static void onRightClickBlock(RightClickBlock event) {
      if (event.getHand() == InteractionHand.MAIN_HAND
         && event.getEntity() instanceof ServerPlayer player
         && player.level().dimension() == HageWorld.LEVEL
         && player.isAlive()
         && !player.isSpectator()) {
         ServerLevel level = player.level();
         BlockPos clicked = event.getPos();
         BlockState clickedState = level.getBlockState(clicked);
         String blockPath = BuiltInRegistries.BLOCK.getKey(clickedState.getBlock()).getPath();
         Vec3 clickedCenter = Vec3.atCenterOf(clicked);

         for (PreludePickups.Spec spec : SPECS) {
            if (isActive(player, spec)) {
               Vec3 at = targetPos(spec);
               BlockPos targetBlock = BlockPos.containing(at);
               boolean matchesHint = spec.blockHint() != null && blockPath.contains(spec.blockHint());
               boolean targetHasBlock = level.isLoaded(targetBlock) && isPlacedPropBlock(level, targetBlock, spec.blockHint());
               boolean clickedTargetSpot = targetHasBlock && clickedCenter.distanceToSqr(at) <= 6.25;
               if ((matchesHint || clickedTargetSpot)
                  && !(player.position().distanceToSqr(clickedCenter) > 36.0)
                  && QuestService.targetedEvent(player, "recover", spec.item(), spec.quest(), spec.step(), spec.place())) {
                  removeProp(player.getUUID(), spec.item());
                  level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                  event.setCancellationResult(InteractionResult.SUCCESS);
                  event.setCanceled(true);
                  return;
               }
            }
         }
      }
   }

   private static boolean isActive(ServerPlayer player, PreludePickups.Spec spec) {
      QuestData.Step step = QuestService.currentStep(player, spec.quest());
      return step != null && "recover".equals(step.type) && spec.step().equals(step.id) && spec.item().equals(step.item);
   }

   private static Vec3 targetPos(PreludePickups.Spec spec) {
      if (spec.anchor() != null) {
         Vec3 anchored = SiteGround.anchor(spec.place(), spec.anchor());
         if (anchored != null) {
            return anchored;
         }
      }

      return spec.fallback();
   }

   private static boolean hasPlacedBlock(ServerLevel level, BlockPos center, @Nullable String blockHint) {
      if (isPlacedPropBlock(level, center, blockHint)) {
         return true;
      } else if (blockHint == null) {
         return false;
      } else {
         for (int dy = 0; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  BlockPos pos = center.offset(dx, dy, dz);
                  if (level.isLoaded(pos)) {
                     String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
                     if (path.contains(blockHint)) {
                        return true;
                     }
                  }
               }
            }
         }

         return false;
      }
   }

   private static boolean isPlacedPropBlock(ServerLevel level, BlockPos pos, @Nullable String blockHint) {
      BlockState state = level.getBlockState(pos);
      if (state.isAir()) {
         return false;
      } else {
         Identifier key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
         String path = key.getPath();
         return blockHint != null
            ? path.contains(blockHint)
            : path.contains("chest")
               || path.contains("barrel")
               || path.contains("lectern")
               || path.contains("crate")
               || path.contains("stash")
               || path.contains("relic")
               || path.contains("cache")
               || path.contains("coffer")
               || path.contains("ledger")
               || path.contains("book")
               || path.contains("key");
      }
   }

   private static void removeProp(UUID owner, String item) {
      Map<String, DrillProp> map = PROPS.get(owner);
      if (map != null) {
         DrillProp prop = map.remove(item);
         if (prop != null) {
            prop.discard();
         }

         if (map.isEmpty()) {
            PROPS.remove(owner);
         }
      }
   }

   private record Spec(String item, String quest, String step, String place, @Nullable String anchor, Vec3 fallback, @Nullable String blockHint) {
   }
}
