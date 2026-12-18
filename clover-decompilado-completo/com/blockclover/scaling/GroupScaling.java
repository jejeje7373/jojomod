package com.blockclover.scaling;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverFighter;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverAttachments;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GroupScaling {
   public static final GroupScaling.Scale SOLO = new GroupScaling.Scale(1.0, 1.0, 1.0, 1.0);
   private static final Identifier HEALTH = BlockClover.id("group_health");
   private static final int SAMPLE_TICKS = 10;

   private GroupScaling() {
   }

   public static void preload() {
      GroupScalingRules.profile("", "standard");
   }

   public static boolean inRange(Entity npc, ServerPlayer player) {
      if (!available(npc, player)) {
         return false;
      } else {
         return usesEventArea(npc) ? FightGroups.participants(npc).contains(player) : nearby(npc, player);
      }
   }

   private static boolean available(Entity npc, ServerPlayer player) {
      return player.level() == npc.level() && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isCreative();
   }

   private static boolean nearby(Entity npc, ServerPlayer player) {
      int radius = GroupScalingRules.TABLE.radiusBlocks();
      return player.distanceToSqr(npc) <= radius * radius;
   }

   private static boolean usesEventArea(Entity npc) {
      String role = Combat.claimOf(npc).role();
      return role.equals("world_event") || role.equals("world_event_witch");
   }

   @Nullable
   private static GroupScaling.Encounter encounter(Entity npc) {
      return npc instanceof CloverFighter fighter && fighter.brain() != null ? fighter.brain().scaling() : null;
   }

   public static GroupScaling.Scale forNpc(Entity npc) {
      GroupScaling.Encounter fight = encounter(npc);
      if (fight != null && npc instanceof LivingEntity living) {
         fight.sample(living, true);
         return fight.scale;
      } else {
         return SOLO;
      }
   }

   public static List<ServerPlayer> participants(Entity npc) {
      GroupScaling.Encounter fight = encounter(npc);
      if (fight != null && npc instanceof LivingEntity living) {
         fight.sample(living, true);
         return fight.players;
      } else {
         return List.of();
      }
   }

   public static void contact(LivingEntity npc, ServerPlayer player) {
      GroupScaling.Encounter fight = encounter(npc);
      if (fight != null
         && fight.profile.hpPerPlayer() != 0.0
         && FightGroups.isPublic(npc)
         && !usesEventArea(npc)
         && available(npc, player)
         && nearby(npc, player)
         && Combat.canHarm(player, npc)) {
         long now = npc.level().getGameTime();
         Long before = fight.lastContact.put(player.getUUID(), now);
         if (before == null || now - before > GroupScalingRules.TABLE.publicContactTicks()) {
            fight.sampled = -4611686018427387904L;
         }
      }
   }

   public static double damageMultiplier(@Nullable Entity attacker, LivingEntity victim) {
      ServerPlayer attackerPlayer = PartyLevel.attackerPlayer(attacker);
      if (attackerPlayer != null) {
         contact(victim, attackerPlayer);
      }

      if (attacker instanceof LivingEntity npc && victim instanceof ServerPlayer player) {
         contact(npc, player);
      }

      double factor = attacker instanceof LivingEntity && victim instanceof ServerPlayer ? forNpc(attacker).damage : 1.0;
      GroupScaling.Encounter defender = encounter(victim);
      if (defender != null) {
         defender.sample(victim, true);
         factor *= defender.overflowFactor;
      }

      return factor;
   }

   static double resize(AttributeInstance hp, double factor) {
      hp.removeModifier(HEALTH);
      double expected = hp.getValue() * factor;
      if (factor != 1.0) {
         hp.addPermanentModifier(new AttributeModifier(HEALTH, factor - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
      }

      return GroupScalingRules.healthDamageFactor(expected, hp.getValue());
   }

   public static final class Encounter {
      private final GroupScalingRules.Profile profile;
      private GroupScalingRules.Headcount count = new GroupScalingRules.Headcount();
      private long sampled = -4611686018427387904L;
      private boolean engagedAtSample;
      private GroupScaling.Scale scale = GroupScaling.SOLO;
      private List<ServerPlayer> players = List.of();
      private final Map<UUID, Long> lastContact = new HashMap<>();
      private boolean initialized;
      private Set<UUID> ids = Set.of();
      @Nullable
      private Vec3 escape;
      private double overflowFactor = 1.0;

      public Encounter(LivingEntity npc, String kit, String kind) {
         this.profile = GroupScalingRules.profile(kit, kind);
         AttributeInstance hp = npc.getAttribute(Attributes.MAX_HEALTH);
         AttributeModifier saved = hp == null ? null : hp.getModifier(GroupScaling.HEALTH);
         if (saved != null && this.profile.hpPerPlayer() > 0.0) {
            double restored = this.count.restore(this.profile, saved.amount(), npc.level().getGameTime());
            this.scale = GroupScalingRules.curve(this.profile, restored);
            this.initialized = true;
            this.applyHealth(npc);
         } else if (saved != null) {
            hp.removeModifier(GroupScaling.HEALTH);
         }
      }

      public GroupScaling.Scale scale() {
         return this.scale;
      }

      public Set<UUID> ids() {
         return this.ids;
      }

      @Nullable
      public Vec3 escape() {
         return this.escape;
      }

      public void sample(LivingEntity npc, boolean engaged) {
         if (npc.level() instanceof ServerLevel level && npc.isAlive() && this.profile.hpPerPlayer() != 0.0) {
            long now = level.getGameTime();
            if (!engaged && this.scale.health == 1.0 && this.players.isEmpty()) {
               if (npc.getHealth() >= npc.getMaxHealth() && npc.hasData(CloverAttachments.FIGHT_LEDGER)) {
                  npc.removeData(CloverAttachments.FIGHT_LEDGER);
               }
            } else {
               if (now - this.sampled >= 10L || engaged && !this.engagedAtSample) {
                  this.sampled = now;
                  this.engagedAtSample = engaged;
                  this.updatePlayers(npc, engaged);
               }

               if (this.initialized || !this.players.isEmpty()) {
                  this.initialized = true;
                  double size = this.count.update(this.players.size(), now);
                  double hp = 1.0 + (size - 1.0) * this.profile.hpPerPlayer();
                  if (hp != this.scale.health) {
                     this.scale = GroupScalingRules.curve(this.profile, size);
                     this.applyHealth(npc);
                  }

                  if (!engaged && size == 1.0 && this.players.isEmpty()) {
                     this.count = new GroupScalingRules.Headcount();
                     this.initialized = false;
                     this.lastContact.clear();
                     this.sampled = -4611686018427387904L;
                     this.engagedAtSample = false;
                     if (npc.getHealth() >= npc.getMaxHealth() && npc.hasData(CloverAttachments.FIGHT_LEDGER)) {
                        npc.removeData(CloverAttachments.FIGHT_LEDGER);
                     }
                  }
               }
            }
         }
      }

      private void updatePlayers(LivingEntity npc, boolean engaged) {
         boolean event = GroupScaling.usesEventArea(npc);
         this.players = engaged
            ? FightGroups.participants(npc)
               .stream()
               .filter(p -> GroupScaling.available(npc, p) && (event || GroupScaling.nearby(npc, p)) && Combat.canHarm(p, npc))
               .toList()
            : List.of();
         if (!this.lastContact.isEmpty()) {
            long now = npc.level().getGameTime();
            this.lastContact.values().removeIf(tick -> now - tick > GroupScalingRules.TABLE.publicContactTicks());
         }

         if (engaged && !event && FightGroups.isPublic(npc)) {
            Set<UUID> parties = new HashSet<>();

            for (ServerPlayer p : this.players) {
               if (this.lastContact.containsKey(p.getUUID())) {
                  Parties.partyId(p).ifPresent(parties::add);
               }
            }

            this.players = this.players
               .stream()
               .filter(px -> this.lastContact.containsKey(px.getUUID()) || !parties.isEmpty() && Parties.partyId(px).filter(parties::contains).isPresent())
               .toList();
         }

         if (this.players.size() < 2) {
            this.ids = Set.of();
            this.escape = null;
         } else {
            Set<UUID> nextIds = new HashSet<>();
            double[] bearings = new double[this.players.size()];
            int nearby = 0;
            int radius = GroupScalingRules.TABLE.surroundRadius();

            for (ServerPlayer player : this.players) {
               nextIds.add(player.getUUID());
               if (player.distanceToSqr(npc) <= radius * radius) {
                  bearings[nearby++] = Math.atan2(player.getZ() - npc.getZ(), player.getX() - npc.getX());
               }
            }

            this.ids = Set.copyOf(nextIds);
            this.escape = GroupScalingRules.escape(npc.position(), bearings, nearby);
         }
      }

      private void applyHealth(LivingEntity npc) {
         AttributeInstance hp = npc.getAttribute(Attributes.MAX_HEALTH);
         if (hp != null) {
            double fraction = (double)npc.getHealth() / npc.getMaxHealth();
            this.overflowFactor = GroupScaling.resize(hp, this.scale.health);
            double displayed = npc.getMaxHealth();
            npc.setHealth((float)(fraction * displayed));
         }
      }
   }

   public record Scale(double health, double damage, double pace, double targetSwitching, int switchTicks, int extraAttackers) {
      public Scale(double health, double damage, double pace, double targetSwitching) {
         this(health, damage, pace, targetSwitching, 0, 0);
      }
   }
}
