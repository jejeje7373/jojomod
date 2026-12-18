package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CombatTable;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.registry.CloverAttachments;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class CloverMana {
   public static final Identifier EXHAUSTION_SLOW = BlockClover.id("mana_exhaustion");
   private static final int SYNC_TICKS = 10;

   private CloverMana() {
   }

   public static PlayerMana of(Player player) {
      return (PlayerMana)player.getData(CloverAttachments.PLAYER_MANA);
   }

   public static double current(Player player) {
      return of(player).current();
   }

   public static double max(Player player) {
      return CloverStats.derived(player).mana();
   }

   public static boolean canCast(Player player) {
      return !of(player).exhausted();
   }

   public static double cost(Player player, String move) {
      CloverMagnaKit.Page page = CloverMagnaKit.page(move);
      CloverLotusKit.Page smoke = CloverLotusKit.page(move);
      CloverMimosaKit.Page plant = CloverMimosaKit.page(move);
      CloverNoelleKit.Page water = CloverNoelleKit.page(move);
      CloverSekkeKit.Page bronze = CloverSekkeKit.page(move);
      CloverMarsKit.Page mineral = CloverMarsKit.page(move);
      CloverHeathKit.Page ice = CloverHeathKit.page(move);
      CloverLuckKit.Page lightning = CloverLuckKit.page(move);
      CloverRevchiKit.MoveSpec chain = CloverRevchiKit.isPage(move) ? CloverRevchiKit.page(move) : null;
      double base = chain != null
         ? chain.mana()
         : (
            lightning != null
               ? lightning.mana()
               : (
                  ice != null
                     ? ice.mana()
                     : (
                        mineral != null
                           ? mineral.mana()
                           : (
                              bronze != null
                                 ? bronze.mana()
                                 : (
                                    water != null
                                       ? water.mana()
                                       : (
                                          plant != null
                                             ? plant.mana()
                                             : (smoke != null ? smoke.mana() : (page == null ? CombatTable.get().mana(move) : page.mana()))
                                       )
                                 )
                           )
                     )
               )
         );
      return !(base <= 0.0) && !player.isCreative() ? CloverCastRules.manaCost(base, CloverStats.derived(player).manaCost()) : 0.0;
   }

   @Nullable
   public static Integer shownCost(Player player, String move) {
      double cost = cost(player, move);
      return cost <= 0.0 ? null : (int)Math.max(1L, Math.round(cost));
   }

   public static double dodgeCost(Player player) {
      double base = CombatTable.get().dodgeMana();
      return !(base <= 0.0) && !player.isCreative() ? CloverCastRules.manaCost(base, CloverStats.derived(player).manaCost()) : 0.0;
   }

   public static boolean canDodge(Player player) {
      double cost = dodgeCost(player);
      PlayerMana mana = of(player);
      return cost <= 0.0 || !mana.exhausted() && (mana.current < 0.0 || mana.current + 1.0E-7 >= cost);
   }

   public static CloverCastRules.Refusal refusal(Player player, String move) {
      PlayerMana mana = of(player);
      return CloverCastRules.checkMana(cost(player, move), mana.exhausted(), mana.current);
   }

   public static double drain(ServerPlayer player, double amount) {
      PlayerMana mana = of(player);
      fillIfUnset(player, mana);
      double taken = Math.min(Math.max(0.0, amount), mana.current);
      mana.current -= taken;
      if (mana.current <= 0.0) {
         mana.current = 0.0;
         exhaust(player, mana);
      }

      sync(player, mana, true);
      return taken;
   }

   public static boolean payChannel(ServerPlayer player, double amount) {
      PlayerMana mana = of(player);
      fillIfUnset(player, mana);
      if (!mana.exhausted && !(mana.current + 1.0E-7 < amount)) {
         mana.current = Math.max(0.0, mana.current - amount);
         if (mana.current == 0.0) {
            exhaust(player, mana);
         }

         sync(player, mana, mana.current == 0.0);
         return true;
      } else {
         return false;
      }
   }

   public static boolean upkeep(ServerPlayer player, double amount) {
      PlayerMana mana = of(player);
      fillIfUnset(player, mana);
      mana.current = Math.max(0.0, mana.current - amount);
      if (mana.current == 0.0) {
         exhaust(player, mana);
      }

      sync(player, mana, mana.current == 0.0);
      return mana.current > 0.0;
   }

   public static void set(ServerPlayer player, double value) {
      PlayerMana mana = of(player);
      mana.current = Math.max(0.0, Math.min(max(player), value));
      if (mana.current <= 0.0) {
         exhaust(player, mana);
      }

      sync(player, mana, true);
   }

   public static void fill(ServerPlayer player) {
      PlayerMana mana = of(player);
      mana.current = max(player);
      sync(player, mana, true);
   }

   public static void fillFresh(ServerPlayer player) {
      PlayerMana mana = of(player);
      mana.current = max(player);
      clearExhaustion(player, mana);
      sync(player, mana, true);
   }

   public static void returnTrialMana(ServerPlayer player, double fraction) {
      PlayerMana mana = of(player);
      fillIfUnset(player, mana);
      if (mana.current < max(player) && fraction > 0.0) {
         restore(player, mana.current + fraction * max(player));
      }
   }

   public static void restore(ServerPlayer player, double value) {
      PlayerMana mana = of(player);
      mana.current = Math.max(0.0, Math.min(max(player), value));
      if (mana.current > 0.0) {
         clearExhaustion(player, mana);
      }

      sync(player, mana, true);
   }

   public static void refundLotus(ServerPlayer player, double paid) {
      if (!(paid <= 0.0)) {
         PlayerMana mana = of(player);
         mana.current = Math.min(max(player), mana.current + paid);
         if (mana.exhausted && mana.current > 0.0) {
            clearExhaustion(player, mana);
         }

         sync(player, mana, true);
      }
   }

   private static void clearExhaustion(ServerPlayer player, PlayerMana mana) {
      mana.exhausted = false;
      mana.exhaustedUntil = 0L;
      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.removeModifier(EXHAUSTION_SLOW);
      }
   }

   static void fit(ServerPlayer player, double max) {
      PlayerMana mana = of(player);
      if (mana.current < 0.0) {
         mana.current = max;
      } else {
         if (!(mana.current > max)) {
            return;
         }

         mana.current = max;
      }

      sync(player, mana, true);
   }

   static void tick(ServerPlayer player, PlayerActivity activity, long now) {
      StatsTable table = CloverStats.table();
      PlayerMana mana = of(player);
      StatRules.Derived derived = CloverStats.derived(player);
      boolean force = false;
      if (mana.current < 0.0) {
         mana.current = derived.mana();
         force = true;
      }

      if (mana.exhaustedUntil != 0L && now >= mana.exhaustedUntil) {
         mana.exhaustedUntil = 0L;
         mana.exhausted = false;
         AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            speed.removeModifier(EXHAUSTION_SLOW);
         }

         force = true;
      }

      CloverLuckStatus luckStatus = CloverLuckStatus.of(player);
      if (mana.current < derived.mana() && !CloverNoelleCombat.holdingNest(player) && !luckStatus.fullCharge()) {
         boolean resting = now - activity.lastMovedTick >= table.regen().restStillSeconds() * 20.0
            && now - activity.lastCombatTick >= RoadTrinkets.restDelay(player, table.regen().restCombatSeconds()) * 20.0
            && !CloverMimosaCombat.sustaining(player)
            && !luckStatus.boots()
            && !luckStatus.gloves();
         double perSecond = resting ? derived.regenResting() : derived.regenActive();
         if (luckStatus.shockedUntil() > now) {
            perSecond *= 1.0 - CloverLuckKit.DATA.shocked().regenPenalty();
         }

         mana.current = Math.min(derived.mana(), mana.current + perSecond / 20.0);
         force |= mana.current >= derived.mana();
      }

      sync(player, mana, force);
   }

   private static void exhaust(ServerPlayer player, PlayerMana mana) {
      StatsTable.Exhaustion exhaustion = CloverStats.table().exhaustion();
      mana.exhaustedUntil = player.level().getGameTime() + Math.round(exhaustion.lockoutSeconds() * 20.0);
      mana.exhausted = true;
      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.addOrUpdateTransientModifier(new AttributeModifier(EXHAUSTION_SLOW, -exhaustion.slow(), Operation.ADD_MULTIPLIED_TOTAL));
      }
   }

   private static void fillIfUnset(ServerPlayer player, PlayerMana mana) {
      if (mana.current < 0.0) {
         mana.current = max(player);
      }
   }

   private static void sync(ServerPlayer player, PlayerMana mana, boolean force) {
      long now = player.level().getGameTime();
      boolean due = Math.abs(mana.current - mana.lastSyncValue) >= 1.0 && now - mana.lastSyncTick >= 10L;
      if (force || due || Double.isNaN(mana.lastSyncValue)) {
         player.syncData(CloverAttachments.PLAYER_MANA.get());
         mana.lastSyncTick = now;
         mana.lastSyncValue = mana.current;
      }
   }
}
