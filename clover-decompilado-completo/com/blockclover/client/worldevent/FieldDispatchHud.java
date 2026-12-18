package com.blockclover.client.worldevent;

import com.blockclover.BlockClover;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.quest.WaypointGuideRules;
import com.blockclover.worldevent.EventDispatch;
import com.blockclover.worldgen.HageWorld;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class FieldDispatchHud {
   public static final KeyMapping JOIN = new KeyMapping("worldevent.blockclover.key", 85, BlockCloverClient.KEYS);
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("field_dispatch");
   private static EventDispatch current = EventDispatch.CLEAR;
   private static EventDispatch painted;
   private static long lastProbe;
   private static int oldSeconds;
   private static int oldDistance;
   private static String oldBearing = "";
   private static String oldKey = "";
   private static String oldLang = "";
   private static final int[] DRAWN = new int[3];
   private static final WaypointGuideRules.WorldEventGuideState GUIDE_STATE = new WaypointGuideRules.WorldEventGuideState();
   private static final EventGroupLayout GROUPS = new EventGroupLayout((x, y) -> QuestHud.overlapsGuide(x, y) || EventPropMarks.overlaps(x, y));
   private static final Vector4f CLIP = new Vector4f();
   private static int groupMarksDrawn;
   @Nullable
   private static LocalPlayer lastPlayer;
   private static boolean showRallyPin;

   private FieldDispatchHud() {
   }

   public static EventDispatch current() {
      return current;
   }

   public static int[] drawn() {
      return (int[])DRAWN.clone();
   }

   public static boolean rallyPinShown() {
      return showRallyPin;
   }

   public static int groupMarksDrawn() {
      return groupMarksDrawn;
   }

   public static String lastBearing() {
      return oldBearing;
   }

   public static void register(IEventBus bus) {
      EventPropMarks.register();
      bus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(JOIN));
      bus.addListener(RegisterGuiLayersEvent.class, e -> e.registerAboveAll(BlockClover.id("field_dispatch"), FieldDispatchHud::draw));
      bus.addListener(RegisterClientPayloadHandlersEvent.class, e -> e.register(EventDispatch.TYPE, (data, ctx) -> {
         current = data;
         groupMarksDrawn = 0;
         if (data.kind().isEmpty()) {
            showRallyPin = false;
            GUIDE_STATE.reset();
            oldBearing = "";
            FieldBoundary.clear();
         }

         painted = null;
      }));
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         current = EventDispatch.CLEAR;
         painted = null;
         showRallyPin = false;
         groupMarksDrawn = 0;
         oldBearing = "";
         GUIDE_STATE.reset();
         lastPlayer = null;
         FieldBoundary.clear();
      });
      NeoForge.EVENT_BUS
         .addListener(
            Pre.class,
            e -> {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player == null || !mc.player.isAlive() || mc.player != lastPlayer) {
                  GUIDE_STATE.reset();
                  lastPlayer = mc.player;
                  showRallyPin = false;
                  painted = null;
               }

               boolean pressed = CloverPressGate.fresh(JOIN);
               if (pressed
                  && !current.kind().isEmpty()
                  && !FieldDispatchPaint.terminal(current.phase())
                  && current.member().equals("invite")
                  && mc.gui.screen() == null
                  && !QuestHud.guidesHidden()
                  && mc.player != null) {
                  mc.player.connection.sendCommand("cloverevent join");
               }
            }
         );
   }

   private static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
      groupMarksDrawn = 0;
      EventPropMarks.reset();
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      boolean recovering = current.member().equals("recover") && (mc.gui.screen() == null || mc.gui.screen() instanceof DeathScreen);
      if (!current.kind().isEmpty() && p != null && mc.level != null && (recovering || p.isAlive() && mc.gui.screen() == null) && !QuestHud.guidesHidden()) {
         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
         boolean joined = current.member().equals("joined");
         boolean inHage = p.level().dimension() == HageWorld.LEVEL;
         Vec3 center = Vec3.atBottomCenterOf(current.center());
         long tick = mc.level.getGameTime();
         if (tick != lastProbe || painted != current || TEXTURE.id() == null) {
            lastProbe = tick;
            int seconds = Math.clamp((current.endTick() - tick + 19L) / 20L, 0, 86400);
            double flatDist = joined && inHage ? Math.hypot(center.x - p.getX(), center.z - p.getZ()) : 0.0;
            double vertDist = joined && inHage ? Math.abs(center.y - p.getY()) : 0.0;
            double turn = joined && inHage ? Mth.wrapDegrees(Math.toDegrees(Math.atan2(p.getX() - center.x, center.z - p.getZ())) - p.getYRot()) : 0.0;
            WaypointGuideRules.WorldEventDecision decision = WaypointGuideRules.stepWorldEventGuide(
               GUIDE_STATE,
               new WaypointGuideRules.WorldEventInput(
                  current.kind(),
                  current.phase(),
                  current.member(),
                  current.site(),
                  current.center().getX(),
                  current.center().getY(),
                  current.center().getZ(),
                  inHage,
                  p.isAlive(),
                  flatDist,
                  vertDist,
                  turn
               )
            );
            String direction = decision.bearing();
            showRallyPin = decision.showRallyPin();
            int distance = decision.showDistance() && joined && inHage ? (int)Math.round(center.distanceTo(p.position())) : 0;
            String key = JOIN.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            String lang = mc.getLanguageManager().getSelected();
            if (painted != current
               || seconds != oldSeconds
               || distance != oldDistance
               || !direction.equals(oldBearing)
               || !key.equals(oldKey)
               || !lang.equals(oldLang)
               || TEXTURE.id() == null) {
               TEXTURE.upload(FieldDispatchPaint.paint(current, seconds, direction, distance, key, FieldDispatchHud::t));
               painted = current;
               oldSeconds = seconds;
               oldDistance = distance;
               oldBearing = direction;
               oldKey = key;
               oldLang = lang;
            }
         }

         int partyFoot = PartyFrames.bottom();
         int taskFoot = Math.ceilDiv(ClientFarming.taskHudBottom() * f.guiScale(), f.t());
         int x = 8;
         int top = FieldNoticeLayout.top(Math.max(partyFoot, taskFoot));
         if (taskFoot > 0 && top + 84 > f.rows() - 4) {
            x = ClientFarming.kitchenRight() + 6;
            top = FieldNoticeLayout.top(partyFoot);
         }

         f.push(g.pose(), x * f.t(), top * f.t());
         f.probe(g.pose(), DRAWN);
         TEXTURE.draw(g, 0, 0);
         g.pose().popMatrix();
         if (inHage
            && p.isAlive()
            && !FieldDispatchPaint.terminal(current.phase())
            && !current.member().equals("locked")
            && !current.member().equals("recover")) {
            GROUPS.reset(f.cols(), f.rows(), x + 242, top + 84);
            EventPropMarks.draw(g, f, delta.getGameTimeDeltaPartialTick(false), x + 242, top + 84);
            groupMarksDrawn = EventPropMarks.drawn();
            if (current.groups().contains(current.center())) {
               groupMark(g, f, current.center(), true, joined && !showRallyPin);
            }

            for (int i = 0; i < current.groups().size(); i++) {
               BlockPos group = current.groups().get(i);
               if (!group.equals(current.center())) {
                  groupMark(g, f, group, false, false);
               }
            }
         }
      }
   }

   private static void groupMark(GuiGraphicsExtractor g, CloverTexelFrame f, BlockPos group, boolean primary, boolean arrived) {
      if (!EventPropMarks.replaces(group)) {
         if (QuestHud.worldToClip(group.getX() + 0.5, group.getY() + 2, group.getZ() + 0.5, CLIP)) {
            int index = GROUPS.place(CLIP.x, CLIP.y, CLIP.w, arrived);
            if (index >= 0) {
               QuestHud.rallyMark(g, f, GROUPS.x(index), GROUPS.y(index), GROUPS.icon(index), primary);
               groupMarksDrawn++;
            }
         }
      }
   }

   private static String t(String key, Object... args) {
      return Component.translatable("worldevent.blockclover." + key, args).getString();
   }
}
