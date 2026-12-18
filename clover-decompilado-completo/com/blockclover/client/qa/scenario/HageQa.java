package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.MovePicks;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.StoryClock;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

final class HageQa {
   private HageQa() {
   }

   static <T> T onServer(Minecraft mc, Function<ServerPlayer, T> work) throws Exception {
      IntegratedServer server = mc.getSingleplayerServer();
      return (T)server.submit(() -> work.apply((ServerPlayer)server.getPlayerList().getPlayers().getFirst())).get(20L, TimeUnit.SECONDS);
   }

   static void later(Minecraft mc, int solarTicks) throws Exception {
      onServer(mc, p -> {
         long midnightTicks = (long)Math.floorMod(StoryClock.timeOfDay(p) + 6000, 24000) + solarTicks;
         int day = Math.toIntExact(StoryClock.day(p) + Math.floorDiv(midnightTicks, 24000));
         QuestQa.setStoryTime(p, day, Math.floorMod(midnightTicks - 6000L, 24000));
         return null;
      });
   }

   static void personalHour(Minecraft mc, int hour) throws Exception {
      onServer(mc, p -> {
         QuestQa.setStoryTime(p, StoryClock.day(p), Math.floorMod(hour - 6, 24) * 1000);
         return null;
      });
   }

   static ServerLevel hage(ServerPlayer player) {
      ServerLevel level = player.level().getServer().getLevel(HageWorld.LEVEL);
      if (level == null) {
         throw new IllegalStateException("dimension " + HageWorld.LEVEL.identifier() + " is not loaded");
      } else {
         return level;
      }
   }

   static void teleport(Minecraft mc, double x, double y, double z, float yaw, float pitch, GameType mode) throws Exception {
      onServer(mc, player -> {
         player.setGameMode(mode);
         return player.teleportTo(hage(player), x, y, z, Set.of(), yaw, pitch, true);
      });
   }

   static Predicate<Minecraft> settled(double x, double z, int radius) {
      int[] streak = new int[]{0};
      return mc -> {
         boolean ready = mc.level != null
            && mc.player != null
            && mc.level.dimension() == HageWorld.LEVEL
            && Math.abs(mc.player.getX() - x) < 2.0
            && Math.abs(mc.player.getZ() - z) < 2.0
            && chunksLoaded(mc, (int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4, radius)
            && mc.levelRenderer.hasRenderedAllSections();
         streak[0] = ready ? streak[0] + 1 : 0;
         return streak[0] >= 40;
      };
   }

   private static boolean chunksLoaded(Minecraft mc, int cx, int cz, int radius) {
      return missingChunks(mc, cx, cz, radius) == 0;
   }

   static int missingChunks(Minecraft mc, int cx, int cz, int radius) {
      int missing = 0;

      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz <= radius * radius && !mc.level.getChunkSource().hasChunk(cx + dx, cz + dz)) {
               missing++;
            }
         }
      }

      return missing;
   }

   static void result(ClientAudit.Script script, String name, boolean ok, String detail) {
      script.log("rule " + name + (ok ? " PASS " : " FAIL ") + detail);
      if (!ok) {
         script.fail(name + ": " + detail);
      }
   }

   static void allPages(ClientAudit.Script script) {
      script.waitFor("qa_open_all_pages", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> {
         IntegratedServer server = mc.getSingleplayerServer();
         if (server != null && !server.getPlayerList().getPlayers().isEmpty()) {
            server.execute(() -> CloverPages.qaOpenAll((ServerPlayer)server.getPlayerList().getPlayers().getFirst()));
            return true;
         } else {
            return false;
         }
      });
   }

   static void putAwayReveal(ClientAudit.Script script, String name) {
      script.waitFor(name + "_reveal_put_away", ClientAudit.AnyScreen.class, 0.0F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof GrimoireRevealScreen reveal && GrimoireRevealScreen.allShown()) {
            reveal.onClose();
         }

         return !GrimoireRevealScreen.due() && !(mc.gui.screen() instanceof GrimoireRevealScreen);
      });
   }

   static void pastTower(ServerPlayer p) {
      p.getInventory().clearContent();
      p.removeData(CloverAttachments.BOUND_GRIMOIRES);
      CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
      QuestQa.reset(p);
      QuestQa.complete(p, "prelude/m6");
      CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
   }

   static void pastChurch(ServerPlayer p, int upTo) {
      pastTower(p);

      for (int i = 1; i <= upTo; i++) {
         QuestQa.complete(p, "prelude/m" + i);
      }
   }

   static void drawBook(ClientAudit.Script script, String label, String edition) {
      script.waitFor(label + "_equipped", ClientAudit.InGame.class, 0.0F, 15.0F, mc -> {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
         return book != null && edition.equals(book.id());
      });
      script.action(label + "_draw", ClientAudit.InGame.class, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      script.waitFor(
         label + "_floating", ClientAudit.InGame.class, 0.0F, 10.0F, mc -> BattleMode.bookDrawn(mc.player) && CloverBookFloatRenderer.drawn(mc.player.getId())
      );
   }

   static void firstPersonRefused(ClientAudit.Script script) {
      script.action("ask_for_first_person", ClientAudit.InGame.class, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      script.waitFor("first_person_refused", ClientAudit.InGame.class, 0.0F, 2.0F, mc -> mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
   }

   static void castPage(Minecraft mc, int page) {
      if (!BattleMode.on()) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
      int slot = book == null ? page : GrimoireUnlockRules.slotOfPage(book.id(), page);
      KeyMapping.click(BattleMode.slotKey(slot).getKey());
   }

   static void fifthPageOff(ClientAudit.Script script, String move) {
      script.action(
         "page_5_pick_falls_back",
         ClientAudit.InGame.class,
         0.0F,
         (mc, audit) -> onServer(
            mc,
            p -> {
               CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(p);
               p.setData(CloverAttachments.MOVE_PICKS, ((MovePicks)p.getData(CloverAttachments.MOVE_PICKS)).with(book.id(), 4));
               result(
                  audit,
                  "page_5_off",
                  book.page(move) == null && book.moves().size() == 4 && CloverPages.page(p, book) == 0 && !CloverPages.cast(p, 4),
                  "page " + CloverPages.page(p, book) + " of " + book.moves()
               );
               return null;
            }
         )
      );
      script.action("page_5_key", ClientAudit.InGame.class, 0.0F, (mc, audit) -> castPage(mc, 4));
      script.check(
         "page_5_key_casts_nothing",
         ClientAudit.InGame.class,
         1.0F,
         mc -> {
            MoveBarPaint.Bar bar = BattleMode.bar();
            return ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
               && bar != null
               && bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == 4L;
         }
      );
   }

   static void castPage(Minecraft mc, String move) {
      castPage(mc, page(mc, move));
   }

   static int page(Minecraft mc, String move) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
      CloverGrimoires.Move page = book == null ? null : book.page(move);
      if (page == null) {
         throw new IllegalStateException(move + " is not a page of the equipped grimoire " + (book == null ? null : book.id()));
      } else {
         return book.moves().indexOf(page);
      }
   }
}
