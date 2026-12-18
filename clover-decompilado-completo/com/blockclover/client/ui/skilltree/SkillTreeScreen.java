package com.blockclover.client.ui.skilltree;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.AlertBadge;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.customize.CustomizeScreenRules;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.ScrollRail;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class SkillTreeScreen extends Screen {
   private StatSheetPaint.Pal P = StatSheetLayout.pal();
   private static final CloverUiTexture SHEET = new CloverUiTexture("skill_tree");
   private static final int SHEET_W = 840;
   private static final int SHEET_H = 472;
   private static final int STEP = 14;
   private static final double NOTICE_SECONDS = 2.5;
   private static final double ERROR_SECONDS = 3.5;
   private static final double ANSWER_TIMEOUT_S = 3.0;
   @Nullable
   private static Map<String, SkillTreeData.Tree> cachedTrees;
   private static String cachedTreeKey = "";
   private final SkillTreeText text = new SkillTreeText(SkillTreeBackend.lang());
   private final Map<String, SkillTreeData.Tree> trees;
   @Nullable
   private final String initialBook;
   private final boolean returnToSheet;
   private final SkillTreeLayout.Frame frame = SkillTreeLayout.frame();
   @Nullable
   private SkillTreeData.Tree book;
   @Nullable
   private SkillTreeRules rules;
   @Nullable
   private String sel;
   @Nullable
   private String over;
   @Nullable
   private int[] at;
   @Nullable
   private String tipNode;
   @Nullable
   private String lastUnlockSound;
   private int scroll;
   private int pan;
   private int zoom = 1;
   private int first;
   @Nullable
   private String hover;
   @Nullable
   private SkillTreeScreen.AskState question;
   @Nullable
   private SkillTreeScreen.MomentState moment;
   @Nullable
   private SkillTreeScreen.NoticeState notice;
   @Nullable
   private SkillTreeScreen.DragState drag;
   private boolean awaiting;
   private int awaitingRevision;
   private List<String> awaitingPreWritten = List.of();
   private List<String> awaitingTarget = List.of();
   private double awaitingSentAt;
   private int lastSeenRevision = -1;
   @Nullable
   private SkillTreeLayout.TreeLayout layout;
   private String layoutKey = "";
   @Nullable
   private CloverTexelSurface base;
   private String baseKey = "";
   @Nullable
   private CloverTexelSurface surface;
   @Nullable
   private CloverTexelSurface scratch;
   private String stamp = "";
   private boolean pointsBadge;
   private List<SkillTreeScreen.Region> regions = List.of();
   private List<SkillTreeScreen.Region> hits = List.of();
   @Nullable
   private SkillTreeLayout.CardLayout card;
   @Nullable
   private String cardNodeId;
   private boolean previewing;
   private List<SkillTreePaint.PaintedHeading> paintedHeadings = List.of();
   private final int[] drawn = new int[3];
   private long lastNanos = -1L;
   private double clock;
   private boolean pausedClock;
   private boolean quietReturn;

   public SkillTreeScreen() {
      this(null, true);
   }

   public SkillTreeScreen(@Nullable String initialBook, boolean returnToSheet) {
      super(Component.translatable("blockclover.screen.skilltree.title"));
      this.initialBook = initialBook;
      this.returnToSheet = returnToSheet;
      this.trees = loadTrees(this.text);
   }

   public static void openFromSheet() {
      Minecraft.getInstance().gui.setScreen(new SkillTreeScreen(null, true));
   }

   public static SkillTreeScreen openDirect(@Nullable String bookId) {
      SkillTreeScreen screen = new SkillTreeScreen(bookId, false);
      Minecraft.getInstance().gui.setScreen(screen);
      return screen;
   }

   private static Map<String, SkillTreeData.Tree> loadTrees(SkillTreeText text) {
      Minecraft mc = Minecraft.getInstance();
      String langCode = mc != null && mc.getLanguageManager() != null ? mc.getLanguageManager().getSelected() : "en_us";
      String dodge = SkillTreeBackend.dodgeName();
      String key = langCode + "|" + dodge;
      if (cachedTrees != null && key.equals(cachedTreeKey)) {
         return cachedTrees;
      } else {
         cachedTrees = SkillTreeData.loadAll(text, SkillTreeBackend::moveName, dodge);
         cachedTreeKey = key;
         return cachedTrees;
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void added() {
      super.added();
      StatSheetSounds.play("page");
      this.lastSeenRevision = SkillTreeBackend.revision();
      ClientSkills.clearRefusal();
      this.ensureOpenBook();
   }

   public void removed() {
      super.removed();
      this.drag = null;
      SHEET.retire();
      this.surface = null;
      this.scratch = null;
      this.base = null;
      this.baseKey = "";
      this.stamp = "";
      this.lastNanos = -1L;
   }

   public void onClose() {
      this.back();
   }

   private LocalPlayer playerEntity() {
      return this.minecraft != null ? this.minecraft.player : null;
   }

   private void ensureOpenBook() {
      if (this.book == null) {
         String pick = this.initialBook;
         if (pick == null || !this.trees.containsKey(pick)) {
            pick = SkillTreeBackend.equippedBook(this.playerEntity());
         }

         if (pick == null || !this.trees.containsKey(pick)) {
            List<String> owned = SkillTreeBackend.ownedBooks(this.playerEntity());
            pick = owned.isEmpty() ? "magna" : owned.getFirst();
         }

         this.openBook(pick);
      }
   }

   private SkillTreeRules.PlayerView currentPlayer() {
      return this.book == null
         ? new SkillTreeRules.PlayerView(1, Set.of(), List.of(), false, false, 0, Set.of())
         : SkillTreeBackend.playerView(this.playerEntity(), this.book.book());
   }

   @Nullable
   private SkillTreeData.Node node(@Nullable String id) {
      return this.book != null && id != null ? this.book.node(id) : null;
   }

   private List<SkillTreeData.Node> twins(SkillTreeData.Node n) {
      if (this.book != null && n.exclusive() != null) {
         List<SkillTreeData.Node> out = new ArrayList<>();

         for (SkillTreeData.Node x : this.book.nodes()) {
            if (n.exclusive().equals(x.exclusive()) && !x.id().equals(n.id())) {
               out.add(x);
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   private void say(String msg, int colour, double duration) {
      this.notice = new SkillTreeScreen.NoticeState(msg, colour, this.clock + duration);
   }

   private void say(String msg, int colour) {
      this.say(msg, colour, 2.5);
   }

   public void openBook(String id) {
      SkillTreeData.Tree target = this.trees.get(id);
      if (target == null) {
         target = this.trees.values().iterator().next();
      }

      boolean switching = this.book != null && !this.book.book().equals(target.book());
      this.book = target;
      this.rules = new SkillTreeRules(target);
      this.sel = null;
      this.over = null;
      this.first = 0;
      this.scroll = 0;
      this.pan = 0;
      this.hover = null;
      this.question = null;
      this.moment = null;
      this.notice = null;
      this.card = null;
      this.cardNodeId = null;
      this.stamp = "";
      if (switching) {
         StatSheetSounds.play("page");
      }
   }

   private String refusalLine(String code, @Nullable SkillTreeData.Node n) {
      if ("equip".equals(code)) {
         return this.text.foot("other");
      } else if ("combat".equals(code)) {
         return this.text.foot("combat");
      } else {
         if (n != null && this.rules != null) {
            SkillTreeRules.PlayerView p = this.currentPlayer();
            String s = this.rules.sentence(n, p, p.written(), this.text, true);
            if (s != null) {
               return s;
            }
         }

         return this.text.foot("none");
      }
   }

   public void ask(@Nullable String id) {
      this.ask(id, null);
   }

   private void ask(@Nullable String id, @Nullable int[] at) {
      if (this.rules != null && (id == null || this.node(id) != null)) {
         if (this.awaiting) {
            StatSheetSounds.play("tree_refused");
         } else {
            this.moment = null;
            SkillTreeRules.Ask q = this.rules.ask(this.currentPlayer(), id);
            if (q.refused() != null) {
               this.say(this.refusalLine(q.refused(), this.node(id)), this.P.down);
               StatSheetSounds.play("tree_refused");
            } else {
               this.question = new SkillTreeScreen.AskState(id, -1.0, at);
               this.notice = null;
               if (id != null) {
                  this.select(id, false);
               }

               StatSheetSounds.play("click");
            }
         }
      }
   }

   private void yes(boolean key) {
      SkillTreeScreen.AskState a = this.question;
      if (a != null && this.rules != null && this.book != null) {
         if (!SkillTreeRules.yesReady(a.shown(), key)) {
            this.question = a.pressed();
            StatSheetSounds.play("tree_refused");
         } else {
            this.question = null;
            SkillTreeRules.Ask q = this.rules.ask(this.currentPlayer(), a.id());
            if (q.refused() == null) {
               this.confirm(q.set());
            }
         }
      }
   }

   private void confirm(List<String> target) {
      SkillTreeRules.PlayerView before = this.currentPlayer();
      int rev = SkillTreeBackend.revision();
      if (SkillTreeBackend.fixture() != null) {
         String refused = SkillTreeBackend.sendConfirm(this.book.book(), target, rev, this.rules, this.playerEntity());
         if (refused != null) {
            this.handleServerRefusal(refused);
         } else {
            this.onConfirmAccepted(this.book, before.written(), this.currentPlayer().written(), this.rules.diff(before, target).add());
         }
      } else {
         this.awaiting = true;
         this.awaitingRevision = rev;
         this.awaitingPreWritten = List.copyOf(before.written());
         this.awaitingTarget = List.copyOf(target);
         this.awaitingSentAt = this.clock;
         SkillTreeBackend.sendConfirm(this.book.book(), target, rev, this.rules, this.playerEntity());
      }
   }

   private void onConfirmAccepted(SkillTreeData.Tree tr, List<String> beforeWritten, List<String> afterWritten, List<String> addedHint) {
      List<String> added = new ArrayList<>();
      if (addedHint != null && !addedHint.isEmpty()) {
         added.addAll(addedHint);
      } else {
         for (String id : afterWritten) {
            if (!beforeWritten.contains(id)) {
               added.add(id);
            }
         }
      }

      this.notice = null;
      boolean major = false;

      for (String idx : added) {
         SkillTreeData.Node n = tr.node(idx);
         if (n != null && ("active".equals(n.type()) || "keystone".equals(n.type()))) {
            major = true;
         }
      }

      this.lastUnlockSound = major ? "tree_unlock_major" : "tree_unlock";
      StatSheetSounds.play(this.lastUnlockSound);
      if (!added.isEmpty() && !QuestHud.reducedMotion()) {
         this.moment = new SkillTreeScreen.MomentState(List.copyOf(added), 0.0);
      }

      if (this.rules != null && !added.isEmpty()) {
         List<SkillTreeRules.BarSlot> bar = this.rules.bar(this.currentPlayer(), afterWritten);
         List<String> slotKeys = SkillTreeBackend.slotKeys();

         for (String idxx : added) {
            SkillTreeData.Node n = tr.node(idxx);
            if (n != null && "newMove".equals(n.role()) && n.move() != null) {
               String key = "";

               for (int i = 0; i < bar.size(); i++) {
                  if ("tree".equals(bar.get(i).kind()) && idxx.equals(bar.get(i).id())) {
                     key = slotKeys.get(i);
                     break;
                  }
               }

               SkillTreeNotices.notifyMoveLearned(tr.book(), n.move(), key);
            }
         }
      }

      this.stamp = "";
   }

   private void handleServerRefusal(String code) {
      this.awaiting = false;
      this.say(SkillTreeBackend.formatRefusal(code, this.text), this.P.down, 3.5);
      StatSheetSounds.play("tree_refused");
      this.stamp = "";
   }

   private static double momentEnd(int count) {
      return 1.25 + Math.max(0, count - 1) * 0.25;
   }

   private void back() {
      if (!this.quietReturn) {
         this.quietReturn = true;
         if (this.returnToSheet && this.minecraft != null && this.minecraft.player != null) {
            CloverStatSheetScreen.openGrimoireQuiet();
         } else if (this.minecraft != null) {
            this.minecraft.gui.setScreen(null);
         }
      }
   }

   private SkillTreeLayout.TreeLayout lay() {
      if (this.layout == null || !this.book.book().equals(this.layoutKey)) {
         this.layout = SkillTreeLayout.layoutTree(this.book, this.frame, this.text);
         this.layoutKey = this.book.book();
      }

      return this.layout;
   }

   private SkillTreeLayout.TreeWindow win() {
      return SkillTreeLayout.treeWindow(this.frame, this.zoom, this.pan);
   }

   private ScrollRail rail() {
      return SkillTreeLayout.treeRail(this.frame, this.lay(), this.zoom);
   }

   private boolean fits() {
      return this.lay().contentH() * this.zoom <= this.frame.view().h();
   }

   private int up() {
      return this.fits() ? 0 : this.rail().shift(this.scroll) / this.zoom;
   }

   private void reveal() {
      SkillTreeLayout.TreeLayout L = this.lay();
      ScrollRail r = this.rail();
      SkillTreeLayout.TreeWindow W = this.win();
      SkillTreeLayout.NodeLayout N = this.sel != null ? L.nodes().get(this.sel) : null;
      if (N != null) {
         int[] b = N.box();

         while (this.scroll > 0 && b[1] - r.shift(this.scroll) / this.zoom < L.top()) {
            this.scroll--;
         }

         while (this.scroll < r.max() && b[1] + b[3] - r.shift(this.scroll) / this.zoom > L.top() + W.box()[3]) {
            this.scroll++;
         }

         int right = Math.max(b[0] + b[2], N.lx() + N.lw() + 2);
         if (b[0] - 2 < W.box()[0]) {
            this.pan = b[0] - 2 - this.frame.view().x();
         } else if (right > W.box()[0] + W.box()[2]) {
            this.pan = Math.min(b[0] - 2, right - W.box()[2]) - this.frame.view().x();
         }
      }

      this.scroll = this.fits() ? 0 : r.clamp(this.scroll);
      this.pan = Math.max(0, Math.min(W.maxPan(), this.pan));
   }

   @Nullable
   private String shown() {
      return this.question != null && this.question.id() != null ? this.question.id() : this.sel;
   }

   @Nullable
   private String peek() {
      return SkillTreeRules.preview(this.sel, this.question != null, this.over);
   }

   public void select(@Nullable String id) {
      this.select(id, true);
   }

   private void select(@Nullable String id, boolean bring) {
      if (!Objects.equals(this.sel, id)) {
         this.first = 0;
      }

      this.sel = id;
      if (bring) {
         this.over = null;
      }

      if (id != null && bring) {
         this.reveal();
      }
   }

   public void step(int dx, int dy) {
      SkillTreeLayout.TreeLayout L = this.lay();
      List<SkillTreeLayout.NodeLayout> all = new ArrayList<>(L.nodes().values());
      String fromId = this.sel != null ? this.sel : this.over;
      SkillTreeLayout.NodeLayout from = fromId != null ? L.nodes().get(fromId) : null;
      if (from == null) {
         SkillTreeLayout.NodeLayout firstRoot = all.stream()
            .filter(nx -> nx.n().parent() == null)
            .min(Comparator.comparingInt(SkillTreeLayout.NodeLayout::cy))
            .orElse(all.isEmpty() ? null : all.getFirst());
         if (firstRoot != null) {
            this.select(firstRoot.n().id());
            StatSheetSounds.play("click");
         }
      } else {
         SkillTreeLayout.NodeLayout to = null;
         if (dx < 0) {
            to = from.n().parent() != null ? L.nodes().get(from.n().parent()) : null;
         } else if (dx > 0) {
            for (SkillTreeLayout.NodeLayout n : all) {
               if (from.n().id().equals(n.n().parent()) && (to == null || Math.abs(n.cy() - from.cy()) < Math.abs(to.cy() - from.cy()))) {
                  to = n;
               }
            }
         } else if (dy != 0) {
            for (SkillTreeLayout.NodeLayout nx : all) {
               if (nx.depth() == from.depth()
                  && Integer.signum(nx.cy() - from.cy()) == dy
                  && (to == null || Math.abs(nx.cy() - from.cy()) < Math.abs(to.cy() - from.cy()))) {
                  to = nx;
               }
            }
         }

         this.select((to != null ? to : from).n().id());
         StatSheetSounds.play("click");
      }
   }

   private void cycleBook(int dir) {
      List<String> owned = SkillTreeBackend.ownedBooks(this.playerEntity());
      if (owned.size() > 1 && this.book != null) {
         int idx = owned.indexOf(this.book.book());
         String next = owned.get(Math.floorMod((idx < 0 ? 0 : idx) + dir, owned.size()));
         if (!next.equals(this.book.book())) {
            this.openBook(next);
         }
      }
   }

   private void scrollBy(int delta) {
      this.scroll = this.fits() ? 0 : this.rail().clamp(this.scroll + delta);
   }

   private void panBy(int delta) {
      this.pan = Math.max(0, Math.min(this.win().maxPan(), this.pan + delta));
   }

   private void zoomTo(int z, @Nullable int[] at) {
      int next = zoomIndex(z) >= 0 ? z : SkillTreeLayout.ZOOMS[0];
      if (next != this.zoom) {
         SkillTreeLayout.Rect V = this.frame.view();
         int sx = at != null ? at[0] : V.x() + (V.w() >> 1);
         int sy = at != null ? at[1] : V.y() + (V.h() >> 1);
         int[] t = SkillTreeLayout.onTree(this.frame, this.win(), sx, sy);
         int row = t[1] + this.up();
         this.zoom = next;
         this.over = null;
         this.pan = 0;
         this.panBy(t[0] - V.x() - Math.floorDiv(sx - V.x(), next));
         this.scroll = 0;
         this.scrollBy((int)Math.round((row - V.y() - (double)(sy - V.y()) / next) / 14.0));
         if (this.sel != null) {
            this.reveal();
         }

         StatSheetSounds.play("click");
      }
   }

   private void zoomStep(int d, @Nullable int[] at) {
      int[] Z = SkillTreeLayout.ZOOMS;
      this.zoomTo(Z[Math.max(0, Math.min(Z.length - 1, zoomIndex(this.zoom) + d))], at);
   }

   private static int zoomIndex(int z) {
      for (int i = 0; i < SkillTreeLayout.ZOOMS.length; i++) {
         if (SkillTreeLayout.ZOOMS[i] == z) {
            return i;
         }
      }

      return -1;
   }

   public void tick() {
      if (this.minecraft != null && this.minecraft.player != null) {
         this.ensureOpenBook();
         this.pollLiveSync();
      } else {
         this.back();
      }
   }

   private void pollLiveSync() {
      if (this.book != null && this.rules != null && SkillTreeBackend.fixture() == null) {
         if (!ClientSkills.enabled()) {
            this.back();
         } else {
            String refusal = ClientSkills.lastRefusal();
            if (refusal != null) {
               ClientSkills.clearRefusal();
               this.handleServerRefusal(refusal);
            } else {
               int rev = ClientSkills.revision();
               if (this.awaiting) {
                  SkillTreeRules.PlayerView p = this.currentPlayer();
                  if (rev == this.awaitingRevision && !Set.copyOf(p.written()).equals(Set.copyOf(this.awaitingTarget))) {
                     if (this.clock - this.awaitingSentAt >= 3.0) {
                        this.awaiting = false;
                        this.say(this.text.error("timeout"), this.P.down, 3.5);
                        StatSheetSounds.play("tree_refused");
                     }
                  } else {
                     this.awaiting = false;
                     this.lastSeenRevision = rev;
                     this.onConfirmAccepted(this.book, this.awaitingPreWritten, p.written(), ClientSkills.consumeNewlyAdded());
                  }
               } else {
                  if (rev != this.lastSeenRevision) {
                     this.lastSeenRevision = rev;
                     this.stamp = "";
                  }
               }
            }
         }
      }
   }

   private CloverTexelFrame texelFrame() {
      return CloverTexelFrame.menu(this.minecraft.getWindow());
   }

   private void ensureSurfaces() {
      if (this.surface == null) {
         this.surface = new CloverTexelSurface(840, 472);
         this.scratch = new CloverTexelSurface(840, 472);
         this.stamp = "";
      }
   }

   private void advanceClock() {
      long now = Util.getNanos();
      double dt = this.lastNanos < 0L ? 0.0 : Math.min(0.1, (now - this.lastNanos) / 1.0E9);
      this.lastNanos = now;
      if (!this.pausedClock) {
         this.stepClock(dt);
      }
   }

   private void stepClock(double dt) {
      this.clock += dt;
      if (this.moment != null) {
         double nt = this.moment.t() + dt;
         this.moment = nt > momentEnd(this.moment.ids().size()) ? null : new SkillTreeScreen.MomentState(this.moment.ids(), nt);
      }

      if (this.question != null) {
         this.question = new SkillTreeScreen.AskState(this.question.id(), CustomizeScreenRules.askShown("ask", this.question.shown(), dt), this.question.at());
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.minecraft.player == null) {
         this.back();
      } else {
         this.ensureOpenBook();
         this.ensureSurfaces();
         this.advanceClock();
         this.pollLiveSync();
         this.paintIfChanged();
         CloverTexelFrame f = this.texelFrame();
         f.push(g.pose(), f.centreX(840), f.centreY(472));
         f.probe(g.pose(), this.drawn);
         SHEET.draw(g, 0, 0);
         if (this.pointsBadge) {
            AlertBadge.draw(g, SkillTreePaint.pointsBadgeX(this.frame), 11, this.clock);
         }

         g.pose().popMatrix();
         if (this.hover != null && !"view".equals(this.hover) && !"body".equals(this.hover) && !"card".equals(this.hover) && !"ask".equals(this.hover)) {
            g.requestCursor(CursorTypes.POINTING_HAND);
         }
      }
   }

   private SkillTreeScreen.AskWords askWords(SkillTreeRules.Ask q) {
      String left = this.text.askLeft(q.left());
      if ("reset".equals(q.kind())) {
         return new SkillTreeScreen.AskWords(this.text.askResetTitle(), this.text.askReset(), List.of(this.text.askRefund(q.gone().size()), left));
      } else {
         SkillTreeData.Node n = this.node(q.id());
         List<String> lines = new ArrayList<>();
         if ("refund".equals(q.kind())) {
            lines.add(this.text.askRefund(q.gone().size() + 1));
            if (!q.gone().isEmpty()) {
               lines.add(this.text.askAlsoRefunds(q.gone().size()));
            }

            lines.add(left);
            return new SkillTreeScreen.AskWords(this.text.askRefundTitle(), n.name(), lines);
         } else {
            lines.add(this.text.askCost());

            for (SkillTreeData.Node t : this.twins(n)) {
               if (q.gone().contains(t.id())) {
                  lines.add(this.text.askReplaces(t.name()));
               }
            }

            lines.add(left);
            return new SkillTreeScreen.AskWords(this.text.askTitle(), n.name(), lines);
         }
      }
   }

   private void paintIfChanged() {
      if (this.book != null && this.rules != null && this.surface != null) {
         SkillTreeData.Tree tr = this.book;
         SkillTreeLayout.Frame F = this.frame;
         SkillTreeLayout.TreeLayout L = this.lay();
         if (this.notice != null && this.clock > this.notice.until()) {
            this.notice = null;
         }

         SkillTreeRules.PlayerView p = this.currentPlayer();
         List<String> own = p.written();
         SkillTreeRules.Ask q = this.question != null ? this.rules.ask(p, this.question.id()) : null;
         if (q != null && q.refused() != null) {
            this.question = null;
            q = null;
         }

         boolean ready = this.question != null && SkillTreeRules.yesReady(this.question.shown(), false);
         String eqBook = SkillTreeBackend.equippedBook(this.playerEntity());
         List<String> owned = SkillTreeBackend.ownedBooks(this.playerEntity());
         List<String> slotKeys = SkillTreeBackend.slotKeys();
         String modeKey = SkillTreeBackend.modeKey();
         String dodgeKey = SkillTreeBackend.dodgeKey();
         int[] tipAt = this.sel != null && this.over != null && !this.over.equals(this.sel) ? this.at : null;
         String nextStamp = tr.book()
            + "|"
            + eqBook
            + "|"
            + owned
            + "|"
            + p.level()
            + "|"
            + p.bankedPoints()
            + "|"
            + p.combat()
            + "|"
            + p.equipped()
            + "|"
            + p.milestones()
            + "|"
            + own
            + "|"
            + p.openPages()
            + "|"
            + this.sel
            + "|"
            + this.over
            + "|"
            + (tipAt != null ? tipAt[0] + "," + tipAt[1] : "")
            + "|"
            + this.scroll
            + "|"
            + this.pan
            + "|"
            + this.zoom
            + "|"
            + this.first
            + "|"
            + this.hover
            + "|"
            + (this.notice != null ? this.notice.text() + ":" + this.notice.colour() : "")
            + "|"
            + (this.question != null ? "ask:" + this.question.id() + ":" + ready : "")
            + "|"
            + (this.moment != null ? (int)Math.floor(this.moment.t() * 8.0) : -1)
            + "|"
            + this.awaiting
            + "|"
            + slotKeys
            + "|"
            + modeKey
            + "|"
            + dodgeKey;
         if (!nextStamp.equals(this.stamp)) {
            this.stamp = nextStamp;
            if (!tr.book().equals(this.baseKey) || this.base == null) {
               this.P = SkillTreeTheme.forBook(tr.book());
               this.base = new CloverTexelSurface(F.w(), F.h());
               SkillTreePaint.paintBase(this.base, this.P, tr, F);
               this.baseKey = tr.book();
            }

            System.arraycopy(this.base.data, 0, this.surface.data, 0, this.base.data.length);
            List<SkillTreeScreen.Region> regs = new ArrayList<>();
            SkillTreeRules.Points pts = this.rules.points(p, own);
            Map<String, String> stOf = new HashMap<>();

            for (SkillTreeData.Node n : tr.nodes()) {
               stOf.put(n.id(), this.rules.stateOf(n, p, own));
            }

            List<SkillTreeRules.BarSlot> bar = this.rules.bar(p, own);
            Function<String, String> keyForMove = id -> {
               if ("dodge".equals(id)) {
                  return dodgeKey;
               } else {
                  for (int i = 0; i < bar.size(); i++) {
                     SkillTreeRules.BarSlot bs = bar.get(i);
                     if ("page".equals(bs.kind()) && id.equals(bs.id()) || "tree".equals(bs.kind()) && id.equals(bs.move())) {
                        return slotKeys.get(i);
                     }
                  }

                  for (SkillTreeData.Page pg : tr.pages()) {
                     if (id.equals(pg.id()) && !pg.numbered()) {
                        return modeKey;
                     }
                  }

                  return null;
               }
            };
            List<SkillTreePaint.OwnedBook> ownedBooks = new ArrayList<>();

            for (String id : owned) {
               ownedBooks.add(new SkillTreePaint.OwnedBook(id, id.equals(eqBook)));
            }

            this.pointsBadge = pts.left() > 0;
            SkillTreePaint.paintHead(
               this.surface, this.P, F, new SkillTreePaint.HeadModel(tr, ownedBooks, p.equipped(), p.level(), pts, this.zoom, this.hover, this.text), false
            );
            addRegion(regs, "back", F.back());
            addRegion(regs, "zoom", F.zoom());

            for (int i = 0; i < owned.size(); i++) {
               int[] cell = SkillTreeLayout.bookCell(F, i);
               regs.add(new SkillTreeScreen.Region("book." + owned.get(i), cell[0], cell[1], 20, 20));
            }

            SkillTreeLayout.TreeWindow W = this.win();
            ScrollRail rail = this.rail();
            int shift = this.up();
            boolean preview = this.shown() == null && this.peek() != null;
            SkillTreeData.Node fNode = this.node(preview ? this.peek() : this.shown());
            SkillTreeLayout.Rect V = F.view();
            CloverTexelSurface tv = W.zoom() > 1 ? this.scratch : this.surface;
            if (tv != this.surface) {
               System.arraycopy(this.base.data, 0, tv.data, 0, this.base.data.length);
            }

            List<String> traceIds = new ArrayList<>();
            if (fNode != null) {
               for (SkillTreeData.Node cur = fNode; cur != null; cur = this.node(cur.parent())) {
                  traceIds.add(cur.id());
               }
            }

            BiFunction<SkillTreeData.Node, String, SkillTreePaint.SealView> sealOf = (n, stx) -> {
               String gate = "locked".equals(stx) && this.rules.storyGate(n, p, own) ? "story" : null;
               boolean shut = this.twins(n).stream().anyMatch(t -> own.contains(t.id()));
               return new SkillTreePaint.SealView(
                  n.type(), null, stx, n.move(), tr.element(), gate, n.exclusive() != null, shut, this.rules.line(n, p, own, this.text), 1.0, 0, null, false
               );
            };
            List<Boolean> openList = new ArrayList<>();
            List<String> startsList = new ArrayList<>();

            for (SkillTreeData.Branch b : tr.branches()) {
               boolean open = b.origin() == null || b.origin().pages().stream().allMatch(id -> this.rules.pageOpen(p, id));
               openList.add(open);
               String firstPg = b.origin() != null && !b.origin().pages().isEmpty() ? b.origin().pages().getFirst() : null;
               startsList.add(this.rules.startLine(b, p, this.text, firstPg != null ? keyForMove.apply(firstPg) : null));
            }

            Function<String, Double> localClock = id -> {
               if (this.moment == null) {
                  return null;
               } else {
                  int idx = this.moment.ids().indexOf(id);
                  return idx < 0 ? null : this.moment.t() - idx * 0.25;
               }
            };
            this.paintedHeadings = SkillTreePaint.paintTree(
               tv,
               F,
               new SkillTreePaint.TreePaintModel(
                  tr,
                  L,
                  shift,
                  stOf,
                  sealOf,
                  openList,
                  startsList,
                  traceIds.isEmpty() ? null : traceIds,
                  fNode != null ? fNode.id() : null,
                  localClock,
                  keyForMove,
                  this.text
               ),
               tr.tones(),
               this.P
            );
            if (!this.fits()) {
               if (this.scroll < rail.max()) {
                  SkillTreePaint.paintMore(tv, this.P, W.box(), 1);
               }

               if (this.scroll > 0) {
                  SkillTreePaint.paintMore(tv, this.P, W.box(), -1);
               }
            }

            regs.add(new SkillTreeScreen.Region("view", V.x(), V.y(), V.w(), V.h()));
            List<SkillTreeScreen.Region> hitList = new ArrayList<>();

            for (SkillTreeLayout.NodeLayout N : L.nodes().values()) {
               if (SkillTreeLayout.inkShows(N, shift, W.box())) {
                  this.put(hitList, W, "node." + N.n().id(), SkillTreeLayout.hitBox(N, shift));
               }
            }

            this.hits = List.copyOf(hitList);
            this.card = null;
            this.cardNodeId = null;
            this.previewing = false;
            SkillTreeScreen.AskWords words = q != null ? this.askWords(q) : null;
            SkillTreeLayout.NodeLayout askN = words != null && q.id() != null ? L.nodes().get(q.id()) : null;
            SkillTreePaint.AskModel askModel = words == null
               ? null
               : new SkillTreePaint.AskModel(words.title(), words.lines(), this.text.askYes(), this.text.askNo(), ready, this.hover);
            if (askN != null) {
               SkillTreeLayout.AskLayout a = SkillTreeLayout.askLayout(W.box(), SkillTreeLayout.askAnchor(askN, shift), words.name(), words.lines().size());
               SkillTreePaint.paintAsk(tv, this.P, tr.tones(), a, askModel);
               this.put(regs, W, "ask", a.box());
               this.put(regs, W, "ask.yes", a.yes());
               this.put(regs, W, "ask.no", a.no());
            } else if (fNode != null && words == null) {
               String st = stOf.get(fNode.id());
               String refused = this.rules.ask(p, fNode.id()).refused();
               List<SkillTreeRules.NeedRow> needRows = new ArrayList<>();

               for (SkillTreeRules.Need r : this.rules.needs(fNode, p, own)) {
                  if (!"point".equals(r.kind()) || !own.contains(fNode.id())) {
                     needRows.add(this.rules.needText(fNode, r, p, this.text));
                  }
               }

               String barLine = null;
               if ("newMove".equals(fNode.role())) {
                  List<SkillTreeRules.BarSlot> projected = own.contains(fNode.id()) ? bar : this.rules.bar(p, appendCopy(own, fNode.id()));
                  int slotIdx = -1;

                  for (int i = 0; i < projected.size(); i++) {
                     if ("tree".equals(projected.get(i).kind()) && fNode.id().equals(projected.get(i).id())) {
                        slotIdx = i;
                        break;
                     }
                  }

                  barLine = slotIdx < 0 ? this.text.barFull() : this.text.barHere(slotKeys.get(slotIdx));
               }

               List<int[]> headingBoxes = this.paintedHeadings.stream().map(SkillTreePaint.PaintedHeading::box).toList();
               SkillTreeLayout.CardDetail detail = new SkillTreeLayout.CardDetail(
                  fNode,
                  st,
                  SkillTreeData.nodeHeading(fNode, keyForMove, this.text),
                  headingBoxes,
                  needRows,
                  barLine,
                  null,
                  sealOf.apply(fNode, st).forCard(fNode.role()),
                  new SkillTreeLayout.CardAction(
                     this.text.cardAction(refused != null ? refused : st), refused == null && !this.awaiting, "card.action".equals(this.hover)
                  ),
                  "card.close".equals(this.hover),
                  preview
               );
               this.card = SkillTreeLayout.cardLayout(W.F(), L, shift, detail, this.text);
               if (this.card != null) {
                  this.first = this.card.rail().clamp(this.first);
                  SkillTreePaint.paintCard(tv, this.P, tr.tones(), this.card, detail, this.text, preview ? 0 : this.first);
                  this.cardNodeId = fNode.id();
                  this.previewing = preview;
                  if (!preview) {
                     this.put(regs, W, "card", this.card.box());
                     this.put(regs, W, "body", this.card.body());
                     this.put(regs, W, "card.close", this.card.close());
                     this.put(regs, W, "card.action", this.card.action());
                  }
               }
            }

            if (tv != this.surface) {
               SkillTreePaint.magnify(this.surface, tv, F, W);
            }

            if (!this.fits()) {
               rail.paint(this.surface, this.P, this.scroll);
            }

            SkillTreeData.Node g = fNode != null ? fNode : this.node(this.over);
            String enter = g == null
               ? "inspect"
               : (this.rules.ask(p, g.id()).refused() != null ? null : ("written".equals(stOf.get(g.id())) ? "refund" : "edit"));
            SkillTreePaint.FootWords foot = SkillTreePaint.footWords(
               this.text, p.equipped(), p.combat(), words != null ? q.kind() : null, enter, this.sel != null
            );
            SkillTreePaint.paintNote(
               this.surface,
               this.P,
               F,
               this.notice != null ? this.notice.text() : foot.idle(),
               this.notice != null ? this.notice.colour() : (words != null || p.equipped() && !p.combat() ? null : this.P.down)
            );
            List<String[]> hints = foot.hints();
            List<String[]> legend = List.of(
               new String[]{"written", this.text.state("written")},
               new String[]{"available", this.text.state("available")},
               new String[]{"locked", this.text.state("locked")}
            );
            SkillTreePaint.paintFoot(
               this.surface,
               this.P,
               tr.tones(),
               F,
               legend,
               hints,
               new SkillTreePaint.EraseButton(
                  this.text.eraseAll() + " (" + this.text.key("all") + ")", !p.equipped() || own.isEmpty(), "eraseAll".equals(this.hover)
               ),
               tr.element(),
               this.text
            );
            addRegion(regs, "eraseAll", F.eraseAll());
            if (words != null && askN == null) {
               SkillTreeLayout.AskLayout a = SkillTreeLayout.resetAskLayout(F, words.name(), words.lines().size());
               SkillTreePaint.paintAsk(this.surface, this.P, tr.tones(), a, askModel);
               addRegion(regs, "ask", a.box());
               addRegion(regs, "ask.yes", a.yes());
               addRegion(regs, "ask.no", a.no());
            }

            SkillTreeData.Node h = words == null && tipAt != null ? this.node(this.over) : null;
            this.tipNode = h != null ? h.id() : null;
            if (h != null) {
               String st = stOf.get(h.id());
               SkillTreePaint.paintTip(
                  this.surface,
                  this.P,
                  tr.tones(),
                  SkillTreeLayout.tipLayout(F, tipAt[0], tipAt[1], h.name(), this.text.state(st)),
                  h.name(),
                  this.text.state(st),
                  st
               );
            }

            this.regions = List.copyOf(regs);
            SHEET.upload(this.surface);
         }
      }
   }

   private static void addRegion(List<SkillTreeScreen.Region> regs, String id, int[] box) {
      regs.add(new SkillTreeScreen.Region(id, box[0], box[1], box[2], box[3]));
   }

   private void put(List<SkillTreeScreen.Region> regs, SkillTreeLayout.TreeWindow W, String id, int[] box) {
      int[] b = SkillTreeLayout.onSheet(this.frame, W, box);
      if (b != null) {
         addRegion(regs, id, b);
      }
   }

   private static List<String> appendCopy(List<String> src, String extra) {
      List<String> out = new ArrayList<>(src.size() + 1);
      out.addAll(src);
      out.add(extra);
      return out;
   }

   private int[] texelAt(double mouseX, double mouseY) {
      CloverTexelFrame f = this.texelFrame();
      return new int[]{f.mouseTexel(mouseX, f.centreX(840)), f.mouseTexel(mouseY, f.centreY(472))};
   }

   @Nullable
   private String regionAt(int x, int y) {
      for (int i = this.regions.size() - 1; i >= 0; i--) {
         SkillTreeScreen.Region r = this.regions.get(i);
         if (r.contains(x, y)) {
            return r.id();
         }
      }

      return null;
   }

   @Nullable
   private String targetAt(int x, int y) {
      String id = this.regionAt(x, y);
      if ("view".equals(id) && this.book != null) {
         SkillTreeLayout.TreeWindow W = this.win();
         int[] t = SkillTreeLayout.onTree(this.frame, W, x, y);
         int[] b = W.box();
         int u = this.up();
         String n = SkillTreeLayout.nodeAt(this.lay(), t[0], t[1] + u, new int[]{b[0], b[1] + u, b[2], b[3]});
         return n != null ? "node." + n : "view";
      } else {
         return id;
      }
   }

   private void press(@Nullable String id, int[] at) {
      if (this.question != null) {
         String target = SkillTreeRules.askClick(id, this.question.shown(), SkillTreeRules.samePress(this.question.at(), at));
         switch (target) {
            case "yes":
               this.yes(false);
               break;
            case "no":
               this.question = null;
               if (SkillTreeRules.emptySpace(id)) {
                  this.select(null, false);
               }

               StatSheetSounds.play("click");
               break;
            case "wait":
               this.question = this.question.pressed();
         }
      } else if (!SkillTreeRules.emptySpace(id) && !"card.close".equals(id)) {
         if ("card.action".equals(id) && Objects.equals(this.cardNodeId, this.shown())) {
            this.ask(this.shown(), at);
         } else if ("back".equals(id)) {
            StatSheetSounds.play("page");
            this.back();
         } else if ("zoom".equals(id)) {
            this.zoomStep(this.zoom == SkillTreeLayout.ZOOMS[SkillTreeLayout.ZOOMS.length - 1] ? -SkillTreeLayout.ZOOMS.length : 1, null);
         } else if ("eraseAll".equals(id)) {
            this.ask(null, at);
         } else if (id.startsWith("book.")) {
            String target = id.substring(5);
            if (this.book == null || !target.equals(this.book.book())) {
               this.openBook(target);
            }
         } else if (id.startsWith("node.")) {
            String target = id.substring(5);
            this.select(target, false);
            if (this.currentPlayer().written().contains(target)) {
               StatSheetSounds.play("click");
            } else {
               this.ask(target, at);
            }
         }
      } else {
         if (this.sel != null) {
            StatSheetSounds.play("click");
         }

         this.select(null, false);
      }
   }

   private void point(int x, int y) {
      this.at = new int[]{x, y};
      this.hover = this.targetAt(x, y);
      this.over = this.hover != null && this.hover.startsWith("node.") ? this.hover.substring(5) : null;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      int[] t = this.texelAt(mouseX, mouseY);
      if (t[0] >= 0 && t[1] >= 0 && t[0] < 840 && t[1] < 472) {
         if (this.drag == null || !this.drag.pan || !this.drag.moved) {
            String previous = this.hover;
            this.point(t[0], t[1]);
            StatSheetSounds.hover(previous, this.hover);
         }
      } else {
         this.hover = null;
         this.over = null;
         this.at = null;
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return false;
      } else {
         int[] t = this.texelAt(event.x(), event.y());
         String id = this.targetAt(t[0], t[1]);
         boolean dragPan = this.question == null
            && this.book != null
            && (!this.fits() || this.win().maxPan() > 0)
            && ("view".equals(id) || id != null && id.startsWith("node."));
         this.drag = new SkillTreeScreen.DragState(t[0], t[1], this.scroll, this.pan, id, this.shown(), dragPan);
         return true;
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (event.button() == 0 && this.drag != null) {
         int[] t = this.texelAt(event.x(), event.y());
         if (Math.abs(t[1] - this.drag.startY) > 3 || Math.abs(t[0] - this.drag.startX) > 3) {
            this.drag.moved = true;
         }

         if (this.drag.pan && this.drag.moved) {
            this.over = null;
            this.scroll = this.drag.startScroll;
            this.scrollBy((int)Math.round((double)(this.drag.startY - t[1]) / (14 * this.zoom)));
            this.pan = this.drag.startPan;
            this.panBy((int)Math.round((double)(this.drag.startX - t[0]) / this.zoom));
         } else {
            this.point(t[0], t[1]);
         }

         return true;
      } else {
         return super.mouseDragged(event, dx, dy);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (event.button() != 0) {
         return super.mouseReleased(event);
      } else {
         SkillTreeScreen.DragState d = this.drag;
         this.drag = null;
         if (d != null && !d.moved) {
            int[] t = this.texelAt(event.x(), event.y());
            if (Objects.equals(this.targetAt(t[0], t[1]), d.id) && (d.id == null || !d.id.startsWith("card.") || Objects.equals(d.shown, this.shown()))) {
               this.press(d.id, t);
               if (this.question == null) {
                  this.point(t[0], t[1]);
               }
            }
         }

         return true;
      }
   }

   private boolean held(int left, int right) {
      return InputConstants.isKeyDown(this.minecraft.getWindow(), left) || InputConstants.isKeyDown(this.minecraft.getWindow(), right);
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      double delta = scrollY != 0.0 ? scrollY : scrollX;
      if (delta == 0.0) {
         return false;
      } else {
         int[] t = this.texelAt(mouseX, mouseY);
         String id = this.targetAt(t[0], t[1]);
         int dir = delta > 0.0 ? -1 : 1;
         if (this.question != null) {
            return true;
         } else if (this.card == null || !"body".equals(id) && (id == null || !id.startsWith("card"))) {
            if ("view".equals(id) || id != null && id.startsWith("node.")) {
               if (this.held(341, 345)) {
                  this.zoomStep(-dir, t);
                  return true;
               } else {
                  this.over = null;
                  if (!this.held(340, 344) && scrollY != 0.0) {
                     this.scrollBy(dir * 2);
                  } else {
                     this.panBy(dir * 2 * 14);
                  }

                  this.point(t[0], t[1]);
                  return true;
               }
            } else {
               return false;
            }
         } else {
            this.first = this.card.rail().clamp(this.first + dir);
            return true;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (!event.hasControlDown() && !event.hasAltDown()) {
         boolean repeat = CloverPressGate.repeating(event);
         int key = event.key();
         if (this.question == null) {
            switch (key) {
               case 45:
               case 333:
                  this.zoomStep(-1, null);
                  break;
               case 61:
               case 334:
                  this.zoomStep(1, null);
                  break;
               case 65:
               case 263:
                  this.step(-1, 0);
                  break;
               case 68:
               case 262:
                  this.step(1, 0);
                  break;
               case 82:
                  if (!repeat) {
                     this.ask(null);
                  }
                  break;
               case 83:
               case 264:
                  this.step(0, 1);
                  break;
               case 87:
               case 265:
                  this.step(0, -1);
                  break;
               case 91:
                  if (!repeat) {
                     this.cycleBook(-1);
                  }
                  break;
               case 93:
                  if (!repeat) {
                     this.cycleBook(1);
                  }
                  break;
               case 256:
                  if (!repeat) {
                     if (this.sel != null) {
                        StatSheetSounds.play("click");
                        this.select(null, false);
                     } else {
                        StatSheetSounds.play("page");
                        this.back();
                     }
                  }
                  break;
               case 257:
               case 335:
                  if (!repeat) {
                     String t = this.sel != null ? this.sel : this.over;
                     if (t != null) {
                        this.ask(t);
                     } else {
                        this.step(1, 0);
                     }
                  }
                  break;
               case 258:
                  if (!repeat) {
                     this.cycleBook(event.hasShiftDown() ? -1 : 1);
                  }
                  break;
               case 266:
                  if (this.card != null && !this.previewing) {
                     this.first = this.card.rail().clamp(this.first - 3);
                  }
                  break;
               case 267:
                  if (this.card != null && !this.previewing) {
                     this.first = this.card.rail().clamp(this.first + 3);
                  }
                  break;
               default:
                  return false;
            }

            return true;
         } else {
            if ((key == 257 || key == 335) && !repeat) {
               this.yes(true);
            } else if (key == 256) {
               this.question = null;
               StatSheetSounds.play("click");
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public int[] drawn() {
      return (int[])this.drawn.clone();
   }

   public SkillTreeLayout.Frame frame() {
      return this.frame;
   }

   public int[] sheetTexels() {
      return new int[]{840, 472};
   }

   public String openBookId() {
      return this.book == null ? "" : this.book.book();
   }

   @Nullable
   public String focusedNode() {
      return this.shown();
   }

   @Nullable
   public String selectedNode() {
      return this.sel;
   }

   @Nullable
   public String previewNode() {
      return this.previewing ? this.cardNodeId : null;
   }

   @Nullable
   public String tipNode() {
      return this.tipNode;
   }

   @Nullable
   public String stateOf(String id) {
      SkillTreeData.Node n = this.node(id);
      if (n != null && this.rules != null) {
         SkillTreeRules.PlayerView p = this.currentPlayer();
         return this.rules.stateOf(n, p, p.written());
      } else {
         return null;
      }
   }

   @Nullable
   public String lastUnlockSound() {
      return this.lastUnlockSound;
   }

   @Nullable
   public int[] cardBox() {
      return this.card == null ? null : (int[])this.card.box().clone();
   }

   public List<SkillTreeScreen.Region> regions() {
      List<SkillTreeScreen.Region> all = new ArrayList<>(this.regions);
      all.addAll(this.hits);
      return all;
   }

   public List<String> written() {
      return this.currentPlayer().written();
   }

   public void yes() {
      this.yes(false);
   }

   public void answerYesForQa() {
      this.yes(true);
   }

   public boolean askOpen() {
      return this.question != null;
   }

   public boolean askReady() {
      return this.question != null && SkillTreeRules.yesReady(this.question.shown(), false);
   }

   public int zoom() {
      return this.zoom;
   }

   public void setView(int zoomStep, int panTexels, int scrollSteps) {
      this.zoomTo(zoomStep, null);
      this.over = null;
      this.pan = 0;
      this.panBy(panTexels);
      this.scroll = 0;
      this.scrollBy(scrollSteps);
   }

   @Nullable
   public String noticeText() {
      return this.notice == null ? null : this.notice.text();
   }

   public boolean awaitingServer() {
      return this.awaiting;
   }

   public boolean momentActive() {
      return this.moment != null;
   }

   public void setPausedClock(boolean paused) {
      this.pausedClock = paused;
   }

   public void advanceClockForQa(double seconds) {
      this.stepClock(seconds);
      this.stamp = "";
   }

   @Nullable
   public double[] regionGuiCentre(String id) {
      List<SkillTreeScreen.Region> all = this.regions();

      for (int i = all.size() - 1; i >= 0; i--) {
         SkillTreeScreen.Region r = all.get(i);
         if (r.id().equals(id)) {
            return this.guiAt(r.x() + r.w() / 2.0, r.y() + r.h() / 2.0);
         }
      }

      return null;
   }

   @Nullable
   public double[] emptyGuiPoint() {
      SkillTreeLayout.Rect V = this.frame.view();

      for (int y = V.y() + 12; y < V.y() + V.h() - 12; y += 6) {
         for (int x = V.x() + 12; x < V.x() + V.w() - 12; x += 6) {
            if ("view".equals(this.targetAt(x, y))) {
               return this.guiAt(x + 0.5, y + 0.5);
            }
         }
      }

      return null;
   }

   @Nullable
   private double[] guiAt(double x, double y) {
      if (this.minecraft == null) {
         return null;
      } else {
         CloverTexelFrame f = this.texelFrame();
         int t = f.t();
         int gs = f.guiScale();
         return new double[]{(f.centreX(840) + x * t) / gs, (f.centreY(472) + y * t) / gs};
      }
   }

   private record AskState(@Nullable String id, double shown, @Nullable int[] at) {
      SkillTreeScreen.AskState pressed() {
         return new SkillTreeScreen.AskState(this.id, CustomizeScreenRules.askPressed("ask", this.shown), this.at);
      }
   }

   private record AskWords(String title, String name, List<String> lines) {
   }

   private static final class DragState {
      final int startX;
      final int startY;
      final int startScroll;
      final int startPan;
      @Nullable
      final String id;
      @Nullable
      final String shown;
      final boolean pan;
      boolean moved;

      DragState(int startX, int startY, int startScroll, int startPan, @Nullable String id, @Nullable String shown, boolean pan) {
         this.startX = startX;
         this.startY = startY;
         this.startScroll = startScroll;
         this.startPan = startPan;
         this.id = id;
         this.shown = shown;
         this.pan = pan;
      }
   }

   private record MomentState(List<String> ids, double t) {
   }

   private record NoticeState(String text, int colour, double until) {
   }

   public record Region(String id, int x, int y, int w, int h) {
      public boolean contains(int px, int py) {
         return px >= this.x && py >= this.y && px < this.x + this.w && py < this.y + this.h;
      }
   }
}
