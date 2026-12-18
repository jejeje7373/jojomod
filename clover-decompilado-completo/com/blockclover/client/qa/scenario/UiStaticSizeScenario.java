package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverCameraSetupScreen;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.mojang.blaze3d.platform.Window;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class UiStaticSizeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> CUSTOMIZE = CustomizeScreen.class;
   private static final Class<?> FARM = FarmScreen.class;
   private static final Class<?> CAMERA = CloverCameraSetupScreen.class;
   private static final String Q = "blockclover.prelude.";
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;
   private CameraType savedCamera;
   private boolean usingLiveMonitor;
   private int token = 700;
   private int[] vitalsWindow = new int[3];
   private int[] vitalsFullscreen = new int[3];
   private int[] sheetWindow = new int[3];
   private int[] sheetFullscreen = new int[3];
   private int autoGuiWindow;
   private int autoGuiSoft;
   private int autoGuiFullscreen;

   @Override
   public String description() {
      return "Static UI size: window (2560x1369) vs borderless (2560x1439) vs fullscreen (2560x1440), live resize, fit-drop, monitor move";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear", GAME, 0.7F, "clear @a");
      script.command("level_3", GAME, 0.8F, "clover stats level @a 3");
      script.command("mana_fill", GAME, 0.8F, "clover stats mana @a fill");
      script.command("spawn_hollo", GAME, 0.9F, "execute as @p at @s positioned ~ ~ ~3 rotated 180 0 run clover npc spawn hollo");
      script.waitFor("hollo_here", GAME, 1.0F, 15.0F, mc -> npc(mc, "hollo") != null);
      script.action("stage_player_and_window", GAME, 0.2F, (mc, s) -> {
         Window w = mc.getWindow();
         this.savedWidth = w.getScreenWidth();
         this.savedHeight = w.getScreenHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.guiScale().set(0);
         CloverTexelFrame.clearQaMonitorHeight();
         int liveMon = CloverTexelFrame.monitorHeight(w);
         this.usingLiveMonitor = liveMon == 1440;
         if (!this.usingLiveMonitor) {
            CloverTexelFrame.setQaMonitorHeight(1440);
         }

         s.log("liveMonitorHeight=" + liveMon + " usingLiveMonitor=" + this.usingLiveMonitor);
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("sekke"));
            p.getInventory().setItem(0, new ItemStack(UiPortScenario.grimoire("sekke")));
            return null;
         });
         QuestUiQa.hold(true);
         GLFW.glfwSetWindowSize(w.handle(), 2560, 1369);
      });
      script.waitFor(
         "window_2560x1369",
         GAME,
         0.3F,
         12.0F,
         mc -> mc.getWindow().getWidth() == 2560 && mc.getWindow().getHeight() == 1369 && !CloverHudLayers.hidden() && CloverHudLayers.inputs() != null
      );
      script.action(
         "ref1_window_setup",
         GAME,
         0.2F,
         (mc, s) -> {
            this.autoGuiWindow = mc.getWindow().getGuiScale();
            QuestUiQa.view(churchHearthView());
            QuestUiQa.waypoint(QuestWaypointPayload.NONE);
            Entity hollo = npc(mc, "hollo");
            QuestUiQa.dialogue(
               new QuestDialoguePayload(
                  this.token++,
                  "hollo",
                  hollo == null ? -1 : hollo.getId(),
                  "hollo",
                  "blockclover.prelude.npc.hollo",
                  "blockclover.prelude.dlg.m3_hollo.n1",
                  List.of(new QuestDialoguePayload.Reply(0, "blockclover.prelude.ui.farewell"))
               )
            );
            QuestUiQa.skipReveal();
         }
      );
      script.waitFor("ref1_window_ready", GAME, 0.2F, 8.0F, mc -> QuestUiQa.talking() && QuestUiQa.trackerShown());
      script.action(
         "ref1_window_probe",
         GAME,
         0.2F,
         (mc, s) -> {
            this.vitalsWindow = CloverHudLayers.drawn();
            CloverTexelFrame f = QuestHud.frame();
            s.log(
               "window 2560x1369: monH="
                  + CloverTexelFrame.monitorHeight(mc.getWindow())
                  + " autoGui="
                  + this.autoGuiWindow
                  + " t="
                  + f.t()
                  + " vitals="
                  + Arrays.toString(this.vitalsWindow)
            );
            HageQa.result(s, "window_texel_2", f.t() == 2 && this.vitalsWindow[2] == 2, "t=" + f.t() + " vitals=" + Arrays.toString(this.vitalsWindow));
         }
      );
      script.capture("ui_ref1_window", GAME, 0.3F);
      script.action(
         "ref2_window_setup",
         GAME,
         0.2F,
         (mc, s) -> {
            QuestUiQa.endDialogue();
            QuestUiQa.view(fistsBeforePagesView());
            QuestUiQa.waypoint(
               new QuestWaypointPayload(
                  true, false, mc.level.dimension().identifier().toString(), "blockclover.prelude.place.yard", "hollo", 2.5, -60.0, 16.5, 2.0F
               )
            );
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }
         }
      );
      script.command("ref2_window_chat", GAME, 0.2F, "time set day");
      script.waitFor("ref2_window_ready", GAME, 0.3F, 8.0F, mc -> !QuestUiQa.talking() && BattleMode.on() && BattleMode.drawnOpening() >= 0.95);
      script.capture("ui_ref2_window", GAME, 0.4F);
      script.action("ref3_window_open", GAME, 0.2F, (mc, s) -> CloverStatSheetScreen.openQuiet());
      script.waitFor("ref3_window_ready", SHEET, 0.3F, 8.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen sh && sh.drawn()[2] == 2);
      script.action("ref3_window_probe", SHEET, 0.2F, (mc, s) -> {
         this.sheetWindow = ((CloverStatSheetScreen)mc.gui.screen()).drawn();
         s.log("sheet window 2560x1369: " + Arrays.toString(this.sheetWindow));
      });
      script.capture("ui_ref3_window", SHEET, 0.3F);
      script.action("resize_borderless_2560x1439", SHEET, 0.2F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1439));
      script.waitFor("borderless_ready", SHEET, 0.2F, 10.0F, mc -> mc.getWindow().getWidth() == 2560 && mc.getWindow().getHeight() == 1439);
      script.action(
         "check_borderless_static",
         SHEET,
         0.2F,
         (mc, s) -> {
            this.autoGuiSoft = mc.getWindow().getGuiScale();
            int[] sheetSoft = ((CloverStatSheetScreen)mc.gui.screen()).drawn();
            s.log("borderless 2560x1439: autoGui=" + this.autoGuiSoft + " sheet=" + Arrays.toString(sheetSoft));
            HageQa.result(
               s,
               "borderless_sheet_fit",
               Arrays.equals(sheetSoft, new int[]{20, 11, 3}),
               "window=" + Arrays.toString(this.sheetWindow) + " borderless=" + Arrays.toString(sheetSoft)
            );
         }
      );
      script.action("resize_fullscreen_2560x1440", SHEET, 0.2F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440));
      script.waitFor("fullscreen_ready", SHEET, 0.2F, 10.0F, mc -> mc.getWindow().getWidth() == 2560 && mc.getWindow().getHeight() == 1440);
      script.action(
         "ref3_fullscreen_probe",
         SHEET,
         0.3F,
         (mc, s) -> {
            this.autoGuiFullscreen = mc.getWindow().getGuiScale();
            this.sheetFullscreen = ((CloverStatSheetScreen)mc.gui.screen()).drawn();
            s.log(
               "fullscreen 2560x1440: autoGui="
                  + this.autoGuiFullscreen
                  + " (window was "
                  + this.autoGuiWindow
                  + ", soft was "
                  + this.autoGuiSoft
                  + ") sheet="
                  + Arrays.toString(this.sheetFullscreen)
            );
            HageQa.result(
               s,
               "fullscreen_sheet_max_fit",
               Arrays.equals(this.sheetFullscreen, new int[]{20, 12, 3}),
               "window=" + Arrays.toString(this.sheetWindow) + " fullscreen=" + Arrays.toString(this.sheetFullscreen)
            );
         }
      );
      script.capture("ui_ref3_fullscreen", SHEET, 0.3F);
      script.key("close_sheet_for_ref2", SHEET, 0.2F, 256);
      script.command("ref2_fullscreen_chat", GAME, 0.3F, "time set day");
      script.waitFor("ref2_fullscreen_ready", GAME, 0.3F, 8.0F, mc -> mc.gui.screen() == null && BattleMode.on());
      script.action(
         "ref2_fullscreen_probe",
         GAME,
         0.2F,
         (mc, s) -> {
            this.vitalsFullscreen = CloverHudLayers.drawn();
            s.log("fullscreen vitals=" + Arrays.toString(this.vitalsFullscreen) + " vs window=" + Arrays.toString(this.vitalsWindow));
            HageQa.result(
               s,
               "fullscreen_vitals_exact_match",
               Arrays.equals(this.vitalsWindow, this.vitalsFullscreen),
               "window=" + Arrays.toString(this.vitalsWindow) + " fullscreen=" + Arrays.toString(this.vitalsFullscreen)
            );
         }
      );
      script.capture("ui_ref2_fullscreen", GAME, 0.4F);
      script.action(
         "ref1_fullscreen_setup",
         GAME,
         0.2F,
         (mc, s) -> {
            if (BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }

            QuestUiQa.view(churchHearthView());
            QuestUiQa.waypoint(QuestWaypointPayload.NONE);
            Entity hollo = npc(mc, "hollo");
            QuestUiQa.dialogue(
               new QuestDialoguePayload(
                  this.token++,
                  "hollo",
                  hollo == null ? -1 : hollo.getId(),
                  "hollo",
                  "blockclover.prelude.npc.hollo",
                  "blockclover.prelude.dlg.m3_hollo.n1",
                  List.of(new QuestDialoguePayload.Reply(0, "blockclover.prelude.ui.farewell"))
               )
            );
            QuestUiQa.skipReveal();
         }
      );
      script.waitFor("ref1_fullscreen_ready", GAME, 0.3F, 8.0F, mc -> QuestUiQa.talking() && QuestUiQa.trackerShown());
      script.action("ref1_fullscreen_check", GAME, 0.2F, (mc, s) -> {
         CloverTexelFrame f = QuestHud.frame();
         HageQa.result(s, "fullscreen_dialogue_texel_2", f.t() == 2, "t=" + f.t());
      });
      script.capture("ui_ref1_fullscreen", GAME, 0.3F);
      script.action("open_sheet_for_resize_tests", GAME, 0.2F, (mc, s) -> {
         QuestUiQa.endDialogue();
         CloverStatSheetScreen.openQuiet();
      });
      script.waitFor("sheet_open_for_resize", SHEET, 0.2F, 8.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.action("shrink_1280x720", SHEET, 0.2F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720));
      script.waitFor(
         "fit_drop_1280x720",
         SHEET,
         0.2F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 1280 && mc.getWindow().getHeight() == 720 && ((CloverStatSheetScreen)mc.gui.screen()).drawn()[2] == 1
      );
      script.action("check_fit_drop", SHEET, 0.1F, (mc, s) -> {
         int[] d = ((CloverStatSheetScreen)mc.gui.screen()).drawn();
         HageQa.result(s, "fit_drop_to_1_at_720p", d[2] == 1, "drawn=" + Arrays.toString(d));
      });
      script.action("back_to_1440p", SHEET, 0.2F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440));
      script.waitFor("recovered_t3", SHEET, 0.2F, 10.0F, mc -> mc.getWindow().getWidth() == 2560 && ((CloverStatSheetScreen)mc.gui.screen()).drawn()[2] == 3);
      script.action("move_to_4k_monitor", SHEET, 0.2F, (mc, s) -> CloverTexelFrame.setQaMonitorHeight(2160));
      script.waitFor("monitor_4k_t3", SHEET, 0.2F, 6.0F, mc -> ((CloverStatSheetScreen)mc.gui.screen()).drawn()[2] == 3);
      script.action("move_to_720p_monitor", SHEET, 0.2F, (mc, s) -> CloverTexelFrame.setQaMonitorHeight(720));
      script.waitFor("monitor_720p_t3", SHEET, 0.2F, 6.0F, mc -> ((CloverStatSheetScreen)mc.gui.screen()).drawn()[2] == 3);
      script.action("restore_1440p_monitor", SHEET, 0.2F, (mc, s) -> {
         if (this.usingLiveMonitor) {
            CloverTexelFrame.clearQaMonitorHeight();
         } else {
            CloverTexelFrame.setQaMonitorHeight(1440);
         }
      });
      script.waitFor("monitor_restored_t3", SHEET, 0.2F, 6.0F, mc -> ((CloverStatSheetScreen)mc.gui.screen()).drawn()[2] == 3);
      script.action(
         "monitor_move_pass", SHEET, 0.1F, (mc, s) -> HageQa.result(s, "monitor_move_live_update", true, "1440p->4K->720p->1440p at fixed 2560x1440 (t=3)")
      );
      script.action("open_customize", SHEET, 0.2F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1369);
         CustomizeScreen.openEdit();
      });
      script.waitFor(
         "customize_window_ready",
         CUSTOMIZE,
         0.3F,
         12.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen c && c.drawn() && mc.getWindow().getHeight() == 1369
      );
      script.action(
         "customize_check_window",
         CUSTOMIZE,
         0.2F,
         (mc, s) -> {
            CustomizeView v = ((CustomizeScreen)mc.gui.screen()).view();
            int t = v.texel();
            HageQa.result(
               s, "customize_window_840x472_t2", t == 2 && v.sheetW() == 840 && v.sheetH() == 472, "t=" + t + " sheet=" + v.sheetW() + "x" + v.sheetH()
            );
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440);
         }
      );
      script.waitFor(
         "customize_fullscreen_ready",
         CUSTOMIZE,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen c && c.drawn() && mc.getWindow().getHeight() == 1440
      );
      script.action(
         "customize_check_fullscreen",
         CUSTOMIZE,
         0.2F,
         (mc, s) -> {
            CustomizeView v = ((CustomizeScreen)mc.gui.screen()).view();
            int t = v.texel();
            HageQa.result(
               s, "customize_fullscreen_840x472_t3", t == 3 && v.sheetW() == 840 && v.sheetH() == 472, "t=" + t + " sheet=" + v.sheetW() + "x" + v.sheetH()
            );
            mc.gui.setScreen(null);
         }
      );
      script.action("open_farm_screen", GAME, 0.2F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1369);
         ClientAudit.Script.tapKey(mc, ClientFarming.BASKET);
      });
      script.waitFor(
         "farm_window_ready",
         FARM,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof FarmScreen fs && fs.layoutFrame() != null && fs.layoutFrame().height() == 1369
      );
      script.action("farm_resize_fullscreen", FARM, 0.2F, (mc, s) -> {
         CloverTexelFrame lf = ((FarmScreen)mc.gui.screen()).layoutFrame();
         HageQa.result(s, "farm_window_t2", lf != null && lf.t() == 2 && lf.height() == 1369, "layoutFrame=" + lf);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440);
      });
      script.waitFor(
         "farm_fullscreen_ready",
         FARM,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof FarmScreen fs && fs.layoutFrame() != null && fs.layoutFrame().height() == 1440
      );
      script.action("farm_check_fullscreen", FARM, 0.2F, (mc, s) -> {
         CloverTexelFrame lf = ((FarmScreen)mc.gui.screen()).layoutFrame();
         HageQa.result(s, "farm_fullscreen_t3", lf != null && lf.t() == 3 && lf.height() == 1440, "layoutFrame=" + lf);
         mc.gui.setScreen(null);
      });
      script.action("open_camera_setup", GAME, 0.2F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1369);
         mc.gui.setScreen(new CloverCameraSetupScreen(new PauseScreen(true)));
      });
      script.waitFor(
         "camera_window_ready",
         CAMERA,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof CloverCameraSetupScreen cs && cs.layoutFrame() != null && cs.layoutFrame().height() == 1369
      );
      script.action("camera_resize_fullscreen", CAMERA, 0.2F, (mc, s) -> {
         CloverTexelFrame lf = ((CloverCameraSetupScreen)mc.gui.screen()).layoutFrame();
         HageQa.result(s, "camera_setup_window_t2", lf != null && lf.t() == 2 && lf.height() == 1369, "layoutFrame=" + lf);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1440);
      });
      script.waitFor(
         "camera_fullscreen_ready",
         CAMERA,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof CloverCameraSetupScreen cs && cs.layoutFrame() != null && cs.layoutFrame().height() == 1440
      );
      script.action("camera_check_fullscreen", CAMERA, 0.2F, (mc, s) -> {
         CloverTexelFrame lf = ((CloverCameraSetupScreen)mc.gui.screen()).layoutFrame();
         HageQa.result(s, "camera_setup_fullscreen_t3", lf != null && lf.t() == 3 && lf.height() == 1440, "layoutFrame=" + lf);
         mc.gui.setScreen(null);
      });
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         QuestUiQa.endDialogue();
         QuestUiQa.view(QuestView.EMPTY);
         QuestUiQa.waypoint(QuestWaypointPayload.NONE);
         QuestUiQa.hold(false);
         CloverTexelFrame.clearQaMonitorHeight();
         mc.options.guiScale().set(this.savedGuiScale);
         if (this.savedCamera != null) {
            mc.options.setCameraType(this.savedCamera);
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.command("creative", GAME, 0.5F, "gamemode creative @a");
      script.command("remove_npcs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("normal", GAME, 0.5F, "difficulty normal");
      script.done(GAME, 0.8F);
   }

   @Nullable
   private static Entity npc(Minecraft mc, String id) {
      if (mc.level == null) {
         return null;
      } else {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson p && p.npcId().equals(id)) {
               return e;
            }
         }

         return null;
      }
   }

   private static QuestView churchHearthView() {
      QuestView.TrackerView tracker = new QuestView.TrackerView(
         "prelude/m3",
         "blockclover.prelude.q.m3.title",
         "main",
         "s5",
         "blockclover.prelude.q.m3.s5",
         0,
         0,
         "blockclover.prelude.place.orphanage",
         "",
         0,
         "blockclover.prelude.npc.hollo",
         false,
         0,
         false,
         null,
         null,
         null
      );
      return new QuestView(
         true,
         null,
         null,
         false,
         tracker,
         List.of(),
         "blockclover.prelude.month.march",
         1,
         12,
         "morning",
         "blockclover.prelude.period.morning",
         null,
         List.of(),
         false,
         List.of()
      );
   }

   private static QuestView fistsBeforePagesView() {
      QuestView.TrackerView tracker = new QuestView.TrackerView(
         "prelude/m4",
         "blockclover.prelude.q.m4.title",
         "main",
         "s2",
         "blockclover.prelude.q.m4.s2",
         0,
         24,
         "blockclover.prelude.place.yard",
         "",
         0,
         "",
         false,
         0,
         false,
         null,
         null,
         null
      );
      return new QuestView(
         true,
         null,
         null,
         false,
         tracker,
         List.of(),
         "blockclover.prelude.month.march",
         1,
         12,
         "morning",
         "blockclover.prelude.period.morning",
         null,
         List.of(),
         false,
         List.of()
      );
   }
}
