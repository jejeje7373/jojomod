package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverKeyHint;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudCrossfade;
import com.blockclover.client.ui.hud.CloverHudFade;
import com.blockclover.client.ui.hud.CloverHudProbe;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.quest.QuestView;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

final class CeremonyHud {
   static int focusedCaptionTop = Integer.MAX_VALUE;
   static int objectiveLeft;
   static int objectiveBottom;
   private static final Resource TEXT = new Resource(BlockClover.id("farming/text"));
   private static final Resource HEAD = new Resource(BlockClover.id("farming/micro"));
   private static final Identifier WAYPOINT = BlockClover.id("textures/gui/farming/waypoint.png");
   private static final Matrix4f MATRIX = new Matrix4f();
   private static final Vector4f CLIP = new Vector4f();
   private static final CloverHudFade CARD = new CloverHudFade();
   private static final CloverHudFade PROMPT = new CloverHudFade();
   private static final CloverHudFade MARK = new CloverHudFade();
   private static final CloverHudCrossfade<String> CAPTION = new CloverHudCrossfade<>();
   private static Component cardHeader = Component.empty();
   private static Component cardText = Component.empty();
   private static Component promptText = Component.empty();
   private static Vec3 markAt = Vec3.ZERO;
   static int shown;

   private CeremonyHud() {
   }

   private static Component label(String key, Resource face, Object... args) {
      return Component.translatable("ceremony.blockclover." + key, args).withStyle(s -> s.withFont(face));
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker dt) {
      Minecraft mc = Minecraft.getInstance();
      shown = 0;
      focusedCaptionTop = Integer.MAX_VALUE;
      objectiveBottom = 0;
      long ms = Util.getMillis();
      CeremonyStatePayload progress = ClientCeremony.state();
      if (progress != null
         && mc.level != null
         && mc.player != null
         && mc.player.isAlive()
         && !mc.player.isSpectator()
         && mc.level.dimension() == HageWorld.LEVEL) {
         CloverTexelFrame f = QuestHud.frame();
         boolean chat = mc.gui.screen() instanceof ChatScreen;
         if (ClientCeremony.active()) {
            cut(false);
            double t = ClientCeremony.seconds(dt.getGameTimeDeltaPartialTick(true));
            boolean invitation = t >= CeremonyDirector.beat("invitation") && t < CeremonyDirector.beat("shelves");
            captions(g, f, invitation ? "master|invitation" : null, chat, ms);
            CeremonyDirector.Frame frame = ClientCeremony.currentFrame();
            if (frame != null && frame.veil() > 0.0) {
               g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int)Math.round(255.0 * frame.veil()) << 24);
            }
         } else if (!mc.gui.hud.isHidden() && (mc.gui.screen() == null || chat)) {
            boolean wantCard = false;
            boolean wantMark = false;
            boolean wantPrompt = false;
            String line = null;
            Vec3 feet = mc.player.position();
            if (!progress.received() || ClientCeremony.inHall() && progress.deliveryPending()) {
               QuestView story = QuestClientModel.view();
               boolean led = story.started() || story.offer() != null;
               boolean towerStep = story.tracker() != null && story.tracker().place().endsWith(".tower");
               boolean outside = !ClientCeremony.inHall() || CeremonySite.toLocal(feet).z > 42.0;
               if (!led || progress.received()) {
                  String key = progress.received() ? "pending" : (!progress.spoken() ? (outside ? "objective.enter" : "objective.talk") : "objective.place");
                  cardText = label(key, TEXT);
                  cardHeader = label(progress.received() ? "receipt.label" : "objective.label", HEAD);
                  wantCard = true;
                  shown |= 1;
               }

               if (!progress.received()) {
                  Vec3 mark = progress.spoken() ? CeremonySite.MARK : (outside ? CeremonySite.DOOR : CeremonySite.TALKER);
                  if (!led || towerStep && !QuestHud.guideShown()) {
                     markAt = mark.add(0.0, mark == CeremonySite.TALKER ? 2.15 : 0.45, 0.0);
                     wantMark = true;
                     shown |= 2;
                  }

                  if (!chat
                     && !ClientCeremony.conversing()
                     && progress.startTick() < 0L
                     && (!progress.spoken() && ClientCeremony.nearFriend() || progress.spoken() && ClientCeremony.atMark(1.35))) {
                     promptText = label(
                        "interact",
                        TEXT,
                        CloverKeyHint.onLeather(mc.options.keyInventory.getTranslatedKeyMessage()),
                        label(progress.spoken() ? "retry" : "talk", TEXT)
                     );
                     wantPrompt = true;
                  }
               }

               if (ClientCeremony.conversing()) {
                  line = "candidate|candidate.line";
               }
            }

            boolean still = QuestHud.reducedMotion();
            if (MARK.step(wantMark, ms) > 0.0) {
               waypoint(g, f, markAt, MARK.alpha());
            }

            if (CARD.step(wantCard, ms) > 0.0) {
               objective(g, f, chat, CARD.rise(still));
            }

            boolean captionUp = CAPTION.shown() != null || CAPTION.leaving() != null;
            if (PROMPT.step(wantPrompt && !captionUp, ms) > 0.0) {
               prompt(g, f, PROMPT.rise(still));
            }

            captions(g, f, PROMPT.visible() ? null : line, chat, ms);
         } else {
            cut(true);
         }
      } else {
         cut(true);
      }
   }

   private static void cut(boolean all) {
      CARD.cut();
      PROMPT.cut();
      MARK.cut();
      if (all) {
         CAPTION.cut();
      }
   }

   private static void objective(GuiGraphicsExtractor g, CloverTexelFrame f, boolean chat, int rise) {
      Font font = Minecraft.getInstance().font;
      double alpha = CARD.alpha();
      int cols = f.cols();
      int right = cols - 7;
      int width = Math.min(cols - 12, Math.max(font.width(cardHeader), font.width(cardText)) + 20);
      List<FormattedCharSequence> rows = font.split(cardText, Math.max(1, width - 14));
      int x = right - width;
      int y = 7 + Math.ceilDiv(QuestHud.trackerBottom() * f.guiScale(), f.t()) + rise;
      int height = 19 + rows.size() * 9;
      f.push(g.pose(), 0, 0);
      ribbon(g, x, y, width, height, alpha);
      g.text(font, cardHeader, x + 8, y + 4, CloverHudFade.tint(-1586551, alpha), false);

      for (int i = 0; i < rows.size(); i++) {
         g.text(font, rows.get(i), x + 8, y + 14 + i * 9, CloverHudFade.tint(-4664, alpha), false);
      }

      CloverHudProbe.drawn("ceremony.objective", f, g.pose(), x, y, width, height, alpha);
      g.pose().popMatrix();
      if (chat) {
         objectiveLeft = x * f.t() / f.guiScale();
         objectiveBottom = Math.ceilDiv((y + height) * f.t(), f.guiScale());
      }
   }

   private static void prompt(GuiGraphicsExtractor g, CloverTexelFrame f, int rise) {
      Font font = Minecraft.getInstance().font;
      double alpha = PROMPT.alpha();
      int w = font.width(promptText) + 18;
      int promptY = !BaseBar.shown() && !BattleMode.bookBar() ? (g.guiHeight() - 65) * f.guiScale() : (f.rows() - 6 - 55 - 6 - 17) * f.t();
      f.push(g.pose(), f.centreX(w), promptY + rise * f.t());
      ribbon(g, 0, 0, w, 17, alpha);
      g.text(font, promptText, 9, 4, CloverHudFade.tint(-4921, alpha), false);
      CloverHudProbe.drawn("ceremony.prompt", f, g.pose(), 0, 0, w, 17, alpha);
      g.pose().popMatrix();
   }

   private static void captions(GuiGraphicsExtractor g, CloverTexelFrame f, String line, boolean chat, long ms) {
      CAPTION.step(line, ms);
      if (CAPTION.leaving() != null) {
         caption(g, f, CAPTION.leaving(), CAPTION.leavingAlpha(), chat, "ceremony.caption_out");
      }

      if (CAPTION.shown() != null) {
         int top = caption(g, f, CAPTION.shown(), CAPTION.alpha(), chat, "ceremony.caption");
         if (chat) {
            focusedCaptionTop = Math.floorDiv(top, f.guiScale());
         }
      }
   }

   private static int caption(GuiGraphicsExtractor g, CloverTexelFrame f, String key, double alpha, boolean chat, String piece) {
      Font font = Minecraft.getInstance().font;
      int bar = key.indexOf(124);
      Component who = label(key.substring(0, bar), HEAD);
      Component text = label(key.substring(bar + 1), TEXT);
      int cols = f.cols();
      int w = Math.max(1, Math.min(cols - 30, Math.min(350, font.width(text) + 20)));
      List<FormattedCharSequence> lines = font.split(text, Math.max(1, w - 18));
      int h = 17 + 10 * lines.size();
      int x = (cols - w) / 2;
      int hotbar = !BaseBar.shown() && !BattleMode.bookBar() ? (g.guiHeight() - 22) * f.guiScale() : (f.rows() - 6 - 55) * f.t();
      int bottom = hotbar - 4 * f.t();
      if (chat) {
         bottom = Math.min(bottom, (g.guiHeight() - 20) * f.guiScale());
      }

      int top = bottom - h * f.t();
      f.push(g.pose(), 0, top);
      ribbon(g, x, 0, w, h, alpha);
      g.text(font, who, (cols - font.width(who)) / 2, 3, CloverHudFade.tint(-1586551, alpha), false);

      for (int i = 0; i < lines.size(); i++) {
         FormattedCharSequence row = lines.get(i);
         g.text(font, row, (cols - font.width(row)) / 2, 14 + i * 10, CloverHudFade.tint(-3372, alpha), false);
      }

      CloverHudProbe.drawn(piece, f, g.pose(), x, 0, w, h, alpha);
      g.pose().popMatrix();
      return top;
   }

   private static void ribbon(GuiGraphicsExtractor g, int x, int y, int width, int height, double alpha) {
      int fade = Math.min(12, width / 5);
      g.fill(x + fade, y, x + width - fade, y + height, CloverHudFade.tint(-602334699, alpha));

      for (int i = 0; i < fade; i++) {
         int color = CloverHudFade.tint((i + 1) * 220 / (fade + 1) << 24 | 1645077, alpha);
         g.fill(x + i, y, x + i + 1, y + height, color);
         g.fill(x + width - i - 1, y, x + width - i, y + height, color);
      }
   }

   private static void waypoint(GuiGraphicsExtractor g, CloverTexelFrame f, Vec3 point, double alpha) {
      Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
      Vec3 relative = point.subtract(camera.position());
      if (!(relative.lengthSqr() < 0.15)) {
         if (!QuestHud.worldToClip(point.x, point.y, point.z, CLIP)) {
            CLIP.set((float)relative.x, (float)relative.y, (float)relative.z, 1.0F);
            camera.getViewRotationProjectionMatrix(MATRIX).transform(CLIP);
         }

         int t = f.t();
         float x = f.width() / 2.0F;
         float y = f.height() / 2.0F;
         if (CLIP.w > 0.0F) {
            x = Math.clamp(x * (1.0F + CLIP.x / CLIP.w), (float)(9 * t), (float)(f.width() - 9 * t));
            y = Math.clamp(y * (1.0F - CLIP.y / CLIP.w), (float)(18 * t), (float)(f.height() - 23 * t));
         } else {
            x = CLIP.x < 0.0F ? 10 * t : f.width() - 10 * t;
         }

         f.push(g.pose(), Math.round(x - 6 * t), Math.round(y - 16 * t));
         g.blit(RenderPipelines.GUI_TEXTURED, WAYPOINT, 0, 0, 0.0F, 0.0F, 13, 17, 13, 17, 13, 17, CloverHudFade.tint(-1, alpha));
         CloverHudProbe.drawn("ceremony.waypoint", f, g.pose(), 0, 0, 13, 17, alpha);
         g.pose().popMatrix();
      }
   }
}
