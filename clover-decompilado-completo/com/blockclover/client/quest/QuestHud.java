package com.blockclover.client.quest;

import com.blockclover.BlockClover;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.party.MinimapBounds;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.party.PartyInviteCard;
import com.blockclover.client.quest.site.YardTargetGuide;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.client.ui.sound.TypingSound;
import com.blockclover.client.ui.tutorial.ClientStatTutorial;
import com.blockclover.farming.FarmSites;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.LootRules;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.quest.WaypointGuideRules;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat;
import net.neoforged.neoforge.client.event.InputEvent.Key;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.event.ScreenEvent.Opening;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class QuestHud {
   public static final KeyMapping JOURNAL = new KeyMapping("key.blockclover.quest_journal", 74, BlockCloverClient.KEYS);
   private static final String K = "blockclover.questui.";
   private static final String NPC_NAME = "blockclover.prelude.npc.";
   private static final Set<Identifier> HIDDEN_WHILE_TALKING = Set.of(
      VanillaGuiLayers.HOTBAR,
      VanillaGuiLayers.SELECTED_ITEM_NAME,
      VanillaGuiLayers.CONTEXTUAL_INFO_BAR,
      VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND,
      BlockClover.id("move_bar")
   );
   private static final String[] PERIODS = new String[]{"morning", "afternoon", "evening", "night"};
   private static final double REVEAL = 55.0;
   private static final int TOASTS = 3;
   private static final double MARK_RANGE = 32.0;
   private static final double IDLE_RANGE = 10.0;
   private static final long START = Util.getMillis();
   private static final CloverUiTexture DIALOGUE = new CloverUiTexture("quest_dialogue");
   private static final CloverUiTexture DIALOGUE_TEXT = new CloverUiTexture("quest_dialogue_text");
   private static final CloverUiTexture TRACKER = new CloverUiTexture("quest_tracker");
   private static final CloverUiTexture MARKS = new CloverUiTexture("quest_marks");
   private static final CloverUiTexture PILL = new CloverUiTexture("quest_pill");
   private static final CloverUiTexture NAME = new CloverUiTexture("quest_name");
   private static final CloverUiTexture[] TOAST = new CloverUiTexture[3];
   private static final CloverTexelSurface DIALOGUE_S = new CloverTexelSurface(500, 140);
   private static final CloverTexelSurface TEXT_S = new CloverTexelSurface(370, 44);
   private static final CloverTexelSurface TRACKER_S = new CloverTexelSurface(200, 272);
   private static final CloverTexelSurface PILL_S = new CloverTexelSurface(72, 11);
   private static final CloverTexelSurface NAME_S = new CloverTexelSurface(240, 18);
   private static final CloverTexelSurface TOAST_S = new CloverTexelSurface(320, 96);
   private static final Matrix4f VIEW;
   private static final Matrix4f VIEW_PROJ;
   private static boolean capturedProjection;
   private static final Vector4f V4;
   private static final Quaternionf FLIP;
   private static final Quaternionf NO_TURN;
   private static double camX;
   private static double camY;
   private static double camZ;
   private static double px;
   private static double py;
   private static int cellX;
   private static int cellY;
   static boolean probe;
   static final Map<Integer, int[]> DRAWN_MARKS;
   @Nullable
   static int[] drawnGuide;
   @Nullable
   private static QuestDialoguePayload box;
   private static List<String> lines;
   private static int[][] ends;
   private static int chars;
   private static long boxAt;
   private static int selected;
   private static boolean sent;
   private static boolean cursorFree;
   private static double hoverX;
   private static double hoverY;
   @Nullable
   private static Entity speaker;
   @Nullable
   private static QuestPaint.Dialogue paintedBox;
   private static int paintedToken;
   private static int drawnToken;
   private static int drawnTop;
   @Nullable
   private static QuestPaint.Tracker tracker;
   @Nullable
   private static QuestPaint.Tracker paintedTracker;
   @Nullable
   private static QuestView.TrackerView previousObjective;
   private static String completedCounter;
   private static double completedUntil;
   private static int trackerH;
   private static boolean guide;
   private static double guideMarkX;
   private static double guideMarkY;
   private static double guideLabelX;
   private static double guideLabelY;
   private static double guideX;
   private static double guideY;
   private static double guideZ;
   private static boolean guideAtFeet;
   @Nullable
   private static Vec3 fieldPoint;
   @Nullable
   private static Vec3 paintedFieldPoint;
   static int kitchenWaypointOffset;
   private static int guideMetres;
   private static int paintedMetres;
   private static long ticks;
   private static final WaypointGuideRules.QuestGuideState GUIDE_STATE;
   @Nullable
   private static LocalPlayer lastGuidePlayer;
   private static boolean lastGuideAlive;
   private static boolean showWhereLine;
   private static final List<CloverPerson> PEOPLE;
   private static final List<QuestHud.Mark> MARK_LIST;
   @Nullable
   private static CloverPerson looked;
   private static String lookedName;
   private static String paintedName;
   private static final List<QuestHud.Live> LIVE;
   private static final ArrayDeque<QuestHud.Live> QUEUE;
   private static int drillHintsReceived;
   private static final List<String> KEEPSAKES_RECEIVED;
   private static final boolean[] SLOT_USED;
   private static long hiddenMillis;
   private static long lastFrame;
   @Nullable
   private static String dismissedMonth;
   private static final long REST_MILLIS = 2000L;
   private static long restAt;
   private static String paintedUse;
   private static final CloverUiTexture REST;
   private static final CloverUiTexture PROMPT;
   private static final CloverTexelSurface REST_S;
   private static final CloverTexelSurface PROMPT_S;
   public static final String DODGE_HINT_KIND = "dodge_hint";

   private QuestHud() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(YardTargetGuide::registerPipeline);
      modBus.addListener(e -> e.register(JOURNAL));
      modBus.addListener(e -> e.registerAboveAll(BlockClover.id("quest_hud"), QuestHud::render));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, Pre.class, e -> keys());
      NeoForge.EVENT_BUS.addListener(Post.class, e -> tick());
      NeoForge.EVENT_BUS.addListener(QuestHud::onKey);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, QuestHud::onMouse);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, QuestHud::onScroll);
      NeoForge.EVENT_BUS.addListener(QuestHud::onScreen);
      NeoForge.EVENT_BUS.addListener(QuestHud::onLayer);
      NeoForge.EVENT_BUS.addListener(QuestHud::onChat);
      NeoForge.EVENT_BUS.addListener(QuestHud::onLevel);
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide() && e.getEntity() instanceof CloverPerson person) {
            PEOPLE.add(person);
         }

         if (e.getLevel().isClientSide() && e.getEntity() instanceof DrillProp prop) {
            YardTargetGuide.add(prop);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            PEOPLE.remove(e.getEntity());
            if (e.getEntity() instanceof DrillProp prop) {
               YardTargetGuide.remove(prop);
            }
         }
      });
      QuestClientModel.listen(new QuestClientModel.Listener() {
         @Override
         public void viewChanged(QuestView before, QuestView now) {
            QuestView.TrackerView old = before.tracker();
            QuestView.TrackerView next = now.tracker();
            QuestHud.previousObjective = null;
            if (now.untracked()) {
               QuestHud.completedCounter = "";
            } else if (old != null && old.counter() != null) {
               if (next == null || !Objects.equals(old.quest(), next.quest()) || !Objects.equals(old.step(), next.step())) {
                  QuestHud.previousObjective = old;
               } else if (next.counter() != null && next.counter().round() > old.counter().round()) {
                  QuestHud.completeCounter(old.counter());
               }
            }

            QuestHud.MARK_LIST.clear();
            now.marks().forEach(m -> QuestHud.MARK_LIST.add(new QuestHud.Mark(m)));
            if (now.montage() == null) {
               QuestHud.dismissedMonth = null;
            }

            QuestHud.refresh();
         }

         @Override
         public void waypointChanged(QuestWaypointPayload now) {
            QuestHud.refresh();
         }

         @Override
         public void dialogue(QuestDialoguePayload next) {
            QuestHud.open(next);
         }

         @Override
         public void dialogueEnded(QuestDialogueEndPayload.Reason reason) {
            QuestHud.box = null;
            QuestHud.speaker = null;
         }

         @Override
         public void notice(QuestState.Notice notice) {
            QuestHud.toast(notice);
         }

         @Override
         public void cleared() {
            QuestHud.capturedProjection = false;
            RoadTrinketScreen.clear();
            QuestHud.box = null;
            QuestHud.speaker = null;
            QuestHud.cursorFree = false;
            QuestHud.tracker = null;
            QuestHud.paintedTracker = null;
            QuestHud.previousObjective = null;
            QuestHud.completedCounter = "";
            QuestHud.guide = false;
            QuestHud.GUIDE_STATE.reset();
            QuestHud.lastGuidePlayer = null;
            QuestHud.showWhereLine = true;
            QuestHud.restAt = 0L;
            QuestHud.looked = null;
            QuestHud.dismissedMonth = null;
            QuestHud.MARK_LIST.clear();
            QuestHud.PEOPLE.clear();
            YardTargetGuide.clear();
            QuestHud.LIVE.clear();
            QuestHud.QUEUE.clear();
            Arrays.fill(QuestHud.SLOT_USED, false);
         }
      });
   }

   static String say(String key, Object... args) {
      return I18n.get("blockclover.questui." + key, args);
   }

   static String lootName(@Nullable String tier, @Nullable String slot) {
      return say("loot.piece", say("loot.tier." + tier), say("loot.slot." + slot));
   }

   static String template(@Nullable String key, Object... args) {
      return key != null && !key.isEmpty() ? I18n.get(key, args) : "";
   }

   static String tr(@Nullable String key, Object... args) {
      return QuestInstruction.resolve(template(key, args)).text();
   }

   public static CloverTexelFrame frame() {
      return CloverTexelFrame.of(Minecraft.getInstance().getWindow());
   }

   public static boolean reducedMotion() {
      return (Double)Minecraft.getInstance().options.screenEffectScale().get() <= 0.0;
   }

   static double clock() {
      return (Util.getMillis() - START) / 1000.0;
   }

   static String nameOf(String npc) {
      String key = "blockclover.prelude.npc." + npc;
      return !npc.isEmpty() && Language.getInstance().has(key) ? I18n.get(key, new Object[0]) : "";
   }

   static String pages(List<String> moves) {
      return String.join(", ", moves.stream().map(id -> {
         String mode = "blockclover.hud.mode." + id;
         return I18n.get(Language.getInstance().has(mode) ? mode : "blockclover.hud.move." + id, new Object[0]);
      }).toList());
   }

   private static boolean hidden() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null || mc.gui.hud.isHidden() || ClientCeremony.active() || ClientRevchiCutscene.active() || GrimoireRevealScreen.showing();
   }

   public static boolean talking() {
      return box != null && Minecraft.getInstance().gui.screen() == null;
   }

   public static boolean dialogueVisible() {
      Screen screen = Minecraft.getInstance().gui.screen();
      return box != null && (screen == null || screen instanceof ChatScreen) && !hidden();
   }

   private static int dialogueTop(CloverTexelFrame f) {
      int editor = Minecraft.getInstance().gui.screen() instanceof ChatScreen ? Math.ceilDiv(16 * f.guiScale(), f.t()) : 0;
      return (f.rows() - 6 - 140 - editor) * f.t();
   }

   public static int focusedChatHeight(int screenHeight) {
      if (!(Minecraft.getInstance().gui.screen() instanceof ChatScreen)) {
         return screenHeight;
      } else {
         int top = ClientCeremony.focusedCaptionTop();
         if (dialogueVisible()) {
            CloverTexelFrame f = frame();
            top = Math.min(top, dialogueTop(f) / f.guiScale());
         }

         return top >= screenHeight ? screenHeight : Math.min(screenHeight, top - 11 + 40);
      }
   }

   public static int visibleChatLines(int lines) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gui.screen() instanceof ChatScreen && !hidden()) {
         CloverTexelFrame f = frame();
         int chatRight = ChatComponent.getWidth((Double)mc.options.chatWidth().get()) + 10;
         int floor = Math.max(ClientFarming.taskHudBottom(), ClientCeremony.chatObjectiveBottom(chatRight));
         floor = Math.max(floor, ClientStatTutorial.chatReminderBottom(chatRight));
         if (trackerShown() && chatRight >= (f.cols() - 6 - 196) * f.t() / f.guiScale()) {
            floor = Math.max(floor, trackerBottom());
         }

         PartyFramesLayout.Rect partyRect = PartyFrames.rect();
         if (partyRect != null && chatRight >= partyRect.x() * f.t() / f.guiScale()) {
            floor = Math.max(floor, Math.ceilDiv(partyRect.bottom() * f.t(), f.guiScale()));
         }

         if (chatRight >= f.centreX(320) / f.guiScale()) {
            floor = Math.max(floor, Math.ceilDiv(topNoticeBottomTexels() * f.t(), f.guiScale()));
         }

         if (!dialogueVisible() && ClientCeremony.focusedCaptionTop() == Integer.MAX_VALUE && floor == 0) {
            return lines;
         } else {
            if (!CloverHudLayers.hidden()) {
               CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
               int foot = Math.max(vitals.y() + vitals.h(), PartyFrames.bottom());
               floor = Math.max(floor, Math.ceilDiv(foot * f.t(), f.guiScale()));
            }

            int bottom = focusedChatHeight(mc.getWindow().getGuiScaledHeight()) - 40;
            double line = (int)(9.0 * (1.0 + (Double)mc.options.chatLineSpacing().get())) * mc.gui.hud.getChat().getScale();
            return Mth.clamp((int)Math.floor((bottom - floor - 3) / line), 1, lines);
         }
      } else {
         return lines;
      }
   }

   public static int topNoticeBottomTexels() {
      int card = hidden() ? 0 : PartyInviteCard.bottom();
      int bottom = card == 0 ? 0 : card + 6;

      for (QuestHud.Live notice : LIVE) {
         if (notice.painted && Double.isFinite(notice.y)) {
            bottom = Math.max(bottom, (int)Math.ceil(notice.y + notice.height + 6.0));
         }
      }

      return bottom;
   }

   public static int talkingTo() {
      return box != null ? box.entityId() : -1;
   }

   public static long lineShownAt() {
      return boxAt;
   }

   private static void open(QuestDialoguePayload next) {
      Minecraft mc = Minecraft.getInstance();
      box = next;
      boxAt = Util.getMillis();
      selected = 0;
      sent = false;
      List<String> wrapped = StatSheetPaint.wrapWords(tr(next.text()), "text", 368, null);
      lines = wrapped.subList(0, Math.min(wrapped.size(), QuestPaint.dialogueLines(next.replies().size())));
      ends = new int[lines.size()][];
      chars = 0;

      for (int i = 0; i < lines.size(); i++) {
         String line = lines.get(i);
         ends[i] = new int[line.length()];

         for (int k = 0; k < line.length(); k++) {
            ends[i][k] = CloverTexelSurface.measure(line.substring(0, k + 1), "text", null, 1) + 1;
         }

         chars = chars + line.length();
      }

      speaker = null;
      if (mc.level != null) {
         Entity talkedTo = mc.level.getEntity(next.entityId());
         if (!(talkedTo instanceof CloverPerson p && (p.npcId().equals(next.speaker()) || next.speaker().equals(next.npc())))) {
            Iterator var9 = PEOPLE.iterator();

            CloverPerson px;
            do {
               if (!var9.hasNext()) {
                  return;
               }

               px = (CloverPerson)var9.next();
            } while (!px.npcId().equals(next.speaker()));

            speaker = px;
         } else {
            speaker = talkedTo;
         }
      }
   }

   private static boolean revealed() {
      return reducedMotion() || (Util.getMillis() - boxAt) * 55.0 / 1000.0 >= chars;
   }

   static void skipReveal() {
      boxAt = -4611686018427387904L;
   }

   private static void answer(int reply) {
      QuestDialoguePayload b = box;
      if (b != null && !sent && reply >= 0 && reply < b.replies().size()) {
         selected = reply;
         sent = true;
         QuestClientModel.reply(b.replies().get(reply).index());
      }
   }

   private static void confirm() {
      if (!revealed()) {
         skipReveal();
      } else {
         answer(selected);
      }
   }

   private static void move(int by) {
      QuestDialoguePayload b = box;
      if (b != null && !sent && b.replies().size() > 1) {
         selected = Math.floorMod(selected + by, b.replies().size());
      }
   }

   static void leave() {
      if (box != null) {
         box = null;
         speaker = null;
         QuestClientModel.closeDialogue();
      }
   }

   private static void onKey(Key e) {
      if (Minecraft.getInstance().gui.screen() == null && e.getAction() == 1 && restFrac() > 0.2) {
         restAt = 0L;
      }

      if (talking() && e.getAction() == 1) {
         int key = e.getKey();
         if (key >= 49 && key <= 52) {
            answer(key - 49);
         } else if (key >= 321 && key <= 324) {
            answer(key - 321);
         } else if (key == 265) {
            move(-2);
         } else if (key == 264) {
            move(2);
         } else if (key == 263) {
            move(-1);
         } else if (key == 262) {
            move(1);
         } else if (key == 257 || key == 335) {
            confirm();
         }
      }
   }

   private static int hovered() {
      Minecraft mc = Minecraft.getInstance();
      QuestDialoguePayload b = box;
      if (b != null && !mc.mouseHandler.isMouseGrabbed()) {
         Window w = mc.getWindow();
         CloverTexelFrame f = frame();
         double x = mc.mouseHandler.xpos() * w.getWidth() / w.getScreenWidth();
         double y = mc.mouseHandler.ypos() * w.getHeight() / w.getScreenHeight();
         return QuestPaint.replyAt((int)Math.floor((x - f.centreX(500)) / f.t()), (int)Math.floor((y - dialogueTop(f)) / f.t()), b.replies().size());
      } else {
         return -1;
      }
   }

   private static void onMouse(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) {
      QuestDialoguePayload b = box;
      if (talking() && b != null && e.getAction() == 1) {
         e.setCanceled(true);
         if (e.getButton() == 0) {
            int over = hovered();
            if (b.replies().size() <= 1) {
               confirm();
            } else if (over >= 0) {
               answer(over);
            } else if (!revealed()) {
               skipReveal();
            }
         }
      }
   }

   private static void cursor(Minecraft mc) {
      QuestDialoguePayload b = box;
      if (talking() && b != null && b.replies().size() > 1) {
         mc.mouseHandler.releaseMouse();
         cursorFree = true;
         double x = mc.mouseHandler.xpos();
         double y = mc.mouseHandler.ypos();
         int over = hovered();
         if (over >= 0 && !sent && (x != hoverX || y != hoverY)) {
            selected = over;
         }

         hoverX = x;
         hoverY = y;
      } else if (cursorFree) {
         cursorFree = false;
         hoverX = Double.NaN;
         if (mc.gui.screen() == null) {
            mc.mouseHandler.grabMouse();
         }
      }
   }

   private static void onScroll(MouseScrollingEvent e) {
      if (talking()) {
         e.setCanceled(true);
         int wheel = e.getAccumulatedScrollY() != 0 ? e.getAccumulatedScrollY() : -e.getAccumulatedScrollX();
         if (wheel != 0) {
            move(wheel > 0 ? -1 : 1);
         }
      }
   }

   private static void onScreen(Opening e) {
      Minecraft mc = Minecraft.getInstance();
      if (box != null && e.getCurrentScreen() == null && e.getNewScreen() instanceof PauseScreen && GLFW.glfwGetKey(mc.getWindow().handle(), 256) == 1) {
         e.setCanceled(true);
         leave();
      }
   }

   private static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) {
      if (dialogueVisible() && HIDDEN_WHILE_TALKING.contains(e.getName())) {
         e.setCanceled(true);
      }
   }

   private static void onChat(Chat e) {
      if (talking() && !hidden()) {
         CloverTexelFrame f = frame();
         e.setPosY(Math.min(e.getPosY(), dialogueTop(f) / f.guiScale() - 11));
      }
   }

   private static void keys() {
      Minecraft mc = Minecraft.getInstance();
      boolean journal = CloverPressGate.fresh(JOURNAL);
      if (talking()) {
         for (KeyMapping slot : mc.options.keyHotbarSlots) {
            while (slot.consumeClick()) {
            }
         }
      } else if (journal && mc.player != null && mc.gui.screen() == null && !ClientCeremony.active() && !ClientRevchiCutscene.active()) {
         mc.gui.setScreen(new QuestJournalScreen());
      }
   }

   private static void refresh() {
      ticks = 0L;
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && mc.level != null) {
         boolean alive = player.isAlive();
         if (player == lastGuidePlayer && (!lastGuideAlive || alive)) {
            lastGuideAlive = alive;
         } else {
            GUIDE_STATE.reset();
            lastGuidePlayer = player;
            lastGuideAlive = alive;
            refresh();
         }

         cursor(mc);
         RoadTrinketScreen.showPending(mc);
         if (hidden()) {
            hiddenMillis += 50L;
         }

         QuestView view = QuestClientModel.view();
         if (ticks++ % 4L == 0L) {
            for (QuestHud.Mark m : MARK_LIST) {
               if (m.who == null || m.who.isRemoved() || !m.who.npcId().equals(m.view.npc())) {
                  m.who = null;

                  for (CloverPerson p : PEOPLE) {
                     if (p.npcId().equals(m.view.npc())) {
                        m.who = p;
                        break;
                     }
                  }
               }

               m.distance = m.who == null ? Double.MAX_VALUE : Math.sqrt(player.distanceToSqr(m.who));
               m.seen = m.distance <= 32.0 && player.hasLineOfSight(m.who);
            }

            QuestView.TrackerView t = view.tracker();
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            boolean sameDim = wp.dimension().equals(mc.level.dimension().identifier().toString());
            boolean here = wp.shown() && !wp.travel() && sameDim;
            guide = false;
            showWhereLine = true;
            fieldPoint = null;
            double flat = 0.0;
            if (t != null && here && !t.waitingLevel()) {
               guideX = wp.x();
               guideZ = wp.z();
               guideAtFeet = Double.isNaN(wp.y());
               guideY = guideAtFeet ? player.getY() + 1.4 : wp.y() + 1.4;
               if ("blockclover.prelude.q.jun_grow.s3".equals(t.text()) && wp.placeName().startsWith("blockclover.prelude.row.")) {
                  guideY = wp.y();
                  guideAtFeet = false;
                  fieldPoint = new Vec3(guideX, guideY, guideZ);
               }

               flat = Math.sqrt(player.distanceToSqr(guideX, player.getY(), guideZ));
               guideMetres = (int)Math.round(Math.sqrt(player.distanceToSqr(guideX, Double.isNaN(wp.y()) ? player.getY() : wp.y(), guideZ)));
               double verticalDist = Double.isNaN(wp.y()) ? 0.0 : Math.abs(player.getY() - wp.y());
               boolean hasNpc = !wp.npc().isEmpty();
               boolean npcLoaded = false;
               boolean npcSeen = false;
               double npcDist = flat;
               if (hasNpc) {
                  for (QuestHud.Mark m : MARK_LIST) {
                     if (m.view.npc().equals(wp.npc()) && m.who != null && !m.who.isRemoved()) {
                        npcLoaded = true;
                        npcSeen = m.seen;
                        npcDist = m.distance;
                        break;
                     }
                  }

                  if (!npcLoaded) {
                     for (CloverPerson person : PEOPLE) {
                        if (!person.isRemoved() && person.npcId().equals(wp.npc())) {
                           npcLoaded = true;
                           npcDist = Math.sqrt(player.distanceToSqr(person));
                           npcSeen = npcDist <= 32.0 && player.hasLineOfSight(person);
                           break;
                        }
                     }
                  }
               }

               String key = (t.quest() == null ? "" : t.quest())
                  + "|"
                  + (t.step() == null ? "" : t.step())
                  + "|"
                  + wp.placeName()
                  + "|"
                  + wp.npc()
                  + "|"
                  + wp.pointTarget();
               WaypointGuideRules.QuestDecision decision = WaypointGuideRules.stepQuestGuide(
                  GUIDE_STATE,
                  new WaypointGuideRules.QuestInput(
                     wp.shown(),
                     wp.travel(),
                     sameDim,
                     t.waitingLevel(),
                     player.isAlive(),
                     key,
                     guideX,
                     guideZ,
                     wp.radius(),
                     wp.pointTarget(),
                     wp.areaRadius(),
                     wp.leaveMargin(),
                     flat,
                     verticalDist,
                     hasNpc,
                     npcLoaded,
                     npcSeen,
                     npcDist
                  )
               );
               guide = decision.showArrow();
               showWhereLine = decision.showWhere();
            } else {
               GUIDE_STATE.reset();
            }

            tracker = model(view, t, wp, here, flat, player);
         }

         CloverPerson under = mc.crosshairPickEntity instanceof CloverPerson px && px.isAlive() ? px : null;
         if (under != null || looked == null || looked.isRemoved() || !looked.faded()) {
            looked = under;
         }

         lookedName = "";
         if (looked != null) {
            String npc = looked.npcId();
            lookedName = view.marks().stream().filter(mx -> mx.npc().equals(npc)).findFirst().map(mx -> tr(mx.name())).orElseGet(() -> nameOf(npc));
         }

         double now = toastClock();
         LIVE.removeIf(l -> {
            if (now >= l.until) {
               SLOT_USED[l.slot] = false;
               return true;
            } else {
               return false;
            }
         });

         while (LIVE.size() < 3 && !QUEUE.isEmpty()) {
            QuestHud.Live l = QUEUE.poll();
            int i = 0;

            while (true) {
               if (i < 3) {
                  if (SLOT_USED[i]) {
                     i++;
                     continue;
                  }

                  SLOT_USED[i] = true;
                  l.slot = i;
               }

               l.born = now;
               l.until = now + l.seconds;
               LIVE.add(l);
               ProgressCues.toastShown(l.kind);
               break;
            }
         }

         QuestView.MontageView montage = view.montage();
         if (montage != null
            && mc.gui.screen() == null
            && restFrac() < 0.0
            && box == null
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !montage.month().equals(dismissedMonth)) {
            mc.gui.setScreen(new QuestMonthScreen(montage));
            ProgressCues.request("month");
         }
      } else {
         GUIDE_STATE.reset();
         lastGuidePlayer = null;
         lastGuideAlive = false;
      }
   }

   static void monthSeen(QuestView.MontageView montage) {
      dismissedMonth = montage.month();
      QuestClientModel.montageSeen();
   }

   @Nullable
   private static QuestPaint.Tracker model(
      QuestView view, @Nullable QuestView.TrackerView t, QuestWaypointPayload wp, boolean here, double flat, LocalPlayer player
   ) {
      int period = Math.max(0, List.of(PERIODS).indexOf(view.periodId()));
      boolean compact = BattleMode.on();
      if (t == null) {
         return !view.started() && !view.untracked() && view.offerTitle() != null
            ? new QuestPaint.Tracker(
               say("kind.offer"),
               "",
               false,
               tr(view.offerTitle()),
               QuestInstruction.resolve(say("tracker.offer")),
               "",
               "",
               0.0,
               "",
               "",
               false,
               QuestInstruction.resolve(""),
               "",
               period,
               compact,
               "",
               "",
               List.of()
            )
            : null;
      } else {
         String place = tr(wp.shown() && !wp.placeName().isEmpty() ? wp.placeName() : t.place());
         String where;
         if (t.waitingLevel() || !wp.shown()) {
            where = place;
         } else if (wp.travel()) {
            where = say("tracker.travel", tr(wp.placeName()));
         } else if (!here) {
            where = place;
         } else if (!showWhereLine) {
            where = "";
         } else {
            where = say("tracker.distance", guideMetres, place);
         }

         String kind = t.kind() == null ? say("kind.next") : say("kind." + t.kind());
         String title = t.title() != null ? tr(t.title()) : tr(view.month());
         int level = t.suggestedLevel();
         QuestRules.RestObjective rest = view.mainRest();
         boolean gatedRest = rest != null && rest.hour() != null && (t.kind() == null || "main".equals(t.kind())) && Objects.equals(t.quest(), rest.quest());
         String objective = gatedRest ? restInstruction(rest, player) : (t.textArg() == null ? template(t.text()) : template(t.text(), tr(t.textArg())));
         String hint = !gatedRest && t.hint() != null && (!view.guidedTraining() || t.opens() == null)
            ? (t.opens() != null ? waiting(t.opens(), player) : (t.hintArg() != 0 ? template(t.hint(), t.hintArg()) : template(t.hint())))
            : "";
         FieldLessonUi field = FieldLessonUi.current(t.text(), player);
         if (field != null) {
            objective = field.instruction();
            hint = field.hint();
         }

         if (t.lost() != null) {
            hint = (hint + " " + tr("blockclover.prelude.ui.lost", tr(t.lost()))).trim();
         }

         if (t.tally() != null) {
            hint = tally(t.tally());
         }

         boolean hasQuests = view.waiting().stream().anyMatch(w -> !w.kind().equals("wait"));
         List<QuestPaint.Idea> ideas = t.kind() != null && !t.kind().equals("main") && (!view.guidedTraining() || t.fight())
            ? List.of()
            : view.waiting()
               .stream()
               .filter(w -> !view.guidedTraining() || !w.id().equals(t.quest()))
               .filter(w -> !hasQuests || !w.kind().equals("wait"))
               .limit(2L)
               .map(w -> new QuestPaint.Idea(tr(w.title()), waitDestination(w)))
               .toList();
         QuestView.Counter counter = t.counter();
         if (counter == null && t.of() > 1) {
            counter = new QuestView.Counter("total", t.count(), t.of(), 1, 1);
         }

         String progress = counter == null ? "" : counterText(counter, counter.count());
         String round = counter != null && counter.rounds() > 1 ? tr("blockclover.quest.tracker.progress.round", counter.round(), counter.rounds()) : "";
         return new QuestPaint.Tracker(
            kind,
            level > 0 ? say("tracker.level", level) : "",
            level > CloverStats.stats(player).level(),
            title,
            QuestInstruction.resolve(objective),
            progress,
            round,
            counter == null ? 0.0 : Mth.clamp((double)counter.count() / counter.goal(), 0.0, 1.0),
            !gatedRest && toastClock() < completedUntil ? completedCounter : "",
            gatedRest ? "" : where.trim(),
            t.waitingLevel(),
            QuestInstruction.resolve(hint),
            say("tracker.clock", tr(view.month()), view.day(), tr(view.period())),
            period,
            compact,
            ideas.isEmpty() ? "" : say(view.guidedTraining() ? "tracker.other_quests" : "tracker.waiting"),
            JOURNAL.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT),
            ideas
         );
      }
   }

   static String waitDestination(QuestView.WaitView w) {
      if (w.id().startsWith("row:")) {
         return say("tracker.optional_food", tr(w.place()));
      } else {
         return w.npc() == null ? tr(w.place()) : say("tracker.contact", tr(w.npc()), tr(w.place()));
      }
   }

   static String restInstruction(QuestRules.RestObjective rest, LocalPlayer player) {
      if (rest.hour() == null) {
         return tr(rest.text());
      } else {
         int minutes = QuestServiceRules.restMinutesUntil(QuestClientModel.storyTimeOfDay(player), rest.hour(), rest.tomorrow());
         return tr(rest.text(), minutes);
      }
   }

   private static String counterText(QuestView.Counter counter, int amount) {
      return tr("blockclover.quest.tracker.progress." + counter.unit(), amount, counter.goal());
   }

   private static void completeCounter(QuestView.Counter counter) {
      completedCounter = counterText(counter, counter.goal());
      completedUntil = toastClock() + 3.5;
      refresh();
   }

   static String tally(QuestView.Tally tally) {
      return tr(tally.label(), tally.first(), tally.second());
   }

   private static String waiting(QuestRules.Wait w, LocalPlayer player) {
      List<Object> args = new ArrayList<>();
      if (w.who() != null) {
         args.add(tr(w.who()));
      }

      if (w.when() != null) {
         args.add(tr(w.when()));
      }

      args.add(QuestServiceRules.minutesUntil(QuestClientModel.storyTimeOfDay(player), w.hour()));
      return tr(w.hint(), args.toArray());
   }

   private static boolean bunkInSight(Minecraft mc) {
      QuestView view = QuestClientModel.view();
      return mc.gui.screen() == null
         && !talking()
         && restFrac() < 0.0
         && view.started()
         && (!view.guidedTraining() || view.mainRest() != null)
         && mc.hitResult instanceof BlockHitResult hit
         && hit.getType() == Type.BLOCK
         && QuestWaypoints.isBunk(mc.level, hit.getBlockPos());
   }

   private static double restFrac() {
      double k = (Util.getMillis() - restAt) / 2000.0;
      return restAt != 0L && k < 1.0 ? k : -1.0;
   }

   private static void restCard(GuiGraphicsExtractor g, CloverTexelFrame f) {
      double k = restFrac();
      if (!(k < 0.0)) {
         if (REST.id() == null) {
            QuestBookPaint.rest(REST_S, say("rest.title"), say("rest.line"));
            REST.upload(REST_S);
         }

         int alpha = (int)Math.round(255.0 * Math.min(1.0, Math.min(k / 0.15, (1.0 - k) / 0.25)));
         g.fill(0, 0, g.guiWidth(), g.guiHeight(), alpha * 200 / 255 << 24 | 723207);
         f.push(g.pose(), f.centreX(264), f.centreY(66));
         REST.draw(g, 0, 0, 0, 0, 264, 66, alpha << 24 | 16777215);
         g.pose().popMatrix();
      }
   }

   private static void bunkPrompt(GuiGraphicsExtractor g, CloverTexelFrame f, Minecraft mc) {
      if (bunkInSight(mc)) {
         String key = mc.options.keyUse.getTranslatedKeyMessage().getString();
         if (!key.equals(paintedUse) || PROMPT.id() == null) {
            QuestPaint.prompt(PROMPT_S, key, say("rest.prompt"));
            PROMPT.upload(PROMPT_S);
            paintedUse = key;
         }

         int promptY = !BaseBar.shown() && !BattleMode.bookBar() ? (g.guiHeight() - 66) * f.guiScale() : (f.rows() - 6 - 55 - 6 - 17) * f.t();
         f.push(g.pose(), f.centreX(240), promptY);
         PROMPT.draw(g, 0, 0);
         g.pose().popMatrix();
      }
   }

   private static double toastClock() {
      return (Util.getMillis() - START - hiddenMillis) / 1000.0;
   }

   private static void toast(QuestState.Notice n) {
      ProgressCues.noticed(n.kind());
      if ("step_done".equals(n.kind())
         && previousObjective != null
         && previousObjective.counter() != null
         && Objects.equals(n.quest(), previousObjective.quest())
         && Objects.equals(n.step(), previousObjective.step())) {
         completeCounter(previousObjective.counter());
         previousObjective = null;
      }

      if ("drill_progress".equals(n.kind()) && n.amount() == n.level()) {
         QuestView.TrackerView active = QuestClientModel.view().tracker();
         if (active != null && "wait".equals(active.kind()) && active.counter() != null && Objects.equals(n.key(), active.title())) {
            completeCounter(active.counter());
         }
      }

      if ("trinket_received".equals(n.kind())) {
         RoadTrinketScreen.enqueue(n.key(), n.source());
      } else {
         String text = n.key() == null ? "" : (n.level() > 0 ? tr(n.key(), n.level()) : tr(n.key()));
         String var2 = n.kind();
         switch (var2) {
            case "quest_started":
            case "quest_done":
            case "hidden_found":
            case "event_started":
            case "offer":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(true, "", say("toast." + n.kind()), text, false), 4.5));
               break;
            case "level_up":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(true, "", say("toast.level_up"), say("toast.level", n.level()), false), 4.5));
               break;
            case "gate_held":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "lock", say("toast.gate_held"), text, false), 7.0));
               break;
            case "release_gate":
               rewrite(n.kind(), 4.0, new QuestPaint.Toast(false, "lock", "", text, false));
               break;
            case "blocked":
               if (n.key() == null
                  || !n.key().startsWith("blockclover.party.result.") && !n.key().startsWith("blockclover.screen.relics.refused.")
                  || !CloverStatSheetScreen.refused(text)) {
                  QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "", say("toast.blocked"), text, true), 5.0));
               }
               break;
            case "rested":
               restAt = Util.getMillis();
               break;
            case "item":
               KEEPSAKES_RECEIVED.add(text);
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "gem", say("toast.item"), text, false), 4.5));
               break;
            case "trinket_returned":
               QUEUE.add(
                  new QuestHud.Live(
                     n.kind(),
                     new QuestPaint.Toast(
                        false,
                        "gem",
                        I18n.get("blockclover.loot.returned.title", new Object[0]),
                        I18n.get(
                           "blockclover.loot.returned",
                           new Object[]{I18n.get(LootPopupRules.nameKey(LootRules.data(), n.key() == null ? "" : n.key()), new Object[0])}
                        ),
                        false
                     ),
                     4.5
                  )
               );
               break;
            case "party":
            case "trade":
               QUEUE.add(
                  new QuestHud.Live(
                     n.kind(),
                     new QuestPaint.Toast(
                        false,
                        "",
                        I18n.get("blockclover." + n.kind() + ".toast.title", new Object[0]),
                        tr(n.key(), n.source() == null ? "" : n.source()),
                        false
                     ),
                     4.5
                  )
               );
               break;
            case "gift":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "", say("toast.gift"), text, false), 4.5));
               break;
            case "store_grant":
            case "store_revoke":
               boolean refund = n.kind().equals("store_revoke");
               boolean money = "blockclover.economy.premium".equals(n.key());
               boolean swapped = !refund && !money && n.amount() > 0L;
               String title = swapped ? text : I18n.get(refund ? "blockclover.store.reversed" : "blockclover.store.received", new Object[0]);
               String line = !money && !swapped ? text : I18n.get(swapped ? "blockclover.store.swap" : "blockclover.store.balance", new Object[]{n.amount()});
               String icon = !money && !swapped ? "" : "mana_essence";
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, icon, title, line, false), 5.0));
               break;
            case "relic_stored":
               if (n.key() != null && n.amount() > 0L) {
                  String name = I18n.get("relic.blockclover." + n.key(), new Object[0]);
                  QUEUE.add(
                     new QuestHud.Live(
                        n.kind(),
                        new QuestPaint.Toast(
                           false,
                           "relic:" + n.key(),
                           I18n.get("blockclover.relic.stored.title", new Object[0]),
                           I18n.get("blockclover.relic.stored", new Object[]{name, n.amount()}),
                           false
                        ),
                        4.5
                     )
                  );
               }
               break;
            case "loot":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "gem", say("toast.loot"), lootName(n.key(), n.step()), false), 4.5));
               break;
            case "drop":
               String item = n.key() == null ? "" : n.key();
               if (item.matches("[a-z0-9_]{1,48}") && n.amount() > 0L && n.amount() <= 4096L) {
                  double now = toastClock();
                  QuestHud.Live chip = null;

                  for (QuestHud.Live l : LIVE) {
                     chip = l.kind.equals("drop") && l.item.equals(item) && l.until - now >= 0.6 ? l : chip;
                  }

                  for (QuestHud.Live l : QUEUE) {
                     chip = l.kind.equals("drop") && l.item.equals(item) ? l : chip;
                  }

                  if (chip == null) {
                     chip = new QuestHud.Live("drop", null, 4.5);
                     chip.item = item;
                     QUEUE.add(chip);
                  } else if (chip.slot >= 0) {
                     chip.until = now + chip.seconds;
                     ProgressCues.toastShown("drop");
                  }

                  chip.amount = chip.amount + n.amount();
                  String icon = CloverUiIcons.get("sheet", "drop_" + item) != null ? "drop_" + item : "gem";
                  chip.model = new QuestPaint.Toast(
                     false, icon, say("toast.drop"), say("toast.drop_line", chip.amount, I18n.get("item.blockclover." + item, new Object[0])), false
                  );
                  chip.painted = false;
               }
               break;
            case "xp":
               QuestHud.Live last = !QUEUE.isEmpty() ? QUEUE.peekLast() : (LIVE.isEmpty() ? null : LIVE.get(LIVE.size() - 1));
               if (last != null && last.kind.equals("xp") && (last.slot < 0 || !(last.until - toastClock() < 0.6))) {
                  if (last.slot >= 0) {
                     last.until = toastClock() + last.seconds;
                  }
               } else {
                  last = new QuestHud.Live("xp", null, 3.0);
                  QUEUE.add(last);
               }

               last.amount = last.amount + n.amount();
               last.model = new QuestPaint.Toast(false, "xp", "", say("toast.xp", last.amount), false);
               last.painted = false;
               break;
            case "drill_progress":
               rewrite(n.kind(), 3.5, new QuestPaint.Toast(false, "", say("toast.drill"), say("toast.count", tr(n.key()), n.amount(), n.level()), false));
               break;
            case "drill_hint":
               drillHintsReceived++;
               rewrite(n.kind(), 3.5, new QuestPaint.Toast(false, "", say("toast.drill"), text, false));
               break;
            case "race":
               rewrite(n.kind(), 1.6, new QuestPaint.Toast(true, "", say("toast.race"), text, false));
               break;
            case "field_bonus":
               QUEUE.add(new QuestHud.Live(n.kind(), new QuestPaint.Toast(false, "gem", tr("blockclover.prelude.field.title"), text, false), 5.0));
               break;
            case "said":
               rewrite(n.kind(), 4.5, new QuestPaint.Toast(false, "", tr(n.source()), text, false));
               break;
            case "spar_down":
               rewrite(n.kind(), 5.0, new QuestPaint.Toast(false, "", tr("blockclover.spar.down.title"), tr(n.key(), n.step(), tr(n.source())), false));
               break;
            case "spar_breather":
               rewrite(n.kind(), 4.0, new QuestPaint.Toast(false, "", tr("blockclover.spar.breather.title"), tr(n.key(), n.level(), n.amount()), false));
         }
      }
   }

   public static void postQuietNotice(String kind, String title, String body, double seconds) {
      QUEUE.add(new QuestHud.Live(kind, new QuestPaint.Toast(false, "", title, body, false), Math.max(1.0, seconds)));
   }

   public static void showDodgeHint(String title, String body) {
      if (!hasLiveToastKind("dodge_hint")) {
         for (QuestHud.Live l : QUEUE) {
            if ("dodge_hint".equals(l.kind)) {
               return;
            }
         }

         QUEUE.add(new QuestHud.Live("dodge_hint", new QuestPaint.Toast(false, "dodge", title, body, false), 5.5));
      }
   }

   public static void dismissDodgeHint() {
      double now = toastClock();

      for (QuestHud.Live l : LIVE) {
         if ("dodge_hint".equals(l.kind)) {
            l.until = Math.min(l.until, now + 0.4);
         }
      }

      QUEUE.removeIf(lx -> "dodge_hint".equals(lx.kind));
   }

   public static void dismissReleaseGate() {
      QUEUE.removeIf(lx -> lx.kind.equals("release_gate"));

      for (QuestHud.Live l : LIVE) {
         if (l.kind.equals("release_gate")) {
            l.until = toastClock();
         }
      }
   }

   public static boolean hasLiveToastKind(String kind) {
      for (QuestHud.Live l : LIVE) {
         if (l.kind.equals(kind)) {
            return true;
         }
      }

      return false;
   }

   public static int paintToastForTest(CloverTexelSurface s, String label, String text) {
      return QuestPaint.toast(s, new QuestPaint.Toast(false, "", label, text, false));
   }

   private static void rewrite(String kind, double seconds, QuestPaint.Toast model) {
      QuestHud.Live chip = null;

      for (QuestHud.Live l : LIVE) {
         chip = l.kind.equals(kind) ? l : chip;
      }

      for (QuestHud.Live l : QUEUE) {
         chip = l.kind.equals(kind) ? l : chip;
      }

      if (chip == null) {
         chip = new QuestHud.Live(kind, null, seconds);
         if (kind.startsWith("spar_") && LIVE.size() >= 3) {
            LIVE.getFirst().until = Math.min(LIVE.getFirst().until, toastClock());
         }

         if (kind.equals("release_gate") && LIVE.size() >= 3) {
            QuestHud.Live oldest = LIVE.getFirst();
            oldest.until = Math.min(oldest.until, Math.max(oldest.born + 1.25, toastClock()));
         }

         if (!kind.equals("race") && !kind.startsWith("spar_") && !kind.equals("release_gate")) {
            QUEUE.add(chip);
         } else {
            QUEUE.addFirst(chip);
         }
      } else if (chip.slot >= 0) {
         chip.until = toastClock() + chip.seconds;
      }

      chip.model = model;
      chip.painted = false;
   }

   private static void onLevel(AfterLevel e) {
      CameraRenderState cam = e.getLevelRenderState().cameraRenderState;
      VIEW.set(e.getModelViewMatrix());
      VIEW_PROJ.set(CloverBookViewProjection.worldProjection()).mul(VIEW);
      camX = cam.pos.x;
      camY = cam.pos.y;
      camZ = cam.pos.z;
      capturedProjection = true;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !hidden() && !dialogueVisible() && !QuestClientModel.view().yardFaces().isEmpty()) {
         YardTargetGuide.draw(cam.pos, mc.level, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
      }
   }

   private static boolean project(double x, double y, double z, CloverTexelFrame f) {
      if (worldToClip(x, y, z, V4) && !(V4.w <= 0.05F)) {
         px = (V4.x / V4.w * 0.5 + 0.5) * f.width() / f.t();
         py = (0.5 - V4.y / V4.w * 0.5) * f.height() / f.t();
         return true;
      } else {
         return false;
      }
   }

   public static boolean worldToClip(double x, double y, double z, Vector4f clip) {
      if (!capturedProjection) {
         return false;
      } else {
         clip.set((float)(x - camX), (float)(y - camY), (float)(z - camZ), 1.0F).mul(VIEW_PROJ);
         return true;
      }
   }

   private static double bob(double phase) {
      return reducedMotion() ? 0.0 : Math.sin(clock() * 3.2 + phase) * 1.4;
   }

   private static int texelSnapped(double centre, CloverTexelFrame f) {
      return (int)Math.round(centre - 8.0) * f.t();
   }

   private static int px(double texels, CloverTexelFrame f) {
      return (int)Math.round(texels * f.t());
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      drawnToken = Integer.MIN_VALUE;
      paintedFieldPoint = null;
      kitchenWaypointOffset = 0;
      guideLabelX = Double.NaN;
      guideMarkX = Double.NaN;
      if (probe) {
         DRAWN_MARKS.clear();
         drawnGuide = null;
      }

      long frameAt = Util.getMillis();
      double dt = Math.min(0.1, (frameAt - lastFrame) / 1000.0);
      lastFrame = frameAt;
      if (!hidden() && mc.level != null) {
         CloverTexelFrame f = frame();
         boolean talk = dialogueVisible();
         if (!talk) {
            marks(g, f, delta.getGameTimeDeltaPartialTick(false));
         }

         if (!CloverHudLayers.covered() && tracker(g, f)) {
            CloverHudLayers.DRAWS[2]++;
         }

         bunkPrompt(g, f, mc);
         restCard(g, f);
         toasts(g, f, dt);
         if (talk) {
            dialogue(g, f);
         }
      }
   }

   private static void cell(GuiGraphicsExtractor g, CloverTexelFrame f, int cell, double x, double y, int tint) {
      cellX = px(x - 8.0, f);
      cellY = px(y - 8.0, f);
      f.push(g.pose(), cellX, cellY);
      MARKS.draw(g, 0, 0, cell * 16, 0, 16, 16, tint);
      g.pose().popMatrix();
   }

   public static void rallyPin(GuiGraphicsExtractor g, CloverTexelFrame f, Vec3 center) {
      if (project(center.x, center.y + 2.0, center.z, f) && !(px < 10.0) && !(py < 10.0) && !(px > f.cols() - 10) && !(py > f.rows() - 20)) {
         rallyMark(g, f, px, py, 0, true);
      }
   }

   public static boolean guidesHidden() {
      return hidden() || dialogueVisible();
   }

   public static boolean overlapsGuide(double x, double y) {
      return Math.abs(x - guideMarkX) < 16.0 && Math.abs(y - guideMarkY) < 16.0 || Math.abs(x - guideLabelX) < 44.0 && Math.abs(y - guideLabelY) < 13.5;
   }

   public static void rallyMark(GuiGraphicsExtractor g, CloverTexelFrame f, double x, double y, int icon, boolean primary) {
      if (MARKS.id() == null) {
         MARKS.upload(QuestPaint.marks());
      }

      int index = icon == 0 ? 0 : 5 + (icon - 1) * 2;
      cell(g, f, index, x, y, primary ? -4656966 : -663364698);
   }

   private static void marks(GuiGraphicsExtractor g, CloverTexelFrame f, float partial) {
      if (MARKS.id() == null) {
         MARKS.upload(QuestPaint.marks());
      }

      int cols = f.cols();
      int rows = f.rows();
      double plateY = Double.NaN;
      double plateX = 0.0;
      Entity me = Minecraft.getInstance().player;

      for (QuestHud.Mark m : MARK_LIST) {
         CloverPerson who = m.who;
         boolean idle = m.view.quest() == null;
         if (who != null && m.seen && (!idle || !(m.distance > 10.0))) {
            double x = Mth.lerp(partial, who.xo, who.getX());
            double y = Mth.lerp(partial, who.yo, who.getY());
            double z = Mth.lerp(partial, who.zo, who.getZ());
            if (project(x, y + who.getBbHeight() + 0.42, z, f) && !(px < 0.0) && !(py < 0.0) && !(px >= cols) && !(py >= rows)) {
               double distance = me == null
                  ? m.distance
                  : Math.sqrt(
                     Mth.square(x - Mth.lerp(partial, me.xo, me.getX()))
                        + Mth.square(y - Mth.lerp(partial, me.yo, me.getY()))
                        + Mth.square(z - Mth.lerp(partial, me.zo, me.getZ()))
                  );
               int alpha = (int)Math.round(255.0 * Mth.clamp((32.0 - distance) / 4.0, 0.0, 1.0) * PersonFade.of(who));
               int cell = idle ? 4 : (m.view.offer() ? 2 : (m.view.main() ? 1 : 3));
               double bob = bob(who.getId());
               cell(g, f, cell, px, py - 8.0 + bob, alpha << 24 | 16777215);
               if (probe) {
                  DRAWN_MARKS.put(who.getId(), new int[]{cellX, cellY, texelSnapped(px, f), texelSnapped(py - 8.0 + Math.round(bob), f)});
               }

               if (who == looked) {
                  plateX = px;
                  plateY = py - 20.0;
               }
            }
         }
      }

      CloverPerson who = looked;
      if (who != null && !lookedName.isEmpty()) {
         if (Double.isNaN(plateY)
            && project(
               Mth.lerp(partial, who.xo, who.getX()),
               Mth.lerp(partial, who.yo, who.getY()) + who.getBbHeight() + 0.42,
               Mth.lerp(partial, who.zo, who.getZ()),
               f
            )) {
            plateX = px;
            plateY = py - 4.0;
         }

         if (!Double.isNaN(plateY)) {
            if (!lookedName.equals(paintedName) || NAME.id() == null) {
               QuestPaint.name(NAME_S, lookedName);
               NAME.upload(NAME_S);
               paintedName = lookedName;
            }

            f.push(g.pose(), px(plateX - 120.0, f), px(plateY - 18.0, f));
            NAME.draw(g, 0, 0, 0, 0, 240, 18, Math.round(255.0F * PersonFade.of(who)) << 24 | 16777215);
            g.pose().popMatrix();
         }
      }

      if (guide) {
         if (guideMetres != paintedMetres || PILL.id() == null) {
            QuestPaint.pill(PILL_S, say("guide.metres", guideMetres));
            PILL.upload(PILL_S);
            paintedMetres = guideMetres;
         }

         double guideBob = 0.0;
         int edge = 26;
         if (guideAtFeet && me != null) {
            guideY = Mth.lerp(partial, me.yo, me.getY()) + 1.4;
         }

         int foot = Math.max(edge, (BattleMode.on() ? 61 : 32 * f.guiScale() / f.t()) + 8 + 11);
         boolean front = project(guideX, guideY, guideZ, f);
         double lx;
         double ly;
         int cellx;
         double ax;
         double ay;
         if (front && px >= edge && py >= edge && px < cols - edge && py < rows - foot) {
            cellx = 0;
            ax = px;
            guideBob = fieldPoint == null ? bob(0.0) : 0.0;
            ay = fieldPoint == null ? py - 8.0 + guideBob : py + 3.0;
            paintedFieldPoint = fieldPoint;
            lx = px;
            ly = py + (fieldPoint == null ? 8 : 17);
         } else {
            V4.set((float)(guideX - camX), (float)(guideY - camY), (float)(guideZ - camZ), 0.0F).mul(VIEW);
            double dx = V4.x;
            double dy = -V4.y;
            double len = Math.sqrt(dx * dx + dy * dy);
            if (len < 1.0E-4) {
               dx = 0.0;
               dy = 1.0;
            } else {
               dx /= len;
               dy /= len;
            }

            double rx = cols / 2.0 - edge;
            double ry = rows / 2.0 - (dy > 0.0 ? foot : edge);
            double k = 1.0 / Math.sqrt(dx * dx / (rx * rx) + dy * dy / (ry * ry));
            ax = cols / 2.0 + dx * k;
            ay = rows / 2.0 + dy * k;
            cellx = 5 + Math.floorMod((int)Math.round(Math.atan2(dx, -dy) / (Math.PI / 4)), 8);
            double back = 13.0 * Math.abs(dy) + 38.0 * Math.abs(dx);
            lx = ax - dx * back;
            ly = ay - dy * back;
            double left = Math.min(ax - 8.0, lx - 36.0);
            double right = Math.max(ax + 8.0, lx + 36.0);
            double top = Math.min(ay - 8.0, ly - 5.5);
            double bottom = Math.max(ay + 8.0, ly + 5.5);
            int clearance = ClientFarming.kitchenClearance(left, top, right, bottom);
            if (clearance <= 0 || !(Minecraft.getInstance().gui.screen() instanceof ChatScreen) && !(bottom + clearance > rows - foot)) {
               kitchenWaypointOffset = clearance;
               ay += clearance;
               ly += clearance;
            } else {
               kitchenWaypointOffset = (int)Math.ceil(ClientFarming.kitchenRight() + 3 - left);
               ax += kitchenWaypointOffset;
               lx += kitchenWaypointOffset;
            }
         }

         guideMarkX = ax;
         guideMarkY = ay;
         guideLabelX = lx;
         guideLabelY = ly;
         cell(g, f, cellx, ax, ay, -1);
         if (probe) {
            drawnGuide = new int[]{cellX, cellY, cellx, texelSnapped(ax, f), texelSnapped(ay - guideBob + Math.round(guideBob), f)};
         }

         f.push(g.pose(), px(lx - 36.0, f), px(ly - 5.5, f));
         PILL.draw(g, 0, 0);
         g.pose().popMatrix();
      }
   }

   public static int trackerEffectsTopTexels(CloverTexelFrame f) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && !player.getActiveEffects().isEmpty() ? (54 * f.guiScale() + f.t() - 1) / f.t() + 4 : 6;
   }

   private static int trackerTop(CloverTexelFrame f, @Nullable LocalPlayer player) {
      int top = player != null && !player.getActiveEffects().isEmpty() ? (54 * f.guiScale() + f.t() - 1) / f.t() + 4 : 6;
      PartyFramesLayout.Rect map = MinimapBounds.topRight(f);
      if (map != null) {
         int tx = f.cols() - 6 - 196;
         if (map.x() < tx + 196 && map.right() > tx) {
            top = Math.max(top, map.bottom() + 4);
         }
      }

      return top;
   }

   @Nullable
   public static PartyFramesLayout.Rect trackerRectTexels(CloverTexelFrame f) {
      QuestPaint.Tracker m = tracker;
      if (m != null && !hidden() && !CloverHudLayers.covered()) {
         if (!m.equals(paintedTracker) || TRACKER.id() == null) {
            trackerH = QuestPaint.tracker(TRACKER_S, m);
            TRACKER.upload(TRACKER_S);
            paintedTracker = m;
         }

         if (trackerH <= 0) {
            return null;
         } else {
            int x = f.cols() - 6 - 196;
            int y = trackerTop(f, Minecraft.getInstance().player);
            return new PartyFramesLayout.Rect(x, y, 196, trackerH);
         }
      } else {
         return null;
      }
   }

   private static boolean tracker(GuiGraphicsExtractor g, CloverTexelFrame f) {
      QuestPaint.Tracker m = tracker;
      if (m == null) {
         return true;
      } else {
         if (!m.equals(paintedTracker) || TRACKER.id() == null) {
            trackerH = QuestPaint.tracker(TRACKER_S, m);
            TRACKER.upload(TRACKER_S);
            paintedTracker = m;
         }

         int tx = (f.cols() - 6 - 196) * f.t();
         int ty = trackerTop(f, Minecraft.getInstance().player) * f.t();
         if (CloverHudLayers.tabListOverlaps(tx, ty, tx + 196 * f.t(), ty + trackerH * f.t())) {
            return false;
         } else {
            f.push(g.pose(), tx, ty);
            TRACKER.draw(g, 0, 0, 0, 0, 200, trackerH, -1);
            g.pose().popMatrix();
            return true;
         }
      }
   }

   private static void toasts(GuiGraphicsExtractor g, CloverTexelFrame f, double dt) {
      double y = PartyInviteCard.draw(g, f);
      if (!LIVE.isEmpty()) {
         double now = toastClock();
         boolean still = reducedMotion();

         for (QuestHud.Live l : LIVE) {
            if (!l.painted) {
               l.height = QuestPaint.toast(TOAST_S, l.model);
               TOAST[l.slot].upload(TOAST_S);
               l.painted = true;
            }

            double age = now - l.born;
            double in = Mth.clamp(age / 0.22, 0.0, 1.0);
            double out = Mth.clamp((l.until - now) / 0.4, 0.0, 1.0);
            l.y = !Double.isNaN(l.y) && !still ? l.y + (y - l.y) * Math.min(1.0, dt * 14.0) : y;
            int rise = still ? 0 : (int)Math.round((1.0 - in) * (1.0 - in) * 6.0);
            int tint = (int)Math.round(255.0 * Math.min(in, out)) << 24 | 16777215;
            f.push(g.pose(), f.centreX(320), ((int)Math.round(l.y) + rise) * f.t());
            TOAST[l.slot].draw(g, 0, 0, 0, 0, 320, Math.min(96, l.height + 2), tint);
            g.pose().popMatrix();
            y += l.height + 5;
         }
      }
   }

   private static void dialogue(GuiGraphicsExtractor g, CloverTexelFrame f) {
      QuestDialoguePayload b = box;
      if (b != null) {
         Entity who = speaker;
         if (who != null && who.isRemoved()) {
            speaker = null;
            who = null;
         }

         boolean one = b.replies().size() <= 1;
         boolean interactive = talking();
         if (paintedBox == null
            || paintedToken != b.token()
            || paintedBox.selected() != selected
            || paintedBox.crest() != (who == null)
            || paintedBox.keyConfirm().isEmpty() == interactive
            || DIALOGUE.id() == null) {
            List<String> replies = new ArrayList<>(b.replies().size());
            b.replies().forEach(r -> replies.add(tr(r.text())));
            String name = tr(b.speakerName());
            QuestPaint.Dialogue m = new QuestPaint.Dialogue(
               name.isEmpty() ? nameOf(b.speaker()) : name,
               replies,
               one ? 0 : selected,
               who == null,
               interactive ? "ENTER" : "",
               say(one ? "dialogue.next" : "dialogue.choose"),
               "ESC",
               say("dialogue.leave")
            );
            QuestPaint.dialogue(DIALOGUE_S, m);
            DIALOGUE.upload(DIALOGUE_S);
            if (paintedToken != b.token() || DIALOGUE_TEXT.id() == null) {
               QuestPaint.dialogueText(TEXT_S, lines);
               DIALOGUE_TEXT.upload(TEXT_S);
            }

            paintedBox = m;
            paintedToken = b.token();
         }

         int ox = f.centreX(500);
         int oy = dialogueTop(f);
         f.push(g.pose(), ox, oy);
         DIALOGUE.draw(g, 0, 0);
         int shown = revealed() ? chars : (int)((Util.getMillis() - boxAt) * 55.0 / 1000.0);
         TypingSound.frame(lines, shown);

         for (int i = 0; i < lines.size() && shown > 0; i++) {
            int n = Math.min(shown, lines.get(i).length());
            if (n > 0) {
               DIALOGUE_TEXT.draw(g, 106, 45 + i * 11, 0, i * 11, ends[i][n - 1] + 1, 11, -1);
            }

            shown -= lines.get(i).length();
         }

         g.pose().popMatrix();
         if (who != null) {
            portrait(g, f, ox, oy, who);
         }

         drawnToken = b.token();
         drawnTop = oy;
      }
   }

   static int drawnDialogueTop(int token) {
      return drawnToken == token ? drawnTop : -1;
   }

   private static void portrait(GuiGraphicsExtractor g, CloverTexelFrame f, int ox, int oy, Entity who) {
      Minecraft mc = Minecraft.getInstance();
      int t = f.t();
      int gs = f.guiScale();
      int[] well = QuestPaint.DLG_WELL;
      float pxPerBlock = 68.0F * t;
      int x0 = -Math.floorDiv(-(ox + well[0] * t), gs);
      int y0 = -Math.floorDiv(-(oy + well[1] * t), gs);
      int x1 = Math.floorDiv(ox + (well[0] + well[2]) * t, gs);
      int y1 = Math.floorDiv(oy + (well[1] + well[3]) * t, gs);
      float headX = ox + (well[0] + well[2] / 2.0F) * t;
      float height = who.getBbHeight() / (who instanceof LivingEntity living ? living.getScale() : 1.0F);
      float feetY = oy + (well[1] + well[3] * 0.5F) * t + height * 0.86F * pxPerBlock;
      float tx = (headX - (x0 * gs + (x1 - x0) * gs / 2.0F)) / pxPerBlock;
      float ty = (feetY - (y0 * gs + (y1 - y0) * gs / 2.0F)) / pxPerBlock;
      EntityRenderer<? super Entity, ?> renderer = mc.getEntityRenderDispatcher().getRenderer(who);
      EntityRenderState state = CharacterRenderer.guiPreview(() -> renderer.createRenderState(who, 1.0F));
      state.shadowPieces.clear();
      state.outlineColor = 0;
      state.isInvisible = false;
      if (state instanceof LivingEntityRenderState livingx) {
         livingx.bodyRot = 158.0F;
         livingx.yRot = 0.0F;
         livingx.xRot = 0.0F;
         livingx.boundingBoxWidth = livingx.boundingBoxWidth / livingx.scale;
         livingx.boundingBoxHeight = livingx.boundingBoxHeight / livingx.scale;
         livingx.scale = 1.0F;
      }

      g.entity(state, pxPerBlock / gs, new Vector3f(tx, ty, 0.0F), FLIP, NO_TURN, x0, y0, x1, y1);
   }

   static int toastsShown() {
      return LIVE.size();
   }

   static int toastsQueued() {
      return QUEUE.size();
   }

   static List<String> keepsakesReceived() {
      return List.copyOf(KEEPSAKES_RECEIVED);
   }

   static boolean trackerShown() {
      return tracker != null && !hidden();
   }

   static List<String> trackerCounterLines() {
      return trackerShown() && paintedTracker != null
         ? Stream.of(paintedTracker.round(), paintedTracker.counter(), paintedTracker.completed()).filter(line -> !line.isEmpty()).toList()
         : List.of();
   }

   static List<String> trackerWaitLines() {
      return trackerShown() && paintedTracker != null
         ? paintedTracker.ideas().stream().flatMap(idea -> Stream.of(idea.title(), idea.destination())).toList()
         : List.of();
   }

   static List<String> trackerLines() {
      if (trackerShown() && paintedTracker != null) {
         QuestPaint.Tracker m = paintedTracker;
         List<String> lines = new ArrayList<>(List.of(m.kind(), m.level(), m.title(), m.step().text(), m.round(), m.counter(), m.completed(), m.where()));
         if (!m.compact() || !m.ideas().isEmpty()) {
            lines.add(m.hint().text());
         }

         if (!m.ideas().isEmpty()) {
            lines.add(m.journalKey() + " " + m.waiting());
            lines.addAll(trackerWaitLines());
         }

         if (!m.compact()) {
            lines.add(m.clock());
         }

         lines.removeIf(String::isEmpty);
         return List.copyOf(lines);
      } else {
         return List.of();
      }
   }

   static List<String> trackerObjectiveKeys() {
      return trackerShown() && paintedTracker != null ? paintedTracker.step().keyNames() : List.of();
   }

   static String drillHintState() {
      String live = LIVE.stream()
         .filter(chip -> chip.kind.equals("drill_hint"))
         .findFirst()
         .map(chip -> "up in slot " + chip.slot + (chip.painted ? ", painted" : ", not painted yet"))
         .orElse("not up");
      boolean queued = QUEUE.stream().anyMatch(chip -> chip.kind.equals("drill_hint"));
      return "received "
         + drillHintsReceived
         + ", "
         + live
         + (queued ? ", queued behind " + LIVE.stream().map(chip -> chip.kind).toList() : "")
         + (hidden() ? ", HUD hidden" : "");
   }

   static String drillHintShown() {
      return hidden() ? "" : LIVE.stream().filter(chip -> chip.kind.equals("drill_hint") && chip.painted).map(chip -> chip.model.text()).findFirst().orElse("");
   }

   public static int trackerBottom() {
      CloverTexelFrame f = frame();
      return trackerShown() ? (trackerTop(f, Minecraft.getInstance().player) + trackerH + 2) * f.t() / f.guiScale() : 0;
   }

   public static List<String> dropChips() {
      List<String> out = new ArrayList<>();

      for (QuestHud.Live l : LIVE) {
         if (l.kind.equals("drop")) {
            out.add(l.item + " x" + l.amount + " up");
         }
      }

      for (QuestHud.Live lx : QUEUE) {
         if (lx.kind.equals("drop")) {
            out.add(lx.item + " x" + lx.amount);
         }
      }

      return out;
   }

   public static boolean guideShown() {
      return guide && !hidden() && !dialogueVisible();
   }

   static String trackerWhere() {
      return tracker == null ? "" : tracker.where();
   }

   @Nullable
   public static Vec3 fieldGuideFor(FarmSites.Row row) {
      return fieldPoint != null && row.questName().equals(QuestClientModel.waypoint().placeName()) ? fieldPoint : null;
   }

   @Nullable
   static Vec3 paintedFieldPoint() {
      return Minecraft.getInstance().gui.screen() == null && guideShown() ? paintedFieldPoint : null;
   }

   static boolean cursorFree() {
      return cursorFree;
   }

   static int selected() {
      return selected;
   }

   static boolean answered() {
      return sent;
   }

   static double[] replyPoint(int k) {
      Window w = Minecraft.getInstance().getWindow();
      CloverTexelFrame f = frame();
      int[] c = QuestPaint.replyCell(k, box.replies().size());
      return new double[]{
         (f.centreX(500) + (c[0] + c[2] / 2.0) * f.t()) * w.getScreenWidth() / w.getWidth(),
         (dialogueTop(f) + (c[1] + c[3] / 2.0) * f.t()) * w.getScreenHeight() / w.getHeight()
      };
   }

   static boolean portraitShown() {
      return box != null && speaker != null;
   }

   static {
      for (int i = 0; i < 3; i++) {
         TOAST[i] = new CloverUiTexture("quest_toast_" + i);
      }

      VIEW = new Matrix4f();
      VIEW_PROJ = new Matrix4f();
      V4 = new Vector4f();
      FLIP = new Quaternionf().rotateZ((float) Math.PI);
      NO_TURN = new Quaternionf();
      DRAWN_MARKS = new HashMap<>();
      lines = List.of();
      ends = new int[0][];
      hoverX = Double.NaN;
      paintedToken = Integer.MIN_VALUE;
      drawnToken = Integer.MIN_VALUE;
      completedCounter = "";
      guideMarkX = Double.NaN;
      guideLabelX = Double.NaN;
      paintedMetres = -1;
      GUIDE_STATE = new WaypointGuideRules.QuestGuideState();
      showWhereLine = true;
      PEOPLE = new ArrayList<>();
      MARK_LIST = new ArrayList<>();
      lookedName = "";
      paintedName = "";
      LIVE = new ArrayList<>();
      QUEUE = new ArrayDeque<>();
      KEEPSAKES_RECEIVED = new ArrayList<>();
      SLOT_USED = new boolean[3];
      paintedUse = "";
      REST = new CloverUiTexture("quest_rest");
      PROMPT = new CloverUiTexture("quest_prompt");
      REST_S = new CloverTexelSurface(264, 66);
      PROMPT_S = new CloverTexelSurface(240, 17);
   }

   private static final class Live {
      QuestPaint.Toast model;
      final String kind;
      long amount;
      String item = "";
      double born;
      double until;
      final double seconds;
      int slot = -1;
      int height;
      double y = Double.NaN;
      boolean painted;

      Live(String kind, QuestPaint.Toast model, double seconds) {
         this.kind = kind;
         this.model = model;
         this.seconds = seconds;
      }
   }

   private static final class Mark {
      final QuestView.MarkView view;
      @Nullable
      CloverPerson who;
      boolean seen;
      double distance;

      Mark(QuestView.MarkView view) {
         this.view = view;
      }
   }
}
