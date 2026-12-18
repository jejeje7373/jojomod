package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GrimoireRevealScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private static final int[] CLOSE = new int[]{257, 32, 256, 335};
   private CeremonyProgress story;
   private CloverPlayerGrimoire books;
   private double before;
   private int limit;
   private boolean vsync;

   @Override
   public String description() {
      return "The grimoire reveal: after the real film it opens, stays and closes only as it should; all pool books";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("stage", GAME, 1.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(false);
            CloverPages.refresh(p);
            this.story = CloverCeremony.progress(p);
            this.books = CloverPlayerGrimoire.of(p);
            return null;
         });
         HageQa.teleport(mc, CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      script.waitFor("tower_loaded", GAME, 0.0F, 60.0F, HageQa.settled(CeremonySite.MARK.x, CeremonySite.MARK.z, 2));
      script.action("take_place", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("yuno")));
         p.teleportTo(HageQa.hage(p), CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, Set.of(), -90.0F, 0.0F, true);
         CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
         return null;
      }));
      script.waitFor("handed_over_in_the_film", GAME, 0.0F, 60.0F, mc -> GrimoireRevealScreen.due() && ClientCeremony.active());
      script.check("waits_for_the_film", GAME, 0.1F, mc -> ClientCeremony.active() && !GrimoireRevealScreen.showing());
      script.waitFor("opens_after_the_film", ANY, 0.0F, 20.0F, mc -> GrimoireRevealScreen.showing() && !ClientCeremony.active());
      script.capture("build_up", REVEAL, 1.2F);
      script.check("still_building", REVEAL, 0.1F, mc -> !GrimoireRevealScreen.allShown() && mc.gui.screen() instanceof GrimoireRevealScreen);
      script.waitFor("all_shown", REVEAL, 0.0F, 12.0F, mc -> GrimoireRevealScreen.allShown());
      script.check(
         "real_book_chance_and_locks",
         REVEAL,
         0.0F,
         mc -> {
            GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
            List<Boolean> locks = book.spells().stream().map(GrimoireRevealPaint.Move::locked).toList();
            return book.id().equals("yuno")
               && Math.abs(book.chance() - 0.015) < 1.0E-6
               && locks.size() == 3
               && !locks.get(0)
               && locks.get(2)
               && book.mode() != null
               && book.mode().locked()
               && !mc.isPaused();
         }
      );
      script.action("click_elsewhere", REVEAL, 0.5F, (mc, s) -> {
         click(mc, 5.0, 5.0);
         click(mc, mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() * 0.4);
         this.before = GrimoireRevealScreen.seconds();
      });
      script.capture("yuno_survival", REVEAL, 0.5F);
      script.waitFor(
         "stays_for_twenty_seconds", REVEAL, 0.0F, 30.0F, mc -> GrimoireRevealScreen.showing() && GrimoireRevealScreen.seconds() > this.before + 20.0
      );
      this.fps(script, "reveal_idle", REVEAL);
      script.action("the_button_closes", REVEAL, 0.0F, (mc, s) -> clickButton(mc, false));
      closed(script, "button");
      this.fps(script, "same_view_closed", GAME);
      script.check("control_is_back", GAME, 0.5F, mc -> mc.gui.screen() == null && !GrimoireRevealScreen.due() && !ClientCeremony.active());
      int n = 0;

      for (GrimoirePoolRules.Entry entry : GrimoirePoolRules.pool()) {
         if (!entry.id().equals("yuno")) {
            int key = CLOSE[n++ % CLOSE.length];
            boolean holds = n == 1;
            script.action(entry.id() + "_sent", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
               sendReveal(p, entry.id());
               return null;
            }));
            script.waitFor(entry.id() + "_opens", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
            script.action(entry.id() + "_skip", REVEAL, 0.5F, (mc, s) -> {
               if (!holds) {
                  click(mc, 5.0, 5.0);
               } else {
                  ClientAudit.Script.keyEvent(mc, 32, true);

                  for (int i = 0; i < 5; i++) {
                     repeat(mc, 32);
                  }
               }
            });
            script.check(entry.id() + "_skipped_and_open", REVEAL, 0.6F, mc -> GrimoireRevealScreen.allShown() && GrimoireRevealScreen.showing());
            if (holds) {
               script.action(entry.id() + "_let_go", REVEAL, 0.0F, (mc, s) -> ClientAudit.Script.keyEvent(mc, 32, false));
            }

            script.capture("book_" + entry.id(), REVEAL, 1.0F);
            script.action(entry.id() + "_close", REVEAL, 0.3F, (mc, s) -> ClientAudit.Script.press(mc, key));
            closed(script, entry.id());
         }
      }

      script.action("two_sent", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         sendReveal(p, "heath");
         return null;
      }));
      script.waitFor("first_opens", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
      script.action("second_sent_over_the_first", REVEAL, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         sendReveal(p, "mars");
         return null;
      }));
      script.action("double_click_on_the_button", REVEAL, 0.6F, (mc, s) -> {
         clickButton(mc, false);
         clickButton(mc, true);
      });
      script.check(
         "first_still_shows",
         REVEAL,
         1.5F,
         mc -> GrimoireRevealScreen.showing() && GrimoireRevealScreen.allShown() && GrimoireRevealScreen.shown().id().equals("heath")
      );
      script.action("first_put_away", REVEAL, 1.6F, (mc, s) -> clickButton(mc, false));
      script.waitFor(
         "second_opens_after_it",
         ANY,
         0.0F,
         5.0F,
         mc -> GrimoireRevealScreen.showing() && GrimoireRevealScreen.shown().id().equals("mars") && !GrimoireRevealScreen.allShown()
      );
      script.action("second_put_away", REVEAL, 0.5F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      closed(script, "second");
      script.action("esc_while_building_sent", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         sendReveal(p, "magna");
         return null;
      }));
      script.waitFor("esc_while_building_opens", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
      script.action("esc_while_building", REVEAL, 0.5F, (mc, s) -> {
         if (GrimoireRevealScreen.allShown()) {
            s.fail("the build-up was already over");
         }

         ClientAudit.Script.press(mc, 256);
      });
      closed(script, "esc_while_building");
      script.action("restore", GAME, 0.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         CloverCeremony.qaRestore(p, this.story);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      script.done(ANY, 2.0F);
   }

   static void sendReveal(ServerPlayer p, String id) {
      double chance = GrimoirePoolRules.tierChanceForBook(id, CloverCeremony.rarityWeights());
      PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, id, chance), new CustomPacketPayload[0]);
   }

   private void fps(ClientAudit.Script script, String name, Class<?> screen) {
      script.action(name + "_uncapped", screen, 0.2F, (mc, s) -> {
         this.limit = (Integer)mc.options.framerateLimit().get();
         this.vsync = (Boolean)mc.options.enableVsync().get();
         mc.options.framerateLimit().set(260);
         mc.options.enableVsync().set(false);
         mc.getFramerateLimitTracker().onInputReceived();
      });
      script.action(name + "_fps", screen, 3.0F, (mc, s) -> {
         s.log(name + ": " + mc.getFps() + " fps at " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
         mc.options.framerateLimit().set(this.limit);
         mc.options.enableVsync().set(this.vsync);
      });
      script.waitFor(name + "_done", screen, 0.0F, 10.0F, mc -> true);
   }

   private static void closed(ClientAudit.Script script, String name) {
      script.waitFor(name + "_closed", ANY, 0.0F, 3.0F, mc -> !GrimoireRevealScreen.due() && mc.gui.screen() == null);
   }

   private static void click(Minecraft mc, double x, double y) {
      click(mc, x, y, false);
   }

   private static void click(Minecraft mc, double x, double y, boolean second) {
      mc.gui.screen().mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), second);
   }

   private static void clickButton(Minecraft mc, boolean second) {
      CloverTexelFrame f = CloverTexelFrame.menu(mc.getWindow());
      int[] b = GrimoireRevealPaint.layout(Math.ceilDiv(f.width(), f.t()), Math.ceilDiv(f.height(), f.t()), GrimoireRevealScreen.shown()).button();
      click(mc, (b[0] + b[2] / 2.0) * f.t() / f.guiScale(), (b[1] + b[3] / 2.0) * f.t() / f.guiScale(), second);
   }

   private static void repeat(Minecraft mc, int key) {
      mc.gui.screen().keyPressed(new KeyEvent(key, 0, 0));
   }
}
