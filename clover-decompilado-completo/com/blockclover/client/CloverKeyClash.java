package com.blockclover.client;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.relic.RelicKeys;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.KeyMapping.Category;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;

public final class CloverKeyClash {
   private static final int BATTLE_BASKET = 1;
   private static final int SCROLL_C = 2;

   private CloverKeyClash() {
   }

   static void register(KeyMapping battle, KeyMapping basket) {
      NeoForge.EVENT_BUS.addListener(e -> {
         int version = CloverClientConfig.keybindMigration();
         if (version < 2) {
            Options options = Minecraft.getInstance().options;
            boolean changed = apply(battle, basket, version >= 1, () -> {});
            KeyMapping scroll = RelicKeys.SCROLL;
            if (migrateScroll(version, scroll.getKey(), scroll.getKeyModifier(), scrollDefaultTaken(options, scroll))) {
               scroll.setToDefault();
               KeyMapping.resetMapping();
               changed = true;
            }

            if (changed) {
               options.save();
            }

            CloverClientConfig.setKeybindMigration(2);
         }
      });
   }

   static boolean migrateScroll(int version, Key key, KeyModifier modifier, boolean taken) {
      return version < 2 && !taken && modifier == KeyModifier.NONE && key.equals(Type.KEYSYM.getOrCreate(72));
   }

   private static boolean scrollDefaultTaken(Options options, KeyMapping scroll) {
      for (KeyMapping other : options.keyMappings) {
         if (other != null
            && other != scroll
            && other != options.keySaveHotbarActivator
            && other.getCategory() != Category.DEBUG
            && !BattleKeyClashRules.F3_STYLE_MOD_KEYS.contains(other.getName())
            && other.getKey().equals(scroll.getDefaultKey())
            && other.getKeyModifier() == KeyModifier.NONE) {
            IKeyConflictContext context = other.getKeyConflictContext();
            if (KeyConflictContext.IN_GAME.conflicts(context) || context.conflicts(KeyConflictContext.IN_GAME)) {
               return true;
            }
         }
      }

      return false;
   }

   public static boolean apply(KeyMapping battle, KeyMapping basket, boolean migrated, Runnable markMigrated) {
      CloverKeyClash.Plan plan = plan(migrated, battle.getKey(), battle.getKeyModifier(), basket.getKey(), basket.getKeyModifier());
      if (plan.resetBattle()) {
         battle.setKeyModifierAndCode(battle.getDefaultKeyModifier(), battle.getDefaultKey());
      }

      if (plan.resetBasket()) {
         basket.setKeyModifierAndCode(basket.getDefaultKeyModifier(), basket.getDefaultKey());
      }

      if (plan.any()) {
         KeyMapping.resetMapping();
      }

      if (!migrated) {
         markMigrated.run();
      }

      return plan.any();
   }

   static CloverKeyClash.Plan plan(boolean migrated, Key battle, KeyModifier battleMod, Key basket, KeyModifier basketMod) {
      if (!migrated && battleMod == KeyModifier.NONE && basketMod == KeyModifier.NONE) {
         Key b = Type.KEYSYM.getOrCreate(66);
         Key z = Type.KEYSYM.getOrCreate(90);
         Key n = Type.KEYSYM.getOrCreate(78);
         if (battle.equals(z) && basket.equals(b)) {
            return new CloverKeyClash.Plan(true, true);
         } else if (!battle.equals(b) || !basket.equals(n) && !basket.equals(b)) {
            return battle.equals(z) && basket.equals(z) ? new CloverKeyClash.Plan(true, false) : new CloverKeyClash.Plan(false, false);
         } else {
            return new CloverKeyClash.Plan(false, true);
         }
      } else {
         return new CloverKeyClash.Plan(false, false);
      }
   }

   record Plan(boolean resetBattle, boolean resetBasket) {
      boolean any() {
         return this.resetBattle || this.resetBasket;
      }
   }
}
