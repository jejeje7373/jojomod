package com.blockclover.client.farming;

import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverKeyHint;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmGoods;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.network.KitchenCookPayload;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

final class KitchenPanel {
   static final int W = 218;
   static final int LIST_H = 266;
   static final int STEPS_H = 188;
   private static final int MARGIN = 4;
   private static int paintedHeight;
   private static int paintedLeft;
   private static int paintedTop;
   private static int paintedRight;
   private static int paintedBottom;
   private static final int[] PROBE = new int[3];
   private static boolean lastList;
   @Nullable
   private static KitchenPlan lastPlan;
   @Nullable
   private static KitchenCookPayload lastOwn;
   private static final int ROW = 36;
   private static final int LINES = 5;
   private static final int RINGS = 8;
   private static final int RING = 17;
   private static final int BAD = -7124942;

   private KitchenPanel() {
   }

   static boolean shown() {
      return KitchenInput.list() || KitchenInput.plan() != null;
   }

   static int draw(
      GuiGraphicsExtractor g, Minecraft mc, FarmStatePayload state, double now, CloverTexelFrame hud, int y, @Nullable int[] map, int rise, boolean showMark
   ) {
      if (shown()) {
         lastList = KitchenInput.list();
         if (!lastList) {
            lastPlan = KitchenInput.plan();
            lastOwn = KitchenCooks.own();
         }
      }

      if (lastList || lastPlan != null && lastOwn != null) {
         int h = lastList ? 266 : 188;
         CloverTexelFrame frame = CloverTexelFrame.menu(mc.getWindow());
         int hudT = hud.t();
         if (map != null && map[0] * hudT < 222 * frame.t() && map[1] * hudT < y * hudT + h * frame.t() && map[3] > y) {
            y = map[3] + 4;
         }

         int fit = Math.max(1, (frame.height() - y * hudT) / (h + 2));
         if (fit < frame.t()) {
            frame = new CloverTexelFrame(frame.width(), frame.height(), frame.guiScale(), fit);
         }

         int t = frame.t();
         int top = Math.max(2, Math.min(Math.ceilDiv(y * hudT, t) + rise, frame.rows() - h - 2));
         paintedLeft = 4 * t / hudT;
         paintedTop = top * t / hudT;
         paintedRight = Math.ceilDiv(222 * t, hudT);
         paintedBottom = Math.ceilDiv((top + h) * t, hudT);
         paintedHeight = h;
         frame.push(g.pose(), 4 * t, top * t);
         frame.probe(g.pose(), PROBE);
         if (lastList) {
            list(g, mc, state);
         } else {
            steps(g, mc, state, now, lastPlan, lastOwn);
         }

         g.pose().popMatrix();
         if (showMark && !lastList) {
            mark(g, mc, hud, now);
         }

         return Math.ceilDiv((top + h) * t, frame.guiScale());
      } else {
         return 0;
      }
   }

   static int paintedHeight() {
      return paintedHeight;
   }

   static int right() {
      return paintedRight;
   }

   static void probe(int[] out) {
      System.arraycopy(PROBE, 0, out, 0, 3);
   }

   static int clearance(double left, double top, double right, double bottom) {
      return shown() && paintedHeight != 0 && !(right < paintedLeft) && !(left > paintedRight) && !(bottom < paintedTop) && !(top > paintedBottom)
         ? (int)Math.ceil(paintedBottom + 3 - top)
         : 0;
   }

   private static void list(GuiGraphicsExtractor g, Minecraft mc, FarmStatePayload state) {
      FarmBasket basket = state == null ? FarmBasket.EMPTY : state.asBasket();
      long ready = FarmCatalog.recipes().keySet().stream().filter(idx -> FarmGoods.recipe(mc.player, basket, idx) != FarmGoods.Availability.MISSING).count();
      FarmPaint.image(g, "kitchen_list", 0, 0, 218, 266);
      FarmPaint.type(g, FarmPaint.words("stove.title"), FarmPaint.Face.DISPLAY, 107, 14, -661564, 1, 180);
      FarmPaint.type(g, FarmPaint.words("stove.ready_count", ready, FarmCatalog.recipes().size()), FarmPaint.Face.TEXT, 107, 27, -926551, 1, 180);
      int y = 48;

      for (Entry<String, FarmCatalog.Recipe> entry : FarmCatalog.recipes().entrySet()) {
         String id = entry.getKey();
         boolean on = id.equals(KitchenInput.selected());
         if (on) {
            FarmPaint.step(g, 15, y, 184, 34, -13087945, 2);
            FarmPaint.step(g, 16, y + 1, 182, 32, -11376564, 1);
            FarmPaint.fill(g, 17, y + 2, 19, y + 36 - 4, -4152737);
            FarmPaint.fill(g, 195, y + 2, 197, y + 36 - 4, -4152737);
         } else if (y < 192) {
            FarmPaint.fill(g, 20, y + 36 - 1, 194, y + 36, -3295092);
         }

         FarmPaint.portion(g, id, 21, y + 1, 32);
         FarmPaint.type(g, FarmPaint.item(id), FarmPaint.Face.TEXT, 57, y + 2, on ? -596035 : -13620448, 0, 138);
         int x = 57;
         List<String> costs = entry.getValue().ingredients();

         for (String part : costs.stream().distinct().toList()) {
            int held = basket.countOf(part) + FarmGoods.inventoryCount(mc.player, part);
            int needed = Collections.frequency(costs, part);
            boolean enough = held >= needed;
            FarmPaint.portion(g, part, x, y + 9, 16, enough ? -1 : 1946157055);
            FarmPaint.type(
               g,
               Component.literal(Math.min(held, needed) + "/" + needed),
               FarmPaint.Face.TEXT,
               x + 18,
               y + 13,
               enough ? (on ? -3152972 : -12621750) : (on ? -804965 : -7124942),
               0,
               0
            );
            x += 44;
         }

         FarmCatalog.Item food = FarmCatalog.items().get(id);
         MutableComponent gives = FarmPaint.words("cook.gives", food.hunger()).copy();
         if (food.healing() > 0.0F) {
            gives.append("   ").append(FarmPaint.words("cook.heals", FarmPaint.health(food.healing())));
         }

         FarmPaint.type(g, gives, FarmPaint.Face.TEXT, 57, y + 25, on ? -2829913 : -10134200, 0, 138);
         y += 36;
      }

      footer(
         g,
         mc,
         state,
         240,
         FarmPaint.words("kitchen.list_keys", CloverKeyHint.onLeather(FarmHud.useKey(mc))),
         FarmPaint.words("kitchen.list_close", CloverKeyHint.onLeather(mc.options.keyShift.getTranslatedKeyMessage()))
      );
   }

   private static void steps(GuiGraphicsExtractor g, Minecraft mc, FarmStatePayload state, double now, KitchenPlan plan, KitchenCookPayload own) {
      int index = own.index();
      int n = plan.steps().size();
      FarmPaint.image(g, "kitchen_steps", 0, 0, 218, 188);
      FarmPaint.portion(g, plan.recipe(), 13, 7, 32);
      FarmPaint.type(g, FarmPaint.item(plan.recipe()), FarmPaint.Face.TEXT, 49, 14, -661564, 0, 150);
      FarmPaint.type(g, FarmPaint.words("kitchen.progress", index + 1, n), FarmPaint.Face.TEXT, 49, 27, -926551, 0, 150);
      int first = Mth.clamp(index - 1, 0, Math.max(0, n - 5));

      for (int i = first; i < Math.min(n, first + 5); i++) {
         int y = 51 + (i - first) * 14;
         boolean at = i == index;
         boolean done = i < index;
         if (at) {
            FarmPaint.step(g, 15, y - 3, 184, 14, -13087945, 2);
            FarmPaint.step(g, 16, y - 2, 182, 12, -11376564, 1);
         }

         FarmPaint.step(g, 20, y, 7, 7, done ? -13676744 : (at ? -598900 : -7371672), 2);
         FarmPaint.fill(g, 21, y + 1, 26, y + 6, done ? -10387110 : (at ? -1918635 : -2701150));
         FarmPaint.type(g, label(plan, plan.steps().get(i)), FarmPaint.Face.TEXT, 32, y, at ? -596035 : (done ? -12621750 : -13620448), 0, 164);
      }

      KitchenPlan.KitchenStep s = plan.steps().get(index);
      String why = KitchenInput.hint((long)now);
      Component instruction = FarmPaint.words("kitchen.hint." + (why.isEmpty() ? key(s.kind()) : why), CloverKeyHint.onParchment(FarmHud.useKey(mc)));
      FarmPaint.type(g, instruction, FarmPaint.Face.TEXT, 20, 125, why.isEmpty() ? -8758756 : -7124942, 0, 176);
      float k = progress(s, own, now);
      if (k >= 0.0F) {
         FarmPaint.fill(g, 20, 138, 194, 143, -3360881);
         FarmPaint.fill(g, 20, 138, 20 + Math.round(174.0F * k), 143, s.kind() == KitchenPlan.Kind.FLIP ? -2909636 : -10189734);
      }

      footer(g, mc, state, 162, FarmPaint.words("kitchen.cancel", CloverKeyHint.onLeather(mc.options.keyShift.getTranslatedKeyMessage())), Component.empty());
      if (KitchenInput.cancelling() > 0.0F) {
         FarmPaint.fill(g, 16, 174, 16 + Math.round(182.0F * KitchenInput.cancelling()), 177, -1918635);
      }
   }

   private static void footer(GuiGraphicsExtractor g, Minecraft mc, FarmStatePayload state, int y, Component first, Component second) {
      boolean fresh = !ClientFarming.notice.isEmpty() && mc.level.getGameTime() < ClientFarming.noticeUntil;
      Component notice = fresh
         ? FarmPaint.notice(ClientFarming.notice)
         : (state != null && state.incoming() && !state.offerItem().isEmpty() ? FarmPaint.words("basket.incoming", FarmPaint.item(state.offerItem())) : null);
      if (notice != null) {
         FarmPaint.wrap(g, notice, FarmPaint.Face.TEXT, 16, y, 184, 2, 10, -798834);
      } else {
         FarmPaint.type(g, first, FarmPaint.Face.TEXT, 16, y, -596035, 0, 184);
         FarmPaint.type(g, second, FarmPaint.Face.TEXT, 16, y + 10, -596035, 0, 184);
      }
   }

   private static float progress(KitchenPlan.KitchenStep s, KitchenCookPayload own, double now) {
      return switch (s.kind()) {
         case HIT -> (float)own.beats() / s.amount();
         case HOLD -> (float)Math.clamp(own.held(now) / s.amount(), 0.0, 1.0);
         case WAIT -> (float)Math.clamp(1.0 - (own.ready() - now) / s.amount(), 0.0, 1.0);
         case FLIP -> (float)Math.clamp(1.0 - (now - own.ready()) / s.amount(), 0.0, 1.0);
         default -> -1.0F;
      };
   }

   private static void mark(GuiGraphicsExtractor g, Minecraft mc, CloverTexelFrame frame, double now) {
      KitchenGuidance.Guide guide = KitchenGuidance.current(mc, frame.cols(), frame.rows(), 24);
      if (guide != null) {
         int x = Math.round(guide.x());
         int y = Math.round(guide.y());
         int trackerBottom = QuestHud.trackerBottom() * frame.guiScale() / frame.t();
         int gap = 13 + (int)Math.ceil(8.0 * frame.guiScale() / frame.t());
         boolean underBoard = x < paintedRight + 12 && y > paintedTop - 8 && y < paintedBottom + gap + 11;
         boolean underTracker = trackerBottom > 0 && x > frame.cols() - 216 && y < trackerBottom + gap + 11;
         boolean edge = guide.placement() != KitchenGuidance.Placement.ON_SCREEN
            || underBoard
            || underTracker
            || y < gap + 12
            || y > frame.rows() - 45 * frame.guiScale() / frame.t();
         float rotation = 0.0F;
         double fx = guide.x();
         double fy = guide.y() - gap;
         if (edge) {
            double cx = frame.cols() * 0.5;
            double cy = frame.rows() * 0.5;
            double dx = guide.dx();
            double dy = guide.dy();
            double rx = dx < 0.0 ? Math.max(14.0, cx - paintedRight - 20.0) : cx * 0.72;
            double ry = cy * 0.5;
            double distance = 1.0 / Math.max(1.0E-5, Math.hypot(dx / rx, dy / ry));
            fx = cx + dx * distance;
            fy = cy + dy * distance;
            x = (int)Math.round(fx);
            y = (int)Math.round(fy);
            rotation = (float)(Math.round(Math.atan2(-dx, dy) / (Math.PI / 4)) * Math.PI / 4.0);
         } else {
            y -= gap;
         }

         frame.push(g.pose(), (int)Math.round(fx * frame.t()), (int)Math.round(fy * frame.t()));
         g.pose().rotate(rotation);
         FarmPaint.image(g, "kitchen_mark", -8, -11, 17, 22);
         float k = progress(guide.step(), KitchenCooks.own(), now);
         int fill = k <= 0.0F ? 0 : Math.min(8, (int)Math.ceil(k * 8.0F));
         if (fill > 0) {
            FarmPaint.section(g, "gui/farming/kitchen_ring", -8, -11, 17, 17, (fill - 1) * 17, 0, 17, 17, 136, 17, -1);
         }

         g.pose().popMatrix();
         if (KitchenInput.guideObserver != null) {
            KitchenInput.guideObserver.drawn(guide, edge, x, y, rotation);
         }
      }
   }

   private static String key(KitchenPlan.Kind kind) {
      return kind.name().toLowerCase(Locale.ROOT);
   }

   private static Component label(KitchenPlan plan, KitchenPlan.KitchenStep s) {
      String part = s.part();
      return part.startsWith("ing")
         ? FarmPaint.words(labelKey(plan, s), FarmPaint.item(FarmCatalog.recipes().get(plan.recipe()).ingredients().get(part.charAt(3) - '0')))
         : FarmPaint.words(labelKey(plan, s));
   }

   static String labelKey(KitchenPlan plan, KitchenPlan.KitchenStep s) {
      String key = "kitchen." + key(s.kind());

      return switch (s.kind()) {
         case HIT -> key + "." + s.cue();
         case HOLD -> key + "." + s.cue() + (s.cue().equals("pour") ? "_" + s.part() : "");
         case WAIT -> key + "." + plan.vessel();
         default -> key;
         case TAKE, PUT -> key
            + "."
            + (
               s.part().startsWith("ing")
                  ? "ing"
                  : (
                     s.part().equals("vessel")
                        ? plan.vessel()
                        : (
                           s.part().equals("serve")
                              ? plan.dishware()
                              : (s.part().equals("mortar") && plan.dishware().equals("flask") ? "mortar_flask" : s.part())
                        )
                  )
            );
      };
   }

   static String verbKey(KitchenPlan.KitchenStep s) {
      return "kitchen.verb." + (s.kind() != KitchenPlan.Kind.HIT && s.kind() != KitchenPlan.Kind.HOLD ? key(s.kind()) : s.cue());
   }
}
