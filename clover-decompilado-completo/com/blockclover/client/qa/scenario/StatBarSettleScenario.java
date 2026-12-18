package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatTutorial;
import com.blockclover.stats.StatsTable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;

public final class StatBarSettleScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final int TRACK_ROOM = 356;
   private final Map<String, int[]> read = new HashMap<>();
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "Stat bar settle: the confirmed STATUS track matches its pending preview (negative and positive lean, reopen)";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static StatSheetLayout.Region region(CloverStatSheetScreen screen, String id) {
      return screen.paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen screen = sheet(mc);
      StatSheetLayout.Region target = region(screen, id);
      int[] origin = screen.drawn();
      double scale = mc.getWindow().getGuiScale();
      double x = (origin[0] + (target.x() + target.w() / 2.0) * origin[2]) / scale;
      double y = (origin[1] + (target.y() + target.h() / 2.0) * origin[2]) / scale;
      screen.mouseMoved(x, y);
      screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }

   private static int tilt(StatsTable t, PlayerStats ps, Stat st) {
      return StatRules.findRace(t, ps.race()).tilt().get(st) + StatRules.findGrimoire(t, ps.grimoire()).tilt().get(st);
   }

   private static int[] track(Minecraft mc, Stat st) {
      CloverStatSheetScreen screen = sheet(mc);
      StatsTable t = CloverStats.table();
      PlayerStats ps = CloverStats.stats(mc.player);
      StatsTable.Race race = StatRules.findRace(t, ps.race());
      int maxEnd = 0;

      for (Stat s : Stat.values()) {
         maxEnd = Math.max(maxEnd, StatRules.capOf(t, race, s) + Math.max(0, tilt(t, ps, s)));
      }

      int cell = maxEnd * 3 + maxEnd / 10 + 2 <= 356 ? 3 : 2;
      int endCap = StatRules.capOf(t, race, st) + Math.max(0, tilt(t, ps, st));
      StatSheetLayout.Region r = region(screen, "stat." + st.id());
      int x0 = r.x() + 34;
      int y = r.y() + 35;
      int empty = screen.texel(x0 + (endCap - 1) * cell + (endCap - 1) / 10, y + 2);
      int solid = 0;
      int hatched = 0;
      int extent = 0;

      for (int k = 0; k < endCap; k++) {
         int cx = x0 + k * cell + k / 10;
         boolean a = screen.texel(cx, y + 2) != empty;
         boolean b = screen.texel(cx, y + 3) != empty;
         if (a || b) {
            extent = k + 1;
            if (a && b) {
               solid++;
            } else {
               hatched++;
            }
         }
      }

      return new int[]{solid, hatched, extent};
   }

   private static int[] expected(Minecraft mc, Stat st) {
      PlayerStats ps = CloverStats.stats(mc.player);
      int[] c = StatSheetLayout.trackCells(ps.trained().get(st), sheet(mc).pending().get(st), tilt(CloverStats.table(), ps, st));
      int solid = c[0] + c[1] + c[2];
      return new int[]{solid, c[3], solid + c[3]};
   }

   private void measure(ClientAudit.Script script, String name, Stat st, float at) {
      script.check(
         "read_" + name,
         SHEET,
         at,
         mc -> {
            int[] got = track(mc, st);
            int[] want = expected(mc, st);
            this.read.put(name, got);
            script.log(
               String.format(
                  "track %s %s: trained %d pending %d -> painted solid/hatched/extent %s, model %s",
                  name,
                  st.id(),
                  CloverStats.stats(mc.player).trained().get(st),
                  sheet(mc).pending().get(st),
                  Arrays.toString(got),
                  Arrays.toString(want)
               )
            );
            return Arrays.equals(got, want);
         }
      );
   }

   private void same(ClientAudit.Script script, String preview, String settled, float at) {
      script.check(
         "settled_" + settled + "_matches_" + preview,
         SHEET,
         at,
         mc -> {
            boolean ok = Arrays.equals(this.read.get(preview), this.read.get(settled));
            script.log(
               "compare "
                  + preview
                  + " "
                  + Arrays.toString(this.read.get(preview))
                  + " vs "
                  + settled
                  + " "
                  + Arrays.toString(this.read.get(settled))
                  + (ok ? " match" : " DIFFER")
            );
            return ok;
         }
      );
   }

   private void spend(ClientAudit.Script script, String tag, Stat st, int n, int trainedAfter) {
      for (int i = 0; i < n; i++) {
         script.action("plus_" + tag + "_" + i, SHEET, 0.2F, (mc, s) -> click(mc, "plus." + st.id()));
      }

      script.check("pending_" + tag, SHEET, 0.4F, mc -> sheet(mc).pending().get(st) == n);
      this.measure(script, "preview_" + tag, st, 0.5F);
      script.capture("preview_" + tag, SHEET, 0.6F);
      script.action("confirm_" + tag, SHEET, 0.8F, (mc, s) -> click(mc, "confirm"));
      script.waitFor(
         "saved_" + tag,
         SHEET,
         0.8F,
         5.0F,
         mc -> !sheet(mc).waiting() && sheet(mc).pending().sum() == 0 && CloverStats.stats(mc.player).trained().get(st) == trainedAfter
      );
      this.measure(script, "settled_" + tag, st, 0.3F);
      script.capture("settled_" + tag, SHEET, 0.4F);
      this.same(script, "preview_" + tag, "settled_" + tag, 0.5F);
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("race", GAME, 0.7F, "clover stats race @a elf commoner");
      script.command("grimoire", GAME, 0.7F, "clover stats grimoire @a none");
      script.action("window_and_player", GAME, 0.9F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         HageQa.onServer(mc, p -> {
            CloverStats.setLevel(p, 10);
            CloverStats.resetPoints(p);
            StatTutorial.reset(p, 2);
            return null;
         });
      });
      script.waitFor(
         "synced_on_ground",
         GAME,
         1.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 1920
            && mc.player.onGround()
            && CloverStats.stats(mc.player).race().equals("elf")
            && CloverStats.stats(mc.player).level() == 10
            && CloverStats.stats(mc.player).spent() == 0
            && CloverStats.stats(mc.player).unspent(CloverStats.table()) >= 10
      );
      script.action("press_e", GAME, 0.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.waitFor("sheet_open", SHEET, 0.0F, 5.0F, mc -> !sheet(mc).paintedRegions().isEmpty());
      script.action("status_tab", SHEET, 0.3F, (mc, s) -> click(mc, "tab.status"));
      script.check("on_status", SHEET, 0.6F, mc -> sheet(mc).tab().equals("status"));
      this.measure(script, "before_body", Stat.BODY, 0.7F);
      script.capture("01_before", SHEET, 0.8F);
      this.spend(script, "body_1", Stat.BODY, 1, 1);
      this.spend(script, "body_3", Stat.BODY, 3, 4);
      this.spend(script, "body_3_past_lean", Stat.BODY, 3, 7);
      this.spend(script, "power_3", Stat.POWER, 3, 3);
      script.action("close", SHEET, 0.5F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      script.action("press_e_again", GAME, 0.5F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.waitFor("sheet_reopened", SHEET, 0.0F, 5.0F, mc -> !sheet(mc).paintedRegions().isEmpty());
      script.action("status_tab_again", SHEET, 0.3F, (mc, s) -> click(mc, "tab.status"));
      this.measure(script, "reopened_body", Stat.BODY, 0.7F);
      this.measure(script, "reopened_power", Stat.POWER, 0.7F);
      script.capture("reopened", SHEET, 0.8F);
      this.same(script, "settled_body_3_past_lean", "reopened_body", 0.9F);
      this.same(script, "settled_power_3", "reopened_power", 0.9F);
      script.action("close_again", SHEET, 1.0F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      script.action("restore_window", GAME, 0.5F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight));
      script.done(GAME, 1.0F);
   }
}
