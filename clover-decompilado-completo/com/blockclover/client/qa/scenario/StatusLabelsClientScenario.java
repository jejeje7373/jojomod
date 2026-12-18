package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.stats.ClientStatusLabels;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.TabListOverlapRules;
import com.blockclover.client.ui.hud.TabListRules;
import com.blockclover.stats.StatusLabelRules;
import com.blockclover.stats.StatusLabels;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.Window;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderNameTagEvent.DoRender;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class StatusLabelsClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final String peer = this.role.equals("A") ? "CloverQaB" : "CloverQaA";
   private final String social = this.role.equals("A") ? "devil_mid" : "royal";
   private final boolean toggleOnly = Boolean.parseBoolean(System.getenv("CLOVER_QA_STATUS_TOGGLE_ONLY"));
   private final boolean round3Only = Boolean.parseBoolean(System.getenv("CLOVER_QA_STATUS_ROUND3"));
   private final Path directory = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private static final String SOCIAL_CHAT = "The status label is visible.";
   private static final String SQUAD_CHAT = "Our squad label is visible.";
   private long lastHeadDraw;
   private long lastScoreDraw;
   private Component head;
   private long holdUntil;
   private boolean captureEmptyBackdrop;
   private Objective scoreFixture;
   private Objective previousObjective;
   private Objective belowNameFixture;
   private Objective previousBelowName;
   private final List<PlayerInfo> fixtureRows = new ArrayList<>();
   private final List<PlayerInfo> partialRows = new ArrayList<>();
   private final List<PlayerInfo> crowdRows = new ArrayList<>();
   private final long[] hudDrawsBefore = new long[3];
   private long chatDraws;
   private long chatDrawsBefore;
   private int savedWinW;
   private int savedWinH;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 960L;
   }

   @Override
   public String description() {
      return "Native peer status labels in overhead names, tab and chat";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("title", ANY, 0.0F, 90.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      script.action(
         "connect",
         ANY,
         0.0F,
         (mc, audit) -> ConnectScreen.startConnecting(
            new TitleScreen(),
            mc,
            ServerAddress.parseString(System.getProperty("blockclover.qa.server")),
            new ServerData("Clover labels QA", System.getProperty("blockclover.qa.server"), Type.OTHER),
            false,
            null
         )
      );
      if (this.role.equals("C")) {
         script.waitFor(
            "joined_as_devil_subject",
            ANY,
            0.0F,
            180.0F,
            mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer() && mc.player.getGameProfile().name().equals("CloverQaC")
         );
         script.waitFor("photographed_by_both_clients", ANY, 0.0F, 330.0F, mc -> Files.exists(this.directory.resolve("gallery_complete")));
         this.signal(script, "done");
         script.done(ANY, 0.1F);
      } else {
         script.waitFor(
            "dedicated_peer",
            ANY,
            0.0F,
            180.0F,
            mc -> mc.player != null
               && mc.level != null
               && !mc.hasSingleplayerServer()
               && Files.exists(this.directory.resolve("staged"))
               && this.other(mc) != null
               && this.social.equals(StatusLabels.id(this.other(mc)))
         );
         script.action(
            "camera",
            ANY,
            0.0F,
            (mc, audit) -> {
               mc.gui.setScreen(null);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               mc.options.fov().set(55);
               if (mc.gui.hud.isHidden()) {
                  mc.gui.hud.toggle();
               }

               CloverClientConfig.saveStatusLabels(true);
               this.observeHeadLabels();
               this.registerBackdropHook();
               NeoForge.EVENT_BUS.addListener(event -> {
                  if (VanillaGuiLayers.CHAT.equals(event.getName())) {
                     this.chatDraws++;
                  }
               });
               mc.player.setYRot(this.role.equals("A") ? -90.0F : 90.0F);
               mc.player.yRotO = mc.player.getYRot();
               mc.player.setXRot(2.0F);
               mc.player.xRotO = 2.0F;
               mc.gui.hud.getChat().clearMessages(true);
               int[] letters = "abcdeghjnopqrsuyz".chars().toArray();

               for (int letter : letters) {
                  audit.log("Minecraft Font.width(" + (char)letter + ") = " + mc.font.width(Character.toString(letter)));
               }

               audit.log(
                  "Minecraft Font.width(Wizard_King_2026) = "
                     + mc.font.width("Wizard_King_2026")
                     + ", Font.width(MWMWMWMWMWMWMWMW) = "
                     + mc.font.width("MWMWMWMWMWMWMWMW")
               );
               audit.log("Role " + this.role + " peer " + this.peer + " label " + this.social + " shader pack active " + CharacterOutline.shaderPackInUse());
            }
         );
         script.check("expected_shader_state", ANY, 0.0F, mc -> CharacterOutline.shaderPackInUse() == this.role.equals("B"));
         this.settle(script, "peer_settled", 1400);
         this.signal(script, "ready");
         this.waitForPeer(script, "ready");
         script.action("peer_chat", ANY, 0.0F, (mc, audit) -> mc.getConnection().sendChat("The status label is visible."));
         script.waitFor("chat_delivered_with_peer_glyph", ANY, 0.0F, 15.0F, mc -> this.chatCorrect(mc, this.social, "The status label is visible.", true));
         script.check("tab_peer_glyph", ANY, 0.0F, mc -> this.tabCorrect(mc, this.social, true));
         script.waitFor(
            "active_remote_head_glyph",
            ANY,
            0.0F,
            10.0F,
            mc -> System.nanoTime() - this.lastHeadDraw < 750000000L && this.head != null && glyphCount(this.head.getVisualOrderText(), this.social) == 1
         );
         if (this.toggleOnly) {
            script.action("toggle_fixture_scale", ANY, 0.0F, (mc, audit) -> {
               mc.options.guiScale().set(3);
               mc.resizeGui();
            });
            this.verifyToggledPoses(script);
            this.signal(script, "done");
            script.done(ANY, 0.2F);
         } else {
            for (int scale : this.round3Only ? List.of(2, 3) : List.of(1, 2, 3)) {
               script.action("scale_" + scale, ANY, 0.0F, (mc, audit) -> {
                  mc.gui.toastManager().clear();
                  mc.options.guiScale().set(scale);
                  mc.resizeGui();
                  audit.log("Requested GUI scale " + scale + ", active scale " + mc.getWindow().getGuiScale());
               });
               if (!this.round3Only) {
                  this.settle(script, "draw_head_" + scale, 400);
                  script.capture(this.role + "_head_chat_scale_" + scale, ANY, 0.7F);
               }

               script.action("tab_down_" + scale, ANY, 0.0F, (mc, audit) -> {
                  mc.options.keyPlayerList.setDown(true);
                  System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
               });
               this.settle(script, "draw_tab_" + scale, 350);
               script.check(
                  "two_player_tab_keeps_hud_" + scale,
                  ANY,
                  0.0F,
                  mc -> CloverHudLayers.DRAWS[0] > this.hudDrawsBefore[0] && CloverHudLayers.DRAWS[2] > this.hudDrawsBefore[2]
               );
               script.capture(this.role + "_tab_scale_" + scale, ANY, 0.4F);
               script.action("tab_up_" + scale, ANY, 0.0F, (mc, audit) -> mc.options.keyPlayerList.setDown(false));
            }

            script.action(
               "partial_tab",
               ANY,
               0.0F,
               (mc, audit) -> {
                  mc.gui.toastManager().clear();
                  this.partialRows.clear();

                  for (int i = 0; i < 20; i++) {
                     String name = i == 0 ? "Knight_123456" : "Knight" + (i + 1);
                     PlayerInfo info = new PlayerInfo(
                        new GameProfile(UUID.nameUUIDFromBytes(("qa-partial-" + name).getBytes(StandardCharsets.UTF_8)), name), false
                     );
                     info.setTabListDisplayName(StatusLabels.prefix("royal").append(Component.literal(name)));
                     this.partialRows.add(info);
                  }

                  mc.getConnection().getListedOnlinePlayers().addAll(this.partialRows);
                  mc.gui.hud.getTabList().setFooter(Component.literal(partialFooter(mc)));
                  mc.options.keyPlayerList.setDown(true);
               }
            );
            this.settle(script, "partial_tab_open", 200);
            script.action("partial_tab_sample", ANY, 0.0F, (mc, audit) -> {
               System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
               audit.log("Partial Tab " + tabPieces(mc));
            });
            this.settle(script, "partial_tab_draw", 350);
            script.check("partial_tab_hides_only_overlapped_vitals", ANY, 0.0F, mc -> this.tabCase(mc, true, false));
            script.capture(this.role + "_partial_tab", ANY, 0.0F);
            script.action("dismiss_partial_tab", ANY, 0.0F, (mc, audit) -> {
               mc.options.keyPlayerList.setDown(false);
               mc.gui.hud.getTabList().setFooter(null);
               mc.getConnection().getListedOnlinePlayers().removeAll(this.partialRows);
               this.partialRows.clear();
            });
            script.action(
               "narrow_tab",
               ANY,
               0.0F,
               (mc, audit) -> {
                  mc.gui.toastManager().clear();
                  Font font = mc.font;
                  this.fixtureRows.clear();

                  for (int i = 0; i < 39; i++) {
                     String name = i == 0 ? "Wizard_King_2026" : (i == 1 ? "MWMWMWMWMWMWMWMW" : "Knight" + (i + 1));
                     String label = i < 2 ? "coral_peacock" : "royal";
                     PlayerInfo info = new PlayerInfo(
                        new GameProfile(UUID.nameUUIDFromBytes(("qa-status-" + name).getBytes(StandardCharsets.UTF_8)), name), false
                     );
                     info.setTabListDisplayName(StatusLabels.prefix(label).append(Component.literal(name)));
                     this.fixtureRows.add(info);
                  }

                  mc.getConnection().getListedOnlinePlayers().addAll(this.fixtureRows);
                  mc.options.keyPlayerList.setDown(true);
                  boolean showHead = mc.getConnection().onlineMode();
                  int slotWidth = (mc.getWindow().getGuiScaledWidth() - 50) / 3;
                  PlayerInfo qaA = mc.getConnection().getPlayerInfo("CloverQaA");
                  PlayerInfo qaB = mc.getConnection().getPlayerInfo("CloverQaB");
                  if (qaA != null && qaB != null) {
                     Component drawnA = mc.gui.hud.getTabList().getNameForDisplay(qaA);
                     Component drawnB = mc.gui.hud.getTabList().getNameForDisplay(qaB);
                     Component fitA = ClientStatusLabels.fitTabName(drawnA, slotWidth, showHead, 0, font);
                     Component fitB = ClientStatusLabels.fitTabName(drawnB, slotWidth, showHead, 0, font);
                     audit.log(
                        "Crowded 3-col slotWidth="
                           + slotWidth
                           + " showHead="
                           + showHead
                           + ": CloverQaA width="
                           + font.width(drawnA)
                           + " kept="
                           + (fitA == drawnA)
                           + ", CloverQaB width="
                           + font.width(drawnB)
                           + " kept="
                           + (fitB == drawnB)
                     );
                     if (!showHead && slotWidth == 125 && fitA != drawnA) {
                        audit.fail("CloverQaA with ROYAL (" + font.width(drawnA) + "px) must keep badge in 125px offline slot");
                     }

                     if (!showHead && slotWidth == 125 && !fitB.getString().equals("CloverQaB")) {
                        audit.fail("CloverQaB with ARCHFIEND (" + font.width(drawnB) + "px) overflows 114px ping start and must drop badge");
                     }
                  }

                  for (int i = 0; i < 2; i++) {
                     Component drawn = mc.gui.hud.getTabList().getNameForDisplay(this.fixtureRows.get(i));
                     Component fit = ClientStatusLabels.fitTabName(drawn, 188, true, 0, font);
                     String name = this.fixtureRows.get(i).getProfile().name();
                     audit.log(
                        "With reserved head and ping, 188px slot: "
                           + name
                           + " full "
                           + font.width(drawn)
                           + " fitted "
                           + font.width(fit)
                           + ", 166px available. Open tab shows 41 rows."
                     );
                     if (!fit.getString().equals(name)) {
                        audit.fail("Overflow badge should yield to full name " + name);
                     }

                     for (boolean headFlag : List.of(false, true)) {
                        int headReserve = headFlag ? 9 : 0;
                        int exactColumn = font.width(drawn) + headReserve + 13;
                        Component exact = ClientStatusLabels.fitTabName(drawn, exactColumn, headFlag, 0, font);
                        Component overflow = ClientStatusLabels.fitTabName(drawn, exactColumn - 1, headFlag, 0, font);
                        int objectiveWidth = font.width(" ") + font.width("100");
                        Component withObjective = ClientStatusLabels.fitTabName(drawn, exactColumn + objectiveWidth, headFlag, objectiveWidth, font);
                        Component objectiveOverflow = ClientStatusLabels.fitTabName(drawn, exactColumn + objectiveWidth - 1, headFlag, objectiveWidth, font);
                        if (exact != drawn || withObjective != drawn || !name.equals(overflow.getString()) || !name.equals(objectiveOverflow.getString())) {
                           audit.fail("Native column fit failed at 1px boundary (showHead=" + headFlag + ") for " + name);
                        }
                     }
                  }

                  if (font.width("Wizard_King_2026") != 88) {
                     audit.fail("Unexpected default font width for Wizard_King_2026");
                  }
               }
            );
            this.settle(script, "narrow_tab_open", 200);
            script.action("narrow_tab_sample", ANY, 0.0F, (mc, audit) -> {
               System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
               audit.log("Narrow Tab " + tabPieces(mc));
            });
            this.settle(script, "draw_narrow_tab", 350);
            script.check("narrow_tab_keeps_clear_corners", ANY, 0.0F, mc -> this.tabCase(mc, false, false));
            script.capture(this.role + "_narrow_tab", ANY, 0.0F);
            script.action(
               "crowded_tab",
               ANY,
               0.0F,
               (mc, audit) -> {
                  this.crowdRows.clear();

                  for (int i = 0; i < 260; i++) {
                     String name = "Squire" + (i + 1);
                     this.crowdRows
                        .add(new PlayerInfo(new GameProfile(UUID.nameUUIDFromBytes(("qa-crowd-" + name).getBytes(StandardCharsets.UTF_8)), name), false));
                  }

                  mc.getConnection().getListedOnlinePlayers().addAll(this.crowdRows);
               }
            );
            this.settle(script, "crowded_tab_open", 200);
            script.action("crowded_tab_sample", ANY, 0.0F, (mc, audit) -> {
               System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
               audit.log("Crowded Tab " + tabPieces(mc));
            });
            this.settle(script, "draw_crowded_tab", 350);
            script.check("crowded_tab_hides_both_overlapped_corners", ANY, 0.0F, mc -> this.tabCase(mc, true, true));
            script.capture(this.role + "_crowded_tab", ANY, 0.0F);
            script.action("dismiss_crowded_rows", ANY, 0.0F, (mc, audit) -> {
               mc.getConnection().getListedOnlinePlayers().removeAll(this.crowdRows);
               this.crowdRows.clear();
            });
            script.action(
               "show_tab_objective",
               ANY,
               0.0F,
               (mc, audit) -> {
                  Scoreboard scoreboard = mc.level.getScoreboard();
                  this.previousObjective = scoreboard.getDisplayObjective(DisplaySlot.LIST);
                  this.scoreFixture = scoreboard.addObjective(
                     "status_qa", ObjectiveCriteria.DUMMY, Component.literal("QA score"), RenderType.INTEGER, false, null
                  );

                  for (PlayerInfo row : mc.getConnection().getListedOnlinePlayers()) {
                     scoreboard.getOrCreatePlayerScore(ScoreHolder.fromGameProfile(row.getProfile()), this.scoreFixture).set(100);
                  }

                  scoreboard.setDisplayObjective(DisplaySlot.LIST, this.scoreFixture);
               }
            );
            this.settle(script, "draw_narrow_score_tab", 500);
            script.capture(this.role + "_narrow_score_tab", ANY, 0.0F);
            script.action("dismiss_narrow_tab", ANY, 0.0F, (mc, audit) -> {
               mc.options.keyPlayerList.setDown(false);
               Scoreboard scoreboard = mc.level.getScoreboard();
               scoreboard.removeObjective(this.scoreFixture);
               scoreboard.setDisplayObjective(DisplaySlot.LIST, this.previousObjective);
               mc.getConnection().getListedOnlinePlayers().removeAll(this.fixtureRows);
               this.fixtureRows.clear();
            });
            if (this.round3Only) {
               script.action("resize_1080p", ANY, 0.0F, (mc, audit) -> {
                  mc.gui.toastManager().clear();
                  Window w = mc.getWindow();
                  this.savedWinW = w.getScreenWidth();
                  this.savedWinH = w.getScreenHeight();
                  GLFW.glfwSetWindowSize(w.handle(), 1920, 1080);
                  if (mc.getConnection() != null) {
                     mc.getConnection().sendChat("The status label is visible.");
                  }
               });
               script.waitFor(
                  "window_1080p", ANY, 0.0F, 10.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080 && !CloverHudLayers.covered()
               );
               script.action("world_1080p_sample", ANY, 0.0F, (mc, audit) -> this.chatDrawsBefore = this.chatDraws);
               this.settle(script, "world_1080p_settled", 400);
               script.check("world_chat_draws_1080p", ANY, 0.0F, mc -> this.chatDraws > this.chatDrawsBefore);
               script.capture(this.role + "_world_1080p", ANY, 0.0F);
               script.action("open_customize_1080p", ANY, 0.0F, (mc, audit) -> {
                  mc.gui.toastManager().clear();
                  CustomizeScreen.openEdit();
                  if (!(mc.gui.screen() instanceof CustomizeScreen)) {
                     mc.gui.setScreen(CustomizeScreen.start());
                  }
               });
               script.waitFor(
                  "customize_1080p_drawn",
                  ANY,
                  0.0F,
                  30.0F,
                  mc -> mc.gui.screen() instanceof CustomizeScreen screen && screen.drawn() && CloverHudLayers.covered()
               );
               script.action("customize_1080p_sample", ANY, 0.0F, (mc, audit) -> {
                  System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
                  this.chatDrawsBefore = this.chatDraws;
               });
               this.settle(script, "customize_1080p_settled", 450);
               script.check(
                  "customize_screen_covers_hud_and_chat_1080p",
                  ANY,
                  0.0F,
                  mc -> CloverHudLayers.covered()
                     && CloverHudLayers.DRAWS[0] == this.hudDrawsBefore[0]
                     && CloverHudLayers.DRAWS[1] == this.hudDrawsBefore[1]
                     && CloverHudLayers.DRAWS[2] == this.hudDrawsBefore[2]
                     && this.chatDraws == this.chatDrawsBefore
               );
               script.capture(this.role + "_customize_1080p", ANY, 0.0F);
               if (this.role.equals("A")) {
                  script.action("resize_customize_4k", ANY, 0.0F, (mc, audit) -> {
                     CloverTexelFrame.setQaMonitorHeight(2160);
                     GLFW.glfwSetWindowSize(mc.getWindow().handle(), 3840, 2160);
                  });
                  script.waitFor(
                     "customize_4k_drawn",
                     ANY,
                     0.0F,
                     15.0F,
                     mc -> mc.getWindow().getWidth() >= 3800
                        && mc.getWindow().getHeight() >= 2000
                        && mc.gui.screen() instanceof CustomizeScreen screen
                        && screen.drawn()
                        && screen.view().texel() == 4
                        && CloverHudLayers.covered()
                  );
                  script.action(
                     "customize_4k_sample",
                     ANY,
                     0.0F,
                     (mc, audit) -> {
                        Window w = mc.getWindow();
                        System.arraycopy(CloverHudLayers.DRAWS, 0, this.hudDrawsBefore, 0, 3);
                        this.chatDrawsBefore = this.chatDraws;
                        audit.log(
                           "4K CustomizeScreen window=" + w.getWidth() + "x" + w.getHeight() + " texel=" + ((CustomizeScreen)mc.gui.screen()).view().texel()
                        );
                     }
                  );
                  this.settle(script, "customize_4k_settled", 450);
                  script.check(
                     "customize_screen_covers_hud_and_chat_4k",
                     ANY,
                     0.0F,
                     mc -> CloverHudLayers.covered()
                        && CloverHudLayers.DRAWS[0] == this.hudDrawsBefore[0]
                        && CloverHudLayers.DRAWS[1] == this.hudDrawsBefore[1]
                        && CloverHudLayers.DRAWS[2] == this.hudDrawsBefore[2]
                        && this.chatDraws == this.chatDrawsBefore
                  );
                  script.capture("A_customize_4k", ANY, 0.0F);
               }

               script.action("close_customize", ANY, 0.0F, (mc, audit) -> {
                  this.chatDrawsBefore = this.chatDraws;
                  mc.gui.setScreen(null);
                  CloverTexelFrame.clearQaMonitorHeight();
                  GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWinW, this.savedWinH);
               });
               script.waitFor(
                  "customize_closed_and_chat_resumes",
                  ANY,
                  0.0F,
                  10.0F,
                  mc -> !CloverHudLayers.covered()
                     && this.chatDraws > this.chatDrawsBefore
                     && mc.getWindow().getScreenWidth() == this.savedWinW
                     && mc.getWindow().getScreenHeight() == this.savedWinH
               );
               this.signal(script, "round3_done");
               this.waitForPeer(script, "round3_done");
               this.signal(script, "done");
               script.done(ANY, 0.2F);
            } else {
               script.action(
                  "show_below_name_score",
                  ANY,
                  0.0F,
                  (mc, audit) -> {
                     Scoreboard scoreboard = mc.level.getScoreboard();
                     this.previousBelowName = scoreboard.getDisplayObjective(DisplaySlot.BELOW_NAME);
                     this.belowNameFixture = scoreboard.addObjective(
                        "status_qa_below", ObjectiveCriteria.DUMMY, Component.literal("Power"), RenderType.INTEGER, false, null
                     );
                     Player target = this.other(mc);
                     if (target != null) {
                        scoreboard.getOrCreatePlayerScore(ScoreHolder.fromGameProfile(target.getGameProfile()), this.belowNameFixture).set(45);
                     }

                     scoreboard.setDisplayObjective(DisplaySlot.BELOW_NAME, this.belowNameFixture);
                  }
               );
               script.waitFor("below_name_score_drawn", ANY, 0.0F, 10.0F, mc -> System.nanoTime() - this.lastScoreDraw < 750000000L);
               this.settle(script, "draw_below_name", 400);
               script.capture(this.role + "_below_name", ANY, 0.0F);
               script.action("dismiss_below_name_score", ANY, 0.0F, (mc, audit) -> {
                  Scoreboard scoreboard = mc.level.getScoreboard();
                  scoreboard.removeObjective(this.belowNameFixture);
                  scoreboard.setDisplayObjective(DisplaySlot.BELOW_NAME, this.previousBelowName);
               });
               this.verifyToggledPoses(script);
               this.signal(script, "social");
               script.waitFor("remote_ghost_pose", ANY, 0.0F, 25.0F, mc -> this.other(mc) != null && ClientFightGroups.hasGhost(this.other(mc).getId()));
               this.settle(script, "draw_ghost", 1000);
               script.capture(this.role + "_anonymous_ghost", ANY, 0.4F);
               script.check("no_head_or_name_while_ghosted", ANY, 0.0F, mc -> System.nanoTime() - this.lastHeadDraw >= 750000000L);
               this.signal(script, "ghost");
               script.waitFor("squad_sync", ANY, 0.0F, 20.0F, mc -> this.other(mc) != null && "black_bulls".equals(StatusLabels.id(this.other(mc))));
               script.action("squad_chat", ANY, 0.0F, (mc, audit) -> mc.getConnection().sendChat("Our squad label is visible."));
               script.waitFor("squad_chat_glyph", ANY, 0.0F, 15.0F, mc -> this.chatCorrect(mc, "black_bulls", "Our squad label is visible.", true));
               script.check("squad_tab_glyph", ANY, 0.0F, mc -> this.tabCorrect(mc, "black_bulls", true));
               this.settle(script, "draw_squad", 450);
               script.waitFor(
                  "squad_nameplate_draw",
                  ANY,
                  0.0F,
                  10.0F,
                  mc -> System.nanoTime() - this.lastHeadDraw < 750000000L
                     && this.head != null
                     && glyphCount(this.head.getVisualOrderText(), "black_bulls") == 1
               );
               script.capture(this.role + "_squad_head_chat", ANY, 0.5F);
               script.action("squad_tab_down", ANY, 0.0F, (mc, audit) -> mc.options.keyPlayerList.setDown(true));
               this.settle(script, "draw_squad_tab", 300);
               script.capture(this.role + "_squad_tab", ANY, 0.4F);
               this.signal(script, "observed");
               this.waitForPeer(script, "observed");
               script.action("gallery_camera", ANY, 0.0F, (mc, audit) -> {
                  mc.options.keyPlayerList.setDown(false);
                  mc.options.guiScale().set(2);
                  mc.resizeGui();
                  mc.gui.hud.getChat().clearMessages(true);
               });

               for (int view = 0; view < 4; view++) {
                  int stage = (this.role.equals("A") ? 0 : 4) + view;
                  int distance = view % 2 == 0 ? 6 : 18;
                  String lighting = view < 2 ? "day" : "night";
                  script.waitFor("gallery_" + stage, ANY, 0.0F, 360.0F, mc -> this.galleryReady(mc, stage, distance));
                  script.action(
                     "face_gallery_" + stage,
                     ANY,
                     0.0F,
                     (mc, audit) -> {
                        mc.player.setYRot(0.0F);
                        mc.player.yRotO = 0.0F;
                        mc.player.setXRot(-3.0F);
                        mc.player.xRotO = -3.0F;
                        audit.log(
                           "Observer "
                              + this.role
                              + " sees real peers "
                              + this.peer
                              + " (witch, Royal) and CloverQaC (devil, Archfiend) at "
                              + distance
                              + " blocks of camera depth in "
                              + lighting
                              + " light"
                        );
                     }
                  );
                  this.settle(script, "gallery_settled_" + stage, 2200);
                  script.capture(this.role + "_pair_" + lighting + "_" + distance + "m", ANY, 0.0F);
                  script.action("hide_labels_for_silhouette_" + stage, ANY, 0.2F, (mc, audit) -> mc.gui.hud.toggle());
                  this.settle(script, "silhouette_settled_" + stage, 450);
                  script.capture(this.role + "_silhouette_" + lighting + "_" + distance + "m", ANY, 0.0F);
                  script.action("hide_subjects_for_backdrop_" + stage, ANY, 0.2F, (mc, audit) -> this.captureEmptyBackdrop = true);
                  this.settle(script, "backdrop_settled_" + stage, 700);
                  script.capture(this.role + "_backdrop_" + lighting + "_" + distance + "m", ANY, 0.0F);
                  script.action("restore_labels_" + stage, ANY, 0.2F, (mc, audit) -> {
                     this.captureEmptyBackdrop = false;
                     mc.gui.hud.toggle();
                  });
                  script.action("gallery_captured_" + stage, ANY, 0.3F, (mc, audit) -> Files.writeString(this.directory.resolve("captured_" + stage), "ok"));
               }

               script.waitFor("both_galleries", ANY, 0.0F, 300.0F, mc -> Files.exists(this.directory.resolve("gallery_complete")));
               this.signal(script, "done");
               script.done(ANY, 0.1F);
            }
         }
      }
   }

   private void registerBackdropHook() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (this.captureEmptyBackdrop) {
            event.setCanceled(true);
         }
      });
   }

   private void verifyToggledPoses(ClientAudit.Script script) {
      for (boolean crouched : List.of(false, true)) {
         String stance = crouched ? "crouched" : "standing";
         script.action(stance + "_keys", ANY, 0.0F, (mc, audit) -> {
            mc.options.keyPlayerList.setDown(false);
            mc.options.keyShift.setDown(crouched);
            CloverClientConfig.saveStatusLabels(true);
         });
         script.waitFor(stance + "_peer_and_observer", ANY, 0.0F, 20.0F, mc -> this.poseMatches(mc, crouched));
         this.settle(script, stance + "_settled", 900);
         this.signal(script, stance + "_ready");
         this.waitForPeer(script, stance + "_ready");
         script.action(stance + "_on_position", ANY, 0.0F, (mc, audit) -> this.recordPose(mc, audit, stance + "_on", crouched));
         script.capture(this.role + "_" + (crouched ? "crouched" : "standing_on"), ANY, 0.0F);
         script.action(stance + "_toggle_off", ANY, 0.15F, (mc, audit) -> CloverClientConfig.saveStatusLabels(false));
         this.settle(script, stance + "_off_drawn", 200);
         script.action(stance + "_off_position", ANY, 0.0F, (mc, audit) -> this.recordPose(mc, audit, stance + "_off", crouched));
         script.capture(this.role + "_" + (crouched ? "crouched_off" : "head_off"), ANY, 0.0F);
         script.check(stance + "_remote_head_disabled", ANY, 0.0F, mc -> this.head == null || System.nanoTime() - this.lastHeadDraw >= 750000000L);
         script.action(stance + "_hide_hud", ANY, 0.2F, (mc, audit) -> mc.gui.hud.toggle());
         this.settle(script, stance + "_hud_hidden", 300);
         script.capture(this.role + "_" + stance + "_silhouette", ANY, 0.0F);
         script.action(stance + "_hide_subject", ANY, 0.2F, (mc, audit) -> this.captureEmptyBackdrop = true);
         this.settle(script, stance + "_backdrop_settled", 650);
         script.capture(this.role + "_" + stance + "_backdrop", ANY, 0.0F);
         script.action(stance + "_restore_subject", ANY, 0.2F, (mc, audit) -> {
            this.captureEmptyBackdrop = false;
            mc.gui.hud.toggle();
         });
         if (!crouched) {
            script.check("existing_chat_becomes_plain", ANY, 0.0F, mc -> this.chatCorrect(mc, this.social, "The status label is visible.", false));
            script.check("tab_peer_becomes_plain", ANY, 0.0F, mc -> this.tabCorrect(mc, this.social, false));
            script.action("tab_off_down", ANY, 0.0F, (mc, audit) -> mc.options.keyPlayerList.setDown(true));
            this.settle(script, "draw_off_tab", 400);
            script.capture(this.role + "_tab_off", ANY, 0.0F);
            script.action("tab_off_up", ANY, 0.15F, (mc, audit) -> mc.options.keyPlayerList.setDown(false));
         }

         this.signal(script, stance + "_captures_complete");
         this.waitForPeer(script, stance + "_captures_complete");
      }

      script.action("stand_and_restore", ANY, 0.0F, (mc, audit) -> {
         mc.options.keyShift.setDown(false);
         CloverClientConfig.saveStatusLabels(true);
      });
   }

   private boolean poseMatches(Minecraft mc, boolean crouched) {
      Player subject = this.other(mc);
      return subject != null
         && mc.player != null
         && mc.player.isCrouching() == crouched
         && subject.isCrouching() == crouched
         && subject.isShiftKeyDown() == crouched
         && mc.player.isShiftKeyDown() == crouched;
   }

   private void recordPose(Minecraft mc, ClientAudit.Script audit, String name, boolean crouched) {
      if (!this.poseMatches(mc, crouched)) {
         audit.fail("Stance changed before " + name);
      }

      audit.log(
         name
            + " viewer feet="
            + mc.player.position()
            + " eye="
            + mc.player.getEyePosition()
            + " yaw="
            + mc.player.getYRot()
            + " pitch="
            + mc.player.getXRot()
            + " peer feet="
            + this.other(mc).position()
            + " peer crouched="
            + this.other(mc).isCrouching()
            + " labels="
            + CloverClientConfig.statusLabels()
      );
   }

   private void observeHeadLabels() throws ReflectiveOperationException {
      Field field = ClientStatusLabels.class.getDeclaredField("HEAD_LABEL");
      field.setAccessible(true);
      ContextKey<Component> labelKey = (ContextKey<Component>)field.get(null);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, DoRender.class, event -> {
         EntityRenderState state = event.getEntityRenderState();
         if (event.getContent() == state.scoreText && event.getContent().getString().contains("Power") && event.isCanceled()) {
            this.lastScoreDraw = System.nanoTime();
         } else if (event.getContent().getString().contains(this.peer)) {
            this.lastHeadDraw = System.nanoTime();
            this.head = (Component)state.getRenderData(labelKey);
         }
      });
   }

   private boolean galleryReady(Minecraft mc, int stage, int distance) {
      if (Files.exists(this.directory.resolve("gallery_" + stage)) && mc.level != null && mc.player != null) {
         Player witch = this.other(mc);
         AbstractClientPlayer devil = mc.level.players().stream().filter(p -> p.getGameProfile().name().equals("CloverQaC")).findFirst().orElse(null);
         return witch != null
            && devil != null
            && Math.abs(mc.player.getZ() - (8.5 - distance)) < 0.1
            && Math.abs(witch.getX() - 9.85) < 0.1
            && Math.abs(devil.getX() - 7.15) < 0.1
            && ClientAppearances.race(witch.getUUID()).equals("witch")
            && ClientAppearances.race(devil.getUUID()).equals("devil")
            && StatusLabels.id(witch).equals("royal")
            && StatusLabels.id(devil).equals("devil_mid");
      } else {
         return false;
      }
   }

   private Player other(Minecraft mc) {
      return mc.level.players().stream().filter(p -> p.getGameProfile().name().equals(this.peer)).findFirst().orElse(null);
   }

   private boolean tabCorrect(Minecraft mc, String label, boolean on) {
      PlayerInfo info = mc.getConnection().getPlayerInfo(this.peer);
      if (info == null) {
         return false;
      } else {
         Component drawn = mc.gui.hud.getTabList().getNameForDisplay(info);
         return drawn.getString().contains(this.peer) && glyphCount(drawn.getVisualOrderText(), label) == (on ? 1 : 0) && !drawn.getString().contains("[");
      }
   }

   private static int glyphCount(FormattedCharSequence text, String label) {
      int[] count = new int[]{0};
      text.accept((index, style, code) -> {
         if (code == StatusLabelRules.codePoint(label) && StatusLabels.FONT.equals(style.getFont())) {
            count[0]++;
         }

         return true;
      });
      return count[0];
   }

   private boolean chatCorrect(Minecraft mc, String label, String message, boolean on) {
      try {
         Field field = ChatComponent.class.getDeclaredField("allMessages");
         field.setAccessible(true);
         List<GuiMessage> history = (List<GuiMessage>)field.get(mc.gui.hud.getChat());
         return history.stream()
            .filter(m -> m.content().getString().contains(this.peer) && m.content().getString().contains(message))
            .anyMatch(
               m -> m.content().getString().contains("[" + StatusLabelRules.word(label) + "]")
                  && m.splitLines(mc.font, 700).stream().mapToInt(line -> glyphCount(line, label)).sum() == (on ? 1 : 0)
            );
      } catch (ReflectiveOperationException var7) {
         throw new IllegalStateException("Could not read the Minecraft chat history", var7);
      }
   }

   private void settle(ClientAudit.Script script, String name, int milliseconds) {
      script.action(name + "_start", ANY, 0.0F, (mc, audit) -> this.holdUntil = System.nanoTime() + milliseconds * 1000000L);
      script.waitFor(name, ANY, 0.0F, 10.0F, mc -> System.nanoTime() >= this.holdUntil);
   }

   private void signal(ClientAudit.Script script, String name) {
      script.action("signal_" + name, ANY, 0.0F, (mc, audit) -> {
         try {
            Files.writeString(this.directory.resolve(this.role + "_" + name), "ok");
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      });
   }

   private void waitForPeer(ClientAudit.Script script, String name) {
      script.waitFor("peer_" + name, ANY, 0.0F, 90.0F, mc -> {
         if (Files.exists(this.directory.resolve("failure.txt"))) {
            throw new IllegalStateException("Server status label audit failed");
         } else {
            return Files.exists(this.directory.resolve((this.role.equals("A") ? "B" : "A") + "_" + name));
         }
      });
   }

   private static TabListOverlapRules.RectPx[] tabRects(Minecraft mc) {
      CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
      int t = f.t();
      CloverHudLayers.Rect v = CloverHudLayers.vitalsRect();
      PartyFramesLayout.Rect q = QuestHud.trackerRectTexels(f);
      return new TabListOverlapRules.RectPx[]{
         CloverHudLayers.tabListBoundsPx(),
         new TabListOverlapRules.RectPx(v.x() * t, v.y() * t, (v.x() + v.w()) * t, (v.y() + v.h()) * t),
         q == null ? null : new TabListOverlapRules.RectPx(q.x() * t, q.y() * t, q.right() * t, q.bottom() * t)
      };
   }

   private static String tabPieces(Minecraft mc) {
      TabListOverlapRules.RectPx[] r = tabRects(mc);
      return "bounds px=" + r[0] + " vitals px=" + r[1] + " tracker px=" + r[2];
   }

   private boolean tabCase(Minecraft mc, boolean vitalsUnder, boolean trackerUnder) {
      TabListOverlapRules.RectPx[] r = tabRects(mc);
      if (r[0] != null && r[2] != null) {
         boolean overV = TabListOverlapRules.overlaps(r[0], r[1]);
         boolean overT = TabListOverlapRules.overlaps(r[0], r[2]);
         boolean drewV = CloverHudLayers.DRAWS[0] > this.hudDrawsBefore[0];
         boolean drewT = CloverHudLayers.DRAWS[2] > this.hudDrawsBefore[2];
         return overV == vitalsUnder && overT == trackerUnder && drewV != overV && drewT != overT;
      } else {
         return false;
      }
   }

   private static String partialFooter(Minecraft mc) {
      TabListOverlapRules.RectPx[] r = tabRects(mc);
      int t = CloverTexelFrame.of(mc.getWindow()).t();
      int target = r[2] == null ? 0 : r[2].left() / t - r[1].right() / t;
      TabListRules.ForeignWidth fw = cp -> Math.max(1, mc.font.width(Character.toString(cp)));
      StringBuilder sb = new StringBuilder();

      while (TabListRules.widthOf(sb.toString(), "text", fw) + 14 + 4 < target) {
         sb.append('=');
      }

      return sb.toString();
   }
}
