package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ChatComponent.State;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.ClickEvent.SuggestCommand;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class ReccaFieldChatScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m2";
   private static final String CHAT_WORD = "Reply";
   private static final String SUGGESTION = "Field chat receipt";
   private static final Class<?> WORLD = ClientAudit.InGame.class;
   private static final Class<?> LEVEL = ClientAudit.InLevel.class;
   private int width;
   private int height;
   private int scale;
   private int token;
   private ResourceKey<Level> dimension;
   private Vec3 position;
   private float yaw;
   private float pitch;
   private GameType mode;
   private CameraType camera;
   private PlayerStats stats;
   private CeremonyProgress ceremony;
   private String story;
   private State savedChat;
   private volatile int[] linkTexels;
   private boolean echoed;
   private final Consumer<ClientChatReceivedEvent> onChat = event -> {
      if (event.getMessage().getString().endsWith("Field chat receipt")) {
         this.echoed = true;
      }
   };

   @Override
   public String description() {
      return "March M2 Recca field dialogue, farm and quest HUD with focused vanilla chat";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("daylight", WORLD, 0.0F, "execute in blockclover:hage run time set day");
      s.action("enter_first_southern_field", WORLD, 0.0F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.savedChat = mc.gui.hud.getChat().storeState();
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.dimension = p.level().dimension();
            this.position = p.position();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.stats = CloverStats.stats(p);
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.ceremony = CloverCeremony.progress(p);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(HageQa.hage(p), -6.6, 73.0, 167.2, Set.of(), 90.0F, 2.0F, true);
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 4);
            QuestQa.complete(p, "prelude/m6");
            CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
            QuestQa.complete(p, "prelude/m1");
            QuestQa.start(p, "prelude/m2");
            return null;
         });
         QuestClientModel.track("prelude/m2");
      });
      int[] aim = new int[]{0};
      s.waitFor("look_at_recca", WORLD, 0.0F, 45.0F, mc -> {
         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof CloverPerson p && p.npcId().equals("recca") && !p.faded() && !p.isInvisible() && p.distanceTo(mc.player) < 4.0F) {
               ShoulderAimScenario.aimAt(mc, p.getEyePosition().add(0.0, -0.35, 0.0), aim);
               return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == p;
            }
         }

         return false;
      });
      s.action("use_on_recca", WORLD, 0.0F, (mc, log) -> {
         if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof CloverPerson person && person.npcId().equals("recca")) {
            log.log("Using Recca at " + person.position() + " from " + mc.player.position() + ", farm claims Use=" + ClientFarming.claimsUse(mc));
            KeyMapping.click(mc.options.keyUse.getKey());
         } else {
            throw new IllegalStateException("Crosshair at " + mc.hitResult + " from " + mc.player.position() + ", tracker " + QuestUiQa.trackerLines());
         }
      });
      s.waitFor(
         "real_field_dialogue",
         WORLD,
         0.0F,
         8.0F,
         mc -> QuestClientModel.dialogue() != null
            && "blockclover.prelude.dlg.m2_recca.n1".equals(QuestClientModel.dialogue().text())
            && QuestUiQa.portraitShown()
      );
      s.action("retain_line_and_chat_history", WORLD, 0.0F, (mc, log) -> {
         this.token = QuestClientModel.dialogue().token();
         QuestUiQa.skipReveal();

         for (int i = 1; i <= 14; i++) {
            mc.gui.hud.getChat().addClientSystemMessage(Component.literal("Field test message " + i));
         }
      });
      this.pass(s, "normal", 1920, 1080, 3);
      this.pass(s, "small", 854, 480, 2);
      s.action("continue_after_chat_releases_focus", WORLD, 0.4F, (mc, log) -> ClientAudit.Script.tapKey(mc, 257));
      s.waitFor(
         "server_sent_reccas_second_line",
         WORLD,
         0.0F,
         8.0F,
         mc -> QuestClientModel.dialogue() != null && "blockclover.prelude.dlg.m2_recca.n2".equals(QuestClientModel.dialogue().text())
      );
      s.action(
         "restore",
         LEVEL,
         0.0F,
         (mc, log) -> {
            NeoForge.EVENT_BUS.unregister(this.onChat);
            mc.gui.hud.getChat().restoreState(this.savedChat);
            QuestClientModel.closeDialogue();
            mc.options.guiScale().set(this.scale);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
            mc.options.setCameraType(this.camera);
            HageQa.onServer(
               mc,
               p -> {
                  p.teleportTo(
                     p.level().getServer().getLevel(this.dimension), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
                  QuestQa.load(p, this.story);
                  CloverCeremony.qaRestore(p, this.ceremony);
                  CloverStats.set(p, this.stats);
                  p.setGameMode(this.mode);
                  return null;
               }
            );
         }
      );
      s.done(LEVEL, 0.3F);
   }

   private void pass(ClientAudit.Script s, String label, int w, int h, int gs) {
      s.action("resize_" + label, WORLD, 0.0F, (mc, log) -> {
         mc.options.guiScale().set(gs);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
      });
      s.waitFor("sized_" + label, WORLD, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h && QuestUiQa.trackerShown());
      s.capture("field_" + label, WORLD, 0.3F);
      s.action("open_vanilla_chat_" + label, WORLD, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyChat));
      s.action("type_into_chat_" + label, ChatScreen.class, 0.2F, (mc, log) -> {
         ChatScreen screen = (ChatScreen)mc.gui.screen();
         screen.insertText("", true);

         for (char c : "field 12".toCharArray()) {
            screen.charTyped(new CharacterEvent(c));
         }

         ClientAudit.Script.tapKey(mc, 263);
         screen.mouseScrolled(24.0, 80.0, 0.0, 1.0);
      });
      s.check(
         "input_and_line_preserved_" + label,
         ChatScreen.class,
         0.3F,
         mc -> mc.gui.screen().getFocused() instanceof EditBox input
            && input.isFocused()
            && input.getValue().equals("field 12")
            && this.sameLine()
            && !QuestUiQa.answered()
      );
      s.action(
         "measure_submitted_ui_" + label,
         ChatScreen.class,
         0.35F,
         (mc, log) -> {
            CloverTexelFrame f = QuestHud.frame();
            int top = QuestUiQa.drawnDialogueTop(this.token);
            int inputTop = (mc.getWindow().getGuiScaledHeight() - 14) * f.guiScale();
            int historyBottom = QuestHud.focusedChatHeight(mc.getWindow().getGuiScaledHeight()) - 40;
            int lines = mc.gui.hud.getChat().getLinesPerPage();
            int lineHeight = (int)(9.0 * (1.0 + (Double)mc.options.chatLineSpacing().get()));
            int historyTop = historyBottom - (int)Math.ceil(lines * lineHeight * mc.gui.hud.getChat().getScale());
            HageQa.result(
               log,
               "dialogue_clear_of_history_and_editor_" + label,
               top > historyBottom * f.guiScale() && top + 140 * f.t() <= inputTop && QuestUiQa.portraitShown(),
               "dialogue framebuffer y=" + top + ".." + (top + 140 * f.t()) + ", input y=" + inputTop + ", chat last baseline=" + historyBottom * f.guiScale()
            );
            HageQa.result(
               log,
               "farm_and_tracker_visible_" + label,
               ClientFarming.taskHudBottom() > 0
                  && historyTop >= ClientFarming.taskHudBottom()
                  && QuestUiQa.trackerShown()
                  && !QuestUiQa.trackerLines().isEmpty(),
               "farm bottom="
                  + ClientFarming.taskHudBottom()
                  + ", chat top="
                  + historyTop
                  + ", visible chat lines="
                  + lines
                  + ", tracker="
                  + QuestUiQa.trackerLines()
            );
         }
      );
      s.capture("field_chat_" + label, ChatScreen.class, 0.4F);
      if (label.equals("small")) {
         this.clickVisibleChatLink(s);
      }

      s.action(
         "dismiss_chat_" + label,
         ChatScreen.class,
         0.5F,
         (mc, log) -> {
            if (label.equals("small")) {
               if (mc.getSingleplayerServer() == null
                  || mc.getSingleplayerServer().isPublished()
                  || !HageQa.onServer(mc, p -> p.level().getServer().getPlayerList().getPlayerCount() == 1)
                  || !(mc.gui.screen().getFocused() instanceof EditBox input)
                  || !"Field chat receipt".equals(input.getValue())) {
                  throw new IllegalStateException("Expected the local one-player world with the clicked suggestion in the editor");
               }

               NeoForge.EVENT_BUS.addListener(ClientChatReceivedEvent.class, this.onChat);
               ClientAudit.Script.tapKey(mc, 257);
            } else {
               ClientAudit.Script.tapKey(mc, 256);
            }
         }
      );
      s.check("same_reply_after_chat_" + label, WORLD, 0.2F, mc -> QuestUiQa.talking() && this.sameLine());
      if (label.equals("small")) {
         s.waitFor("private_server_echo_with_same_recca_line", WORLD, 0.0F, 6.0F, mc -> this.echoed && this.sameLine() && !QuestUiQa.answered());
      }
   }

   private void clickVisibleChatLink(ClientAudit.Script s) {
      s.action(
         "add_styled_chat_word",
         ChatScreen.class,
         0.45F,
         (mc, log) -> {
            MutableComponent word = Component.literal("Reply")
               .withStyle(style -> style.withColor(16720080).withUnderlined(true).withClickEvent(new SuggestCommand("Field chat receipt")));
            mc.gui.hud.getChat().addClientSystemMessage(word);
            mc.gui.screen().mouseScrolled(20.0, 90.0, 0.0, -1.0);
            mc.gui.screen().mouseScrolled(20.0, 90.0, 0.0, -1.0);
         }
      );
      s.capture("field_chat_clickable_word_small", ChatScreen.class, 0.7F);
      s.action("locate_link_ink_in_framebuffer", ChatScreen.class, 0.8F, (mc, log) -> Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), pixels -> {
         NativeImage twrVar0$ = pixels;

         try {
            int left = 200;
            int right = -1;
            int top = pixels.getHeight();
            int bottom = -1;

            for (int y = pixels.getHeight() / 4; y < pixels.getHeight() * 3 / 4; y++) {
               for (int x = 0; x < 200; x++) {
                  int rgb = pixels.getPixel(x, y);
                  if ((rgb >> 16 & 0xFF) > 218 && (rgb >> 8 & 0xFF) < 85 && (rgb & 0xFF) > 166) {
                     left = Math.min(left, x);
                     right = Math.max(right, x);
                     top = Math.min(top, y);
                     bottom = Math.max(bottom, y);
                  }
               }
            }

            this.linkTexels = new int[]{left, top, right, bottom};
         } catch (Throwable var11) {
            if (pixels != null) {
               try {
                  twrVar0$.close();
               } catch (Throwable var10) {
                  var11.addSuppressed(var10);
               }
            }

            throw var11;
         }

         if (pixels != null) {
            pixels.close();
         }
      }));
      s.waitFor("link_pixels_returned", ChatScreen.class, 0.0F, 5.0F, mc -> this.linkTexels != null);
      s.action(
         "click_rendered_link",
         ChatScreen.class,
         0.0F,
         (mc, log) -> {
            int[] ink = this.linkTexels;
            Window window = mc.getWindow();
            double expected = mc.font.width("Reply") * window.getGuiScale() * mc.gui.hud.getChat().getScale();
            if (!(Math.abs(ink[2] - ink[0] + 1 - expected) > 5.0) && ink[3] - ink[1] >= 3 && ink[3] - ink[1] <= 30) {
               double x = (ink[0] + ink[2] + 1) * 0.5;
               double y = (ink[1] + ink[3] + 1) * 0.5;
               QuestUiScenario.mouse(
                  mc, new double[]{x * window.getScreenWidth() / window.getWidth(), y * window.getScreenHeight() / window.getHeight()}, 0.0, true
               );
               log.log("Clicked framebuffer (" + x + ", " + y + ") inside link ink " + Arrays.toString(ink));
            } else {
               throw new IllegalStateException("Unreadable link ink " + Arrays.toString(ink) + ", expected width " + expected);
            }
         }
      );
      s.check(
         "visible_link_filled_editor_without_answering",
         ChatScreen.class,
         0.0F,
         mc -> mc.gui.screen().getFocused() instanceof EditBox input
            && input.isFocused()
            && "Field chat receipt".equals(input.getValue())
            && this.sameLine()
            && !QuestUiQa.answered()
      );
      s.capture("field_chat_link_suggestion_small", ChatScreen.class, 0.0F);
   }

   private boolean sameLine() {
      return QuestClientModel.dialogue() != null && QuestClientModel.dialogue().token() == this.token;
   }
}
