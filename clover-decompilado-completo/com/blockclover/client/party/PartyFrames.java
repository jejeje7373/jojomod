package com.blockclover.client.party;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.party.PartyPayloads;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public final class PartyFrames {
   private static final double FAR_BLOCKS = 64.0;
   private static final int MAX_SURF_W = 275;
   private static final int MAX_SURF_H = 234;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("party_frames");
   @Nullable
   private static CloverTexelSurface surface;
   private static List<PartyHudPaint.Member> members = List.of();
   @Nullable
   private static PartyFrames.PaintKey paintedKey;
   @Nullable
   private static PartyFramesLayout.Rect lastRect;
   private static int lastVisibleCount;
   private static int lastMoreCount;
   private static boolean lastHiddenByTab;
   @Nullable
   private static Field bossEventsField;
   private static boolean bossFieldChecked;

   private PartyFrames() {
   }

   static void clear() {
      members = List.of();
      paintedKey = null;
      lastRect = null;
      lastVisibleCount = 0;
      lastMoreCount = 0;
      lastHiddenByTab = false;
   }

   static void tick(Minecraft mc) {
      if (mc.player != null && mc.level != null && ClientParties.inParty()) {
         if (CloverHudLayers.hidden() || CloverHudLayers.covered()) {
            lastRect = null;
            lastVisibleCount = 0;
            lastMoreCount = 0;
            lastHiddenByTab = false;
         }

         if (mc.player.tickCount % 5 == 0) {
            members = read(mc);
         }
      } else {
         members = List.of();
         lastRect = null;
         lastVisibleCount = 0;
         lastMoreCount = 0;
         lastHiddenByTab = false;
      }
   }

   private static List<PartyHudPaint.Member> read(Minecraft mc) {
      List<PartyHudPaint.Member> out = new ArrayList<>();

      for (PartyPayloads.Member m : ClientParties.named()) {
         if (!m.id().equals(mc.player.getUUID())) {
            PartyPayloads.Frame f = ClientParties.frame(m.id());
            if (f == null) {
               f = new PartyPayloads.Frame(m.id(), 0.0F, 0.0F, 0.0F, 0.0F, 0, m.online() ? 0 : 2);
            }

            Entity body = mc.level.getEntity(m.id());
            boolean far = body == null || body.distanceToSqr(mc.player) > 4096.0;
            int flags = f.flags() | (m.online() ? 0 : 2) | (far ? 4 : 0);
            out.add(
               new PartyHudPaint.Member(m.id(), m.name(), f.level(), f.health(), f.maxHealth(), f.mana(), f.maxMana(), flags, ClientParties.isLeader(m.id()))
            );
         }
      }

      return List.copyOf(out);
   }

   public static int bottom() {
      return 0;
   }

   @Nullable
   public static PartyFramesLayout.Rect rect() {
      return lastRect;
   }

   public static int visibleCount() {
      return lastVisibleCount;
   }

   public static int moreCount() {
      return lastMoreCount;
   }

   public static boolean hiddenByTabList() {
      return lastHiddenByTab;
   }

   public static void draw(GuiGraphicsExtractor g, CloverTexelFrame f) {
      List<PartyHudPaint.Member> now = members;
      if (now.isEmpty()) {
         lastRect = null;
         lastVisibleCount = 0;
         lastMoreCount = 0;
         lastHiddenByTab = false;
      } else {
         PartyFramesLayout.Rect quest = QuestHud.trackerRectTexels(f);
         int effectsTop = QuestHud.trackerEffectsTopTexels(f);
         PartyFramesLayout.Rect minimap = MinimapBounds.topRight(f);
         PartyFramesLayout.BossBounds boss = activeBossBounds(f);
         int leftClear = leftHudClearance(f);
         PartyFramesLayout.Layout layout = PartyFramesLayout.compute(f.cols(), f.rows(), now.size(), quest, effectsTop, minimap, boss, leftClear);
         PartyFramesLayout.Rect bounds = layout.bounds();
         if (bounds != null && !layout.slots().isEmpty()) {
            int bx = bounds.x();
            int by = bounds.y();
            int bw = Math.min(275, bounds.w() + 3);
            int bh = Math.min(234, bounds.h() + 3);
            int px = bx * f.t();
            int py = by * f.t();
            if (CloverHudLayers.tabListOverlaps(px, py, px + bw * f.t(), py + bh * f.t())) {
               lastRect = null;
               lastVisibleCount = 0;
               lastMoreCount = 0;
               lastHiddenByTab = true;
            } else {
               List<PartyFramesLayout.Slot> relSlots = new ArrayList<>(layout.slots().size());

               for (PartyFramesLayout.Slot sl : layout.slots()) {
                  relSlots.add(new PartyFramesLayout.Slot(sl.x() - bx, sl.y() - by, sl.index()));
               }

               PartyFramesLayout.More relMore = layout.more() == null
                  ? null
                  : new PartyFramesLayout.More(layout.more().count(), layout.more().x() - bx, layout.more().y() - by);
               PartyFrames.PaintKey key = new PartyFrames.PaintKey(now, List.copyOf(relSlots), relMore, bw, bh);
               if (TEXTURE.id() == null || !key.equals(paintedKey)) {
                  CloverTexelSurface s = surface();
                  Arrays.fill(s.data, 0);

                  for (PartyFramesLayout.Slot sl : relSlots) {
                     PartyHudPaint.frame(s, sl.x(), sl.y(), I18n::get, now.get(sl.index()));
                  }

                  if (relMore != null) {
                     PartyHudPaint.moreAt(s, I18n::get, relMore.count(), relMore.x(), relMore.y());
                  }

                  TEXTURE.upload(s);
                  paintedKey = key;
               }

               f.push(g.pose(), px, py);
               TEXTURE.draw(g, 0, 0, 0, 0, bw, bh, -1);

               for (PartyFramesLayout.Slot sl : relSlots) {
                  PartyHudPaint.Member member = now.get(sl.index());
                  PartyFaces.draw(g, member.id(), sl.x() + 4, sl.y() + 5, member.offline());
               }

               g.pose().popMatrix();
               lastRect = bounds;
               lastVisibleCount = relSlots.size();
               lastMoreCount = relMore == null ? 0 : relMore.count();
               lastHiddenByTab = false;
            }
         } else {
            lastRect = null;
            lastVisibleCount = 0;
            lastMoreCount = 0;
            lastHiddenByTab = false;
         }
      }
   }

   private static CloverTexelSurface surface() {
      CloverTexelSurface s = surface;
      if (s == null) {
         s = new CloverTexelSurface(275, 234);
         surface = s;
      }

      return s;
   }

   private static int leftHudClearance(CloverTexelFrame f) {
      CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
      int clear = vitals.x() + vitals.w() + 6;
      if (!FieldDispatchHud.current().kind().isEmpty()) {
         int[] ev = FieldDispatchHud.drawn();
         int evX = ev[2] > 0 ? ev[0] / ev[2] : 8;
         clear = Math.max(clear, evX + 242 + 6);
      }

      int kitchenRight = ClientFarming.kitchenRight();
      if (kitchenRight > 0) {
         clear = Math.max(clear, kitchenRight + 6);
      }

      return clear;
   }

   @Nullable
   private static PartyFramesLayout.BossBounds activeBossBounds(CloverTexelFrame f) {
      Minecraft mc = Minecraft.getInstance();
      BossHealthOverlay overlay = mc.gui.hud.getBossOverlay();
      if (overlay == null) {
         return null;
      } else {
         if (!bossFieldChecked) {
            bossFieldChecked = true;

            try {
               for (Field field : BossHealthOverlay.class.getDeclaredFields()) {
                  if (Map.class.isAssignableFrom(field.getType())) {
                     field.setAccessible(true);
                     bossEventsField = field;
                     break;
                  }
               }
            } catch (RuntimeException var13) {
               bossEventsField = null;
            }
         }

         if (bossEventsField == null) {
            return null;
         } else {
            try {
               if (bossEventsField.get(overlay) instanceof Map<?, ?> events && !events.isEmpty()) {
                  int guiW = mc.getWindow().getGuiScaledWidth();
                  int guiH = mc.getWindow().getGuiScaledHeight();
                  int gs = f.guiScale();
                  int t = f.t();
                  int bottomGui = Math.min(guiH / 3, 12 + events.size() * 19) + 2;
                  int left = Math.floorDiv((guiW / 2 - 91) * gs, t);
                  int right = Math.ceilDiv((guiW / 2 + 91) * gs, t);
                  int bottom = Math.ceilDiv(bottomGui * gs, t);
                  return new PartyFramesLayout.BossBounds(left, right, bottom);
               } else {
                  return null;
               }
            } catch (RuntimeException | IllegalAccessException var12) {
               return null;
            }
         }
      }
   }

   private record PaintKey(List<PartyHudPaint.Member> members, List<PartyFramesLayout.Slot> relSlots, @Nullable PartyFramesLayout.More relMore, int bw, int bh) {
   }
}
