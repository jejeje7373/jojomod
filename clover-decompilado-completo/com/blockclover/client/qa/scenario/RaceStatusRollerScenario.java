package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.stats.ClientStatReset;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollPaint;
import com.blockclover.client.ui.roll.RaceStatusRollScreen;
import com.blockclover.network.RerollAnswerPayload;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RaceStatusRollerScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> ROLL = RaceStatusRollScreen.class;
   private static final String[][] FORCED = new String[][]{
      {"devil", "", "devil", "low"}, {"devil_king", "s", "devil", "highest"}, {"elf", "", "elf", "noble"}, {"dwarf", "", "dwarf", "commoner"}
   };
   private final List<String> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null && s.getIdentifier().getPath().startsWith("ui/")) {
         this.heard.add((s.getSource() == SoundSource.UI ? "" : "!") + s.getIdentifier().getPath().substring(3));
      }
   };
   private RerollState savedRerolls;
   private String savedRace = "";
   private String savedCls = "";
   private RerollState before;
   private int opened;
   private double motion;

   @Override
   public String description() {
      return "Race / Status reroll roller: 4 rerolls through E > INVENTORY > REROLL each open it, land on the server's roll and return to the sheet";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      size(script, 1920, 1080);
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
         this.motion = (Double)mc.options.screenEffectScale().get();
         mc.options.screenEffectScale().set(1.0);
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            CloverStats.rollIfNeeded(p);
            this.savedRerolls = CloverRerolls.of(p);
            this.savedRace = CloverStats.stats(p).race();
            this.savedCls = CloverStats.stats(p).cls();
            CloverRerolls.set(p, new RerollState(0, 2, 3, false, 0, List.of(), ""));
            return null;
         });
      });
      script.waitFor("setup_synced", GAME, 0.2F, 5.0F, mc -> CloverRerolls.of(mc.player).race() == 2 && CloverRerolls.of(mc.player).status() == 3);
      script.waitFor("reroll_window_ready", GAME, 0.1F, 15.0F, mc -> !ClientStatReset.blocked());
      this.real(script, "roll_1", false, 257);
      this.real(script, "roll_2", true, -1);
      this.real(script, "roll_3", false, 32);
      this.real(script, "roll_4", true, 256);

      for (int[] size : new int[][]{{1920, 1080}, {854, 480}}) {
         script.key("close_for_" + size[0], SHEET, 0.5F, 256);
         script.waitFor("closed_for_" + size[0], GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
         size(script, size[0], size[1]);
         openInventory(script, "forced_" + size[0]);

         for (String[] roll : FORCED) {
            this.forced(script, roll, size[0] + "x" + size[1]);
         }

         SheetInputQa.number(script, "dwarf_race_tab_" + size[0], 0.6F, "race");
         script.check("dwarf_sheet_" + size[0], SHEET, 0.9F, mc -> sheet(mc).tab().equals("race") && sheet(mc).shown()[0].equals("dwarf"));
         script.capture("dwarf_race_sheet_" + size[0], SHEET, 1.2F);
      }

      script.key("close_for_reduced", SHEET, 0.5F, 256);
      script.waitFor("closed_for_reduced", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      size(script, 1920, 1080);
      script.action("reduced_on", GAME, 0.2F, (mc, s) -> mc.options.screenEffectScale().set(0.0));
      openInventory(script, "reduced");
      this.click(script, "reduced", true);
      script.check(
         "reduced_opens_landed",
         ROLL,
         0.1F,
         mc -> RaceStatusRollScreen.landed()
            && RaceStatusRollScreen.result().equals(CloverStats.stats(mc.player).cls())
            && CloverRerolls.of(mc.player).status() == this.before.status() - 1
      );
      script.capture("reduced_panel", ROLL, 0.4F);
      script.action(
         "reduced_cues", ROLL, 0.2F, (mc, s) -> HageQa.result(s, "reduced_reroll_cue_alone", this.heard.equals(List.of("reroll")), this.heard.toString())
      );
      this.leave(script, "reduced", 257);
      script.action("reduced_off", SHEET, 0.2F, (mc, s) -> mc.options.screenEffectScale().set(this.motion));
      script.key("sheet_close", SHEET, 0.6F, 256);
      script.waitFor("sheet_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         NeoForge.EVENT_BUS.unregister(this.onSound);
         HageQa.onServer(mc, p -> {
            CloverRerolls.set(p, this.savedRerolls);
            CloverStats.setRace(p, this.savedRace, this.savedCls);
            return null;
         });
      });
      script.done(ANY, 1.0F);
   }

   private static void size(ClientAudit.Script script, int w, int h) {
      script.action("window_" + w, GAME, 0.3F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      script.waitFor("window_" + w + "_on", GAME, 0.2F, 5.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private static void openInventory(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      SheetInputQa.number(script, tag + "_inventory_key", 0.4F, "inventory");
      script.check(tag + "_inventory_tab", SHEET, 0.6F, mc -> sheet(mc).tab().equals("inventory") && has(mc, "act.roll_status"));
   }

   private void click(ClientAudit.Script script, String tag, boolean status) {
      script.action(tag + "_click_reroll", SHEET, 0.8F, (mc, s) -> {
         this.heard.clear();
         this.before = CloverRerolls.of(mc.player);
         this.opened = RaceStatusRollScreen.opened();
         s.log(tag + ": " + (status ? "status" : "race") + " reroll from " + CloverStats.stats(mc.player).race() + "/" + CloverStats.stats(mc.player).cls());
         s.log(tag + ": server ready=" + HageQa.onServer(mc, CloverStats::canRerollStats));
         clickSheet(mc, status ? "act.roll_status" : "act.roll_race");
      });
      script.waitFor(tag + "_roller_open", ANY, 0.0F, 5.0F, mc -> {
         if (mc.gui.screen() instanceof CloverStatSheetScreen menu && Boolean.FALSE.equals(menu.saved())) {
            throw new IllegalStateException("Reroll refused: " + menu.noticeText());
         } else {
            return mc.gui.screen() instanceof RaceStatusRollScreen;
         }
      });
   }

   private void real(ClientAudit.Script script, String tag, boolean status, int key) {
      if (!tag.equals("roll_1")) {
         script.check(tag + "_back_on_inventory", SHEET, 0.3F, mc -> sheet(mc).tab().equals("inventory"));
      } else {
         openInventory(script, tag);
      }

      this.click(script, tag, status);
      script.check(
         tag + "_spinning",
         ROLL,
         0.0F,
         mc -> !RaceStatusRollScreen.landed() && RaceStatusRollScreen.seconds() < 1.5 && RaceStatusRollScreen.opened() == this.opened + 1
      );
      script.waitFor(
         tag + "_synced",
         ROLL,
         0.1F,
         3.0F,
         mc -> status ? CloverRerolls.of(mc.player).status() == this.before.status() - 1 : CloverRerolls.of(mc.player).race() == this.before.race() - 1
      );
      script.action(
         tag + "_result",
         ROLL,
         0.1F,
         (mc, s) -> {
            RerollState now = CloverRerolls.of(mc.player);
            PlayerStats server = HageQa.onServer(mc, CloverStats::stats);
            PlayerStats client = CloverStats.stats(mc.player);
            String rolled = status ? server.cls() : server.race();
            HageQa.result(
               s,
               tag + "_lands_on_server_roll",
               RaceStatusRollScreen.result().equals(rolled) && client.race().equals(server.race()) && client.cls().equals(server.cls()),
               "roller " + RaceStatusRollScreen.result() + ", server " + server.race() + "/" + server.cls()
            );
            HageQa.result(
               s,
               tag + "_spends_one",
               now.race() == this.before.race() - (status ? 0 : 1)
                  && now.status() == this.before.status() - (status ? 1 : 0)
                  && now.grimoire() == this.before.grimoire(),
               "race " + this.before.race() + " -> " + now.race() + ", status " + this.before.status() + " -> " + now.status()
            );
         }
      );
      script.key(tag + "_key_in_spin", ROLL, 0.8F, 257);
      script.check(tag + "_key_in_spin_ignored", ROLL, 0.2F, mc -> RaceStatusRollScreen.showing() && !RaceStatusRollScreen.landed());
      script.capture(tag + "_spin", ROLL, 0.1F);
      script.waitFor(tag + "_landed", ROLL, 0.0F, 12.0F, mc -> RaceStatusRollScreen.landed());
      script.action(tag + "_heard", ROLL, 0.8F, (mc, s) -> {
         String land = "roller/" + (status ? "class_" : "race_") + RaceStatusRollScreen.result();
         long ticks = this.heard.stream().filter(h -> h.equals("roller/tick") || h.equals("roller/edge")).count();
         HageQa.result(s, tag + "_cues", this.once("roller/start") && this.once(land) && ticks >= 8L && this.heard.size() == ticks + 2L, this.heard.toString());
         frames(s, tag);
         this.heard.clear();
      });
      script.capture(tag + "_panel", ROLL, 0.3F);
      this.leave(script, tag, key);
      script.capture(tag + "_sheet", SHEET, 0.4F);
   }

   private void leave(ClientAudit.Script script, String tag, int key) {
      script.action(tag + "_continue", ROLL, 0.4F, (mc, s) -> {
         this.heard.clear();
         this.opened = RaceStatusRollScreen.opened();
         if (key >= 0) {
            ClientAudit.Script.press(mc, key);
         } else {
            GrimoireRollPaint.Region r = RaceStatusRollScreen.button();
            CloverTexelFrame f = CloverTexelFrame.menu(mc.getWindow());
            double k = (double)f.t() / f.guiScale();
            double x = (r.x() + r.w() / 2.0) * k;
            double y = (r.y() + r.h() / 2.0) * k;
            mc.gui.screen().mouseMoved(0.0, 0.0);
            mc.gui.screen().mouseMoved(x, y);
            HageQa.result(s, tag + "_continue_hover_silent", this.heard.isEmpty(), this.heard.toString());
            mc.gui.screen().mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
         }
      });
      script.waitFor(tag + "_sheet_back", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.action(
         tag + "_sheet_shows",
         SHEET,
         0.5F,
         (mc, s) -> {
            PlayerStats stats = CloverStats.stats(mc.player);
            String[] shown = sheet(mc).shown();
            HageQa.result(
               s,
               tag + "_sheet_shows_roll",
               sheet(mc).tab().equals("inventory")
                  && Boolean.TRUE.equals(sheet(mc).saved())
                  && shown[0].equals(stats.race())
                  && shown[1].equals(stats.cls())
                  && !RaceStatusRollScreen.showing()
                  && RaceStatusRollScreen.opened() == this.opened,
               "sheet " + Arrays.toString((Object[])shown) + ", stats " + stats.race() + "/" + stats.cls()
            );
            HageQa.result(s, tag + "_continue_cue", this.heard.equals(List.of("click")), this.heard.toString());
         }
      );
   }

   private boolean once(String id) {
      return this.heard.stream().filter(id::equals).count() == 1L;
   }

   private static void frames(ClientAudit.Script s, String tag) {
      List<double[]> f = RaceStatusRollScreen.frames();
      double[] paint = f.stream().mapToDouble(x -> x[0]).sorted().toArray();
      double[] gap = f.stream().mapToDouble(x -> x[1]).sorted().toArray();
      if (paint.length < 30) {
         HageQa.result(s, tag + "_frames", false, paint.length + " frames");
      } else {
         double p95 = paint[(int)(paint.length * 0.95)];
         HageQa.result(
            s,
            tag + "_frame_time",
            p95 < 16.666666666666668,
            String.format(
               "%d frames: paint+upload avg %.2f p95 %.2f max %.2f ms; frame gap avg %.2f p95 %.2f max %.2f ms",
               paint.length,
               Arrays.stream(paint).average().orElse(0.0),
               p95,
               paint[paint.length - 1],
               Arrays.stream(gap).average().orElse(0.0),
               gap[(int)(gap.length * 0.95)],
               gap[gap.length - 1]
            )
         );
      }
   }

   private void forced(ClientAudit.Script script, String[] roll, String size) {
      String tag = roll[0] + "_" + size;
      boolean status = !roll[1].isEmpty();
      script.action(
         tag + "_roll",
         SHEET,
         0.6F,
         (mc, s) -> {
            this.heard.clear();
            RaceStatusRollScreen.asked(CloverStats.stats(mc.player).race(), CloverStats.stats(mc.player).cls());
            HageQa.onServer(
               mc,
               p -> {
                  CloverStats.setRace(p, roll[2], roll[3]);
                  PacketDistributor.sendToPlayer(
                     p,
                     new RerollAnswerPayload((status ? RerollRules.Action.ROLL_STATUS : RerollRules.Action.ROLL_RACE).ordinal(), "ok", roll[2], roll[3]),
                     new CustomPacketPayload[0]
                  );
                  return null;
               }
            );
         }
      );
      script.waitFor(
         tag + "_open",
         ANY,
         0.0F,
         5.0F,
         mc -> mc.gui.screen() instanceof RaceStatusRollScreen && RaceStatusRollScreen.result().equals(status ? roll[3] : roll[2])
      );
      at(script, tag, "spin", 0.6, false);
      at(script, tag, "slowing", -1.0, true);
      at(script, tag, "landed", 0.2, true);
      at(script, tag, "panel", 1.2, true);
      this.leave(script, tag, 257);
   }

   private static void at(ClientAudit.Script script, String tag, String moment, double when, boolean fromSettle) {
      script.waitFor(
         tag + "_" + moment + "_due",
         ROLL,
         0.0F,
         30.0F,
         mc -> RaceStatusRollScreen.seconds() >= when + (fromSettle ? RaceStatusRollScreen.plan().settle() : 0.0)
      );
      script.action(tag + "_" + moment + "_rt", ROLL, 0.0F, (mc, s) -> {
         RaceStatusRollScreen.hold(true);
         s.log("frame " + tag + "_" + moment + " " + RaceStatusRollScreen.frame());
      });
      script.capture(tag + "_" + moment, ROLL, 0.15F);
      script.action(tag + "_" + moment + "_on", ROLL, 0.15F, (mc, s) -> RaceStatusRollScreen.hold(false));
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static void clickSheet(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double x = (d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs;
      double y = (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs;
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }
}
