package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminAnalytics;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.RaceLooks;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;

public final class CloverStats {
   public static final Identifier HEALTH_MODIFIER = BlockClover.id("stats_health");
   public static final Identifier MELEE_MODIFIER = BlockClover.id("stats_melee");

   private CloverStats() {
   }

   public static StatsTable table() {
      return StatsTable.get();
   }

   public static PlayerStats stats(Player player) {
      return (PlayerStats)player.getData(CloverAttachments.PLAYER_STATS);
   }

   public static StatRules.Derived derived(Player player) {
      return RoadTrinkets.derive(player, StatRules.derive(table(), stats(player)));
   }

   public static boolean antiMagic(Player player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(player);
      return book != null && StatRules.antiMagic(book.id());
   }

   public static void grimoireChanged(ServerPlayer player) {
      QuestService.grimoireChanged(player);
      BlockClover.LOGGER.info("Stats: {} uses the {} stat set", player.getPlainTextName(), antiMagic(player) ? "anti magic" : "magic");
   }

   public static long worldClock(ServerPlayer player) {
      return player.level().getServer().overworld().getGameTime();
   }

   public static boolean canAllocate(ServerPlayer player) {
      return player.isAlive() && !player.isSpectator() && !player.isRemoved();
   }

   public static void recordCombat(ServerPlayer player) {
      long now = worldClock(player);
      long end = now + (long)Math.ceil(table().regen().restCombatSeconds() * 20.0);
      long previous = (Long)player.getData(CloverAttachments.STAT_COMBAT_UNTIL);
      if (end > previous) {
         player.setData(CloverAttachments.STAT_COMBAT_UNTIL, end);
         if (previous <= now) {
            syncResetWindow(player);
         } else {
            XpAwards.activity(player).resetWindowDirty = true;
         }
      }
   }

   public static void recordSpell(LivingEntity owner) {
      recordSpell(owner, false);
   }

   public static void recordFlight(LivingEntity owner) {
      recordSpell(owner, true);
   }

   private static void recordSpell(LivingEntity owner, boolean flight) {
      if (owner instanceof ServerPlayer player) {
         if (player.isRemoved()) {
            player = player.level().getServer().getPlayerList().getPlayer(player.getUUID());
         }

         if (player != null) {
            if (flight) {
               XpAwards.activity(player).lastSpellTick = player.level().getGameTime();
            }

            recordCombat(player);
         }
      }
   }

   public static boolean recentCombat(ServerPlayer player) {
      return worldClock(player) < (Long)player.getData(CloverAttachments.STAT_COMBAT_UNTIL);
   }

   public static boolean fightingNow(ServerPlayer player) {
      if (player.hurtTime > 0
         || XpAwards.activity(player).resolvingHitOrSpell(player.level().getGameTime())
         || CloverComboService.committed(player)
         || CloverUnrealSword.controlsTravel(player)
         || CloverLuckCombat.controlsTravel(player)
         || CloverCastService.casting(player) != null) {
         return true;
      } else if (!CloverSkills.castOrChannelInProgress(player)) {
         return false;
      } else {
         CloverMarsCombat.TitanCommand titan = CloverMarsCombat.titanCommand(player);
         return titan == null || !titan.ready();
      }
   }

   private static boolean allocationCombat(ServerPlayer player) {
      return recentCombat(player)
         || FightGroups.inPrivateArena(player)
         || CloverModeService.active(player.getUUID())
         || CloverSkills.castOrChannelInProgress(player);
   }

   public static boolean canRerollStats(ServerPlayer player) {
      return canAllocate(player) && !allocationCombat(player) && resetWaitTicks(player) == 0L;
   }

   public static void set(ServerPlayer player, PlayerStats next) {
      PlayerStats previous = stats(player);
      String race = previous.race();
      player.setData(CloverAttachments.PLAYER_STATS, next);
      if (previous.level() != next.level()) {
         AdminAnalytics.levelChanged(player);
      }

      apply(player);
      if (!Objects.equals(race, next.race())) {
         CloverAppearances.raceChanged(player);
      }

      StatusLabels.refresh(player);
   }

   public static void apply(ServerPlayer player) {
      StatRules.Derived derived = derived(player);
      AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
      if (maxHealth != null) {
         maxHealth.addOrReplacePermanentModifier(new AttributeModifier(HEALTH_MODIFIER, derived.health() - maxHealth.getBaseValue(), Operation.ADD_VALUE));
      }

      if (player.isAlive() && player.getHealth() > player.getMaxHealth()) {
         player.setHealth(player.getMaxHealth());
      }

      AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
      if (attack != null) {
         attack.addOrReplacePermanentModifier(new AttributeModifier(MELEE_MODIFIER, derived.meleeDamage() - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
      }

      RoadTrinkets.speed(player);
      CloverMana.fit(player, derived.mana());
      PartyLevel.statsChanged(player);
      RaceLooks.applyScale(player);
   }

   public static boolean rollDone(Player player) {
      return stats(player).rolled();
   }

   public static void rollIfNeeded(ServerPlayer player) {
      if (!rollDone(player)) {
         enter(player, StatRules.roll(table(), player.getRandom().nextDouble(), player.getRandom().nextDouble()));
      }
   }

   static void enter(ServerPlayer player, StatRules.Roll roll) {
      set(player, stats(player).withRoll(roll.race(), roll.cls()));
      player.setHealth(player.getMaxHealth());
      CloverMana.fill(player);
      BlockClover.LOGGER
         .info(
            "Stats: {} rolled {} {} (1 in {})",
            new Object[]{player.getPlainTextName(), roll.race(), roll.cls(), Math.round(1.0 / StatRules.rollOdds(table(), roll.race(), roll.cls()))}
         );
   }

   public static StatRules.Roll reroll(ServerPlayer player) {
      StatRules.Roll roll = StatRules.roll(table(), player.getRandom().nextDouble(), player.getRandom().nextDouble());
      set(player, stats(player).withRoll(roll.race(), roll.cls()).withTrained(StatPoints.ZERO));
      return roll;
   }

   public static StatRules.Roll rerollStatus(ServerPlayer player) {
      String race = stats(player).race();
      StatRules.Roll roll = new StatRules.Roll(race, StatRules.rollClass(table(), race, player.getRandom().nextDouble()));
      set(player, stats(player).withRoll(roll.race(), roll.cls()).withTrained(StatPoints.ZERO));
      return roll;
   }

   public static void setRace(ServerPlayer player, String race, String cls) {
      set(player, TrainingRules.fit(table(), stats(player).withRoll(race, cls)));
   }

   public static void setLevel(ServerPlayer player, int level) {
      int clamped = StatRules.clampLevel(table(), level);
      set(player, TrainingRules.fit(table(), stats(player).withProgress(clamped, 0L)));
      CloverPages.refresh(player);
   }

   public static int earnXp(ServerPlayer player, long amount) {
      PlayerStats stats = stats(player);
      return addXp(player, paced(player, stats.level(), stats.xp(), amount));
   }

   public static long paced(ServerPlayer player, int level, long xp, long amount) {
      PlayerStats stats = stats(player);
      StoryPace.Pace pace = StoryPace.game();
      Map<String, Boolean> flags = QuestService.flags(player);
      StoryPace.Position at = StoryPace.paceAt(pace.steps(), pace.start(), st -> st.flag() != null && flags.getOrDefault(st.flag(), false));
      return StoryPace.pace(
         pace.settings(),
         table(),
         level,
         xp,
         amount,
         at,
         StoryPace.hold(table(), pace.holds(), level, stats.gatesCleared()),
         (lv, x, a) -> LevelHolds.addXp(table(), lv, x, a, stats.gatesCleared())
      );
   }

   public static int addXp(ServerPlayer player, long amount) {
      return addXp(player, amount, true);
   }

   public static int addXp(ServerPlayer player, long amount, boolean earned) {
      PlayerStats stats = stats(player);
      LevelRules.XpState next = LevelHolds.addXp(table(), stats.level(), stats.xp(), amount, stats.gatesCleared());
      if (next.level() == stats.level() && next.xp() == stats.xp()) {
         return 0;
      } else {
         PlayerStats updated = stats.withProgress(next.level(), next.xp());
         if (next.level() == stats.level()) {
            player.setData(CloverAttachments.PLAYER_STATS, updated);
            return 0;
         } else {
            set(player, updated);
            CloverPages.refresh(player);
            if (earned) {
               StatTutorial.levelled(player, updated);
            }

            BlockClover.LOGGER.debug("Stats: {} reached level {}", player.getPlainTextName(), next.level());
            return next.level() - stats.level();
         }
      }
   }

   public static void openHolds(ServerPlayer player, Predicate<String> questDone) {
      for (int level : LevelHolds.owed(stats(player).gatesCleared(), questDone)) {
         setGate(player, level, true);
         BlockClover.LOGGER.info("Stats: {} opened the level {} hold", player.getPlainTextName(), level);
      }
   }

   public static void setGate(ServerPlayer player, int gateLevel, boolean cleared) {
      player.setData(CloverAttachments.PLAYER_STATS, stats(player).withGate(gateLevel, cleared));
      addXp(player, 0L);
   }

   public static TrainingRules.Result train(ServerPlayer player, Stat stat, int points) {
      if (!canAllocate(player)) {
         return TrainingRules.Result.UNAVAILABLE;
      } else {
         PlayerStats stats = stats(player);
         TrainingRules.Result result = TrainingRules.check(table(), stats, stat, points);
         if (result == TrainingRules.Result.OK) {
            set(player, TrainingRules.apply(stats, stat, points));
            StatTutorial.spent(player);
         }

         return result;
      }
   }

   public static void resetPoints(ServerPlayer player) {
      StatResetRules.Applied applied = StatResetRules.apply(table(), stats(player));
      if (applied.repaired()) {
         BlockClover.LOGGER
            .warn(
               "Stats: reset repaired {}'s invalid training {} ({} allocated, {} earned at level {})",
               new Object[]{player.getPlainTextName(), stats(player).trained(), applied.spentBefore(), applied.earned(), applied.stats().level()}
            );
      }

      set(player, applied.stats());
      CloverLuckCombat.clearEquipment(player);
      CloverMarsCombat.clearModes(player);
      CloverModeService.forceStop(player);
   }

   public static StatResetRules.Result requestReset(ServerPlayer player) {
      if (!canAllocate(player)) {
         return StatResetRules.Result.UNAVAILABLE;
      } else {
         StatResetRules.Result result = StatResetRules.check(stats(player), allocationCombat(player), resetWaitTicks(player));
         if (result == StatResetRules.Result.OK) {
            resetPoints(player);
            recordReset(player);
            BlockClover.LOGGER.debug("Stats: {} reset their Training Points", player.getPlainTextName());
         }

         return result;
      }
   }

   public static void recordReset(ServerPlayer player) {
      player.setData(CloverAttachments.STAT_RESET_TICK, Math.max(1L, worldClock(player)));
      syncResetWindow(player);
   }

   public static void syncResetWindow(ServerPlayer player) {
      XpAwards.activity(player).resetWindowDirty = false;
      long clock = worldClock(player);
      long local = player.level().getGameTime();
      long combat = Math.max(0L, (Long)player.getData(CloverAttachments.STAT_COMBAT_UNTIL) - clock);
      long wait = resetWaitTicks(player);
      long combatUntil = combat > 0L ? local + combat : 0L;
      long cooldownUntil = wait > 0L ? local + wait : 0L;
      StatResetRules.Window old = (StatResetRules.Window)player.getData(CloverAttachments.STAT_RESET_WINDOW);
      if (combatUntil != old.combatUntil() || cooldownUntil != old.cooldownUntil()) {
         player.setData(CloverAttachments.STAT_RESET_WINDOW, new StatResetRules.Window(combatUntil, cooldownUntil));
      }
   }

   public static int resetWaitSeconds(ServerPlayer player, boolean throttled) {
      long ticks = throttled
         ? resetWaitTicks(player)
         : StatResetRules.waitTicks(worldClock(player), (Long)player.getData(CloverAttachments.STAT_RESET_TICK), resetCooldownTicks());
      return (int)Math.min(2147483647L, Math.ceilDiv(ticks, 20L));
   }

   private static long resetWaitTicks(ServerPlayer player) {
      return StatResetRules.waitTicks(worldClock(player), (Long)player.getData(CloverAttachments.STAT_RESET_TICK), Math.max(20L, resetCooldownTicks()));
   }

   private static long resetCooldownTicks() {
      return CloverServerConfig.resetCooldownSeconds() * 20L;
   }

   public static void setGrimoire(ServerPlayer player, String grimoire) {
      set(player, stats(player).withGrimoire(grimoire));
   }
}
