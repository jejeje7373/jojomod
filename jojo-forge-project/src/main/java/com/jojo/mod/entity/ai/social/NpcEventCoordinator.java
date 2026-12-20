package com.jojo.mod.entity.ai.social;

import com.jojo.mod.JojoMod;
import com.jojo.mod.dialogue.DialogueSessionManager;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.mob.HabitantEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Lightweight server-side coordinator preventing NPCs from stealing partners mid-interaction,
 * running active micro-event state machines, and throttling nearby ambient chat per player.
 */
@EventBusSubscriber(modid = JojoMod.MOD_ID, bus = Bus.FORGE)
public final class NpcEventCoordinator {
   public static final double PLAYER_ACTIVATION_RADIUS = 32.0;
   public static final double AMBIENT_CHAT_RADIUS = 16.0;
   private static final double DEFAULT_PARTNER_SEARCH_RADIUS = 9.0;
   private static final long PLAYER_EVENT_FOCUS_TICKS = 140L;
   private static final long SAME_EVENT_LINE_MIN_GAP_TICKS = 20L;

   private record PlayerChatFocus(UUID activeEventId, long lastLineTick) {
   }

   private static final Map<UUID, ActiveSocialEvent> ACTIVE_BY_NPC = new ConcurrentHashMap<>();
   private static final Map<UUID, ActiveSocialEvent> ACTIVE_BY_ID = new ConcurrentHashMap<>();
   private static final Map<UUID, PlayerChatFocus> PLAYER_CHAT_FOCUS = new ConcurrentHashMap<>();

   private NpcEventCoordinator() {
   }

   public static boolean hasPlayerWithin(ServerLevel level, Vec3 pos, double radius) {
      if (level == null || pos == null) {
         return false;
      }
      double rSq = radius * radius;
      for (ServerPlayer player : level.players()) {
         if (player.isAlive() && !player.isSpectator() && player.position().distanceToSqr(pos) <= rSq) {
            return true;
         }
      }
      return false;
   }

   public static boolean isLocked(@Nullable AbstractSmartNpcEntity npc) {
      if (npc == null) {
         return false;
      }
      ActiveSocialEvent active = ACTIVE_BY_NPC.get(npc.getUUID());
      return active != null && active.getPhase() != ActiveSocialEvent.Phase.ENDED;
   }

   @Nullable
   public static ActiveSocialEvent getActiveEvent(@Nullable AbstractSmartNpcEntity npc) {
      if (npc == null) {
         return null;
      }
      ActiveSocialEvent active = ACTIVE_BY_NPC.get(npc.getUUID());
      if (active == null || active.getPhase() == ActiveSocialEvent.Phase.ENDED) {
         return null;
      }
      return active;
   }

   public static boolean isAvailableForSocial(@Nullable AbstractSmartNpcEntity npc, ServerLevel level) {
      if (npc == null || level == null || !npc.isAlive() || npc.isRemoved()) {
         return false;
      }
      if (npc.isCinematicFrozen()
         || npc.isSleeping()
         || npc.isConversingWithPlayer()
         || npc.isHostileToPlayers()
         || npc.isFleeingNow()
         || npc.isBusyWithCompanion()
         || npc.isTemporaryFollowing()
         || npc.isRaceCheerForced()
         || npc.getTarget() != null) {
         return false;
      }
      if (npc instanceof HabitantEntity hab && (hab.isDiegoRacer() || hab.isProvokedBrawlActive() || hab.isStationLockedNow())) {
         return false;
      }
      if (isLocked(npc) || npc.isOnSocialCooldown(level.getGameTime())) {
         return false;
      }
      if (npc.getBrain() != null) {
         if (BrainUtils.hasMemory(npc, ModSmartBrainRegistry.NEARBY_DANGER.get())
            || BrainUtils.hasMemory(npc, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())
            || BrainUtils.hasMemory(npc, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get())
            || BrainUtils.hasMemory(npc, ModSmartBrainRegistry.SOCIAL_PARTNER.get())) {
            return false;
         }
      }
      return true;
   }

   public static boolean tryStartEvent(ServerLevel level, AbstractSmartNpcEntity initiator) {
      if (level == null || initiator == null) {
         return false;
      }
      if (!hasPlayerWithin(level, initiator.position(), PLAYER_ACTIVATION_RADIUS)) {
         return false;
      }
      if (!isAvailableForSocial(initiator, level)) {
         return false;
      }

      List<AbstractSmartNpcEntity> nearbyAvailable = collectAvailableNearby(level, initiator, DEFAULT_PARTNER_SEARCH_RADIUS);
      if (nearbyAvailable.isEmpty()) {
         return false;
      }

      // 1. Prioritize world-condition events
      List<MicroEventPlan> conditionalPlans = collectPlans(level, initiator, nearbyAvailable, NpcMicroEventRegistry.worldConditionEvents());
      if (!conditionalPlans.isEmpty()) {
         MicroEventPlan chosen = pickWeighted(conditionalPlans, initiator);
         if (chosen != null && launchPlan(level, chosen)) {
            return true;
         }
      }

      // 2. Otherwise consider random idle events (unless seeking shelter outdoors)
      boolean seekingShelter = initiator.getBrain() != null
         && Boolean.TRUE.equals(BrainUtils.getMemory(initiator, ModSmartBrainRegistry.SEEK_SHELTER.get()));
      if (seekingShelter) {
         return false;
      }
      if (initiator.getRandom().nextFloat() >= 0.45F) {
         return false;
      }

      List<MicroEventPlan> randomPlans = collectPlans(level, initiator, nearbyAvailable, NpcMicroEventRegistry.randomIdleEvents());
      if (randomPlans.isEmpty()) {
         return false;
      }
      MicroEventPlan chosen = pickWeighted(randomPlans, initiator);
      return chosen != null && launchPlan(level, chosen);
   }

   private static List<AbstractSmartNpcEntity> collectAvailableNearby(ServerLevel level, AbstractSmartNpcEntity initiator, double radius) {
      double maxDistSq = radius * radius;
      List<AbstractSmartNpcEntity> result = new ArrayList<>();

      List<AbstractSmartNpcEntity> cached = initiator.getBrain() != null
         ? BrainUtils.getMemory(initiator, ModSmartBrainRegistry.NEARBY_SMART_NPCS.get())
         : null;

      if (cached != null && !cached.isEmpty()) {
         for (AbstractSmartNpcEntity other : cached) {
            if (other != null
               && other != initiator
               && Math.abs(other.getY() - initiator.getY()) <= 3.0
               && other.distanceToSqr(initiator) <= maxDistSq
               && isAvailableForSocial(other, level)) {
               result.add(other);
            }
         }
         if (!result.isEmpty()) {
            return result;
         }
      }

      List<AbstractSmartNpcEntity> scanned = level.getEntitiesOfClass(
         AbstractSmartNpcEntity.class,
         initiator.getBoundingBox().inflate(radius, 3.0, radius),
         other -> other != null && other != initiator && isAvailableForSocial(other, level)
      );
      for (AbstractSmartNpcEntity other : scanned) {
         if (other.distanceToSqr(initiator) <= maxDistSq) {
            result.add(other);
         }
      }
      return result;
   }

   private static List<MicroEventPlan> collectPlans(
      ServerLevel level,
      AbstractSmartNpcEntity initiator,
      List<AbstractSmartNpcEntity> allNearby,
      List<NpcMicroEvent> events
   ) {
      List<MicroEventPlan> plans = new ArrayList<>();
      for (NpcMicroEvent event : events) {
         double radiusSq = event.searchRadius() * event.searchRadius();
         List<AbstractSmartNpcEntity> filtered = new ArrayList<>();
         for (AbstractSmartNpcEntity cand : allNearby) {
            if (cand.distanceToSqr(initiator) <= radiusSq) {
               filtered.add(cand);
            }
         }
         if (filtered.size() + 1 < event.minParticipants()) {
            continue;
         }
         MicroEventPlan plan = event.tryBuildPlan(level, initiator, filtered);
         if (plan != null && plan.participants().size() >= event.minParticipants() && !plan.steps().isEmpty()) {
            plans.add(plan);
         }
      }
      return plans;
   }

   @Nullable
   private static MicroEventPlan pickWeighted(List<MicroEventPlan> plans, AbstractSmartNpcEntity initiator) {
      if (plans.isEmpty()) {
         return null;
      }
      int totalWeight = 0;
      int[] weights = new int[plans.size()];
      for (int i = 0; i < plans.size(); i++) {
         int w = computeEffectiveWeight(plans.get(i));
         weights[i] = w;
         totalWeight += w;
      }
      int roll = initiator.getRandom().nextInt(totalWeight);
      int acc = 0;
      for (int i = 0; i < plans.size(); i++) {
         acc += weights[i];
         if (roll < acc) {
            return plans.get(i);
         }
      }
      return plans.get(0);
   }

   private static int computeEffectiveWeight(MicroEventPlan plan) {
      int base = Math.max(1, plan.event().weight());
      List<AbstractSmartNpcEntity> participants = plan.participants();
      if (participants.size() < 2) {
         return base;
      }
      if (!(participants.get(0) instanceof HabitantEntity a) || !(participants.get(1) instanceof HabitantEntity b)) {
         return base;
      }
      if (!a.hasLoreProfile() || !b.hasLoreProfile()) {
         return base;
      }
      var relation = a.getLoreProfile().archetype().relationTo(b.getLoreProfile().archetype());
      String eventId = plan.event().id();
      if ("brief_argument".equals(eventId)) {
         return switch (relation) {
            case OPPOSED -> base * 3;
            case AFFINE -> Math.max(1, base / 3);
            case NEUTRAL -> base;
         };
      }
      if ("gossip_chat".equals(eventId)) {
         return switch (relation) {
            case AFFINE -> base * 2;
            case OPPOSED -> Math.max(1, base / 2);
            case NEUTRAL -> base;
         };
      }
      return base;
   }

   private static boolean launchPlan(ServerLevel level, MicroEventPlan plan) {
      List<AbstractSmartNpcEntity> participants = plan.participants();
      if (participants.size() < 2) {
         return false;
      }
      for (AbstractSmartNpcEntity npc : participants) {
         if (!isAvailableForSocial(npc, level)) {
            return false;
         }
      }

      ActiveSocialEvent active = new ActiveSocialEvent(level, plan);
      for (AbstractSmartNpcEntity npc : participants) {
         if (ACTIVE_BY_NPC.putIfAbsent(npc.getUUID(), active) != null) {
            for (AbstractSmartNpcEntity rollback : participants) {
               ACTIVE_BY_NPC.remove(rollback.getUUID(), active);
            }
            return false;
         }
      }
      ACTIVE_BY_ID.put(active.getInstanceId(), active);
      active.onStart();
      return true;
   }

   public static void cancelFor(@Nullable AbstractSmartNpcEntity npc) {
      if (npc == null) {
         return;
      }
      ActiveSocialEvent active = ACTIVE_BY_NPC.get(npc.getUUID());
      if (active == null) {
         return;
      }
      unregister(active);
      active.cancel(npc.getUUID());
   }

   private static void unregister(ActiveSocialEvent active) {
      ACTIVE_BY_ID.remove(active.getInstanceId(), active);
      for (AbstractSmartNpcEntity npc : active.getParticipants()) {
         if (npc != null) {
            ACTIVE_BY_NPC.remove(npc.getUUID(), active);
         }
      }
   }

   public static boolean canSendAmbientChatTo(ServerPlayer player, @Nullable UUID eventInstanceId, long gameTime) {
      if (player == null || player.hasDisconnected() || DialogueSessionManager.isPlayerInDialogue(player)) {
         return false;
      }
      UUID playerId = player.getUUID();
      UUID eventKey = eventInstanceId != null ? eventInstanceId : playerId;
      PlayerChatFocus focus = PLAYER_CHAT_FOCUS.get(playerId);
      if (focus != null) {
         long elapsed = gameTime - focus.lastLineTick();
         if (focus.activeEventId().equals(eventKey)) {
            if (elapsed < SAME_EVENT_LINE_MIN_GAP_TICKS) {
               return false;
            }
         } else if (elapsed < PLAYER_EVENT_FOCUS_TICKS) {
            return false;
         }
      }
      PLAYER_CHAT_FOCUS.put(playerId, new PlayerChatFocus(eventKey, gameTime));
      return true;
   }

   @SubscribeEvent
   public static void onServerTick(TickEvent.ServerTickEvent event) {
      if (event.phase != TickEvent.Phase.END || ACTIVE_BY_ID.isEmpty()) {
         return;
      }
      for (ActiveSocialEvent active : new ArrayList<>(ACTIVE_BY_ID.values())) {
         boolean running;
         try {
            running = active.tick();
         } catch (Throwable ignored) {
            running = false;
            active.cancel(null);
         }
         if (!running) {
            unregister(active);
         }
      }
   }

   @SubscribeEvent
   public static void onLivingHurt(LivingHurtEvent event) {
      if (event.getEntity().level().isClientSide()) {
         return;
      }
      if (event.getEntity() instanceof AbstractSmartNpcEntity victim) {
         cancelFor(victim);
      }
      if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker instanceof AbstractSmartNpcEntity smartAttacker) {
         cancelFor(smartAttacker);
      }
   }

   @SubscribeEvent
   public static void onLivingDeath(LivingDeathEvent event) {
      if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof AbstractSmartNpcEntity npc) {
         cancelFor(npc);
      }
   }

   @SubscribeEvent
   public static void onLevelUnload(LevelEvent.Unload event) {
      if (!(event.getLevel() instanceof ServerLevel unloaded)) {
         return;
      }
      for (ActiveSocialEvent active : new ArrayList<>(ACTIVE_BY_ID.values())) {
         if (active.getLevel() == unloaded) {
            unregister(active);
            active.cancel(null);
         }
      }
   }

   @SubscribeEvent
   public static void onServerStopping(ServerStoppingEvent event) {
      for (ActiveSocialEvent active : new ArrayList<>(ACTIVE_BY_ID.values())) {
         active.cancel(null);
      }
      ACTIVE_BY_ID.clear();
      ACTIVE_BY_NPC.clear();
      PLAYER_CHAT_FOCUS.clear();
   }
}
