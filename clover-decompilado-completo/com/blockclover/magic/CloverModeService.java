package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitStun;
import com.blockclover.network.ModeStatePayload;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverModeService {
   private static final int MAX_ACTIVE = 256;
   private static final Map<UUID, CloverModeService.Mode> MODES = new HashMap<>();
   private static final Map<String, Optional<CloverModeService.Def>> DEFS = new ConcurrentHashMap<>();

   private CloverModeService() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(CloverModeService::onServerTick);
      NeoForge.EVENT_BUS.addListener(CloverModeService::onStartTracking);
      NeoForge.EVENT_BUS.addListener(CloverModeService::onLogout);
      NeoForge.EVENT_BUS.addListener(CloverModeService::onChangedDimension);
      NeoForge.EVENT_BUS.addListener(CloverModeService::onLeaveLevel);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverModeService::onDeath);
      NeoForge.EVENT_BUS.addListener(CloverModeService::onServerStopped);
   }

   public static boolean active(UUID player) {
      return MODES.containsKey(player);
   }

   public static boolean isMode(UUID entity, String moveId) {
      CloverModeService.Mode mode = MODES.get(entity);
      return mode != null && moveId.equals(mode.moveId());
   }

   static boolean allowsCast(UUID player, CloverGrimoires.Book book, long now) {
      CloverModeService.Mode mode = MODES.get(player);
      if (mode != null && !mode.over(now)) {
         CloverMoveDef.Mode def = modeOf(mode.moveId());
         return def != null
            && CloverModeRules.allowsHeldCast(
               mode.moveId().equals(book.mode()), now - mode.startTick(), activationTicks(mode.moveId(), def), mode.last().held()
            );
      } else {
         return true;
      }
   }

   private static int activationTicks(String moveId, CloverMoveDef.Mode def) {
      return "mimosa_princess_healing_flower_robe".equals(moveId) ? CloverMimosaKit.page(moveId).castAt() : def.hold();
   }

   public static boolean held(LivingEntity entity, String moveId) {
      if ("mars_heavy_armored_titan".equals(moveId)) {
         return CloverMarsStatus.of(entity).titanEnd() > entity.level().getGameTime();
      } else {
         CloverModeService.Mode mode = MODES.get(entity.getUUID());
         CloverMoveDef.Mode def = mode == null ? null : modeOf(mode.moveId());
         return def != null
            && mode.moveId().equals(moveId)
            && mode.endTick() == Long.MAX_VALUE
            && entity.level().getGameTime() - mode.startTick() >= activationTicks(moveId, def);
      }
   }

   public static boolean demonSlayerDrawn(ServerPlayer player) {
      CloverModeService.Mode mode = MODES.get(player.getUUID());
      if (mode != null && "asta_demon_slayer_sword".equals(mode.moveId()) && holdsBook(player, mode.moveId())) {
         long now = player.level().getGameTime();
         CloverModeService.Def def = DEFS.get(mode.moveId()).orElseThrow();
         double takeTick = mode.endTick() == Long.MAX_VALUE
            ? Math.min(now - mode.startTick(), (long)def.mode().hold())
            : def.mode().end() + now - mode.endTick();
         return !mode.over(now) && def.unreal() != null && def.unreal().swordShown(takeTick);
      } else {
         return false;
      }
   }

   public static boolean in(LivingEntity entity, String moveId) {
      if ("mars_heavy_armored_titan".equals(moveId)) {
         return CloverMarsStatus.of(entity).titanEnd() > entity.level().getGameTime();
      } else {
         CloverModeService.Mode mode = MODES.get(entity.getUUID());
         return mode != null && mode.moveId().equals(moveId) && !mode.over(entity.level().getGameTime());
      }
   }

   public static boolean setNpcMode(LivingEntity npc, String moveId, boolean on) {
      if ("mars_heavy_armored_titan".equals(moveId) && !(npc instanceof ServerPlayer)) {
         return on ? CloverMarsCombat.npcCast(npc, moveId, () -> npc.position().add(npc.getLookAngle().scale(8.0))) : CloverMarsCombat.npcDismount(npc);
      } else if (!on || !CloverMagnaCombat.isCaged(npc) && !CloverNoelleCombat.cannotCast(npc)) {
         CloverMoveDef.Mode def = modeOf(moveId);
         if (!(npc instanceof ServerPlayer) && def != null && npc.level() instanceof ServerLevel level && npc.isAlive() && !npc.isRemoved()) {
            long now = level.getGameTime();
            CloverModeService.Mode mode = MODES.get(npc.getUUID());
            if (mode != null && mode.over(now)) {
               mode = null;
            }

            if (on) {
               return mode == null && !CloverCastService.drawing(npc.getUUID(), now) && MODES.size() < 256 && begin(npc, level, moveId);
            } else if (mode != null
               && mode.moveId().equals(moveId)
               && CloverModeRules.checkOff(now - mode.startTick(), activationTicks(moveId, def), mode.endTick() != Long.MAX_VALUE)
                  == CloverModeRules.Refusal.NONE) {
               end(npc, level, mode, now);
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void dropNpcMode(LivingEntity npc, String moveId) {
      CloverModeService.Mode mode = MODES.get(npc.getUUID());
      if (!(npc instanceof ServerPlayer)
         && mode != null
         && mode.moveId().equals(moveId)
         && mode.endTick() == Long.MAX_VALUE
         && npc.level() instanceof ServerLevel level) {
         end(npc, level, mode, level.getGameTime());
      }
   }

   private static boolean begin(LivingEntity holder, ServerLevel level, String moveId) {
      Optional<CloverModeService.Def> def = DEFS.getOrDefault(moveId, Optional.empty());
      if (def.isEmpty()) {
         return false;
      } else {
         long now = level.getGameTime();
         if ("mimosa_princess_healing_flower_robe".equals(moveId) && !CloverMimosaCombat.allows(holder, moveId, holder.position())) {
            return false;
         } else {
            ModeStatePayload payload = ModeStatePayload.start(
               holder.getId(),
               moveId,
               now,
               holder.position(),
               holder.getYRot(),
               CloverCastService.ground(level, holder.position()),
               holder.getRandom().nextInt()
            );
            MODES.put(holder.getUUID(), new CloverModeService.Mode(holder, moveId, now, Long.MAX_VALUE, def.get().endTicks(), payload));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(holder, payload, new CustomPacketPayload[0]);
            if ("mimosa_princess_healing_flower_robe".equals(moveId)) {
               CloverMimosaCombat.start(holder, moveId, now, holder.position(), holder::position);
            }

            return true;
         }
      }
   }

   public static void keyToggle(ServerPlayer player, boolean slot) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      if (slot == (book != null && GrimoireUnlockRules.MODE_SLOT.contains(book.id()))) {
         keyToggle(player);
      }
   }

   public static void keyToggle(ServerPlayer player) {
      if (!CloverTaskLock.active(player)) {
         ItemStack stack = CloverPlayerGrimoire.stack(player);
         if (CloverMarsCombat.holds(player)) {
            if (CloverPages.free(player) && CloverMarsCombat.toggle(player)) {
               CloverPages.used(player, "mars_heavy_armored_titan");
            }
         } else if (CloverLuckCombat.holds(player)) {
            if (CloverPages.free(player)) {
               CloverLuckCombat.toggleFullCharge(player);
            }
         } else {
            if (stack.getItem() instanceof CloverGrimoireItem item
               && item.book().mode() != null
               && HitStun.canAct(player)
               && !CloverMagnaStatus.of(player).caged()
               && !player.getCooldowns().isOnCooldown(stack)) {
               toggle(player, player.level(), InteractionHand.MAIN_HAND, stack, item.book());
            }
         }
      }
   }

   static boolean toggle(ServerPlayer player, ServerLevel level, InteractionHand hand, ItemStack stack, CloverGrimoires.Book book) {
      if (CloverTaskLock.active(player)) {
         return false;
      } else {
         long now = level.getGameTime();
         if (!"mars_heavy_armored_titan".equals(book.mode())) {
            UUID id = player.getUUID();
            CloverModeService.Mode mode = MODES.get(id);
            if (mode != null && mode.over(now)) {
               MODES.remove(id);
               mode = null;
            }

            CloverMoveDef.Mode def = book.mode() == null ? null : modeOf(book.mode());
            if (def == null) {
               return false;
            } else if (mode != null) {
               if ("yuno_spirit_dive".equals(mode.moveId()) && CloverCastService.drawing(id, now)) {
                  return false;
               } else if (mode.moveId().equals(book.mode())
                  && CloverModeRules.checkOff(now - mode.startTick(), activationTicks(book.mode(), def), mode.endTick() != Long.MAX_VALUE)
                     == CloverModeRules.Refusal.NONE) {
                  end(player, level, mode, now);
                  player.getCooldowns().addCooldown(stack, CloverModeRules.guardTicks(false, def.hold(), mode.endTicks()));
                  return true;
               } else {
                  return false;
               }
            } else if (!CloverNoelleCombat.cannotCast(player) && CloverPages.unlocked(player, book.mode())) {
               if (!canBeginMode(player, hand) || MODES.size() >= 256) {
                  return false;
               } else if (!begin(player, level, book.mode())) {
                  return false;
               } else {
                  player.getCooldowns().addCooldown(stack, CloverModeRules.guardTicks(true, activationTicks(book.mode(), def), 0));
                  CloverPages.used(player, book.mode());
                  return true;
               }
            } else {
               return false;
            }
         } else {
            return hand == InteractionHand.MAIN_HAND && CloverMarsCombat.toggle(player);
         }
      }
   }

   public static boolean canBeginMode(ServerPlayer player, InteractionHand hand) {
      if (CloverHeathCombat.busy(player)) {
         return false;
      } else {
         long now = player.level().getGameTime();
         UUID id = player.getUUID();
         return CloverModeRules.checkOn(
               true,
               hand == InteractionHand.MAIN_HAND,
               player.isAlive(),
               player.isSpectator(),
               CloverCastService.drawing(id, now),
               now,
               CloverCastService.readyAt(id)
            )
            == CloverModeRules.Refusal.NONE;
      }
   }

   @Nullable
   static CloverMoveDef.Mode modeOf(String moveId) {
      return DEFS.computeIfAbsent(moveId, CloverModeService::load).map(CloverModeService.Def::mode).orElse(null);
   }

   private static Optional<CloverModeService.Def> load(String moveId) {
      try {
         CloverMoveDef def = CloverMoveDef.load(moveId);
         CloverMoveDef.Mode mode = def.mode();
         if (mode != null && mode.loop() > 0) {
            return Optional.of(new CloverModeService.Def(mode, CloverModeRules.endTicks(def), def.unreal()));
         } else {
            BlockClover.LOGGER.warn("Move {} has no mode block; its mode cannot start", moveId);
            return Optional.empty();
         }
      } catch (RuntimeException | IOException var3) {
         BlockClover.LOGGER.warn("Move {} could not be read for its mode: {}", moveId, var3.toString());
         return Optional.empty();
      }
   }

   private static void end(LivingEntity holder, ServerLevel level, CloverModeService.Mode mode, long now) {
      if ("mimosa_princess_healing_flower_robe".equals(mode.moveId())) {
         CloverMimosaCombat.endRobe(holder);
      }

      CloverComboService.stop(holder);
      if (holder instanceof ServerPlayer player && "asta_demon_slayer_sword".equals(mode.moveId())) {
         CloverUnrealSword.stowing(player);
         if (!holdsBook(player, mode.moveId())) {
            CloverDemonSlayerRpg.update(player, false);
         }
      }

      ModeStatePayload payload = mode.last().ended(now, holder.position(), holder.getYRot(), CloverCastService.ground(level, holder.position()));
      MODES.put(holder.getUUID(), new CloverModeService.Mode(holder, mode.moveId(), mode.startTick(), now, mode.endTicks(), payload));
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(holder, payload, new CustomPacketPayload[0]);
   }

   public static void forceStop(LivingEntity holder) {
      stop(holder);
      if (holder instanceof ServerPlayer player) {
         CloverDemonSlayerRpg.update(player, false);
      }
   }

   private static void stop(LivingEntity holder) {
      CloverModeService.Mode mode = MODES.remove(holder.getUUID());
      if (mode != null) {
         if ("mimosa_princess_healing_flower_robe".equals(mode.moveId())) {
            CloverMimosaCombat.endRobe(holder);
         }

         CloverComboService.stop(holder);
         sheathed(holder, mode);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(holder, mode.last().stop(), new CustomPacketPayload[0]);
      }
   }

   public static void endMimosa(LivingEntity holder) {
      CloverModeService.Mode mode = MODES.get(holder.getUUID());
      if (mode != null
         && mode.endTick() == Long.MAX_VALUE
         && "mimosa_princess_healing_flower_robe".equals(mode.moveId())
         && holder.level() instanceof ServerLevel level) {
         end(holder, level, mode, level.getGameTime());
      }
   }

   private static void onServerTick(Post event) {
      if (!MODES.isEmpty()) {
         for (CloverModeService.Mode mode : List.copyOf(MODES.values())) {
            UUID id = mode.holder().getUUID();
            LivingEntity holder = (LivingEntity)(mode.holder() instanceof ServerPlayer
               ? event.getServer().getPlayerList().getPlayer(id)
               : (mode.holder().isRemoved() ? null : mode.holder()));
            if (holder instanceof ServerPlayer player && "asta_demon_slayer_sword".equals(mode.moveId())) {
               CloverDemonSlayerRpg.update(player, demonSlayerDrawn(player));
            }

            if (holder == null || mode.over(holder.level().getGameTime())) {
               MODES.remove(id);
            } else if (holder.isSpectator()) {
               stop(holder);
            } else if (mode.endTick() == Long.MAX_VALUE && holder instanceof ServerPlayer player && !holdsBook(player, mode.moveId())) {
               end(player, player.level(), mode, player.level().getGameTime());
            } else if (mode.endTick() == Long.MAX_VALUE) {
               long age = holder.level().getGameTime() - mode.startTick();
               int hold = modeOf(mode.moveId()).hold();
               if (age <= hold) {
                  CloverMoveSounds.timed(holder, mode.moveId(), age - 1L, age);
               }

               if (age == hold && holder instanceof ServerPlayer player && "asta_demon_slayer_sword".equals(mode.moveId())) {
                  CloverUnrealSword.drawn(player);
               }
            } else if ("asta_demon_slayer_sword".equals(mode.moveId())) {
               long sourceTick = modeOf(mode.moveId()).end() + holder.level().getGameTime() - mode.endTick();
               CloverMoveSounds.timed(holder, mode.moveId(), sourceTick - 1L, sourceTick);
            }
         }
      }
   }

   private static void sheathed(LivingEntity holder, CloverModeService.Mode mode) {
      if (holder instanceof ServerPlayer player && "asta_demon_slayer_sword".equals(mode.moveId())) {
         CloverUnrealSword.sheathed(player);
         CloverDemonSlayerRpg.update(player, false);
      }
   }

   private static boolean holdsBook(ServerPlayer player, String moveId) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      return book != null && moveId.equals(book.mode());
   }

   private static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer tracker) {
         CloverModeService.Mode mode = MODES.get(event.getTarget().getUUID());
         if (mode != null && !mode.over(tracker.level().getGameTime())) {
            PacketDistributor.sendToPlayer(tracker, mode.last(), new CustomPacketPayload[0]);
         }
      }
   }

   private static void onDeath(LivingDeathEvent event) {
      if (!MODES.isEmpty() && !event.getEntity().level().isClientSide()) {
         stop(event.getEntity());
      }
   }

   private static void onLeaveLevel(EntityLeaveLevelEvent event) {
      if (!MODES.isEmpty() && !event.getLevel().isClientSide() && !(event.getEntity() instanceof ServerPlayer)) {
         MODES.remove(event.getEntity().getUUID());
      }
   }

   private static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         stop(player);
      }
   }

   private static void onChangedDimension(PlayerChangedDimensionEvent event) {
      CloverModeService.Mode mode = MODES.remove(event.getEntity().getUUID());
      if (event.getEntity() instanceof ServerPlayer player) {
         if (mode != null) {
            if ("mimosa_princess_healing_flower_robe".equals(mode.moveId())) {
               CloverMimosaCombat.endRobe(player);
            }

            CloverComboService.stop(player);
            sheathed(player, mode);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, mode.last().stop(), new CustomPacketPayload[0]);
         } else {
            CloverDemonSlayerRpg.update(player, false);
         }
      }
   }

   private static void onServerStopped(ServerStoppedEvent event) {
      MODES.clear();
   }

   private record Def(CloverMoveDef.Mode mode, int endTicks, @Nullable CloverUnrealMove.Spec unreal) {
   }

   private record Mode(LivingEntity holder, String moveId, long startTick, long endTick, int endTicks, ModeStatePayload last) {
      boolean over(long now) {
         return CloverModeRules.over(this.endTick, now, this.endTicks);
      }
   }
}
