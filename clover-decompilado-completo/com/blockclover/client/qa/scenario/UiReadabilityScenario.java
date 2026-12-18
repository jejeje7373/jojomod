package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatTutorial;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class UiReadabilityScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m2";
   private static final Class<?> WORLD = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final boolean includeJournal;
   private PlayerStats stats;
   private GameType mode;
   private String story;
   private int tutorial;
   private int width;
   private int height;
   private int scale;

   public UiReadabilityScenario() {
      this(true);
   }

   public UiReadabilityScenario(boolean includeJournal) {
      this.includeJournal = includeJournal;
   }

   @Override
   public String description() {
      return this.includeJournal
         ? "Spendable Upgrade points and March journal markers through bound E and J at two UI scales"
         : "Spendable and fully allocated Upgrade points through bound E at two UI scales";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("ground", WORLD, 0.5F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.waitFor("no_unlock_moment", WORLD, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      script.action("survival_and_field_quest", WORLD, 0.25F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         HageQa.onServer(mc, p -> {
            this.stats = CloverStats.stats(p);
            this.mode = p.gameMode.getGameModeForPlayer();
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.tutorial = StatTutorial.state(p);
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            QuestQa.start(p, "prelude/m2");
            QuestQa.step(p, "prelude/m2");
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 5);
            CloverStats.resetPoints(p);
            StatTutorial.reset(p, 2);
            return null;
         });
         QuestClientModel.track("prelude/m2");
      });
      script.waitFor(
         "field_quest_synced",
         WORLD,
         0.0F,
         12.0F,
         mc -> QuestClientModel.view()
               .journal()
               .stream()
               .anyMatch(e -> e.quest().equals("prelude/m2") && e.steps().stream().anyMatch(s -> s.done()) && e.steps().stream().anyMatch(s -> !s.done()))
            && CloverStats.stats(mc.player).level() == 5
      );
      this.size(script, "normal", 1280, 720, 2);
      this.size(script, "small", 854, 480, 2);
      script.action("restore", WORLD, 0.0F, (mc, log) -> {
         mc.options.guiScale().set(this.scale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.story);
            CloverStats.set(p, this.stats);
            StatTutorial.reset(p, this.tutorial);
            p.setGameMode(this.mode);
            return null;
         });
      });
      script.done(WORLD, 0.3F);
   }

   private void size(ClientAudit.Script s, String tag, int w, int h, int guiScale) {
      s.action(tag + "_resize", WORLD, 0.0F, (mc, log) -> {
         mc.options.guiScale().set(guiScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
      });
      s.waitFor(tag + "_window", WORLD, 0.0F, 5.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
      s.action(tag + "_inventory_key", WORLD, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      s.key(tag + "_status", CloverStatSheetScreen.class, 0.3F, 49);
      s.check(tag + "_points_ink", CloverStatSheetScreen.class, 0.55F, mc -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         int ink = StatSheetLayout.pal().up;
         int header = pixels(sheet, 570, 44, 248, 13, ink);
         int plus = pixels(sheet, 797, 81, 14, 12, ink);
         s.log(tag + " positive heading and enabled plus pixels of #" + Integer.toHexString(ink) + ": " + header + ", " + plus);
         return sheet.tab().equals("status") && header > 12 && plus > 4 && CloverStats.stats(mc.player).unspent(CloverStats.table()) == 8;
      });
      s.capture(tag + "_upgrade", CloverStatSheetScreen.class, 0.65F);
      s.action(tag + "_stage_all_points", CloverStatSheetScreen.class, 0.7F, (mc, log) -> {
         for (int ix = 0; ix < 8; ix++) {
            ClientAudit.Script.press(mc, 262);
         }

         ((CloverStatSheetScreen)mc.gui.screen()).mouseMoved(0.0, 0.0);
      });
      s.check(
         tag + "_no_more_points",
         CloverStatSheetScreen.class,
         0.85F,
         mc -> {
            CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
            StatSheetPaint.Pal pal = StatSheetLayout.pal();
            return sheet.pending().sum() == 8
               && pixels(sheet, 570, 44, 248, 13, pal.up) == 0
               && pixels(sheet, 570, 44, 248, 13, pal.textMute) > 12
               && pixels(sheet, 797, 81, 14, 12, pal.up) == 0
               && pixels(sheet, 797, 81, 14, 12, pal.textMute) > 4;
         }
      );
      s.capture(tag + "_upgrade_spent", CloverStatSheetScreen.class, 0.9F);
      s.key(tag + "_undo_pending", CloverStatSheetScreen.class, 1.0F, 259);
      s.key(tag + "_focus_up", CloverStatSheetScreen.class, 0.2F, 87);
      s.key(tag + "_focus_body", CloverStatSheetScreen.class, 0.2F, 83);
      s.check(tag + "_body_tooltip_shown", CloverStatSheetScreen.class, 0.35F, mc -> {
         int ink = ((CloverStatSheetScreen)mc.gui.screen()).topInk();
         s.log(tag + " Body key-focus tooltip texels: " + ink);
         return ink > 200;
      });
      SheetInputQa.number(s, tag + "_grimoire_tab", 0.3F, "grimoire");
      s.check(tag + "_tooltip_gone_after_tab_key", CloverStatSheetScreen.class, 0.35F, mc -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         s.log(tag + " tooltip texels after the keyboard tab switch: " + sheet.topInk());
         return sheet.tab().equals("grimoire") && sheet.topInk() == 0;
      });
      s.action(tag + "_show_odds", CloverStatSheetScreen.class, 0.5F, (mc, log) -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         sheet.paintedRegions().stream().filter(r -> r.id().equals("act.grim_bag")).findFirst().ifPresent(r -> {
            int[] frame = sheet.drawn();
            double scale = mc.getWindow().getGuiScale();
            double x = (frame[0] + (r.x() + r.w() / 2.0) * frame[2]) / scale;
            double y = (frame[1] + (r.y() + r.h() / 2.0) * frame[2]) / scale;
            sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
         });
         sheet.mouseMoved(0.0, 0.0);
      });
      s.check(
         tag + "_tier_names_clear_of_percentages",
         CloverStatSheetScreen.class,
         0.65F,
         mc -> {
            CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
            List<StatSheetLayout.Region> cards = sheet.paintedRegions().stream().filter(rx -> rx.id().startsWith("grimtier.")).toList();
            StatSheetPaint.Pal pal = StatSheetLayout.pal();
            boolean ok = cards.size() == 6;

            for (StatSheetLayout.Region r : cards) {
               CloverUiThemes.Tones tones = GrimoireBagData.tones(r.id().substring("grimtier.".length()));
               int[] name = inkBox(sheet, r.x() + 14, r.y() + 3, r.x() + r.w() - 3, r.y() + 18, pal.textShadow, tones.l(), tones.hOrL());
               int[] pct = inkBox(sheet, r.x() + r.w() / 2, r.y() + 10, r.x() + r.w() - 3, r.y() + 27, null, pal.gold.l(), pal.bright);
               boolean shared = rgb(tones.l()) == rgb(pal.gold.l()) || rgb(tones.hOrL()) == rgb(pal.gold.l()) || rgb(tones.l()) == rgb(pal.bright);
               int gap = name != null && pct != null
                  ? Math.max(Math.max(pct[0] - name[2], name[0] - pct[2]), Math.max(pct[1] - name[3], name[1] - pct[3])) - 1
                  : -9;
               s.log(
                  tag
                     + " "
                     + r.id()
                     + " name box "
                     + Arrays.toString(name)
                     + " pct box "
                     + Arrays.toString(pct)
                     + " clear texels "
                     + gap
                     + (shared ? " (shared ink)" : "")
               );
               ok &= !shared && gap >= 1;
            }

            return ok;
         }
      );
      s.capture(tag + "_six_tiers", CloverStatSheetScreen.class, 0.8F);
      s.key(tag + "_close_sheet", CloverStatSheetScreen.class, 1.1F, 256);
      if (this.includeJournal) {
         s.action(tag + "_journal_key", WORLD, 0.25F, (mc, log) -> ClientAudit.Script.tapKey(mc, QuestHud.JOURNAL));

         for (int i = 0; i < 4; i++) {
            s.key(tag + "_main_" + i, QuestJournalScreen.class, 0.2F, 265);
         }

         s.waitFor(tag + "_actual_field_objective", QuestJournalScreen.class, 0.3F, 8.0F, mc -> {
            QuestJournalScreen journal = (QuestJournalScreen)mc.gui.screen();
            if (journal.displayedObjective().equals(Component.translatable("blockclover.prelude.q.m2.s2").getString())) {
               return true;
            } else {
               if (mc.player.tickCount % 6 == 0) {
                  ClientAudit.Script.press(mc, 264);
               }

               return false;
            }
         });
         s.check(tag + "_journal_revealed_states", QuestJournalScreen.class, 0.5F, mc -> {
            QuestJournalScreen journal = (QuestJournalScreen)mc.gui.screen();
            StatSheetPaint.Pal pal = StatSheetLayout.pal();
            int completed = markerY(journal, pal.up, "....x", "...x.", "x.x..", ".x...");
            int current = markerY(journal, pal.gold.l(), "x....", "xxx..", "xxxxx", "xxx..", "x....");
            s.log(tag + " revealed completed/current marker y = " + completed + "/" + current);
            return completed >= 0 && current > completed;
         });
         s.check(
            tag + "_unrevealed_objectives_hidden",
            QuestJournalScreen.class,
            0.55F,
            mc -> {
               QuestJournalScreen journal = (QuestJournalScreen)mc.gui.screen();
               return QuestClientModel.view().journal().stream().anyMatch(e -> e.quest().equals("prelude/m2") && e.steps().size() == 2)
                  && markerY(journal, StatSheetLayout.pal().textMute, "xxxxx", "x...x", "x...x", "x...x", "xxxxx") == -1;
            }
         );
         s.capture(tag + "_journal", QuestJournalScreen.class, 0.65F);
         s.key(tag + "_close_journal", QuestJournalScreen.class, 0.8F, 256);
      }
   }

   private static int pixels(CloverStatSheetScreen sheet, int left, int top, int width, int height, int colour) {
      int total = 0;

      for (int y = top; y < top + height; y++) {
         for (int x = left; x < left + width; x++) {
            if (sheet.texel(x, y) == colour) {
               total++;
            }
         }
      }

      return total;
   }

   private static int rgb(int c) {
      return c & 16777215;
   }

   @Nullable
   private static int[] inkBox(CloverStatSheetScreen sheet, int left, int top, int right, int bottom, @Nullable Integer shadow, int... inks) {
      int[] box = null;

      for (int y = top; y < bottom; y++) {
         for (int x = left; x < right; x++) {
            boolean hit = ink(sheet.texel(x, y), inks) || shadow != null && rgb(sheet.texel(x, y)) == rgb(shadow) && ink(sheet.texel(x - 1, y - 1), inks);
            if (hit) {
               if (box == null) {
                  box = new int[]{x, y, x, y};
               }

               box[0] = Math.min(box[0], x);
               box[1] = Math.min(box[1], y);
               box[2] = Math.max(box[2], x);
               box[3] = Math.max(box[3], y);
            }
         }
      }

      return box;
   }

   private static boolean ink(int c, int... inks) {
      for (int i : inks) {
         if (rgb(c) == rgb(i)) {
            return true;
         }
      }

      return false;
   }

   private static int markerY(QuestJournalScreen journal, int ink, String... rows) {
      for (int y = 65; y < 409; y++) {
         boolean match = true;

         for (int row = 0; row < rows.length && match; row++) {
            for (int x = 0; x < 5; x++) {
               if (journal.texel(327 + x, y + row) == ink != (rows[row].charAt(x) == 'x')) {
                  match = false;
                  break;
               }
            }
         }

         if (match) {
            return y;
         }
      }

      return -1;
   }
}
