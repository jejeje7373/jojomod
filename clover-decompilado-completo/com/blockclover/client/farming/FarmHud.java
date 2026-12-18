package com.blockclover.client.farming;

import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverKeyHint;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudFade;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.quest.QuestView;
import com.blockclover.worldgen.HageWorld;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class FarmHud {
   private static final Matrix4f VIEW = new Matrix4f();
   private static final Vector4f CLIP = new Vector4f();
   private static final int CARD_W = 207;
   private static final int CARD_H = 46;
   private static final int STEPS_H = 58;
   private static final int EDGE = 6;
   private static final int GAP = 4;
   private static final boolean HAS_MINIMAP = ModList.get().isLoaded("xaerominimap");
   private static final CloverHudFade CARD = new CloverHudFade();
   private static final CloverHudFade BOARD = new CloverHudFade();
   private static final CloverHudFade CHIP = new CloverHudFade();
   private static final CloverHudFade MARK = new CloverHudFade();
   private static final int[] PROBE = new int[3];
   @Nullable
   private static FarmHud.Card card;
   @Nullable
   private static Component chipLabel;
   @Nullable
   private static Vec3 markAt;
   private static boolean markCentred;
   @Nullable
   static ClientFarming.PanelObserver observer;
   static String prompted = "";
   static int taskHudBottom;

   private FarmHud() {
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      prompted = "";
      taskHudBottom = 0;
      boolean chat = mc.gui.screen() instanceof ChatScreen;
      if ((mc.gui.screen() == null || chat) && mc.level != null && mc.player != null && !mc.gui.hud.isHidden()) {
         long now = mc.level.getGameTime();
         float partial = delta.getGameTimeDeltaPartialTick(false);
         FarmHud.Card shownCard = null;
         Component shownChip = null;
         Vec3 shownMark = null;
         boolean centred = false;
         boolean kitchen = false;
         boolean dialogue = QuestHud.dialogueVisible();
         FarmStatePayload state = ClientFarming.state();
         FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
         boolean inHage = mc.level.dimension() == HageWorld.LEVEL && CloverServerConfig.farmingEnabled();
         if (motion != null && motion.task().equals("mine")) {
            shownCard = mineCard(motion, Mth.clamp(((float)now + partial - (float)motion.startTick()) / motion.ticks(), 0.0F, 1.0F));
         } else {
            boolean hasNotice = !ClientFarming.notice.isEmpty() && now < ClientFarming.noticeUntil;
            boolean incoming = state != null && state.incoming() && !state.offerItem().isEmpty();
            boolean stove = inHage && FarmSites.STAND.distanceToSqr(mc.player.position()) < 28.0;
            QuestView.TrackerView quest = QuestClientModel.view().tracker();
            boolean fight = quest != null && quest.fight();
            stove &= !fight;
            FarmSites.Row row = inHage && !fight ? ClientFarming.nearby : null;
            boolean chore = inHage && motion != null && !motion.task().equals("cook") && !motion.task().equals("consume");
            boolean guide = inHage && !fight && FarmGuide.active();
            FarmSites.Target aim = inHage && !dialogue && !chat ? ClientFarming.aimed : null;
            if (inHage && KitchenInput.plan() != null) {
               String part = KitchenCooks.aimed();
               if (!chat && !dialogue && part.equals(KitchenInput.step().part()) && KitchenInput.step().kind() != KitchenPlan.Kind.WAIT) {
                  prompted = KitchenPanel.verbKey(KitchenInput.step());
                  shownChip = FarmPaint.words(prompted);
               }
            } else if (aim != null) {
               shownChip = prompt(aim, chore ? motion : null, state);
            }

            kitchen = inHage && KitchenPanel.shown();
            Component title = null;
            Component hint = null;
            Component kicker = null;
            Vec3 mark = null;
            FarmSites.Row markedRow = null;
            float progress = -1.0F;
            boolean steps = chore;
            boolean wrapTitle = false;
            boolean any = true;
            if (!kitchen) {
               if (guide) {
                  mark = FarmGuide.mark(mc.player.position());
                  kicker = FarmPaint.words("guide.resume");
                  title = FarmPaint.words("guide.title");
                  hint = FarmGuide.hasPath()
                     ? FarmPaint.words("guide.distance", FarmGuide.remaining(mc.player.position()))
                     : FarmPaint.words("guide.return_lane");
               } else if (chore) {
                  FarmSites.Row active = FarmSites.row(motion.site(), motion.crop());
                  if (active != null) {
                     markedRow = active;
                     List<Vec3> cells = motion.task().equals("harvest") ? active.ripe() : active.work();
                     float elapsed = motion.startTick() < 0L ? 0.0F : (float)(now - motion.startTick()) + partial;
                     int cell = Mth.clamp((int)(elapsed / Math.max(1, motion.ticks())), 0, cells.size() - 1);
                     mark = cells.get(cell);
                     kicker = FarmPaint.words("site." + motion.site());
                     title = FarmPaint.words("task." + motion.task());
                     hint = motion.startTick() < 0L
                        ? FarmPaint.words(motion.task().equals("harvest") ? "guide.ripe" : "guide.next", CloverKeyHint.onParchment(useKey(mc)))
                        : FarmPaint.words("hud.stage", motion.step() + 1);
                     if (motion.startTick() >= 0L) {
                        progress = Mth.clamp(elapsed / (3 * motion.ticks()), 0.0F, 1.0F);
                     }
                  } else {
                     any = false;
                  }
               } else if (hasNotice || incoming) {
                  kicker = FarmPaint.words("basket.title");
                  title = incoming ? FarmPaint.words("basket.incoming", FarmPaint.item(state.offerItem())) : FarmPaint.notice(ClientFarming.notice);
                  hint = FarmPaint.words(
                     "hud.basket",
                     CloverKeyHint.onParchment(ClientFarming.BASKET.getTranslatedKeyMessage()),
                     state == null ? 0 : state.totalPortions(),
                     FarmCatalog.MAX_PORTIONS
                  );
                  wrapTitle = hasNotice;
               } else if (stove) {
                  kicker = FarmPaint.words("site.stove");
                  title = FarmPaint.words("stove.title");
                  hint = FarmPaint.words("guide.stove", CloverKeyHint.onParchment(useKey(mc)));
                  mark = Vec3.atCenterOf(FarmSites.STOVE);
               } else if (row != null) {
                  markedRow = row;
                  mark = row.work().get(1);
                  int d = (int)Math.ceil(mc.player.position().distanceTo(mark));
                  kicker = FarmPaint.words("site." + row.site());
                  title = FarmPaint.words("row." + row.crop());
                  hint = d < 5 ? FarmPaint.words("hud.begin", CloverKeyHint.onParchment(useKey(mc))) : FarmPaint.words("guide.row", d);
                  steps = d < 5;
               } else {
                  any = false;
               }
            }

            if (mark != null && !dialogue) {
               Vec3 fieldPoint = markedRow == null ? null : QuestHud.fieldGuideFor(markedRow);
               if (fieldPoint == null) {
                  shownMark = mark.add(0.0, stove ? 1.35 : 0.46, 0.0);
               } else if (!QuestHud.guideShown()) {
                  shownMark = fieldPoint;
                  centred = true;
               }
            }

            if (!kitchen && any) {
               FarmHud.Tab tab = null;
               if (steps) {
                  FarmSites.Row visited = chore ? FarmSites.row(motion.site(), motion.crop()) : row;
                  if (visited != null) {
                     tab = new FarmHud.Tab(
                        chore ? motion.rotation() : FarmCatalog.rotation(state == null ? 0 : state.visits()),
                        chore ? motion.step() : 0,
                        visited.crop(),
                        Math.min(FarmCatalog.HARVEST_YIELD, state == null ? FarmCatalog.HARVEST_YIELD : state.roomFor(visited.crop()))
                     );
                  }
               }

               shownCard = fieldCard(kicker, title, hint, progress, tab, steps, wrapTitle);
            }
         }

         if (shownCard != null) {
            card = shownCard;
         }

         if (shownChip != null) {
            chipLabel = shownChip;
         }

         if (shownMark != null) {
            markAt = shownMark;
            markCentred = centred;
         }

         long ms = Util.getMillis();
         CARD.step(shownCard != null, ms);
         BOARD.step(kitchen, ms);
         CHIP.step(shownChip != null, ms);
         MARK.step(shownMark != null, ms);
         boolean still = QuestHud.reducedMotion();
         CloverTexelFrame f = QuestHud.frame();

         try {
            if (MARK.visible() && markAt != null) {
               FarmPaint.alpha = (float)MARK.alpha();
               marker(g, f, mc.gameRenderer.mainCamera(), markAt, markCentred);
            }

            if (CHIP.visible() && chipLabel != null) {
               FarmPaint.alpha = (float)CHIP.alpha();
               chip(g, mc, f, chipLabel, CHIP.rise(still));
            }

            int top = 6;
            if (!CloverHudLayers.hidden()) {
               CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
               top = Math.max(vitals.y() + vitals.h(), PartyFrames.bottom()) + 4;
            }

            int[] map = mapTexels(g, f);
            if (BOARD.visible()) {
               FarmPaint.alpha = (float)BOARD.alpha();
               taskHudBottom = KitchenPanel.draw(g, mc, state, (float)now + partial, f, top, map, BOARD.rise(still), !dialogue && kitchen);
               observe("board", 218, KitchenPanel.paintedHeight(), BOARD.alpha(), ms);
            }

            if (CARD.visible() && card != null) {
               int x = 6;
               int y = top;
               int h = card.h();
               if (map != null && map[1] < top + h + 4 && map[3] > top - 4 && map[0] < x + 207 + 4 && map[2] > x - 4) {
                  int right = f.cols() - 6 - 207;
                  if (right >= map[2] + 4) {
                     x = right;
                     int tracker = QuestHud.trackerBottom();
                     y = tracker == 0 ? 6 : Math.ceilDiv(tracker * f.guiScale(), f.t()) + 4;
                  } else {
                     y = Math.min(map[3] + 4, Math.max(6, f.rows() - h - 6));
                  }
               }

               FarmPaint.alpha = (float)CARD.alpha();
               f.push(g.pose(), x * f.t(), (y + CARD.rise(still)) * f.t());
               if (observer != null) {
                  f.probe(g.pose(), PROBE);
               }

               card.paint().accept(g);
               g.pose().popMatrix();
               observe("card", 207, h, CARD.alpha(), ms);
               taskHudBottom = Math.max(taskHudBottom, Math.ceilDiv((y + h) * f.t(), f.guiScale()));
            }
         } finally {
            FarmPaint.alpha = 1.0F;
         }
      } else {
         CARD.cut();
         BOARD.cut();
         CHIP.cut();
         MARK.cut();
      }
   }

   private static void observe(String panel, int w, int h, double alpha, long ms) {
      if (observer != null) {
         if (panel.equals("board")) {
            KitchenPanel.probe(PROBE);
         }

         observer.drawn(panel, PROBE[0], PROBE[1], w * PROBE[2], h * PROBE[2], PROBE[2], alpha, ms);
      }
   }

   private static FarmHud.Card mineCard(FarmMotionPayload motion, float progress) {
      int stage = motion.step() + 1;
      int stages = motion.rotation();
      return new FarmHud.Card(58, g -> {
         FarmPaint.fill(g, 9, 40, 199, 60, -13620704);
         FarmPaint.fill(g, 7, 38, 197, 58, -5599130);
         FarmPaint.fill(g, 9, 38, 196, 56, -1715028);

         for (int i = 1; i <= stages; i++) {
            FarmPaint.line(g, Component.literal(Integer.toString(i)), FarmPaint.Face.MICRO, 8 + i * 11, 47, i <= stage ? -11967938 : -10134200);
         }

         FarmPaint.line(g, FarmPaint.words("mine.yield"), FarmPaint.Face.MICRO, 149, 47, -11967938);
         FarmPaint.image(g, "field_card", 0, 0, 207, 46);
         FarmPaint.line(g, FarmPaint.words("mine.site"), FarmPaint.Face.MICRO, 9, 5, -11967938);
         FarmPaint.line(g, FarmPaint.words("mine.action"), FarmPaint.Face.DISPLAY, 9, 14, -13620448);
         FarmPaint.line(g, Component.literal(stage + " / " + stages), FarmPaint.Face.MICRO, 9, 33, -10134200);
         FarmPaint.fill(g, 9, 26, 180, 29, -3360881);
         FarmPaint.fill(g, 9, 26, 9 + (int)(171.0F * progress), 29, -10189734);
      });
   }

   private static FarmHud.Card fieldCard(
      Component kicker, Component title, Component hint, float progress, @Nullable FarmHud.Tab tab, boolean steps, boolean wrapTitle
   ) {
      return new FarmHud.Card(steps ? 58 : 46, g -> {
         if (tab != null) {
            steps(g, tab.rotation(), tab.at(), tab.crop(), tab.yield());
         }

         FarmPaint.image(g, "field_card", 0, 0, 207, 46);
         FarmPaint.line(g, kicker, FarmPaint.Face.MICRO, 9, 5, -11967938);
         if (wrapTitle) {
            FarmPaint.wrap(g, title, FarmPaint.Face.TEXT, 9, 13, 178, 2, 9, -13620448);
         } else {
            FarmPaint.line(g, title, FarmPaint.Face.DISPLAY, 9, 14, -13620448);
         }

         FarmPaint.type(g, hint, FarmPaint.Face.MICRO, 9, 33, -10134200, 0, 187);
         if (progress >= 0.0F) {
            FarmPaint.fill(g, 9, 26, 180, 29, -3360881);
            FarmPaint.fill(g, 9, 26, 9 + (int)(171.0F * progress), 29, -10189734);
         }
      });
   }

   @Nullable
   private static int[] mapTexels(GuiGraphicsExtractor g, CloverTexelFrame f) {
      if (!HAS_MINIMAP) {
         return null;
      } else {
         int x = 0;
         int y = 0;
         int w = Math.min(110, g.guiWidth() / 2);
         int h = 110;
         FarmHud.MapBounds map = FarmHud.MapBounds.LIVE;
         if (map != null) {
            try {
               int mw = map.w.getInt(map.state);
               int mh = map.h.getInt(map.state);
               if (mw > 0 && mh > 0) {
                  x = map.x.getInt(map.state);
                  y = map.y.getInt(map.state);
                  w = mw;
                  h = mh;
               }
            } catch (IllegalAccessException var9) {
            }
         }

         int s = f.guiScale();
         int t = f.t();
         return new int[]{x * s / t, y * s / t, Math.ceilDiv((x + w) * s, t), Math.ceilDiv((y + h) * s, t)};
      }
   }

   private static void steps(GuiGraphicsExtractor g, int rotation, int at, String crop, int yield) {
      Font font = Minecraft.getInstance().font;
      int x = 7;
      int y = 38;
      int w = 190;
      int h = 20;
      int ty = 47;
      FarmPaint.fill(g, x + 2, y + 2, x + w + 2, y + h + 2, -13620704);
      FarmPaint.fill(g, x, y, x + w, y + h, -5599130);
      FarmPaint.fill(g, x + 2, y, x + w - 1, y + h - 2, -1715028);
      FarmPaint.fill(g, x, y, x + 2, y + h - 1, -3558004);
      int cx = x + 8;

      for (int i = 0; i < 3; i++) {
         Component step = FarmPaint.face(FarmPaint.words("step." + FarmCatalog.task(rotation, i)), FarmPaint.Face.MICRO);
         if (i > 0) {
            FarmPaint.fill(g, cx, ty + 1, cx + 1, ty + 2, -10134200);
            FarmPaint.fill(g, cx + 1, ty + 2, cx + 2, ty + 3, -10134200);
            FarmPaint.fill(g, cx, ty + 3, cx + 1, ty + 4, -10134200);
            cx += 7;
         }

         int width = font.width(step);
         g.text(font, step, cx, ty - 1, FarmPaint.faded(i < at ? -11967938 : (i == at ? -13620448 : -7371672)), false);
         if (i == at) {
            FarmPaint.fill(g, cx, ty + 7, cx + width - 1, ty + 8, -11967938);
         }

         cx += width + 5;
      }

      if (yield > 0) {
         Component gain = FarmPaint.face(FarmPaint.words("hud.yield", yield, FarmPaint.words("crop." + crop)), FarmPaint.Face.MICRO);
         g.text(font, gain, x + w - 7 - font.width(gain), ty - 1, FarmPaint.faded(-11967938), false);
      }
   }

   @Nullable
   private static Component prompt(FarmSites.Target aim, FarmMotionPayload visit, FarmStatePayload state) {
      String what;
      if (aim.kind().equals("stove")) {
         what = "cook";
      } else if (aim.kind().equals("basket")) {
         what = "basket";
      } else if (visit == null) {
         what = FarmCatalog.task(FarmCatalog.rotation(state == null ? 0 : state.visits()), 0);
      } else {
         if (visit.startTick() >= 0L || aim.row() != FarmSites.row(visit.site(), visit.crop()) || aim.ripe() != visit.task().equals("harvest")) {
            return null;
         }

         what = visit.task();
      }

      prompted = what;
      return FarmPaint.words(what.equals("cook") ? "hud.cook" : (what.equals("basket") ? "stove.open_basket" : "task." + what));
   }

   static Component useKey(Minecraft mc) {
      return (ClientFarming.gesture(mc) ? mc.options.keySwapOffhand : mc.options.keyUse).getTranslatedKeyMessage();
   }

   private static void chip(GuiGraphicsExtractor g, Minecraft mc, CloverTexelFrame f, Component label, int rise) {
      Component key = useKey(mc);
      int keyW = Math.max(11, mc.font.width(FarmPaint.face(key, FarmPaint.Face.TEXT)) + 6);
      int w = keyW + mc.font.width(FarmPaint.face(label, FarmPaint.Face.TEXT)) + 17;
      int promptY = !BaseBar.shown() && !BattleMode.bookBar() ? (g.guiHeight() - 66) * f.guiScale() : (f.rows() - 6 - 55 - 6 - 15) * f.t();
      f.push(g.pose(), f.centreX(w), promptY + rise * f.t());
      if (observer != null) {
         f.probe(g.pose(), PROBE);
      }

      FarmPaint.bevel(g, 0, 0, w, 15, -7045028, -1319494, -2372697);
      FarmPaint.bevel(g, 4, 2, keyW, 11, -13940939, -9928092, -13083325);
      FarmPaint.centered(g, key, FarmPaint.Face.TEXT, 4 + keyW / 2, 4, -596035);
      FarmPaint.line(g, label, FarmPaint.Face.TEXT, keyW + 9, 4, -13620448);
      g.pose().popMatrix();
      observe("chip", w, 15, FarmPaint.alpha, Util.getMillis());
   }

   static float[] project(GuiGraphicsExtractor g, Camera camera, Vec3 at) {
      if (!QuestHud.worldToClip(at.x, at.y, at.z, CLIP)) {
         Vec3 relative = at.subtract(camera.position());
         CLIP.set((float)relative.x, (float)relative.y, (float)relative.z, 1.0F);
         camera.getViewRotationProjectionMatrix(VIEW).transform(CLIP);
      }

      return !(CLIP.w <= 0.0F) && !(Math.abs(CLIP.x) >= CLIP.w) && !(Math.abs(CLIP.y) >= CLIP.w)
         ? new float[]{(CLIP.x / CLIP.w + 1.0F) * g.guiWidth() / 2.0F, (1.0F - CLIP.y / CLIP.w) * g.guiHeight() / 2.0F}
         : null;
   }

   private static void marker(GuiGraphicsExtractor g, CloverTexelFrame f, Camera camera, Vec3 at, boolean centred) {
      float[] p = project(g, camera, at);
      int t = f.t();
      int s = f.guiScale();
      float x = p != null ? p[0] * s : (CLIP.x < 0.0F ? 13 * t : f.width() - 13 * t);
      float y = p != null ? p[1] * s : f.height() / 2.0F;
      int left = Math.round(Mth.clamp(x - 6 * t, t, f.width() - 14 * t));
      int top = Math.round(Mth.clamp(y - (centred ? 8 : 17) * t, t, f.height() - 18 * t));
      f.push(g.pose(), left, top);
      FarmPaint.image(g, "waypoint", 0, 0, 13, 17);
      g.pose().popMatrix();
   }

   private record Card(int h, Consumer<GuiGraphicsExtractor> paint) {
   }

   private record MapBounds(Object state, Field x, Field y, Field w, Field h) {
      static final FarmHud.MapBounds LIVE = find();

      private static FarmHud.MapBounds find() {
         try {
            Object module = Class.forName("xaero.hud.minimap.BuiltInHudModules").getField("MINIMAP").get(null);
            Object state = module.getClass().getMethod("getPushState").invoke(module);
            Class<?> type = state.getClass();
            return new FarmHud.MapBounds(state, type.getField("x"), type.getField("y"), type.getField("w"), type.getField("h"));
         } catch (LinkageError | ReflectiveOperationException var3) {
            return null;
         }
      }
   }

   private record Tab(int rotation, int at, String crop, int yield) {
   }
}
