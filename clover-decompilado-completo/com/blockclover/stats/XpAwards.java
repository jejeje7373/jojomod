package com.blockclover.stats;

import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightGroups;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.scaling.PartyLevelRules;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import org.jspecify.annotations.Nullable;

public final class XpAwards {
   static final float TURN_DEGREES = 1.0F;
   private static final double MOVE_EPSILON_SQR = 1.0E-4;
   private static final int RECENT_KILLS_MAX = 256;
   static final Map<String, Set<EntitySpawnReason>> SPAWN_WORDS = Map.of(
      "spawners",
      EnumSet.of(EntitySpawnReason.SPAWNER, EntitySpawnReason.TRIAL_SPAWNER),
      "spawn eggs",
      EnumSet.of(EntitySpawnReason.SPAWN_ITEM_USE, EntitySpawnReason.DISPENSER),
      "summons",
      EnumSet.of(EntitySpawnReason.MOB_SUMMONED, EntitySpawnReason.REINFORCEMENT),
      "breeding",
      EnumSet.of(EntitySpawnReason.BREEDING)
   );
   static final Map<String, String> DEATH_WORDS = Map.of("falls", "fall", "lava", "lava", "drowning", "drown", "suffocation", "in_wall", "cramming", "cramming");
   private static Set<EntitySpawnReason> noXpSpawns;
   private static Set<ResourceKey<DamageType>> noXpDeaths;
   private static final Map<ServerPlayer, XpAwards.Wound> WOUNDS = new WeakHashMap<>();

   private XpAwards() {
   }

   static Set<EntitySpawnReason> noXpSpawnReasons(StatsTable table) {
      Set<EntitySpawnReason> reasons = EnumSet.noneOf(EntitySpawnReason.class);

      for (String word : table.xp().antiFarm().noXpSpawns()) {
         Set<EntitySpawnReason> mapped = SPAWN_WORDS.get(word);
         if (mapped == null) {
            throw new IllegalStateException("Stats table noXpSpawns has '" + word + "'; XpAwards.SPAWN_WORDS knows " + SPAWN_WORDS.keySet());
         }

         reasons.addAll(mapped);
      }

      return reasons;
   }

   static Set<String> noXpDeathTypes(StatsTable table) {
      Set<String> types = new HashSet<>();

      for (String word : table.xp().antiFarm().noXpDeaths()) {
         String mapped = DEATH_WORDS.get(word);
         if (mapped == null) {
            throw new IllegalStateException("Stats table noXpDeaths has '" + word + "'; XpAwards.DEATH_WORDS knows " + DEATH_WORDS.keySet());
         }

         types.add(mapped);
      }

      return types;
   }

   public static boolean isEnemy(Entity entity) {
      return entity instanceof LivingEntity living
         && living.hasData(CloverAttachments.ENEMY_PROFILE)
         && ((EnemyProfile)living.getData(CloverAttachments.ENEMY_PROFILE)).isEnemy();
   }

   public static boolean setEnemy(LivingEntity entity, int level, String kind) {
      if (entity instanceof Player) {
         return false;
      } else {
         if (level <= 0) {
            entity.removeData(CloverAttachments.ENEMY_PROFILE);
         } else {
            entity.setData(CloverAttachments.ENEMY_PROFILE, new EnemyProfile(level, LevelRules.findKind(CloverStats.table(), kind).id()));
         }

         return true;
      }
   }

   static PlayerActivity activity(ServerPlayer player) {
      return (PlayerActivity)player.getData(CloverAttachments.PLAYER_ACTIVITY);
   }

   static void sample(ServerPlayer player, PlayerActivity a, long now) {
      XpAwards.Wound wound = WOUNDS.get(player);
      if (wound != null && (now > wound.until || wound.enemy.isRemoved() || wound.enemy.level() != player.level())) {
         WOUNDS.remove(player);
      }

      double x = player.getX();
      double y = player.getY();
      double z = player.getZ();
      if (!a.sampled) {
         a.sampled = true;
         a.lastActiveTick = a.lastMovedTick = now;
         a.lastYaw = player.getYRot();
         a.lastPitch = player.getXRot();
      } else {
         double dx = x - a.lastX;
         double dy = y - a.lastY;
         double dz = z - a.lastZ;
         boolean moved = dx * dx + dy * dy + dz * dz > 1.0E-4;
         if (moved) {
            a.lastMovedTick = now;
         }

         Input input = player.getLastClientInput();
         boolean keys = input.forward() || input.backward() || input.left() || input.right() || input.jump();
         boolean turned = Math.abs(Mth.wrapDegrees(player.getYRot() - a.lastYaw)) > 1.0F || Math.abs(player.getXRot() - a.lastPitch) > 1.0F;
         if (turned || keys && moved) {
            a.lastActiveTick = now;
            a.lastYaw = player.getYRot();
            a.lastPitch = player.getXRot();
         }
      }

      a.lastX = x;
      a.lastY = y;
      a.lastZ = z;
      double reach = CloverStats.table().xp().antiFarm().inPlaceMoveBlocks();
      double ax = x - a.anchorX;
      double ay = y - a.anchorY;
      double az = z - a.anchorZ;
      if (!a.anchored || ax * ax + ay * ay + az * az > reach * reach) {
         a.anchored = true;
         a.anchorX = x;
         a.anchorY = y;
         a.anchorZ = z;
         a.killsInPlace = 0;
      }
   }

   static double idleSeconds(PlayerActivity a, long now) {
      return a.sampled ? (now - a.lastActiveTick) / 20.0 : Double.MAX_VALUE;
   }

   private static boolean encounter(LivingEntity victim) {
      return isEnemy(victim) || PartyLevel.content(victim) > 0;
   }

   static void forgetWound(ServerPlayer player) {
      WOUNDS.remove(player);
   }

   public static void absorbed(@Nullable LivingEntity caster, LivingEntity target, @Nullable Entity source, double amount) {
      if (!(amount <= 0.0)
         && caster instanceof ServerPlayer helper
         && target instanceof ServerPlayer protectedPlayer
         && source instanceof LivingEntity enemy
         && encounter(enemy)
         && FightGroups.togetherAt(enemy, helper, protectedPlayer)
         && eligible(helper, enemy)
         && eligible(protectedPlayer, enemy)) {
         FightLedger ledger = (FightLedger)enemy.getData(CloverAttachments.FIGHT_LEDGER);
         UUID affiliation = PartyLevelRules.affiliation(
            helper.getUUID(), FightGroups.affiliation(enemy, helper), PartyLevel.partyPresent(helper, enemy), ledger.wasMentor(helper.getUUID())
         );
         FightLedger.Contribution var10000 = ledger.contribution(helper.getUUID(), affiliation);
         var10000.defended = var10000.defended + Math.min(amount, (double)protectedPlayer.getMaxHealth()) / protectedPlayer.getMaxHealth();
      }
   }

   private static boolean eligible(ServerPlayer player, LivingEntity enemy) {
      return GroupScaling.inRange(enemy, player) && FightGroups.canInteract(player, enemy);
   }

   public static void healed(LivingEntity healer, LivingEntity target, float amount) {
      if (!(amount <= 0.0F) && healer instanceof ServerPlayer p && target instanceof ServerPlayer patient && p != patient) {
         XpAwards.Wound wound = WOUNDS.get(patient);
         if (wound != null
            && p.level().getGameTime() <= wound.until
            && wound.enemy.isAlive()
            && FightGroups.togetherAt(wound.enemy, p, patient)
            && eligible(p, wound.enemy)
            && eligible(patient, wound.enemy)) {
            double used = Math.min((double)amount, wound.remaining);
            FightLedger ledger = (FightLedger)wound.enemy.getData(CloverAttachments.FIGHT_LEDGER);
            UUID affiliation = PartyLevelRules.affiliation(
               p.getUUID(), FightGroups.affiliation(wound.enemy, p), PartyLevel.partyPresent(p, wound.enemy), ledger.wasMentor(p.getUUID())
            );
            FightLedger.Contribution var10000 = ledger.contribution(p.getUUID(), affiliation);
            var10000.defended = var10000.defended + used / patient.getMaxHealth();
            if (used >= wound.remaining) {
               WOUNDS.remove(patient);
            } else {
               WOUNDS.put(patient, new XpAwards.Wound(wound.enemy, wound.remaining - used, wound.until));
            }
         }
      }
   }

   static void onDamagePre(Pre event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && encounter(victim)) {
         FightLedger ledger = (FightLedger)victim.getData(CloverAttachments.FIGHT_LEDGER);
         ledger.healthBeforeHit = victim.getHealth();
         ledger.hitPending = true;
      }
   }

   private static void dealt(FightLedger ledger, LivingEntity enemy, @Nullable Entity source, double removed) {
      if (!(removed <= 0.0)) {
         ServerPlayer player = PartyLevel.attackerPlayer(source);
         if (player != null && eligible(player, enemy)) {
            UUID affiliation = PartyLevelRules.affiliation(
               player.getUUID(), FightGroups.affiliation(enemy, player), PartyLevel.partyPresent(player, enemy), ledger.wasMentor(player.getUUID())
            );
            FightLedger.Contribution var10000 = ledger.contribution(player.getUUID(), affiliation);
            var10000.dealt = var10000.dealt + removed / Math.max(1.0F, enemy.getMaxHealth());
         }
      }
   }

   static void onDamagePost(Post event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide()) {
         Entity attacker = event.getSource().getEntity();
         long now = victim.level().getGameTime();
         if (victim instanceof ServerPlayer hurt) {
            activity(hurt).lastCombatTick = now;
            CloverStats.recordCombat(hurt);
            if (attacker instanceof LivingEntity enemy && encounter(enemy) && event.getHealthDamage() > 0.0F && eligible(hurt, enemy)) {
               FightLedger ledger = (FightLedger)enemy.getData(CloverAttachments.FIGHT_LEDGER);
               UUID affiliation = PartyLevelRules.affiliation(
                  hurt.getUUID(), FightGroups.affiliation(enemy, hurt), PartyLevel.partyPresent(hurt, enemy), ledger.wasMentor(hurt.getUUID())
               );
               FightLedger.Contribution entry = ledger.contribution(hurt.getUUID(), affiliation);
               entry.takenHp = entry.takenHp + event.getHealthDamage();
               entry.defended = entry.defended + event.getHealthDamage() / Math.max(1.0F, hurt.getMaxHealth());
               if (FightGroups.affiliation(enemy, hurt).isPresent()) {
                  WOUNDS.put(hurt, new XpAwards.Wound(enemy, (double)event.getHealthDamage(), now + 160L));
               }
            }
         }

         if (attacker instanceof ServerPlayer player) {
            activity(player).lastCombatTick = now;
            CloverStats.recordCombat(player);
         }

         FightLedger ledger = (FightLedger)victim.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
         if (ledger != null && ledger.hitPending) {
            ledger.hitPending = false;
            if (ledger.killingHitCounted) {
               ledger.killingHitCounted = false;
            } else {
               dealt(ledger, victim, attacker, Math.min(event.getHealthDamage(), ledger.healthBeforeHit));
            }
         }
      }
   }

   public static boolean earnedEncounter(ServerPlayer player, LivingEntity enemy) {
      FightLedger ledger = (FightLedger)enemy.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
      boolean publicFight = FightGroups.isPublic(enemy);
      boolean soloOwner = !publicFight && FightGroups.roster(enemy).size() == 1 && FightGroups.ownedBy(enemy, player) && FightGroups.canInteract(player, enemy);
      return FightLedger.storyCredit(
         publicFight, soloOwner, ledger != null && ledger.groupEncounter, ledger != null && ledger.qualifies(player.getUUID()) && eligible(player, enemy)
      );
   }

   static void onDeath(LivingDeathEvent event) {
      LivingEntity enemy = event.getEntity();
      if (enemy.level() instanceof ServerLevel level) {
         FightLedger ledger = (FightLedger)enemy.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
         if (ledger != null) {
            if (ledger.hitPending && !ledger.killingHitCounted) {
               dealt(ledger, enemy, event.getSource().getEntity(), ledger.healthBeforeHit);
               ledger.killingHitCounted = true;
            }

            if (isEnemy(enemy) && !diedWithoutXp(event.getSource()) && !spawnedWithoutXp(enemy)) {
               payDefeat(level, enemy, ledger);
            }
         }
      }
   }

   public static void routed(ServerLevel level, LivingEntity enemy) {
      FightLedger ledger = (FightLedger)enemy.getExistingDataOrNull(CloverAttachments.FIGHT_LEDGER);
      if (ledger != null && isEnemy(enemy) && !spawnedWithoutXp(enemy)) {
         payDefeat(level, enemy, ledger);
      }

      setEnemy(enemy, 0, "");
   }

   private static void payDefeat(ServerLevel level, LivingEntity enemy, FightLedger ledger) {
      if (!ledger.paid) {
         ledger.paid = true;
         Map<UUID, ServerPlayer> present = new HashMap<>();

         for (UUID id : ledger.contributors()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && eligible(player, enemy)) {
               present.put(id, player);
            }
         }

         StatsTable table = CloverStats.table();
         EnemyProfile profile = (EnemyProfile)enemy.getData(CloverAttachments.ENEMY_PROFILE);
         ledger.shares(present.keySet(), table.xp().antiFarm().minDamageShare(), table.xp().party().share())
            .forEach((idx, share) -> awardKill(table, present.get(idx), enemy, profile, ledger, level.getGameTime(), share));
      }
   }

   static long awardKill(StatsTable table, ServerPlayer earner, LivingEntity enemy, EnemyProfile profile, FightLedger ledger, long now, double share) {
      PlayerActivity a = activity(earner);
      a.killsInPlace++;
      int areaKills = areaKills(table, a, now, enemy.chunkPosition().x(), enemy.chunkPosition().z());
      int level = CloverStats.stats(earner).level();
      boolean mentor = ledger.wasMentor(earner.getUUID());
      int rewardLevel = mentor ? profile.level() : level;
      long base = LevelRules.killXp(table, rewardLevel, profile.level(), profile.kind());
      double mult = LevelRules.areaMult(table, areaKills) * LevelRules.activityMult(table, idleSeconds(a, now), a.killsInPlace, true);
      StatsTable.Area area = table.xp().antiFarm().area();
      long fightXp = rated(base * mult * share);
      if (mentor && fightXp > 0L && (areaKills > area.fullKills() || !claimMentorReward(earner, area))) {
         fightXp = 0L;
      }

      long bonus = 0L;
      if (fightXp > 0L && !mentor) {
         double sinceLast = a.lastSurpassTick == -4611686018427387904L ? Double.MAX_VALUE : (now - a.lastSurpassTick) / 20.0;
         bonus = LevelRules.surpassBonus(
            table, level, profile.level(), earner.getMaxHealth(), earner.getHealth(), ledger.takenBy(earner.getUUID()), fightXp, sinceLast
         );
         if (bonus > 0L) {
            a.lastSurpassTick = now;
         }
      }

      CloverStats.earnXp(earner, fightXp + bonus);
      return fightXp + bonus;
   }

   private static boolean claimMentorReward(ServerPlayer player, StatsTable.Area area) {
      MentorRewards previous = (MentorRewards)player.getData(CloverAttachments.MENTOR_REWARDS);
      long clock = player.level().getServer().overworld().getGameTime();
      MentorRewards next = previous.claim(clock, Math.round(area.windowSeconds() * 20.0), area.fullKills());
      if (next == previous) {
         return false;
      } else {
         player.setData(CloverAttachments.MENTOR_REWARDS, next);
         return true;
      }
   }

   static long rated(double xp) {
      return Math.round(xp * CloverServerConfig.xpRate());
   }

   static int areaKills(StatsTable table, PlayerActivity a, long now, int chunkX, int chunkZ) {
      StatsTable.Area area = table.xp().antiFarm().area();
      long window = Math.round(area.windowSeconds() * 20.0);

      while (!a.recentKills.isEmpty() && (now - ((long[])a.recentKills.peekFirst())[0] > window || a.recentKills.size() >= 256)) {
         a.recentKills.pollFirst();
      }

      a.recentKills.addLast(new long[]{now, chunkX, chunkZ});
      int radius = area.chunks() / 2;
      int count = 0;

      for (long[] kill : a.recentKills) {
         if (Math.abs(kill[1] - chunkX) <= radius && Math.abs(kill[2] - chunkZ) <= radius) {
            count++;
         }
      }

      return count;
   }

   private static boolean diedWithoutXp(DamageSource source) {
      if (noXpDeaths == null) {
         Set<ResourceKey<DamageType>> keys = new HashSet<>();

         for (String path : noXpDeathTypes(CloverStats.table())) {
            keys.add(ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.withDefaultNamespace(path)));
         }

         noXpDeaths = keys;
      }

      for (ResourceKey<DamageType> key : noXpDeaths) {
         if (source.is(key)) {
            return true;
         }
      }

      return false;
   }

   private static boolean spawnedWithoutXp(LivingEntity enemy) {
      if (noXpSpawns == null) {
         noXpSpawns = noXpSpawnReasons(CloverStats.table());
      }

      return enemy instanceof Mob mob && mob.getSpawnType() != null && noXpSpawns.contains(mob.getSpawnType());
   }

   private record Wound(LivingEntity enemy, double remaining, long until) {
   }
}
