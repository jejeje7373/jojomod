package com.blockclover.client.ui.skilltree;

import com.blockclover.BlockClover;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class SkillTreeNotices {
   private static final Identifier LAYER = BlockClover.id("skill_tree_notices");
   private static final StatSheetPaint.Pal P = StatSheetLayout.pal();
   public static final int W = 320;
   public static final int H = 56;
   private static final double DURATION_S = 4.5;
   private static final double FADE_IN_S = 0.22;
   private static final double FADE_OUT_S = 0.4;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("skill_tree_notice");
   private static final CloverTexelSurface SURFACE = new CloverTexelSurface(320, 56);
   private static final Deque<SkillTreeNotices.Notice> QUEUE = new ArrayDeque<>();
   private static final List<SkillTreeNotices.Notice> HISTORY = new ArrayList<>();
   @Nullable
   private static SkillTreeNotices.Live active;
   private static boolean settled;
   private static String trackedBook = "";
   private static int trackedTotalPoints;
   private static Set<String> trackedAvailable = Set.of();
   @Nullable
   private static Map<String, SkillTreeData.Tree> trees;
   @Nullable
   private static SkillTreeText cachedText;

   private SkillTreeNotices() {
   }

   @SubscribeEvent
   static void registerLayer(RegisterGuiLayersEvent event) {
      event.registerAboveAll(LAYER, SkillTreeNotices::render);
   }

   @SubscribeEvent
   static void onLoggingOut(LoggingOut event) {
      clear();
   }

   @SubscribeEvent
   static void onClientTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && SkillTreeBackend.isAvailable(player)) {
         String bookId = SkillTreeBackend.equippedBook(player);
         if (!bookId.isEmpty() && SkillTreeData.TREE_BOOKS.contains(bookId)) {
            int totalPts = SkillTreeBackend.totalPoints(player);
            Set<String> avail = availableNodes(player, bookId);
            if (settled && bookId.equals(trackedBook)) {
               if (totalPts > trackedTotalPoints) {
                  int unspent = Math.max(1, SkillTreeBackend.unspentPoints(player));
                  String key = SkillTreeBackend.inventoryKey();
                  String title = Component.translatable("blockclover.screen.skilltree.notice.points_title").getString();
                  String body = unspent == 1
                     ? Component.translatable("blockclover.screen.skilltree.notice.point_one", new Object[]{key}).getString()
                     : Component.translatable("blockclover.screen.skilltree.notice.points_many", new Object[]{unspent, key}).getString();
                  enqueue(new SkillTreeNotices.Notice(SkillTreeNotices.Kind.POINT, bookId, null, title, body));
               } else if (!avail.equals(trackedAvailable)) {
                  List<String> newlyOpen = new ArrayList<>();

                  for (String id : avail) {
                     if (!trackedAvailable.contains(id)) {
                        newlyOpen.add(id);
                     }
                  }

                  if (!newlyOpen.isEmpty()) {
                     SkillTreeData.Tree tr = ensureTrees().get(bookId);
                     String title = Component.translatable("blockclover.screen.skilltree.notice.open_title").getString();
                     String body;
                     if (newlyOpen.size() == 1 && tr != null && tr.node(newlyOpen.getFirst()) != null) {
                        body = Component.translatable("blockclover.screen.skilltree.notice.open_one", new Object[]{tr.node(newlyOpen.getFirst()).name()})
                           .getString();
                     } else {
                        body = Component.translatable("blockclover.screen.skilltree.notice.open_many", new Object[]{newlyOpen.size()}).getString();
                     }

                     enqueue(new SkillTreeNotices.Notice(SkillTreeNotices.Kind.SKILL_OPEN, bookId, null, title, body));
                  }
               }

               trackedTotalPoints = totalPts;
               trackedAvailable = avail;
            } else {
               settled = true;
               trackedBook = bookId;
               trackedTotalPoints = totalPts;
               trackedAvailable = avail;
            }
         }
      } else {
         settled = false;
         trackedBook = "";
         trackedAvailable = Set.of();
      }
   }

   private static Map<String, SkillTreeData.Tree> ensureTrees() {
      if (trees == null) {
         cachedText = new SkillTreeText(SkillTreeBackend.lang());
         trees = SkillTreeData.loadAll(cachedText, SkillTreeBackend::moveName, SkillTreeBackend.dodgeName());
      }

      return trees;
   }

   private static Set<String> availableNodes(LocalPlayer player, String bookId) {
      SkillTreeData.Tree tr = ensureTrees().get(bookId);
      if (tr == null) {
         return Set.of();
      } else {
         SkillTreeRules rules = new SkillTreeRules(tr);
         SkillTreeRules.PlayerView p = SkillTreeBackend.playerView(player, bookId);
         Set<String> out = new LinkedHashSet<>();

         for (SkillTreeData.Node n : tr.nodes()) {
            if ("available".equals(rules.stateOf(n, p, p.written()))) {
               out.add(n.id());
            }
         }

         return Set.copyOf(out);
      }
   }

   public static void notifyMoveLearned(String bookId, String moveId, String keyLabel) {
      String moveName = SkillTreeBackend.moveName(moveId);
      String title = Component.translatable("blockclover.screen.skilltree.notice.move_title").getString();
      String key = keyLabel != null && !keyLabel.isEmpty() ? keyLabel : "?";
      String body = Component.translatable("blockclover.screen.skilltree.notice.move_line", new Object[]{moveName, key}).getString();
      enqueue(new SkillTreeNotices.Notice(SkillTreeNotices.Kind.MOVE_LEARNED, bookId, moveId, title, body));
   }

   public static void notifyRetiredRefunds(String bookId, List<String> retiredIds) {
      if (bookId != null && !bookId.isEmpty() && retiredIds != null && !retiredIds.isEmpty()) {
         SkillTreeDef.Tree tree = SkillTrees.get(bookId);
         String title = translateOr("blockclover.screen.skilltree.notice.refund_title", "SKILLS UPDATED");
         String body;
         if (retiredIds.size() == 1) {
            String oldId = retiredIds.getFirst();
            SkillTreeDef.Retired ret = tree == null ? null : tree.retired(oldId);
            String oldName = ret != null ? ret.name() : oldId;
            SkillTreeDef.Node rep = tree != null && ret != null && ret.replacedBy() != null ? tree.node(ret.replacedBy()) : null;
            if (rep != null) {
               body = translateOr("blockclover.screen.skilltree.notice.refund_one", "1 point returned: %s is now %s.", oldName, rep.name());
            } else {
               body = translateOr("blockclover.screen.skilltree.notice.refund_one_plain", "1 point returned from %s.", oldName);
            }
         } else {
            String firstId = retiredIds.getFirst();
            SkillTreeDef.Retired ret = tree == null ? null : tree.retired(firstId);
            SkillTreeDef.Node rep = tree != null && ret != null && ret.replacedBy() != null ? tree.node(ret.replacedBy()) : null;
            if (ret != null && rep != null) {
               body = translateOr(
                  "blockclover.screen.skilltree.notice.refund_many_named",
                  "%s points returned (%s is now %s, and %s more).",
                  retiredIds.size(),
                  ret.name(),
                  rep.name(),
                  retiredIds.size() - 1
               );
            } else {
               body = translateOr("blockclover.screen.skilltree.notice.refund_many", "%s points returned from updated skills.", retiredIds.size());
            }
         }

         enqueue(new SkillTreeNotices.Notice(SkillTreeNotices.Kind.SKILL_REFUNDED, bookId, null, title, body));
      }
   }

   private static String translateOr(String key, String fallback, Object... args) {
      String s = Component.translatable(key, args).getString();
      return key.equals(s) ? String.format(fallback, args) : s;
   }

   public static void enqueue(SkillTreeNotices.Notice notice) {
      QUEUE.addLast(notice);
      HISTORY.add(notice);
   }

   public static void clear() {
      QUEUE.clear();
      HISTORY.clear();
      active = null;
      settled = false;
      trackedBook = "";
      trackedTotalPoints = 0;
      trackedAvailable = Set.of();
      TEXTURE.retire();
   }

   @Nullable
   public static SkillTreeNotices.Notice activeNotice() {
      return active == null ? null : active.notice;
   }

   public static List<SkillTreeNotices.Notice> history() {
      return List.copyOf(HISTORY);
   }

   private static double nowSeconds() {
      return Util.getMillis() / 1000.0;
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !mc.gui.hud.isHidden() && mc.gui.screen() == null) {
         double now = nowSeconds();
         if (active != null && !Double.isNaN(active.until) && now >= active.until) {
            active = null;
         }

         if (active == null && !QUEUE.isEmpty()) {
            active = new SkillTreeNotices.Live(QUEUE.removeFirst());
            active.born = now;
            active.until = now + 4.5;
            StatSheetSounds.play("click");
         }

         if (active != null) {
            if (!active.painted || TEXTURE.id() == null) {
               active.height = paintNotice(SURFACE, active.notice);
               TEXTURE.upload(SURFACE);
               active.painted = true;
            }

            double age = now - active.born;
            double in = Mth.clamp(age / 0.22, 0.0, 1.0);
            double out = Mth.clamp((active.until - now) / 0.4, 0.0, 1.0);
            boolean still = QuestHud.reducedMotion();
            int rise = still ? 0 : (int)Math.round((1.0 - in) * (1.0 - in) * 6.0);
            int alpha = (int)Math.round(255.0 * Math.min(in, out));
            if (alpha > 0) {
               int tint = alpha << 24 | 16777215;
               Window win = mc.getWindow();
               CloverTexelFrame f = CloverTexelFrame.of(win.getWidth(), win.getHeight(), win.getGuiScale());
               int yTexel = Math.max(14, QuestHud.topNoticeBottomTexels()) + rise;
               f.push(g.pose(), f.centreX(320), yTexel * f.t());
               TEXTURE.draw(g, 0, 0, 0, 0, 320, Math.min(56, active.height + 2), tint);
               g.pose().popMatrix();
            }
         }
      }
   }

   public static int paintNotice(CloverTexelSurface s, SkillTreeNotices.Notice n) {
      Arrays.fill(s.data, 0);
      int cx = 160;
      MoveBarPaint.Look look = MoveBarPaint.look(n.bookId());
      int[] tones = look != null ? look.tones() : new int[]{2367000, 6047272, 10255422, 13938780, 15916172, 16775388};
      List<String> lines = StatSheetPaint.wrapWords(n.body(), "text", 232, null);
      int titleW = CloverTexelSurface.measure(n.title(), CloverTexelSurface.Text.of("micro").tracking(1));
      int bodyW = 0;

      for (String ln : lines) {
         bodyW = Math.max(bodyW, CloverTexelSurface.measure(ln, CloverTexelSurface.Text.of("text")));
      }

      int contentW = Math.max(titleW, bodyW);
      int w = Math.min(312, Math.max(140, contentW + 44));
      int h = Math.min(54, Math.max(30, 23 + lines.size() * 10));
      int x = cx - w / 2;
      StatSheetPaint.panel(s, x, 0, w, h, P, "page", P.tip, false, 73, 2, true);

      for (int j = 0; j < 2; j++) {
         for (int i = 0; i < 2 - j; i++) {
            s.data[j * s.w + x + i] = 0;
            s.data[j * s.w + (x + w - 1 - i)] = 0;
            s.data[(h - 1 - j) * s.w + x + i] = 0;
            s.data[(h - 1 - j) * s.w + (x + w - 1 - i)] = 0;
         }
      }

      s.hline(x + 5, 1, w - 10, tones[3]);
      int ix = x + 9;
      int iy = (h - 16) / 2;
      boolean drewMove = false;
      if (n.moveId() != null && !n.moveId().isEmpty()) {
         String[] rows = CloverUiIcons.get("moves", n.moveId());
         if (rows != null) {
            Map<Character, Integer> pal = Map.of('1', tones[0], '2', tones[1], '3', tones[2], '4', tones[3], '5', tones[4], '6', tones[5]);
            s.sprite(ix, iy, rows, pal);
            drewMove = true;
         }
      }

      if (!drewMove && n.bookId() != null && !n.bookId().isEmpty()) {
         SkillTreePaint.paintEditionIcon(s, n.bookId(), ix, iy);
      }

      int tx = x + 31;
      int ty = 6;
      s.type(
         n.title(),
         tx,
         ty,
         CloverTexelSurface.Text.of("micro").colour(n.kind() == SkillTreeNotices.Kind.MOVE_LEARNED ? tones[4] : P.gold.hOrL()).tracking(1).shadow(P.ink)
      );
      ty += 10;

      for (String ln : lines) {
         s.type(ln, tx, ty, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.ink));
         ty += 10;
      }

      return h;
   }

   public static enum Kind {
      POINT,
      SKILL_OPEN,
      MOVE_LEARNED,
      SKILL_REFUNDED;
   }

   private static final class Live {
      final SkillTreeNotices.Notice notice;
      double born = Double.NaN;
      double until = Double.NaN;
      int height;
      boolean painted;

      Live(SkillTreeNotices.Notice notice) {
         this.notice = notice;
      }
   }

   public record Notice(SkillTreeNotices.Kind kind, String bookId, @Nullable String moveId, String title, String body) {
   }
}
