package com.blockclover.client;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.party.PartyInviteCard;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.relic.RelicSwitch;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class BattleKeyClash {
   private static final double NOTICE_SECONDS = 8.5;
   private static final int WORLD_SETTLE_TICKS = 10;
   private static boolean checked;
   private static List<String> freedThisLaunch = List.of();
   @Nullable
   private static String pendingNotice;
   @Nullable
   private static String lastNotice;
   private static boolean noticePosted;

   private BattleKeyClash() {
   }

   public static List<KeyMapping> protectedActions() {
      List<KeyMapping> keys = new ArrayList<>(
         List.of(
            BattleMode.KEY,
            PartyInviteCard.ACCEPT,
            FieldDispatchHud.JOIN,
            ClientFarming.BASKET,
            QuestHud.JOURNAL,
            ClientModes.SPIRIT_DIVE,
            ClientFarming.QUICK,
            ClientMarsDefense.DODGE
         )
      );
      if (RelicSwitch.onHere()) {
         keys.add(RelicKeys.TOME);
         keys.add(RelicKeys.SCROLL);
      }

      return keys;
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(event -> onClientTick());
   }

   private static void onClientTick() {
      Minecraft mc = Minecraft.getInstance();
      if (!checked) {
         if (mc.gui.overlay() != null || !mc.isGameLoadFinished() || !CloverClientConfig.SPEC.isLoaded()) {
            return;
         }

         checked = true;
         freeClashes(mc, protectedActions());
      }

      if (pendingNotice != null
         && mc.player != null
         && mc.player.tickCount >= 10
         && mc.level != null
         && mc.gui.screen() == null
         && !CloverHudLayers.covered()
         && !mc.gui.hud.isHidden()) {
         String title = Component.translatable("blockclover.controls.battle_freed.title").getString();
         QuestHud.postQuietNotice("controls", title, pendingNotice, 8.5);
         pendingNotice = null;
         noticePosted = true;
      }
   }

   private static void freeClashes(Minecraft mc, List<KeyMapping> actions) {
      List<BattleKeyClashRules.ProtectedAction> activeActions = new ArrayList<>(actions.size());

      for (KeyMapping action : actions) {
         if (action != null && !action.isUnbound()) {
            activeActions.add(
               new BattleKeyClashRules.ProtectedAction(
                  action.getName(), actionLabel(action), action.getTranslatedKeyMessage().getString(), action.getKey(), action.getKeyModifier()
               )
            );
         }
      }

      if (!activeActions.isEmpty()) {
         Set<KeyMapping> vanilla = vanillaMappings(mc.options);
         List<BattleKeyClashRules.Binding> candidates = new ArrayList<>(mc.options.keyMappings.length);
         Map<String, List<KeyMapping>> byName = new LinkedHashMap<>();

         for (KeyMapping mapping : mc.options.keyMappings) {
            if (mapping != null) {
               candidates.add(snapshot(mapping, vanilla.contains(mapping)));
               byName.computeIfAbsent(mapping.getName(), k -> new ArrayList<>(1)).add(mapping);
            }
         }

         Set<String> alreadyFreed = CloverClientConfig.freedClashingKeys();
         List<BattleKeyClashRules.Freed> clashes = BattleKeyClashRules.findClashes(
            activeActions, candidates, alreadyFreed, InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY
         );
         if (!clashes.isEmpty()) {
            List<String> freedNames = new ArrayList<>(clashes.size());
            List<BattleKeyClashRules.Freed> actuallyFreed = new ArrayList<>(clashes.size());
            List<String> logEntries = new ArrayList<>(clashes.size());

            for (BattleKeyClashRules.Freed clash : clashes) {
               List<KeyMapping> matches = byName.get(clash.name());
               if (matches != null) {
                  boolean unboundAny = false;

                  for (KeyMapping mappingx : matches) {
                     if (!isOwnMod(mappingx) && !vanilla.contains(mappingx)) {
                        mappingx.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
                        mappingx.setDown(false);
                        unboundAny = true;
                     }
                  }

                  if (unboundAny) {
                     freedNames.add(clash.name());
                     actuallyFreed.add(clash);
                     logEntries.add(
                        clash.name()
                           + " ["
                           + clash.protectedKeyLabel()
                           + "] ("
                           + clash.label()
                           + (clash.category().isEmpty() ? "" : " / " + clash.category())
                           + ")"
                     );
                  }
               }
            }

            if (!freedNames.isEmpty()) {
               KeyMapping.resetMapping();
               mc.options.save();
               CloverClientConfig.rememberFreedClashingKeys(freedNames);
               String notice = BattleKeyClashRules.formatNotice(actuallyFreed, (key, args) -> Component.translatable(key, args).getString());
               BlockClover.LOGGER.info("Freed Clover Kingdom: Rebirth protected key(s) by unbinding {}: {}", String.join(", ", logEntries), notice);
               freedThisLaunch = List.copyOf(freedNames);
               pendingNotice = notice;
               lastNotice = notice;
            }
         }
      }
   }

   public static Set<KeyMapping> vanillaMappings(Options options) {
      Set<KeyMapping> vanilla = Collections.newSetFromMap(new IdentityHashMap<>());

      for (Field field : Options.class.getFields()) {
         if (field.getDeclaringClass() == Options.class && !Modifier.isStatic(field.getModifiers()) && !field.getName().equals("keyMappings")) {
            try {
               Object value = field.get(options);
               if (value instanceof KeyMapping mapping) {
                  vanilla.add(mapping);
               } else if (value instanceof KeyMapping[] array) {
                  Collections.addAll(vanilla, array);
               }
            } catch (IllegalAccessException var9) {
               BlockClover.LOGGER.warn("Could not read vanilla key field {}", field.getName(), var9);
            }
         }
      }

      return vanilla;
   }

   private static BattleKeyClashRules.Binding snapshot(KeyMapping mapping, boolean vanilla) {
      boolean ownMod = isOwnMod(mapping);
      IKeyConflictContext otherCtx = mapping.getKeyConflictContext();
      boolean activeInGame = KeyConflictContext.IN_GAME.conflicts(otherCtx) || otherCtx.conflicts(KeyConflictContext.IN_GAME);
      String label = Component.translatable(mapping.getName()).getString();
      String category = categoryLabel(mapping);
      return new BattleKeyClashRules.Binding(mapping.getName(), label, category, mapping.getKey(), mapping.getKeyModifier(), activeInGame, ownMod, vanilla);
   }

   private static String actionLabel(KeyMapping action) {
      if (action == BattleMode.KEY) {
         return Component.translatable("blockclover.controls.battle_freed.action.battle_mode").getString();
      } else if (action == PartyInviteCard.ACCEPT) {
         return Component.translatable("blockclover.controls.battle_freed.action.party_accept").getString();
      } else if (action == FieldDispatchHud.JOIN) {
         return Component.translatable("blockclover.controls.battle_freed.action.world_event").getString();
      } else if (action == ClientFarming.BASKET) {
         return Component.translatable("blockclover.controls.battle_freed.action.farm_basket").getString();
      } else if (action == QuestHud.JOURNAL) {
         return Component.translatable("blockclover.controls.battle_freed.action.quest_journal").getString();
      } else if (action == ClientModes.SPIRIT_DIVE) {
         return Component.translatable("blockclover.controls.battle_freed.action.grimoire_mode").getString();
      } else if (action == ClientFarming.QUICK) {
         return Component.translatable("blockclover.controls.battle_freed.action.quick_eat").getString();
      } else if (action == ClientMarsDefense.DODGE) {
         return Component.translatable("blockclover.controls.battle_freed.action.dodge").getString();
      } else if (action == RelicKeys.TOME) {
         return Component.translatable("blockclover.controls.battle_freed.action.use_tome").getString();
      } else {
         return action == RelicKeys.SCROLL
            ? Component.translatable("blockclover.controls.battle_freed.action.use_scroll").getString()
            : Component.translatable(action.getName()).getString();
      }
   }

   private static boolean isOwnMod(KeyMapping mapping) {
      if (BlockCloverClient.KEYS.equals(mapping.getCategory())) {
         return true;
      } else {
         String name = mapping.getName();
         return name.startsWith("key.blockclover.") || name.startsWith("worldevent.blockclover.");
      }
   }

   private static String categoryLabel(KeyMapping mapping) {
      Category category = mapping.getCategory();
      String langKey = category.id().toLanguageKey("key.category");
      if (!Language.getInstance().has(langKey)) {
         return "";
      } else {
         String resolved = category.label().getString();
         return resolved.equals(langKey) ? "" : resolved;
      }
   }

   public static boolean checked() {
      return checked;
   }

   public static List<String> freedThisLaunch() {
      return freedThisLaunch;
   }

   @Nullable
   public static String lastNotice() {
      return lastNotice;
   }

   public static boolean noticePosted() {
      return noticePosted;
   }
}
