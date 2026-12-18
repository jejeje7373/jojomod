package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.GrimoirePagesPaint;
import com.blockclover.client.ui.paint.MoveEffectLines;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class GrimoireEffectsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private PlayerStats savedStats;
   private CloverPlayerGrimoire savedBooks;
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "E menu GRIMOIRE pages: status effect marks and tooltips, dwarf second-grimoire note";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("stage", GAME, 0.5F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.6F, "gamemode survival @a");
      script.waitFor("no_unlock_moment", ANY, 0.1F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      script.action("dwarf_heath", GAME, 0.5F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            CloverStats.rollIfNeeded(p);
            this.savedStats = CloverStats.stats(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            p.getInventory().clearContent();
            CloverStats.setRace(p, "dwarf", "commoner");
            CloverStats.setLevel(p, 30);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("heath")));
            CloverPages.refresh(p);
            return null;
         });
      });
      script.waitFor("dwarf_synced", GAME, 0.2F, 5.0F, mc -> CloverStats.stats(mc.player).race().equals("dwarf") && book(mc).equals("heath"));
      script.action(
         "lines_match_data",
         GAME,
         0.1F,
         (mc, s) -> {
            List<GrimoirePagesPaint.Effect> fx = MoveEffectLines.of("heath_ground_freeze", (key, args) -> Component.translatable(key, args).getString());
            CloverHeathKit.Data data = CloverHeathKit.DATA;
            String frozen = MoveEffectLines.number(data.freeze().ticks() / 20.0);
            String thaw = MoveEffectLines.number(data.freeze().immune() / 20.0);
            String slow = MoveEffectLines.number(data.rime().slow() * 100.0);
            boolean ok = fx.size() == 3
               && fx.get(0).line().contains(slow + "%")
               && fx.get(1).name().equals("Frozen")
               && fx.get(1).line().contains(frozen + " s")
               && fx.get(2).line().contains(thaw + " s");
            HageQa.result(s, "heath_freeze_lines_match_kit", ok, fx.stream().map(e -> e.name() + ": " + e.line()).toList().toString());
            List<GrimoirePagesPaint.Effect> burn = MoveEffectLines.of("magna_exploding_fireball", (key, args) -> Component.translatable(key, args).getString());
            String burnTime = MoveEffectLines.number(CloverMagnaKit.burn().ticks() / 20.0);
            HageQa.result(
               s,
               "magna_burn_line_matches_kit",
               burn.size() == 2 && burn.get(0).line().contains(burnTime + " s"),
               burn.stream().map(e -> e.name() + ": " + e.line()).toList().toString()
            );
         }
      );

      for (int[] size : new int[][]{{1920, 1080}, {854, 480}}) {
         String tag = size[0] + "x" + size[1];
         window(script, tag, size);
         openGrimoire(script, tag);
         script.check(
            tag + "_effect_marks",
            SHEET,
            0.3F,
            mc -> has(mc, "effect.0.0") && has(mc, "effect.1.0") && has(mc, "effect.1.2") && !has(mc, "effect.2.0") && has(mc, "effect.4.1")
         );
         script.check(tag + "_dwarf_note", SHEET, 0.1F, mc -> has(mc, "info.second"));
         script.capture(tag + "_dwarf_heath_pages", SHEET, 0.2F);
         script.action(tag + "_hover_frozen", SHEET, 0.1F, (mc, s) -> hover(mc, "effect.1.1"));
         script.capture(tag + "_frozen_tooltip", SHEET, 0.4F);
         script.action(tag + "_hover_note", SHEET, 0.1F, (mc, s) -> hover(mc, "info.second"));
         script.capture(tag + "_second_note_tooltip", SHEET, 0.4F);
         close(script, tag);
      }

      window(script, "magna", new int[]{1920, 1080});
      script.action("give_magna", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor("magna_synced", GAME, 0.2F, 5.0F, mc -> book(mc).equals("magna"));
      openGrimoire(script, "magna");
      script.check("magna_marks", SHEET, 0.3F, mc -> has(mc, "effect.0.0") && has(mc, "effect.0.1") && has(mc, "effect.4.0"));
      script.action("magna_hover_burn", SHEET, 0.1F, (mc, s) -> hover(mc, "effect.0.0"));
      script.capture("magna_burn_tooltip", SHEET, 0.4F);
      close(script, "magna");
      script.action("human", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverStats.setRace(p, "human", "commoner");
         return null;
      }));
      script.waitFor("human_synced", GAME, 0.2F, 5.0F, mc -> CloverStats.stats(mc.player).race().equals("human"));
      openGrimoire(script, "human");
      script.check("human_no_note", SHEET, 0.3F, mc -> !has(mc, "info.second") && has(mc, "effect.0.0"));
      script.capture("human_no_note", SHEET, 0.4F);
      close(script, "human");
      script.action("restore", GAME, 0.1F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            CloverStats.set(p, this.savedStats);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            CloverPages.refresh(p);
            return null;
         });
      });
   }

   private static void window(ClientAudit.Script script, String tag, int[] size) {
      script.action(tag + "_window", GAME, 0.1F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), size[0], size[1]));
      script.waitFor(tag + "_sized", GAME, 0.1F, 5.0F, mc -> mc.getWindow().getWidth() == size[0] && mc.getWindow().getHeight() == size[1]);
   }

   private static void openGrimoire(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.key(tag + "_key_4", SHEET, 0.3F, 52);
      script.waitFor(tag + "_pages", SHEET, 0.2F, 5.0F, mc -> {
         if (has(mc, "act.grim_pages") && !has(mc, "effect.0.0")) {
            click(mc, "act.grim_pages");
         }

         return tab(mc).equals("grimoire") && has(mc, "effect.0.0");
      });
   }

   private static void close(ClientAudit.Script script, String tag) {
      script.key(tag + "_close", SHEET, 0.2F, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static String book(Minecraft mc) {
      CloverGrimoires.Book b = CloverPlayerGrimoire.equipped(mc.player);
      return b == null ? "" : b.id();
   }

   private static String tab(Minecraft mc) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet ? sheet.tab() : "";
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static double[] at(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(x -> x.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      return new double[]{(d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs, (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs};
   }

   private static void hover(Minecraft mc, String id) {
      double[] p = at(mc, id);
      ((CloverStatSheetScreen)mc.gui.screen()).mouseMoved(p[0], p[1]);
   }

   private static void click(Minecraft mc, String id) {
      double[] p = at(mc, id);
      CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
      sheet.mouseMoved(p[0], p[1]);
      sheet.mouseClicked(new MouseButtonEvent(p[0], p[1], new MouseButtonInfo(0, 0)), false);
   }
}
