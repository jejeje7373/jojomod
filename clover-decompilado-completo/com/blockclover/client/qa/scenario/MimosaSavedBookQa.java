package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.PlayerStats;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;

final class MimosaSavedBookQa {
   private MimosaSavedBookQa() {
   }

   static void add(ClientAudit.Script script) {
      script.action(
         "load_december_second_mimosa_book",
         ClientAudit.AnyScreen.class,
         0.0F,
         (mc, audit) -> {
            Path fixture = Path.of("src/test/resources/mimosa/legacy-player.nbt");
            Path dir = Path.of("").toAbsolutePath();

            while (dir != null && !Files.isRegularFile(dir.resolve(fixture))) {
               dir = dir.getParent();
            }

            if (dir == null) {
               throw new IllegalStateException("Missing Minecraft legacy player fixture " + fixture);
            } else {
               CompoundTag saved = NbtIo.readCompressed(dir.resolve(fixture), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("neoforge:attachments");
               NbtOps ops = NbtOps.INSTANCE;
               MovePicks picks = (MovePicks)MovePicks.CODEC.codec().parse(ops, saved.get("blockclover:move_picks")).getOrThrow();
               UnlockMarks marks = (UnlockMarks)UnlockMarks.CODEC.codec().parse(ops, saved.get("blockclover:unlock_marks")).getOrThrow();
               CloverPlayerGrimoire books = (CloverPlayerGrimoire)CloverPlayerGrimoire.CODEC
                  .codec()
                  .parse(ops, saved.get("blockclover:bound_grimoires"))
                  .getOrThrow();
               CeremonyProgress ceremony = (CeremonyProgress)CeremonyProgress.CODEC.codec().parse(ops, saved.get("blockclover:hage_ceremony")).getOrThrow();
               PlayerStats stats = (PlayerStats)PlayerStats.CODEC.codec().parse(ops, saved.get("blockclover:player_stats")).getOrThrow();
               QuestSave story = (QuestSave)QuestSave.CODEC.codec().parse(ops, saved.get("blockclover:quest_save")).getOrThrow();
               HageQa.onServer(
                  mc,
                  p -> {
                     p.setData(CloverAttachments.BOUND_GRIMOIRES, books);
                     p.setData(CloverAttachments.HAGE_CEREMONY, ceremony);
                     p.setData(CloverAttachments.PLAYER_STATS, stats);
                     QuestQa.load(p, story.json().toString());

                     for (int index = 0; index <= 1; index++) {
                        p.setData(CloverAttachments.UNLOCK_MARKS, marks);
                        p.setData(CloverAttachments.MOVE_PICKS, index == 0 ? picks : picks.with("mimosa", index));
                        CloverPages.refresh(p);
                        CloverPages.refresh(p);
                        CloverGrimoires.Book book = CloverPlayerGrimoire.owned(p);
                        int selected = CloverPages.page(p, book);
                        String expected = index == 0 ? "mimosa_flower_of_truth" : "mimosa_healing_flower_touch";
                        HageQa.result(
                           audit,
                           "legacy_book_retains_" + expected,
                           selected == index + 1 && book.moves().get(selected).id().equals(expected) && CloverPages.unlocked(p, "mimosa_healing_flower_touch"),
                           "saved page " + index + " reopened as " + selected + ", written " + ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).known()
                        );
                     }

                     return null;
                  }
               );
            }
         }
      );
      script.waitFor("client_reopens_migrated_touch_selection", ClientAudit.InGame.class, 0.0F, 10.0F, mc -> {
         CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
         return book != null && CloverPages.page(mc.player, book) == 2 && CloverPages.unlocked(mc.player, "mimosa_healing_flower_touch");
      });
   }
}
