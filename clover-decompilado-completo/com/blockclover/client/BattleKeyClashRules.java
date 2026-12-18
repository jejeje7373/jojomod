package com.blockclover.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import net.neoforged.neoforge.client.settings.KeyModifier;

public final class BattleKeyClashRules {
   static final int MAX_LISTED_MIXED = 3;
   static final int MAX_LISTED_SHARED_CATEGORY = 4;
   public static final Set<String> F3_STYLE_MOD_KEYS = Set.of("iris.keybind.reload");

   private BattleKeyClashRules() {
   }

   public static KeyModifier effectiveModifier(KeyModifier modifier, boolean macCommandQuirk) {
      return !macCommandQuirk && modifier == KeyModifier.CONTROL_OR_COMMAND ? KeyModifier.CONTROL : modifier;
   }

   public static boolean shouldFree(
      BattleKeyClashRules.ProtectedAction action, BattleKeyClashRules.Binding candidate, Set<String> alreadyFreed, boolean macCommandQuirk
   ) {
      if (action.key().equals(InputConstants.UNKNOWN) || candidate.key().equals(InputConstants.UNKNOWN)) {
         return false;
      } else if (candidate.ownMod() || candidate.vanilla() || !candidate.conflictsInGame() || F3_STYLE_MOD_KEYS.contains(candidate.name())) {
         return false;
      } else if (candidate.name().equals(action.name()) || alreadyFreed.contains(candidate.name())) {
         return false;
      } else {
         return !candidate.key().equals(action.key())
            ? false
            : effectiveModifier(candidate.modifier(), macCommandQuirk) == effectiveModifier(action.modifier(), macCommandQuirk);
      }
   }

   public static List<BattleKeyClashRules.Freed> findClashes(
      List<BattleKeyClashRules.ProtectedAction> actions, List<BattleKeyClashRules.Binding> allBindings, Set<String> alreadyFreed, boolean macCommandQuirk
   ) {
      if (!actions.isEmpty() && !allBindings.isEmpty()) {
         List<BattleKeyClashRules.Freed> freed = new ArrayList<>();
         Set<String> seen = new HashSet<>();

         for (BattleKeyClashRules.ProtectedAction action : actions) {
            if (!action.key().equals(InputConstants.UNKNOWN)) {
               for (BattleKeyClashRules.Binding candidate : allBindings) {
                  if (shouldFree(action, candidate, alreadyFreed, macCommandQuirk) && seen.add(candidate.name())) {
                     freed.add(
                        new BattleKeyClashRules.Freed(
                           candidate.name(), candidate.label(), candidate.category(), action.name(), action.actionLabel(), action.keyLabel()
                        )
                     );
                  }
               }
            }
         }

         return List.copyOf(freed);
      } else {
         return List.of();
      }
   }

   public static String formatEntry(String label, String category, BiFunction<String, Object[], String> tr) {
      String cleanLabel = clean(label);
      String cleanCategory = category == null ? "" : category.trim();
      return !cleanCategory.isEmpty() && !cleanCategory.equalsIgnoreCase(cleanLabel)
         ? tr.apply("blockclover.controls.battle_freed.entry", new Object[]{cleanLabel, cleanCategory})
         : cleanLabel;
   }

   public static String formatNotice(List<BattleKeyClashRules.Freed> freed, BiFunction<String, Object[], String> tr) {
      if (freed.isEmpty()) {
         return "";
      } else {
         Set<String> actionNames = new LinkedHashSet<>();
         Set<String> keyLabels = new LinkedHashSet<>();

         for (BattleKeyClashRules.Freed item : freed) {
            actionNames.add(item.protectedActionName());
            keyLabels.add(item.protectedKeyLabel());
         }

         if (actionNames.size() == 1) {
            BattleKeyClashRules.Freed first = freed.get(0);
            List<String> entries = new ArrayList<>(freed.size());

            for (BattleKeyClashRules.Freed item : freed) {
               entries.add(formatEntry(item.label(), item.category(), tr));
            }

            return entries.size() == 1
               ? tr.apply("blockclover.controls.battle_freed.single", new Object[]{first.protectedKeyLabel(), first.protectedActionLabel(), entries.get(0)})
               : tr.apply(
                  "blockclover.controls.battle_freed.multiple", new Object[]{first.protectedKeyLabel(), first.protectedActionLabel(), joinList(entries, 3, tr)}
               );
         } else {
            String keysText = joinList(new ArrayList<>(keyLabels), Integer.MAX_VALUE, tr);
            String sharedCategory = sharedCategory(freed);
            if (sharedCategory.isEmpty()) {
               List<String> items = new ArrayList<>(freed.size());
               boolean compact = freed.size() > 3;

               for (BattleKeyClashRules.Freed item : freed) {
                  items.add(compact ? clean(item.label()) : formatEntry(item.label(), item.category(), tr));
               }

               return tr.apply("blockclover.controls.battle_freed.multi_mixed", new Object[]{keysText, joinList(items, 3, tr)});
            } else {
               List<String> labels = new ArrayList<>(freed.size());

               for (BattleKeyClashRules.Freed item : freed) {
                  labels.add(clean(item.label()));
               }

               String actionsText = joinList(labels, 4, tr);
               return tr.apply("blockclover.controls.battle_freed.multi_shared_category", new Object[]{keysText, sharedCategory, actionsText});
            }
         }
      }
   }

   private static String clean(String value) {
      return value == null ? "" : value.replaceAll("\\s*\\([^()]*\\+\\s*\\)\\s*$", "").trim();
   }

   private static String sharedCategory(List<BattleKeyClashRules.Freed> freed) {
      String first = freed.get(0).category() == null ? "" : freed.get(0).category().trim();
      if (first.isEmpty()) {
         return "";
      } else {
         for (int i = 1; i < freed.size(); i++) {
            String other = freed.get(i).category() == null ? "" : freed.get(i).category().trim();
            if (!first.equalsIgnoreCase(other)) {
               return "";
            }
         }

         return first;
      }
   }

   private static String joinList(List<String> items, int maxListed, BiFunction<String, Object[], String> tr) {
      if (items.size() == 1) {
         return items.get(0);
      } else if (items.size() == 2) {
         return tr.apply("blockclover.controls.battle_freed.list_pair", new Object[]{items.get(0), items.get(1)});
      } else if (items.size() <= maxListed) {
         String head = String.join(", ", items.subList(0, items.size() - 1));
         return tr.apply("blockclover.controls.battle_freed.list_series", new Object[]{head, items.get(items.size() - 1)});
      } else {
         int keep = Math.max(2, maxListed - 1);
         String head = String.join(", ", items.subList(0, keep));
         int remaining = items.size() - keep;
         return tr.apply("blockclover.controls.battle_freed.list_more", new Object[]{head, remaining});
      }
   }

   public record Binding(String name, String label, String category, Key key, KeyModifier modifier, boolean conflictsInGame, boolean ownMod, boolean vanilla) {
   }

   public record Freed(String name, String label, String category, String protectedActionName, String protectedActionLabel, String protectedKeyLabel) {
   }

   public record ProtectedAction(String name, String actionLabel, String keyLabel, Key key, KeyModifier modifier) {
   }
}
