package com.blockclover.client.ui.skilltree;

import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class SkillTreeBackend {
   @Nullable
   private static SkillTreeBackend.Fixture fixture;
   private static int confirmsSent;

   private SkillTreeBackend() {
   }

   public static void setFixture(@Nullable SkillTreeBackend.Fixture next) {
      fixture = next;
   }

   @Nullable
   public static SkillTreeBackend.Fixture fixture() {
      return fixture;
   }

   public static boolean isAvailable(@Nullable LocalPlayer player) {
      if (fixture != null) {
         return true;
      } else if (player != null && ClientSkills.enabled()) {
         String eq = equippedBook(player);
         return !eq.isEmpty() && SkillTreeData.TREE_BOOKS.contains(eq);
      } else {
         return false;
      }
   }

   public static String equippedBook(@Nullable LocalPlayer player) {
      if (fixture != null) {
         return fixture.equippedBook == null ? "" : fixture.equippedBook;
      } else {
         String synced = ClientSkills.equippedBook();
         if (synced != null && !synced.isEmpty()) {
            return synced;
         } else if (player == null) {
            return "";
         } else {
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
            return book == null ? "" : book.id();
         }
      }
   }

   public static List<String> ownedBooks(@Nullable LocalPlayer player) {
      if (fixture != null) {
         List<String> out = new ArrayList<>();

         for (String id : fixture.ownedBooks) {
            if (SkillTreeData.TREE_BOOKS.contains(id) && !out.contains(id)) {
               out.add(id);
            }
         }

         if (!fixture.equippedBook.isEmpty() && SkillTreeData.TREE_BOOKS.contains(fixture.equippedBook) && !out.contains(fixture.equippedBook)) {
            out.addFirst(fixture.equippedBook);
         }

         return List.copyOf(out);
      } else if (player == null) {
         return List.of();
      } else {
         LinkedHashSet<String> out = new LinkedHashSet<>();
         String eq = equippedBook(player);
         if (SkillTreeData.TREE_BOOKS.contains(eq)) {
            out.add(eq);
         }

         for (String idx : CloverPlayerGrimoire.of(player).books()) {
            if (SkillTreeData.TREE_BOOKS.contains(idx)) {
               out.add(idx);
            }
         }

         for (String idxx : CloverRerolls.of(player).stored()) {
            if (idxx != null && SkillTreeData.TREE_BOOKS.contains(idxx)) {
               out.add(idxx);
            }
         }

         return List.copyOf(out);
      }
   }

   public static int unspentPoints(@Nullable LocalPlayer player) {
      if (fixture != null) {
         int total = Math.max(0, Math.min(10, fixture.level)) + Math.max(0, fixture.bankedPoints);
         int spent = fixture.writtenByBook.getOrDefault(fixture.equippedBook, List.of()).size();
         return Math.max(0, total - spent);
      } else {
         return player != null && ClientSkills.enabled() ? ClientSkills.pointsUnspent() : 0;
      }
   }

   public static int totalPoints(@Nullable LocalPlayer player) {
      if (fixture != null) {
         return Math.max(0, Math.min(10, fixture.level)) + Math.max(0, fixture.bankedPoints);
      } else {
         return player != null && ClientSkills.enabled() ? ClientSkills.pointsTotal() : 0;
      }
   }

   public static SkillTreeRules.PlayerView playerView(@Nullable LocalPlayer player, String bookId) {
      if (fixture != null) {
         List<String> written = List.copyOf(fixture.writtenByBook.getOrDefault(bookId, List.of()));
         Set<String> openPages = fixture.openPagesByBook.get(bookId);
         return new SkillTreeRules.PlayerView(
            fixture.level, Set.copyOf(fixture.milestones), written, fixture.combat, bookId.equals(fixture.equippedBook), fixture.bankedPoints, openPages
         );
      } else if (player == null) {
         return new SkillTreeRules.PlayerView(1, Set.of(), List.of(), false, false, 0, Set.of());
      } else {
         String eq = equippedBook(player);
         int level = CloverStats.stats(player).level();
         int banked = ClientSkills.bankedPoints();
         int syncedTotal = ClientSkills.pointsTotal();
         int effectiveLevel = Math.max(level, Math.max(0, syncedTotal - banked));
         List<String> written = List.copyOf(ClientSkills.ofBook(bookId).nodes());
         Set<String> openPages = resolveOpenPages(player, bookId);
         return new SkillTreeRules.PlayerView(effectiveLevel, ClientSkills.milestones(), written, ClientSkills.inCombat(), bookId.equals(eq), banked, openPages);
      }
   }

   private static Set<String> resolveOpenPages(LocalPlayer player, String bookId) {
      Set<String> synced = ClientSkills.openPages(bookId);
      if (!synced.isEmpty()) {
         return synced;
      } else {
         LinkedHashSet<String> fallback = new LinkedHashSet<>();

         for (GrimoireUnlockRules.StepState st : ClientUnlocks.steps(player, bookId)) {
            if (st.open()) {
               fallback.add(st.move());
            }
         }

         return fallback.isEmpty() ? synced : Set.copyOf(fallback);
      }
   }

   public static int revision() {
      return fixture != null ? fixture.revision : ClientSkills.revision();
   }

   public static Set<String> activeNodes(String bookId) {
      return fixture != null ? Set.copyOf(fixture.writtenByBook.getOrDefault(bookId, List.of())) : ClientSkills.ofBook(bookId).nodes();
   }

   public static int confirmsSent() {
      return confirmsSent;
   }

   @Nullable
   public static String sendConfirm(String bookId, List<String> draft, int rev, SkillTreeRules rules, LocalPlayer player) {
      confirmsSent++;
      if (fixture != null) {
         if (fixture.nextRefusal != null) {
            String ref = fixture.nextRefusal;
            fixture.nextRefusal = null;
            if (fixture.staleNodes != null) {
               fixture.writtenByBook.put(bookId, new ArrayList<>(fixture.staleNodes));
               fixture.staleNodes = null;
            }

            fixture.revision++;
            return ref;
         } else {
            SkillTreeRules.PlayerView before = playerView(player, bookId);
            SkillTreeRules.PlayerView after = rules.confirm(before, draft);
            if (after == before) {
               if (!before.equipped()) {
                  return "equip";
               } else {
                  return before.combat() && !rules.diff(before, draft).erase().isEmpty() ? "combat" : "none";
               }
            } else {
               fixture.writtenByBook.put(bookId, new ArrayList<>(after.written()));
               fixture.revision++;
               return null;
            }
         }
      } else {
         ClientSkills.clearRefusal();
         ClientSkills.request(new LinkedHashSet<>(draft), rev);
         return null;
      }
   }

   public static List<String> slotKeys() {
      return fixture != null && fixture.labDefaultKeys ? SkillTreeData.DEFAULT_SLOT_KEYS : BattleMode.slotKeyNames();
   }

   public static String modeKey() {
      if (fixture != null && fixture.labDefaultKeys) {
         return "G";
      } else {
         String key = BattleMode.keyName(ClientModes.SPIRIT_DIVE);
         return "-".equals(key) ? "G" : key;
      }
   }

   public static String dodgeKey() {
      if (fixture != null && fixture.labDefaultKeys) {
         return "ALT";
      } else {
         String key = BattleMode.keyName(ClientMarsDefense.DODGE);
         return "-".equals(key) ? "ALT" : key;
      }
   }

   @Nullable
   public static String dodgeName() {
      return Language.getInstance().has("key.blockclover.mars_dodge")
         ? Component.translatable("key.blockclover.mars_dodge").getString().toUpperCase(Locale.ROOT)
         : null;
   }

   public static String moveName(String id) {
      if (id != null && !id.isEmpty()) {
         String mode = "blockclover.hud.mode." + id;
         if (Language.getInstance().has(mode)) {
            return Component.translatable(mode).getString();
         } else {
            String move = "blockclover.hud.move." + id;
            return Language.getInstance().has(move) ? Component.translatable(move).getString() : id.toUpperCase(Locale.ROOT);
         }
      } else {
         return "";
      }
   }

   public static SkillTreeText.Lang lang() {
      return new SkillTreeText.Lang() {
         @Override
         public String tr(String key, Object... args) {
            return Component.translatable(key, args).getString();
         }

         @Override
         public boolean has(String key) {
            return Language.getInstance().has(key);
         }
      };
   }

   public static String formatRefusal(String code, SkillTreeText text) {
      if (code != null && !code.isEmpty()) {
         if (code.startsWith("blockclover.") && Language.getInstance().has(code)) {
            return Component.translatable(code).getString();
         } else {
            String lower = code.toLowerCase(Locale.ROOT);
            if (lower.contains("stale")) {
               return text.error("stale_revision");
            } else if (lower.contains("combat")) {
               return text.error("in_combat");
            } else if (lower.contains("point")) {
               return text.error("not_enough_points");
            } else if (lower.contains("equip")) {
               return text.error("not_equipped");
            } else {
               return lower.contains("disabled") ? text.error("disabled") : text.error(code);
            }
         }
      } else {
         return text.error("invalid_build");
      }
   }

   public static String inventoryKey() {
      Minecraft mc = Minecraft.getInstance();
      return mc != null && mc.options != null ? mc.options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT) : "E";
   }

   public static final class Fixture {
      public String equippedBook;
      public List<String> ownedBooks;
      public int level;
      public int bankedPoints;
      public Set<String> milestones;
      public boolean combat;
      public boolean labDefaultKeys;
      public int revision = 1;
      public final Map<String, List<String>> writtenByBook = new LinkedHashMap<>();
      public final Map<String, Set<String>> openPagesByBook = new LinkedHashMap<>();
      @Nullable
      public String nextRefusal;
      @Nullable
      public List<String> staleNodes;

      public Fixture(
         String equippedBook,
         List<String> ownedBooks,
         int level,
         Set<String> milestones,
         Map<String, List<String>> written,
         boolean combat,
         boolean labDefaultKeys
      ) {
         this.equippedBook = equippedBook;
         this.ownedBooks = new ArrayList<>(ownedBooks);
         this.level = level;
         this.milestones = new LinkedHashSet<>(milestones);
         this.combat = combat;
         this.labDefaultKeys = labDefaultKeys;
         if (written != null) {
            for (Entry<String, List<String>> e : written.entrySet()) {
               this.writtenByBook.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
         }
      }
   }
}
