package com.blockclover.scaling;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.stats.FightLedger;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class PartyLevel {
   private static final Identifier SYNC = BlockClover.id("party_level");
   private static final int QUIET_TICKS = 160;
   private static final Map<UUID, Map<LivingEntity, Long>> ACTIVE = new HashMap<>();
   private static final Map<UUID, Map<LivingEntity, Long>> SUPPORT_FIGHTS = new HashMap<>();

   private PartyLevel() {
   }

   @Nullable
   public static ServerPlayer attackerPlayer(@Nullable Entity source) {
      if (source instanceof ServerPlayer player) {
         return player;
      } else if (source != null && source.level() instanceof ServerLevel world) {
         UUID owner = Parties.playerOf(source);
         if (owner == null) {
            owner = Combat.creditOf(source);
            if (source.getUUID().equals(owner)) {
               return null;
            }
         }

         return owner == null ? null : world.getServer().getPlayerList().getPlayer(owner);
      } else {
         return null;
      }
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && (p.tickCount + p.getId()) % 5 == 0) {
            if (ACTIVE.containsKey(p.getUUID())) {
               refresh(p);
            }

            if ((p.tickCount + p.getId()) % 20 == 0) {
               recentOpponents(p);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         ACTIVE.clear();
         SUPPORT_FIGHTS.clear();
      });
   }

   public static int effective(ServerPlayer player) {
      Integer synced = (Integer)player.getExistingDataOrNull(CloverAttachments.FIGHTING_LEVEL);
      return synced != null && synced > 0 ? synced : CloverStats.stats(player).level();
   }

   public static int content(LivingEntity npc) {
      FighterClaim claim = Combat.claimOf(npc);
      if (!claim.present()) {
         EnemyProfile profile = (EnemyProfile)npc.getExistingDataOrNull(CloverAttachments.ENEMY_PROFILE);
         return profile == null ? 0 : profile.level();
      } else {
         CombatTable.Kit kit = CombatTable.get().kit(claim.kit());
         return !claim.over() && kit != null && !"allies".equals(kit.side()) ? claim.level() : 0;
      }
   }

   private static PartyLevel.Peers peers(ServerPlayer player, LivingEntity npc, int content) {
      List<ServerPlayer> party = FightGroups.membersAt(npc, player);
      if (party.size() < 2) {
         return new PartyLevel.Peers(List.of(), 0, content, 0);
      } else {
         List<ServerPlayer> nearby = party.stream().filter(memberx -> GroupScaling.inRange(npc, memberx) && FightGroups.canInteract(memberx, npc)).toList();
         int weakest = nearby.stream().mapToInt(memberx -> CloverStats.stats(memberx).level()).min().orElse(Integer.MAX_VALUE);
         int scopeCount = nearby.size();
         if (!FightGroups.isPublic(npc)) {
            for (ServerPlayer member : party) {
               if (!nearby.contains(member)) {
                  boolean creditRange = member.level() == npc.level()
                     && member.isAlive()
                     && !member.isSpectator()
                     && member.distanceToSqr(npc) <= 2304.0
                     && FightGroups.canInteract(member, npc);
                  if (FightGroups.ownedBy(npc, member) || creditRange) {
                     weakest = Math.min(weakest, CloverStats.stats(member).level());
                     scopeCount++;
                  }
               }
            }
         }

         return new PartyLevel.Peers(nearby, weakest == Integer.MAX_VALUE ? 0 : weakest, content, scopeCount);
      }
   }

   public static boolean partyPresent(ServerPlayer player, LivingEntity npc) {
      List<ServerPlayer> party = FightGroups.membersAt(npc, player);
      if (party.size() < 2) {
         return false;
      } else {
         int present = 0;

         for (ServerPlayer member : party) {
            if (GroupScaling.inRange(npc, member) && FightGroups.canInteract(member, npc)) {
               if (++present >= 2) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   private static boolean hasPeerWithin(ServerPlayer player, LivingEntity npc, int blocks) {
      double limit = (double)blocks * blocks;

      for (ServerPlayer member : FightGroups.membersAt(npc, player)) {
         if (member != player
            && member.level() == npc.level()
            && member.isAlive()
            && !member.isSpectator()
            && member.distanceToSqr(npc) <= limit
            && FightGroups.canInteract(member, npc)) {
            return true;
         }
      }

      return false;
   }

   public static void engage(ServerPlayer player, LivingEntity npc) {
      GroupScaling.contact(npc, player);
      int content = content(npc);
      if (content != 0 && GroupScaling.inRange(npc, player) && FightGroups.canInteract(player, npc)) {
         long now = player.level().getGameTime();
         SUPPORT_FIGHTS.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).put(npc, now + 160L);
         FightLedger existing = (FightLedger)npc.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
         if (existing != null && existing.wasMentor(player.getUUID())) {
            int prior = existing.mentor(player.getUUID()).effective;
            if (prior < CloverStats.stats(player).level()) {
               ACTIVE.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).put(npc, now + 160L);
               if (effective(player) > prior) {
                  apply(player, prior);
               }
            }
         }

         if (!FightGroups.affiliation(npc, player).isEmpty()) {
            PartyLevel.Peers peers = peers(player, npc, content);
            if (peers.nearby().contains(player) && peers.scopeCount() >= 2) {
               for (ServerPlayer member : peers.nearby()) {
                  int level = peers.effective(member);
                  if (level < CloverStats.stats(member).level()) {
                     ((FightLedger)npc.getData(CloverAttachments.FIGHT_LEDGER)).mentor(member.getUUID(), level);
                     ACTIVE.computeIfAbsent(member.getUUID(), id -> new HashMap<>()).put(npc, now + 160L);
                     if (effective(member) > level) {
                        apply(member, level);
                     }
                  }
               }
            }
         }
      }
   }

   public static void contact(@Nullable Entity source, LivingEntity victim) {
      if (!(victim instanceof ServerPlayer)) {
         ServerPlayer player = attackerPlayer(source);
         if (player != null) {
            engage(player, victim);
         }
      } else if (victim instanceof ServerPlayer player && source instanceof LivingEntity npc && !(npc instanceof ServerPlayer)) {
         engage(player, npc);
      }
   }

   private static void refresh(ServerPlayer player) {
      Map<LivingEntity, Long> fights = ACTIVE.get(player.getUUID());
      long now = player.level().getGameTime();
      int actual = CloverStats.stats(player).level();
      int lowest = actual;
      Iterator<Entry<LivingEntity, Long>> it = fights.entrySet().iterator();

      while (it.hasNext()) {
         Entry<LivingEntity, Long> entry = it.next();
         LivingEntity npc = entry.getKey();
         boolean pressing = pressing(npc, player);
         int content = content(npc);
         if (content != 0
            && player.isAlive()
            && npc.isAlive()
            && (pressing || now <= entry.getValue())
            && GroupScaling.inRange(npc, player)
            && FightGroups.canInteract(player, npc)) {
            int cap = actual;
            FightLedger ledger = (FightLedger)npc.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
            if (ledger != null && ledger.wasMentor(player.getUUID())) {
               cap = Math.min(actual, ledger.mentor(player.getUUID()).effective);
            }

            if (FightGroups.affiliation(npc, player).isPresent()) {
               PartyLevel.Peers peers = peers(player, npc, content);
               if (peers.nearby().contains(player)) {
                  cap = Math.min(cap, peers.effective(player));
               }
            }

            if (cap < actual) {
               lowest = Math.min(lowest, cap);
            } else {
               it.remove();
            }
         } else {
            it.remove();
         }
      }

      if (fights.isEmpty()) {
         ACTIVE.remove(player.getUUID());
      }

      if (lowest != effective(player) || lowest == actual && player.hasData(CloverAttachments.FIGHTING_LEVEL)) {
         apply(player, lowest);
      }
   }

   public static void partyChanged(ServerPlayer player) {
      if (ACTIVE.containsKey(player.getUUID())) {
         refresh(player);
      }
   }

   public static void statsChanged(ServerPlayer player) {
      if (ACTIVE.containsKey(player.getUUID())) {
         refresh(player);
         if (effective(player) < CloverStats.stats(player).level()) {
            apply(player, effective(player));
         }
      }
   }

   private static boolean pressing(LivingEntity npc, ServerPlayer player) {
      if (npc instanceof Mob mob && npc.level() == player.level()) {
         UUID id = FighterKits.targetId(mob);
         Entity target;
         if (id == null) {
            target = mob.getTarget();
         } else {
            ServerPlayer found = player.level().getServer().getPlayerList().getPlayer(id);
            target = found != null && found.level() == player.level() ? found : null;
         }

         return target instanceof ServerPlayer other && FightGroups.togetherAt(npc, other, player) && GroupScaling.inRange(npc, other);
      } else {
         return false;
      }
   }

   private static void clear(ServerPlayer player) {
      ACTIVE.remove(player.getUUID());
      SUPPORT_FIGHTS.remove(player.getUUID());
      if (player.hasData(CloverAttachments.FIGHTING_LEVEL)) {
         apply(player, CloverStats.stats(player).level());
      }
   }

   private static Set<LivingEntity> recentOpponents(ServerPlayer patient) {
      Map<LivingEntity, Long> fights = SUPPORT_FIGHTS.get(patient.getUUID());
      if (fights == null) {
         return Set.of();
      } else {
         long now = patient.level().getGameTime();
         fights.entrySet()
            .removeIf(
               e -> {
                  LivingEntity npc = e.getKey();
                  return !npc.isAlive()
                     || npc.isRemoved()
                     || content(npc) <= 0
                     || !GroupScaling.inRange(npc, patient)
                     || now > e.getValue() && !pressing(npc, patient)
                     || !FightGroups.canInteract(patient, npc);
               }
            );
         if (fights.isEmpty()) {
            SUPPORT_FIGHTS.remove(patient.getUUID());
         }

         return fights.keySet();
      }
   }

   public static boolean allowsSupport(@Nullable LivingEntity helper, LivingEntity target, @Nullable Entity attacker) {
      if (helper instanceof ServerPlayer caster && target instanceof ServerPlayer patient && caster != patient) {
         int casterLevel = CloverStats.stats(caster).level();
         int patientLevel = CloverStats.stats(patient).level();
         LivingEntity direct = attacker instanceof LivingEntity enemy && content(enemy) > 0 ? enemy : null;
         List<LivingEntity> active = new ArrayList<>();
         if (direct != null) {
            if (!supportAt(caster, FightGroups.togetherAt(direct, caster, patient), direct)) {
               return false;
            }

            active.add(direct);
         }

         for (LivingEntity recent : recentOpponents(patient)) {
            if (recent != direct) {
               if (!supportAt(caster, FightGroups.togetherAt(recent, caster, patient), recent)) {
                  return false;
               }

               active.add(recent);
            }
         }

         for (LivingEntity enemyx : active) {
            int cap = Math.min(patientLevel, content(enemyx)) + PartyLevelRules.TERMS.levelAllowance();
            if (!FightGroups.togetherAt(enemyx, caster, patient) && casterLevel > cap) {
               return false;
            }
         }

         long now = caster.level().getGameTime();

         for (LivingEntity enemyxx : active) {
            GroupScaling.contact(enemyxx, caster);
            if (FightGroups.togetherAt(enemyxx, caster, patient)) {
               int cap = Math.min(patientLevel, content(enemyxx)) + PartyLevelRules.TERMS.levelAllowance();
               if (casterLevel > cap) {
                  ((FightLedger)enemyxx.getData(CloverAttachments.FIGHT_LEDGER)).mentor(caster.getUUID(), cap);
                  ACTIVE.computeIfAbsent(caster.getUUID(), id -> new HashMap<>()).put(enemyxx, now + 160L);
                  if (effective(caster) > cap) {
                     apply(caster, cap);
                  }
               }
            }
         }

         return true;
      } else {
         return true;
      }
   }

   public static boolean allowsBarrier(@Nullable LivingEntity owner, @Nullable LivingEntity attacker) {
      if (!(owner instanceof ServerPlayer caster && attacker != null && !(attacker instanceof ServerPlayer) && content(attacker) != 0)) {
         return true;
      } else if (FightGroups.canInteract(caster, attacker) && GroupScaling.inRange(attacker, caster)) {
         FightLedger ledger = (FightLedger)attacker.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
         if (ledger != null && ledger.wasMentor(caster.getUUID()) && !partyPresent(caster, attacker)) {
            return false;
         } else {
            int casterLevel = CloverStats.stats(caster).level();
            int syncCap = casterLevel;
            int enemyLevel = content(attacker);

            for (ServerPlayer p : GroupScaling.participants(attacker)) {
               if (p != caster) {
                  int cap = Math.min(CloverStats.stats(p).level(), enemyLevel) + PartyLevelRules.TERMS.levelAllowance();
                  if (casterLevel > cap) {
                     if (!FightGroups.togetherAt(attacker, caster, p)) {
                        return false;
                     }

                     syncCap = Math.min(syncCap, cap);
                  }
               }
            }

            GroupScaling.contact(attacker, caster);
            if (syncCap < casterLevel) {
               ((FightLedger)attacker.getData(CloverAttachments.FIGHT_LEDGER)).mentor(caster.getUUID(), syncCap);
               ACTIVE.computeIfAbsent(caster.getUUID(), id -> new HashMap<>()).put(attacker, caster.level().getGameTime() + 160L);
               if (effective(caster) > syncCap) {
                  apply(caster, syncCap);
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean supportAt(ServerPlayer caster, boolean sameParty, LivingEntity npc) {
      FightLedger ledger = (FightLedger)npc.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
      return PartyLevelRules.canSupport(
         FightGroups.isPublic(npc),
         sameParty,
         FightGroups.canInteract(caster, npc),
         GroupScaling.inRange(npc, caster),
         ledger != null && ledger.wasMentor(caster.getUUID())
      );
   }

   private static void apply(ServerPlayer p, int level) {
      PlayerStats stats = CloverStats.stats(p);
      float fraction = p.getHealth() / Math.max(1.0F, p.getMaxHealth());
      double hp = 1.0;
      double strength = 1.0;
      if (level < stats.level()) {
         StatRules.Derived normal = StatRules.derive(CloverStats.table(), stats);
         StatRules.Derived reduced = projectedStats(stats, level);
         strength = PartyLevelRules.equipmentStrength(stats.level(), level);
         double equipped = RoadTrinkets.derive(p, normal).health();
         double gearBonus = Math.max(0.0, RoadTrinkets.derive(p, reduced).health() - reduced.health());
         hp = Math.min(1.0, (reduced.health() + gearBonus * strength) / Math.max(1.0, equipped));
      }

      modifier(p, Attributes.MAX_HEALTH, hp);
      modifier(p, Attributes.ARMOR, strength);
      modifier(p, Attributes.ARMOR_TOUGHNESS, strength);
      if (p.isAlive()) {
         p.setHealth(fraction * p.getMaxHealth());
      }

      int value = level < stats.level() ? level : 0;
      Integer old = (Integer)p.getExistingDataOrNull(CloverAttachments.FIGHTING_LEVEL);
      if ((old == null ? 0 : old) != value) {
         p.setData(CloverAttachments.FIGHTING_LEVEL, value);
         RoadTrinkets.speed(p);
      }
   }

   private static StatRules.Derived projectedStats(PlayerStats stats, int level) {
      return StatRules.derive(
         CloverStats.table(), level, stats.race(), stats.cls(), stats.grimoire(), PartyLevelRules.trained(stats.trained(), stats.level(), level)
      );
   }

   public static double knockbackResistance(ServerPlayer player) {
      int level = effective(player);
      PlayerStats stats = CloverStats.stats(player);
      if (level >= stats.level()) {
         return CloverStats.derived(player).knockbackResist();
      } else {
         StatRules.Derived bare = projectedStats(stats, level);
         return projectBonus(player, bare.knockbackResist(), RoadTrinkets.derive(player, bare).knockbackResist());
      }
   }

   private static void modifier(ServerPlayer p, Holder<Attribute> type, double multiplier) {
      AttributeInstance attribute = p.getAttribute(type);
      if (attribute != null) {
         if (multiplier == 1.0) {
            attribute.removeModifier(SYNC);
         } else {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(SYNC, multiplier - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   public static float savedHealth(ServerPlayer p, float health) {
      AttributeInstance attribute = p.getAttribute(Attributes.MAX_HEALTH);
      AttributeModifier modifier = attribute == null ? null : attribute.getModifier(SYNC);
      return modifier == null ? health : (float)(health / (1.0 + modifier.amount()));
   }

   public static double ward(ServerPlayer p, double original) {
      return original == 1.0 ? 1.0 : 1.0 - (1.0 - original) * bonusStrength(p);
   }

   public static double bonusStrength(LivingEntity entity) {
      if (!(entity instanceof ServerPlayer p)) {
         return 1.0;
      } else {
         Integer level = (Integer)p.getExistingDataOrNull(CloverAttachments.FIGHTING_LEVEL);
         return level != null && level != 0 ? PartyLevelRules.equipmentStrength(CloverStats.stats(p).level(), level) : 1.0;
      }
   }

   public static float skillReduction(LivingEntity entity, float before, float after) {
      return after >= before ? after : (float)(before - (before - after) * bonusStrength(entity));
   }

   public static double projectBonus(LivingEntity entity, double base, double enhanced) {
      return PartyLevelRules.projectBonus(base, enhanced, bonusStrength(entity));
   }

   public static boolean blockedOutOfRange(@Nullable Entity source, LivingEntity victim) {
      if (source != null && !(victim instanceof ServerPlayer)) {
         int content = content(victim);
         if (content == 0) {
            return false;
         } else {
            ServerPlayer p = attackerPlayer(source);
            if (p != null && !FightGroups.affiliation(victim, p).isEmpty()) {
               PartyLevel.Peers peers = peers(p, victim, content);
               boolean privateHelper = !FightGroups.isPublic(victim) && !FightGroups.ownedBy(victim, p);
               return !peers.nearby().contains(p)
                  && !PartyLevelRules.canDamageOutOfRange(
                     true, privateHelper, !peers.nearby().isEmpty(), hasPeerWithin(p, victim, GroupScalingRules.TABLE.radiusBlocks() * 2)
                  );
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static float damage(@Nullable Entity source, LivingEntity victim, float input) {
      if (input <= 0.0F) {
         return input;
      } else {
         double npcScale = GroupScaling.damageMultiplier(source, victim) * FighterKits.phaseDamage(source);
         if (source == null) {
            return (float)(input * npcScale);
         } else {
            ServerPlayer p = attackerPlayer(source);
            if (p != null && !(victim instanceof ServerPlayer) && content(victim) != 0) {
               FightLedger ledger = (FightLedger)victim.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
               boolean grouped = FightGroups.affiliation(victim, p).isPresent();
               if (grouped || ledger != null && ledger.wasMentor(p.getUUID())) {
                  PartyLevel.Peers peers = peers(p, victim, content(victim));
                  int actual = CloverStats.stats(p).level();
                  boolean privateHelper = !FightGroups.isPublic(victim) && !FightGroups.ownedBy(victim, p);
                  if (!peers.nearby().contains(p)
                     && !PartyLevelRules.canDamageOutOfRange(
                        grouped, privateHelper, !peers.nearby().isEmpty(), grouped && hasPeerWithin(p, victim, GroupScalingRules.TABLE.radiusBlocks() * 2)
                     )) {
                     return 0.0F;
                  } else {
                     int level = peers.effective(p);
                     if (level < actual) {
                        ledger = (FightLedger)victim.getData(CloverAttachments.FIGHT_LEDGER);
                        ledger.mentor(p.getUUID(), level);
                     }

                     if (ledger != null && ledger.wasMentor(p.getUUID())) {
                        FightLedger.Mentor previous = ledger.mentor(p.getUUID());
                        level = Math.min(level, previous.effective);
                        if (level < actual) {
                           float limited = previous.budget.spend(victim.level().getGameTime(), level, input * PartyLevelRules.damageFactor(actual, level));
                           return (float)(limited * npcScale);
                        }
                     }

                     return (float)(input * npcScale);
                  }
               } else {
                  return (float)(input * npcScale);
               }
            } else {
               return (float)(input * npcScale);
            }
         }
      }
   }

   private record Peers(List<ServerPlayer> nearby, int weakest, int content, int scopeCount) {
      int effective(ServerPlayer player) {
         return PartyLevelRules.effective(CloverStats.stats(player).level(), this.content, this.weakest, this.scopeCount);
      }
   }
}
