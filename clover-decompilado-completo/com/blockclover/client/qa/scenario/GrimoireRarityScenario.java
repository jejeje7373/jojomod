package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;

public final class GrimoireRarityScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private static final int DRAWS = 200000;
   private static final Map<String, Double> TIERS = Map.of("common", 0.8, "uncommon", 0.1, "rare", 0.05, "epic", 0.03, "legendary", 0.015, "mythical", 0.005);
   private static final List<String> EXAMPLES = List.of("sekke", "heath", "luck", "mars", "yuno", "asta");
   private final Map<String, Double> odds = new HashMap<>();
   private Difficulty difficulty;
   private CloverPlayerGrimoire original;

   @Override
   public String description() {
      return "200000 tower rolls on the integrated server and six grimoire reveals with live odds";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.waitFor("alive", GAME, 0.2F, 30.0F, mc -> mc.player != null && mc.player.isAlive());
      script.action("sample_tower", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         MinecraftServer server = p.level().getServer();
         this.difficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.PEACEFUL, true);
         this.sample(p, s);
         return null;
      }));
      HageQa.putAwayReveal(script, "prior");
      script.waitFor("clear_stage", GAME, 0.0F, 30.0F, mc -> !QuestHud.talking() && !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());

      for (int i = 0; i < EXAMPLES.size(); i++) {
         this.reveal(script, GrimoirePoolRules.RARITIES.get(i), EXAMPLES.get(i));
      }

      GrimoireBagScenario.captureTierCards(script);
      script.action(
         "restore",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               p.level().getServer().setDifficulty(this.difficulty, true);
               this.difficulty = null;
               HageQa.result(
                  s,
                  "reveals_preserve_player_books",
                  this.original.equals(CloverPlayerGrimoire.of(p)),
                  "before=" + this.original.books() + " after=" + CloverPlayerGrimoire.of(p).books()
               );
               return null;
            }
         )
      );
      script.done(GAME, 0.5F);
   }

   private void sample(ServerPlayer p, ClientAudit.Script s) {
      this.original = CloverPlayerGrimoire.of(p);
      CloverPlayerGrimoire before = this.original.books().isEmpty() ? new CloverPlayerGrimoire(List.of("noelle")) : this.original;
      Map<String, Integer> counts = new HashMap<>();

      try {
         if (before != this.original) {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, before);
         }

         for (int i = 0; i < 200000; i++) {
            counts.merge(CloverCeremony.roll(p).id(), 1, Integer::sum);
         }

         HageQa.result(
            s,
            "rolls_preserve_player_books",
            before.equals(CloverPlayerGrimoire.of(p)),
            "before=" + before.books() + " after=" + CloverPlayerGrimoire.of(p).books()
         );
      } finally {
         if (before != this.original) {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.original);
         }
      }

      int[] weights = CloverCeremony.rarityWeights();

      for (String rarity : GrimoirePoolRules.RARITIES) {
         List<GrimoirePoolRules.Entry> members = GrimoirePoolRules.pool().stream().filter(b -> b.rarity().equals(rarity)).toList();
         int total = members.stream().mapToInt(b -> counts.getOrDefault(b.id(), 0)).sum();
         double target = TIERS.get(rarity);
         double chance = GrimoirePoolRules.tierChance(rarity, weights);
         double sigma = Math.sqrt(200000.0 * target * (1.0 - target));
         HageQa.result(
            s,
            "tier_" + rarity,
            Math.abs(chance - target) < 1.0E-12 && Math.abs(total - 200000.0 * target) <= 6.0 * sigma,
            String.format(Locale.ROOT, "%d/%d observed=%.4f%% configured=%.2f%%", total, 200000, total * 100.0 / 200000.0, chance * 100.0)
         );
         double fraction = 1.0 / members.size();
         double spread = Math.sqrt(total * fraction * (1.0 - fraction));

         for (GrimoirePoolRules.Entry book : members) {
            int seen = counts.getOrDefault(book.id(), 0);
            double reported = GrimoirePoolRules.tierChanceForBook(book.id(), weights);
            HageQa.result(
               s,
               "roll_" + book.id(),
               seen > 0 && Math.abs(seen - total * fraction) <= 6.0 * spread && Math.abs(reported - target) < 1.0E-12,
               rarity + " " + seen + " of " + total + " tier draws, tier shown=" + GrimoireRevealPaint.chanceText(reported)
            );
            if (seen > 0) {
               this.odds.put(book.id(), target);
            }
         }
      }
   }

   private void reveal(ClientAudit.Script script, String rarity, String id) {
      String tag = rarity + "_" + id;
      script.action(tag + "_send", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         if (!this.odds.containsKey(id)) {
            throw new IllegalStateException("No sampled result for " + id);
         } else {
            GrimoireRevealScenario.sendReveal(p, id);
            return null;
         }
      }));
      script.waitFor(tag + "_ready", ANY, 0.0F, 20.0F, mc -> GrimoireRevealScreen.showing() && GrimoireRevealScreen.allShown());
      script.check(
         tag + "_book_and_chance",
         REVEAL,
         0.2F,
         mc -> {
            GrimoireRevealPaint.Book shown = GrimoireRevealScreen.shown();
            GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(id);
            return shown.id().equals(id)
               && entry != null
               && entry.rarity().equals(rarity)
               && shown.leaves() == entry.leaf()
               && Math.abs(shown.chance() - this.odds.get(id)) < 1.0E-12;
         }
      );
      script.check(tag + "_ribbon_colour", REVEAL, 0.2F, mc -> {
         GrimoireRevealPaint.Book shown = GrimoireRevealScreen.shown();
         int[] grid = GrimoireRevealScreen.grid();
         GrimoireRevealPaint.Layout layout = GrimoireRevealPaint.layout(grid[0], grid[1], shown);
         int rule = GrimoireRevealScreen.uiTexel(layout.cx(), layout.ribbon() + 1);
         return shown.rarity().equals(rarity) && rule == (0xFF000000 | GrimoireBagData.tones(rarity).l());
      });
      script.capture(tag, REVEAL, 0.5F);
      script.action(tag + "_continue", REVEAL, 0.8F, (mc, s) -> ClientAudit.Script.press(mc, 257));
      script.waitFor(tag + "_closed", ANY, 0.0F, 5.0F, mc -> !GrimoireRevealScreen.due() && mc.gui.screen() == null);
   }

   @Override
   public void cleanup(Minecraft mc) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (this.difficulty != null && server != null) {
         server.execute(() -> server.setDifficulty(this.difficulty, true));
      }
   }
}
