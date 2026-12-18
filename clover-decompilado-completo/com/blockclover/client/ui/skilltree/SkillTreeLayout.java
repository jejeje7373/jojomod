package com.blockclover.client.ui.skilltree;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.ScrollRail;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class SkillTreeLayout {
   public static final double MOMENT_S = 1.25;
   public static final double STAGGER_S = 0.25;
   public static final int STEPS = 8;
   public static final int TOP = 27;
   public static final int FOOT = 31;
   public static final int LINE = 9;
   public static final int SMALL = 7;
   public static final int TAG_H = 8;
   public static final int STEP = 14;
   public static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);
   public static final int SEAL_X = 11;
   public static final int WORDS_X = 25;
   public static final int FAN = 18;
   public static final int FAN_MAX = 84;
   public static final double FAN_RISE = 0.6;
   public static final int START_W = 96;
   public static final int GLOW = 3;
   public static final int GROUP_FOOT = 2;
   public static final int[] PLATE = new int[]{3, 2};
   public static final int SHEET_W = 840;
   public static final int SHEET_H = 472;
   public static final int[] ZOOMS = new int[]{1, 2};
   private static final int[] CAPS = new int[]{0, 132, 120, 108, 96, 84, 72, 60};
   public static final int HIT_PAD = 5;
   public static final int NOTE_X = 31;

   private SkillTreeLayout() {
   }

   public static int radius(String shape) {
      return switch (shape) {
         case "minor" -> 6;
         case "notable", "modifier" -> 7;
         case "keystone" -> 9;
         case "active" -> 11;
         default -> 6;
      };
   }

   public static int[] reach(String shape) {
      if ("active".equals(shape)) {
         return new int[]{14, 17};
      } else {
         int r = radius(shape);
         return new int[]{r + 1, r + 1};
      }
   }

   public static String roleOf(SkillTreeData.Node n) {
      if (n.role() != null && !n.role().isEmpty()) {
         return n.role();
      } else {
         return "active".equals(n.type()) ? "newMove" : (n.improves() != null ? "upgrade" : "passive");
      }
   }

   public static String roleOutline(String role) {
      return switch (role) {
         case "newMove" -> "page";
         case "upgrade" -> "diamond";
         default -> "circle";
      };
   }

   public static String sealType(String role) {
      String var1 = roleOutline(role);

      return switch (var1) {
         case "page" -> "active";
         case "diamond" -> "modifier";
         default -> "minor";
      };
   }

   public static String nodeRoleLabel(SkillTreeData.Node n, @Nullable String context, SkillTreeText text) {
      String role = roleOf(n);
      List<SkillTreeData.Target> targets = n.targets();
      List<SkillTreeData.Target> remaining = new ArrayList<>();
      SkillTreeData.Target ctxTarget = null;

      for (SkillTreeData.Target t : targets) {
         if (t.id().equals(context)) {
            ctxTarget = t;
         } else {
            remaining.add(t);
         }
      }

      String[] shared = ctxTarget != null ? ctxTarget.name().toUpperCase(Locale.ROOT).split(" ") : new String[0];
      List<String> names = new ArrayList<>();

      for (SkillTreeData.Target tx : remaining) {
         String[] words = tx.name().toUpperCase(Locale.ROOT).split(" ");
         int prefix = 0;

         while (prefix < words.length - 1 && prefix < shared.length && words[prefix].equals(shared[prefix])) {
            prefix++;
         }

         int from = prefix >= 2 ? prefix : 0;
         names.add(String.join(" ", Arrays.copyOfRange(words, from, words.length)));
      }

      String label;
      if (!"upgrade".equals(role)) {
         label = text.role(role);
      } else if (!remaining.isEmpty()) {
         String joined = String.join(" / ", names);
         label = remaining.size() < targets.size() ? text.roleAlso(joined) : joined;
      } else {
         label = "";
      }

      String choose = n.exclusive() != null ? text.roleChooseOne() : "";
      if (!label.isEmpty() && !choose.isEmpty()) {
         return label + " / " + choose;
      } else {
         return !label.isEmpty() ? label : choose;
      }
   }

   public static int wordsWidth(SkillTreeLayout.NodeLayout n) {
      return n.lw();
   }

   public static int[] plateBox(SkillTreeLayout.NodeLayout n) {
      return new int[]{
         n.lx() - PLATE[0],
         n.ty() - PLATE[1],
         n.lw() + PLATE[0] * 2,
         n.lines().size() * n.lineH() + n.tagH() + n.scanLines().size() * n.scanH() - 2 + PLATE[1] * 2
      };
   }

   public static int[] focusSpan(String shape) {
      int r = radius(shape);
      return new int[]{Math.min(r + 3, 11), r + 3};
   }

   public static int[] bookCell(SkillTreeLayout.Frame f, int i) {
      return new int[]{f.books()[0] + i * 22, f.books()[1]};
   }

   public static SkillTreeLayout.Frame frame() {
      int w = 840;
      int h = 472;
      SkillTreeLayout.Rect tree = new SkillTreeLayout.Rect(9, 27, w - 18, h - 58);
      SkillTreeLayout.Rect view = new SkillTreeLayout.Rect(tree.x() + 3, tree.y() + 3, tree.w() - 6, tree.h() - 6);
      return new SkillTreeLayout.Frame(
         w, h, tree, view, new int[]{12, 6, 70, 18}, new int[]{88, 5}, h - 13, new int[]{w - 246, 8, 52, 15}, new int[]{w - 112, h - 21, 100, 15}, h - 29
      );
   }

   public static ScrollRail treeRail(SkillTreeLayout.Frame f, SkillTreeLayout.TreeLayout l, int zoom) {
      int count = (int)Math.ceil(l.contentH() / 14.0);
      List<ScrollRail.Row> rows = new ArrayList<>(count);

      for (int i = 0; i < count; i++) {
         rows.add(new ScrollRail.Row(l.top() + i * 14 * zoom, 14 * zoom));
      }

      return new ScrollRail(f.tree().x() + f.tree().w() - 5, l.top(), l.rowsH(), rows);
   }

   public static SkillTreeLayout.TreeWindow treeWindow(SkillTreeLayout.Frame F, int zoom, int pan) {
      SkillTreeLayout.Rect V = F.view();
      int w = (V.w() + zoom - 1) / zoom;
      int h = (V.h() + zoom - 1) / zoom;
      int maxPan = V.w() - w;
      int x = V.x() + clamp(pan, 0, maxPan);
      return new SkillTreeLayout.TreeWindow(zoom, maxPan, new int[]{x, V.y(), w, h}, F.withView(new SkillTreeLayout.Rect(x, V.y(), w, h)));
   }

   @Nullable
   public static int[] onSheet(SkillTreeLayout.Frame F, SkillTreeLayout.TreeWindow win, int[] b) {
      int[] wb = win.box();
      int x0 = Math.max(b[0], wb[0]);
      int y0 = Math.max(b[1], wb[1]);
      int x1 = Math.min(b[0] + b[2], wb[0] + wb[2]);
      int y1 = Math.min(b[1] + b[3], wb[1] + wb[3]);
      if (x1 > x0 && y1 > y0) {
         int z = win.zoom();
         SkillTreeLayout.Rect V = F.view();
         int sx = V.x() + (x0 - wb[0]) * z;
         int sy = V.y() + (y0 - wb[1]) * z;
         return new int[]{sx, sy, Math.min(V.x() + V.w(), V.x() + (x1 - wb[0]) * z) - sx, Math.min(V.y() + V.h(), V.y() + (y1 - wb[1]) * z) - sy};
      } else {
         return null;
      }
   }

   public static int[] onTree(SkillTreeLayout.Frame F, SkillTreeLayout.TreeWindow win, int x, int y) {
      return new int[]{win.box()[0] + Math.floorDiv(x - F.view().x(), win.zoom()), win.box()[1] + Math.floorDiv(y - F.view().y(), win.zoom())};
   }

   public static int[] ink(SkillTreeLayout.NodeLayout N) {
      int half = Math.max(N.left(), N.r() + 2);
      int x0 = N.cx() - half;
      int y0 = N.cy() - N.up();
      int x1 = N.cx() + N.r() + 3;
      int y1 = N.cy() + N.down() + 1;

      for (SkillTreeLayout.TextLine l : N.textLines()) {
         int[] b = l.box();
         x0 = Math.min(x0, b[0]);
         y0 = Math.min(y0, b[1]);
         x1 = Math.max(x1, b[0] + b[2]);
         y1 = Math.max(y1, b[1] + b[3]);
      }

      return new int[]{x0, y0, x1 - x0, y1 - y0};
   }

   public static int[] hitBox(SkillTreeLayout.NodeLayout N, int up) {
      int[] k = ink(N);
      return new int[]{k[0] - 5, k[1] - 5 - up, k[2] + 10, k[3] + 10};
   }

   public static boolean inkShows(SkillTreeLayout.NodeLayout N, int up, int[] w) {
      int[] k = ink(N);
      return k[0] < w[0] + w[2] && k[0] + k[2] > w[0] && N.cy() - up >= w[1] && N.cy() - up < w[1] + w[3];
   }

   @Nullable
   public static String nodeAt(SkillTreeLayout.TreeLayout L, int x, int y, @Nullable int[] seen) {
      String best = null;
      long least = Long.MAX_VALUE;

      for (SkillTreeLayout.NodeLayout N : L.nodes().values()) {
         int[] k = ink(N);
         int dx = Math.max(Math.max(k[0] - x, 0), x - (k[0] + k[2] - 1));
         int dy = Math.max(Math.max(k[1] - y, 0), y - (k[1] + k[3] - 1));
         long d = (long)dx * dx + (long)dy * dy;
         if (dx <= 5 && dy <= 5 && d < least && (seen == null || inkShows(N, 0, seen))) {
            best = N.n().id();
            least = d;
         }
      }

      return best;
   }

   public static int[] tipLayout(SkillTreeLayout.Frame F, int px, int py, String name, String word) {
      int w = CloverTexelSurface.measure(name, CloverTexelSurface.Text.of("text")) + CloverTexelSurface.measure(word, MICRO) + 18;
      int h = 14;
      int x = px + 10 + w <= F.w() - 4 ? px + 10 : Math.max(4, px - 6 - w);
      return new int[]{x, Math.max(4, Math.min(F.h() - h - 6, py + 8)), w, h};
   }

   public static SkillTreeLayout.Overview branchOverview(
      SkillTreeData.Branch branch, Function<String, String> keyForMove, List<SkillTreeData.Branch> siblings, List<SkillTreeData.Node> nodes, SkillTreeText text
   ) {
      SkillTreeData.Target primary = branch.targets().isEmpty() ? null : branch.targets().getFirst();
      SkillTreeData.Target unlock = branch.newMoves().isEmpty() ? null : branch.newMoves().getFirst();
      List<SkillTreeData.Node> upgrades = nodes.stream().filter(nx -> "upgrade".equals(nx.role())).toList();
      int primaryCount = 0;
      if (primary != null) {
         for (SkillTreeData.Node n : upgrades) {
            if (n.targets().size() == 1 && n.targets().getFirst().id().equals(primary.id())) {
               primaryCount++;
            }
         }
      }

      boolean originHasPrimary = primary != null && branch.origin() != null && branch.origin().pages().contains(primary.id());
      SkillTreeData.Target move = branch.focusLabel() != null
            || primary == null
            || branch.targets().size() != 1 && !originHasPrimary && !(primaryCount > upgrades.size() * 0.66)
         ? null
         : primary;
      if (move != null) {
         String key = keyForMove.apply(move.id());
         String title = move.name().contains("_") && originHasPrimary ? branch.origin().name() : move.name();
         String stem = key == null ? text.branchYourMove() : text.branchYourMoveKey(key);
         boolean shared = false;

         for (SkillTreeData.Branch other : siblings) {
            if (other != branch) {
               boolean samePrimary = !other.targets().isEmpty() && other.targets().getFirst().id().equals(move.id());
               boolean sameOrigin = other.origin() != null && other.origin().pages().contains(move.id());
               if (samePrimary || sameOrigin) {
                  shared = true;
                  break;
               }
            }
         }

         String line;
         if (shared) {
            line = (key == null ? "" : text.branchKeyPrefix(key)) + branch.purpose() + ".";
         } else if (unlock != null) {
            line = text.branchUnlock(stem, unlock.name());
         } else {
            line = text.branchUpgradeIt(stem);
         }

         return new SkillTreeLayout.Overview(title, move.id(), null, move.id(), line);
      } else if (branch.focusLabel() == null) {
         String line = unlock != null ? text.branchUnlock(branch.purpose(), unlock.name()) : branch.purpose();
         return new SkillTreeLayout.Overview(branch.name(), null, null, null, line);
      } else {
         SkillTreeData.Target single = null;
         if (unlock == null && !upgrades.isEmpty()) {
            SkillTreeData.Target firstTarget = upgrades.getFirst().targets().isEmpty() ? null : upgrades.getFirst().targets().getFirst();
            if (firstTarget != null) {
               boolean allSame = true;

               for (SkillTreeData.Node nx : upgrades) {
                  if (nx.targets().size() != 1 || !nx.targets().getFirst().id().equals(firstTarget.id())) {
                     allSame = false;
                     break;
                  }
               }

               if (allSame) {
                  single = firstTarget;
               }
            }
         }

         String line = unlock != null
            ? text.branchPassivesMove(unlock.name())
            : (single != null ? text.branchWithMove(branch.purpose(), single.name()) : branch.purpose());
         return new SkillTreeLayout.Overview(branch.focusLabel(), null, single != null ? single.id() : null, "movement", line);
      }
   }

   public static SkillTreeLayout.TreeLayout layoutTree(SkillTreeData.Tree tree, SkillTreeLayout.Frame f, SkillTreeText text) {
      SkillTreeLayout.Rect V = f.view();
      Map<String, SkillTreeData.Node> byId = new HashMap<>();

      for (SkillTreeData.Node n : tree.nodes()) {
         byId.put(n.id(), n);
      }

      CloverTexelSurface.Text nameFont = CloverTexelSurface.Text.of("text");
      CloverTexelSurface.Text roleFont = MICRO;
      int lineH = 9;
      CloverTexelSurface.Text scanFont = MICRO;
      int scanH = 7;
      CloverTexelSurface.Text groupFont = MICRO;
      int groupH = 8;
      CloverTexelSurface.Text branchTitleFont = CloverTexelSurface.Text.of("text");
      CloverTexelSurface.Text branchFont = MICRO;
      int branchW = 96;
      int branchTitleH = 9;
      int branchLineH = 7;
      Map<String, List<SkillTreeData.Node>> kidsMap = new HashMap<>();

      for (int b = 0; b < tree.branches().size(); b++) {
         int bi = b;
         List<SkillTreeData.Node> roots = new ArrayList<>();

         for (SkillTreeData.Node n : tree.nodes()) {
            if (n.branch() == bi && n.parent() == null) {
               roots.add(n);
            }
         }

         roots.sort(Comparator.comparingInt(SkillTreeData.Node::level));
         kidsMap.put(bi + ":", roots);

         for (SkillTreeData.Node p : tree.nodes()) {
            if (p.branch() == bi) {
               List<SkillTreeData.Node> ch = new ArrayList<>();

               for (SkillTreeData.Node nx : tree.nodes()) {
                  if (nx.branch() == bi && p.id().equals(nx.parent())) {
                     ch.add(nx);
                  }
               }

               ch.sort(Comparator.comparingInt(SkillTreeData.Node::level));
               kidsMap.put(bi + ":" + p.id(), ch);
            }
         }
      }

      BiFunction<Integer, String, List<SkillTreeData.Node>> kids = (b, parent) -> kidsMap.getOrDefault(b + ":" + (parent == null ? "" : parent), List.of());
      Map<String, String> contexts = new HashMap<>();

      for (int b = 0; b < tree.branches().size(); b++) {
         SkillTreeData.Branch branch = tree.branches().get(b);
         int bi = b;
         List<SkillTreeData.Node> bNodes = tree.nodes().stream().filter(nxx -> nxx.branch() == b).toList();
         SkillTreeLayout.Overview overview = branchOverview(branch, id -> null, tree.branches(), bNodes, text);
         String rootCtx = overview.inheritedTarget() != null ? overview.inheritedTarget() : overview.move();

         for (SkillTreeData.Node root : kids.apply(b, null)) {
            assignContext(root, rootCtx, branch, bi, kids, contexts);
         }
      }

      List<SkillTreeLayout.HeadMetrics> heads = new ArrayList<>();
      int maxTw = 0;

      for (int b = 0; b < tree.branches().size(); b++) {
         SkillTreeData.Branch B = tree.branches().get(b);
         int bi = b;
         List<SkillTreeData.Node> bNodes = tree.nodes().stream().filter(nxx -> nxx.branch() == bi).toList();
         int allCount = bNodes.size();
         List<SkillTreeData.Page> originPages = new ArrayList<>();
         if (B.origin() != null) {
            for (String pid : B.origin().pages()) {
               SkillTreeData.Page pg = tree.page(pid);
               if (pg != null) {
                  originPages.add(pg);
               }
            }
         }

         boolean gated = originPages.stream().anyMatch(pg -> pg.level() > 1 || !"grimoire".equals(pg.milestone()));
         SkillTreeLayout.Overview heading = branchOverview(B, id -> "9", tree.branches(), bNodes, text);
         List<String> purpose = wrapBranch(heading.line(), branchFont, branchW);
         List<String> closed = gated
            ? wrapBranch(SkillTreeData.closedPageText(originPages, 1, id -> "grimoire".equals(id), text, "9"), branchFont, branchW)
            : List.of();
         int gateRows = Math.max(0, closed.size() - purpose.size());
         int sw = 0;

         for (String ln : closed) {
            sw = Math.max(sw, CloverTexelSurface.measure(ln, branchFont));
         }

         int titleScale = branchTitleFont.scale();
         List<String> authored = StatSheetPaint.wrapWords(heading.title(), branchTitleFont.face(), branchW / titleScale, null);
         int tw = sw;

         for (String ln : authored) {
            tw = Math.max(tw, CloverTexelSurface.measure(ln, branchTitleFont));
         }

         for (String ln : purpose) {
            tw = Math.max(tw, CloverTexelSurface.measure(ln, branchFont));
         }

         tw = Math.max(tw, CloverTexelSurface.measure(text.count(allCount, allCount).toUpperCase(Locale.ROOT), branchFont));
         List<String> title = StatSheetPaint.wrapWords(
            heading.title().toUpperCase(Locale.ROOT), branchTitleFont.face(), Math.min(branchW, tw) / titleScale, null
         );
         int th = title.size() * branchTitleH + 1 + (purpose.size() + gateRows + 1) * branchLineH + 2;
         heads.add(new SkillTreeLayout.HeadMetrics(title, purpose, gateRows, tw, sw, th));
         maxTw = Math.max(maxTw, tw);
      }

      int startW = 5 + maxTw + 6 + 25 + 4;
      int room = V.w() - startW - 4;
      List<SkillTreeLayout.BranchPlan> plans = new ArrayList<>();
      int[] capList = CAPS;

      for (int b = 0; b < tree.branches().size(); b++) {
         int bi = b;
         SkillTreeData.Branch B = tree.branches().get(b);
         Map<String, Integer> depth = new LinkedHashMap<>();

         for (SkillTreeData.Node root : kids.apply(b, null)) {
            walkDepth(root, 0, bi, kids, depth);
         }

         Map<String, SkillTreeLayout.Cell> bestCells = null;
         int[] bestCw = null;

         for (int cap : capList) {
            Map<String, SkillTreeLayout.Cell> cells = new HashMap<>();
            int maxDepth = -1;

            for (int d : depth.values()) {
               maxDepth = Math.max(maxDepth, d);
            }

            int[] cw = new int[maxDepth + 1];

            for (Entry<String, Integer> entry : depth.entrySet()) {
               SkillTreeData.Node nxx = byId.get(entry.getKey());
               String shape = sealType(roleOf(nxx));
               int r = radius(shape);
               int[] su = reach(shape);
               String ctx = contexts.get(nxx.id());
               String label = nodeRoleLabel(nxx, ctx, text);
               List<String> lines = cap > 0 ? StatSheetPaint.wrapWords(nxx.name(), nameFont.face(), cap / nameFont.scale(), null) : List.of(nxx.name());
               int naturalRole = CloverTexelSurface.measure(label, roleFont);
               boolean stacked = !label.isEmpty() && cap > 0 && CloverTexelSurface.measure(lines.getLast(), nameFont) + naturalRole + 7 > cap;
               List<String> labelLines = label.isEmpty()
                  ? List.of()
                  : (stacked ? StatSheetPaint.wrapWords(label, roleFont.face(), cap / roleFont.scale(), roleFont.tracking()) : List.of(label));
               int roleW = stacked ? 0 : naturalRole;
               int nameInkW = 0;

               for (int i = 0; i < lines.size(); i++) {
                  int wLine = CloverTexelSurface.measure(lines.get(i), nameFont) + (i == lines.size() - 1 && roleW > 0 ? 7 + roleW : 0);
                  nameInkW = Math.max(nameInkW, wLine);
               }

               for (String ll : labelLines) {
                  nameInkW = Math.max(nameInkW, CloverTexelSurface.measure(ll, roleFont));
               }

               String scan = nxx.shortEffect() != null ? nxx.shortEffect() : "";
               List<String> scanLines = scan.isEmpty()
                  ? List.of()
                  : (cap > 0 ? StatSheetPaint.wrapWords(scan, scanFont.face(), cap / scanFont.scale(), scanFont.tracking()) : List.of(scan));
               int slw = 0;

               for (String sl : scanLines) {
                  slw = Math.max(slw, CloverTexelSurface.measure(sl, scanFont));
               }

               int tagH = (stacked ? labelLines.size() : 0) * 7;
               int lw = Math.max(nameInkW, slw);
               int th = lines.size() * lineH + tagH + scanLines.size() * scanH;
               int h = Math.max(su[0] + su[1] + 2, th - 2 + PLATE[1] * 2);
               cells.put(
                  nxx.id(),
                  new SkillTreeLayout.Cell(
                     nxx, r, su[0], su[1], lines, scanLines.size(), slw, lw, th, scan, scanLines, label, ctx, nameInkW, roleW, stacked, labelLines, tagH, h
                  )
               );
               int d = entry.getValue();
               cw[d] = Math.max(cw[d], 25 + lw + 2);
            }

            bestCells = cells;
            bestCw = cw;
            if (sum(cw) + 18 * cw.length <= room) {
               break;
            }
         }

         plans.add(new SkillTreeLayout.BranchPlan(bi, depth, bestCells, bestCw, B));
      }

      int maxCols = 0;

      for (SkillTreeLayout.BranchPlan pl : plans) {
         maxCols = Math.max(maxCols, pl.cw().length);
      }

      int[] shared = new int[maxCols];

      for (SkillTreeLayout.BranchPlan pl : plans) {
         for (int d = 0; d < pl.cw().length; d++) {
            shared[d] = Math.max(shared[d], pl.cw()[d]);
         }
      }

      boolean allSingleLine = plans.stream().allMatch(pl -> pl.cells().values().stream().allMatch(c -> c.lines().size() == 1));
      boolean useShared = sum(shared) + 18 * shared.length <= room && allSingleLine;
      List<int[]> planCws = new ArrayList<>();

      for (SkillTreeLayout.BranchPlan pl : plans) {
         planCws.add(useShared ? Arrays.copyOf(shared, pl.cw().length) : (int[])pl.cw().clone());
      }

      int leaves = 0;

      for (SkillTreeData.Node nxx : tree.nodes()) {
         boolean hasChild = false;

         for (SkillTreeData.Node x : tree.nodes()) {
            if (nxx.id().equals(x.parent())) {
               hasChild = true;
               break;
            }
         }

         if (!hasChild) {
            leaves++;
         }
      }

      BiFunction<Integer, Integer, SkillTreeLayout.BuildPass> build = (pad, gapx) -> {
         Map<String, SkillTreeLayout.NodeDraft> nds = new LinkedHashMap<>();
         List<SkillTreeLayout.BandDraft> bds = new ArrayList<>();
         int yx = V.y();

         for (int pi = 0; pi < plans.size(); pi++) {
            SkillTreeLayout.BranchPlan pl = plans.get(pi);
            int b = pl.b();
            int[] cw = planCws.get(pi);
            Map<String, int[]> sizeMap = new HashMap<>();
            Map<String, String> tagMap = new HashMap<>();
            List<SkillTreeData.Node> roots = kids.apply(b, null);
            int rootsAll = 0;

            for (SkillTreeData.Node root : roots) {
               rootsAll += computeTall(root, false, b, pl.branch(), pl.depth(), pl.cells(), cw, kids, text, groupFont, groupH, pad, sizeMap, tagMap);
            }

            SkillTreeLayout.HeadMetrics H = heads.get(b);
            int bh = Math.max(rootsAll, H.th() + 4);
            int yy = yx + (bh - rootsAll >> 1);
            List<SkillTreeLayout.NodeDraft> placed = new ArrayList<>();

            for (SkillTreeData.Node root : roots) {
               placed.add(placeNode(root, yy, b, pl.depth(), pl.cells(), kids, sizeMap, tagMap, pad, nds));
               yy += ((int[])sizeMap.get(root.id()))[2];
            }

            int oy = Math.max(yx + 13, Math.min(yx + bh - 14, placed.getFirst().cy() + placed.getLast().cy() >> 1));
            bds.add(
               new SkillTreeLayout.BandDraft(b, V.x(), yx, V.w(), bh, startW, new int[]{V.x() + startW - 17, oy}, V.x() + 5, yx + (bh - H.th() >> 1) + 1, H)
            );
            yx += bh + gapx;
         }

         return new SkillTreeLayout.BuildPass(nds, bds, yx - gapx - V.y());
      };
      SkillTreeLayout.BuildPass pass = build.apply(0, 2);
      if (pass.contentH() > V.h()) {
         pass = build.apply(0, 1);
      }

      int pad = Math.max(0, Math.min(14, leaves > 0 ? Math.floorDiv(V.h() - pass.contentH(), leaves) : 0));
      if (pad > 0) {
         pass = build.apply(pad, 2);
      }

      int gap = 2 + Math.max(0, Math.min(6, Math.floorDiv(V.h() - pass.contentH(), Math.max(1, plans.size() - 1))));
      if (gap > 2) {
         pass = build.apply(pad, gap);
      }

      int[] want = new int[maxCols];
      Arrays.fill(want, 18);

      for (SkillTreeLayout.NodeDraft nd : pass.nodes().values()) {
         int pCy = nd.n().parent() != null ? pass.nodes().get(nd.n().parent()).cy() : pass.bands().get(nd.branch()).origin()[1];
         int d = nd.depth();
         int needed = Math.min(84, (int)Math.ceil(Math.abs(nd.cy() - pCy) * 0.6) + 7);
         want[d] = Math.max(want[d], needed);
      }

      List<int[][]> cols = new ArrayList<>();

      for (int pi = 0; pi < plans.size(); pi++) {
         int[] cw = planCws.get(pi);
         int wantSum = 0;

         for (int d = 0; d < cw.length; d++) {
            wantSum += want[d];
         }

         int cwSum = sum(cw);
         int over = wantSum - 18 * cw.length;
         double k = over > 0 ? Math.max(0.0, Math.min(1.0, (double)(room - cwSum - 18 * cw.length) / over)) : 0.0;
         int surplus = Math.max(0, room - cwSum - wantSum);
         int gutter = Math.min(50, surplus / (cw.length + 1));
         int xx = V.x() + startW;
         int[][] c = new int[cw.length][2];

         for (int d = 0; d < cw.length; d++) {
            xx += 18 + gutter + (int)Math.floor((want[d] - 18) * k);
            c[d][0] = xx;
            c[d][1] = cw[d];
            xx += cw[d];
         }

         cols.add(c);
      }

      int[][] deepest = cols.getFirst();

      for (int[][] c : cols) {
         if (c.length > deepest.length) {
            deepest = c;
         }
      }

      boolean allEqualShared = true;

      for (int pi = 0; pi < plans.size(); pi++) {
         int[] cw = planCws.get(pi);

         for (int d = 0; d < cw.length; d++) {
            if (cw[d] != shared[d]) {
               allEqualShared = false;
               break;
            }
         }
      }

      if (allEqualShared) {
         for (int i = 0; i < cols.size(); i++) {
            int len = cols.get(i).length;
            int[][] slice = new int[len][2];

            for (int dx = 0; dx < len; dx++) {
               slice[dx] = (int[])deepest[dx].clone();
            }

            cols.set(i, slice);
         }
      }

      Map<String, SkillTreeLayout.NodeLayout> tempNodes = new LinkedHashMap<>();

      for (SkillTreeLayout.NodeDraft nd : pass.nodes().values()) {
         int[] col = cols.get(nd.branch())[nd.depth()];
         int x0 = col[0];
         int cw = col[1];
         int cx = x0 + 11;
         int lx = x0 + 25;
         int nl = nd.lines().size();
         int[] box = new int[]{x0 - 1, nd.top(), cw + 1, nd.h()};
         List<int[]> boxes = new ArrayList<>();

         for (int k = 0; k < nl; k++) {
            int extra = k == nl - 1 ? nd.roleW() + (nd.roleW() > 0 ? 7 : 0) : 0;
            boxes.add(new int[]{lx, nd.ty() + k * lineH, CloverTexelSurface.measure(nd.lines().get(k), nameFont) + extra, lineH - 2});
         }

         if (nd.stacked()) {
            for (int k = 0; k < nd.labelLines().size(); k++) {
               boxes.add(new int[]{lx, nd.ty() + nl * lineH + k * 7, CloverTexelSurface.measure(nd.labelLines().get(k), roleFont), 5});
            }
         }

         for (int k = 0; k < nd.sl(); k++) {
            boxes.add(new int[]{lx, nd.ty() + nl * lineH + nd.tagH() + k * scanH, CloverTexelSurface.measure(nd.scanLines().get(k), scanFont), scanH - 2});
         }

         List<SkillTreeLayout.TextLine> textLines = buildNodeTextLines(
            lx, nd.ty(), nd.lines(), nd.label(), nd.labelLines(), nd.stacked(), nd.tagH(), nd.scanLines(), nameFont, roleFont, scanFont, lineH, scanH
         );
         tempNodes.put(
            nd.n().id(),
            new SkillTreeLayout.NodeLayout(
               nd.n(),
               nd.branch(),
               nd.depth(),
               cx,
               nd.cy(),
               nd.r(),
               nd.up(),
               nd.down(),
               nd.left(),
               nd.top(),
               nd.h(),
               nd.ty(),
               lx,
               nd.lw(),
               nd.slw(),
               box,
               0,
               nd.lines(),
               nd.scan(),
               nd.scanLines(),
               nd.label(),
               nd.labelLines(),
               nd.stacked(),
               nd.tagH(),
               nd.context(),
               nameFont,
               roleFont,
               scanFont,
               lineH,
               scanH,
               nd.nameInkW(),
               nd.roleW(),
               nd.sl(),
               nd.span(),
               nd.tag(),
               List.copyOf(boxes),
               List.copyOf(textLines)
            )
         );
      }

      Map<String, SkillTreeLayout.NodeLayout> nodes = new LinkedHashMap<>();

      for (SkillTreeLayout.NodeLayout N : tempNodes.values()) {
         SkillTreeLayout.BandDraft bd = pass.bands().get(N.branch());
         int minFree = Math.min(N.cy() - N.up() - bd.y() - 2, bd.y() + bd.h() - N.cy() - N.down() - 3);

         for (SkillTreeLayout.NodeLayout o : tempNodes.values()) {
            if (o != N && o.cx() == N.cx() && o.branch() == N.branch()) {
               int fDist = Math.abs(o.cy() - N.cy()) - (o.cy() > N.cy() ? N.down() + o.up() : N.up() + o.down()) - 3 >> 1;
               minFree = Math.min(minFree, fDist);
            }
         }

         int glow = Math.max(0, Math.min(3, minFree));
         nodes.put(
            N.n().id(),
            new SkillTreeLayout.NodeLayout(
               N.n(),
               N.branch(),
               N.depth(),
               N.cx(),
               N.cy(),
               N.r(),
               N.up(),
               N.down(),
               N.left(),
               N.top(),
               N.h(),
               N.ty(),
               N.lx(),
               N.lw(),
               N.slw(),
               N.box(),
               glow,
               N.lines(),
               N.scan(),
               N.scanLines(),
               N.label(),
               N.labelLines(),
               N.stacked(),
               N.tagH(),
               N.context(),
               N.nameFont(),
               N.roleFont(),
               N.scanFont(),
               N.lineH(),
               N.scanH(),
               N.nameInkW(),
               N.roleW(),
               N.sl(),
               N.span(),
               N.tag(),
               N.boxes(),
               N.textLines()
            )
         );
      }

      List<SkillTreeLayout.GroupLayout> groups = new ArrayList<>();

      for (SkillTreeLayout.NodeLayout N : nodes.values()) {
         if (N.tag() != null) {
            List<String> subtree = new ArrayList<>();
            collectSubtree(N.n().id(), tree.nodes(), subtree);
            int x0 = cols.get(N.branch())[N.depth()][0];
            int right = Integer.MIN_VALUE;

            for (String id : subtree) {
               SkillTreeLayout.NodeLayout q = nodes.get(id);
               right = Math.max(right, q.box()[0] + q.box()[2]);
            }

            int[] tagRect = new int[]{x0 + 1, N.span()[0] + 2, CloverTexelSurface.measure(N.tag(), groupFont), groupH - 3};
            groups.add(
               new SkillTreeLayout.GroupLayout(
                  N.branch(), N.n().improves(), x0 - 3, N.span()[0], right + 2 - (x0 - 3), N.span()[1] - 1, N.tag(), groupFont, tagRect
               )
            );
         }
      }

      List<SkillTreeLayout.BandLayout> bands = new ArrayList<>();

      for (SkillTreeLayout.BandDraft bd : pass.bands()) {
         SkillTreeLayout.HeadMetrics H = bd.head();
         List<int[]> labels = new ArrayList<>();
         int yy = bd.ty();

         for (int i = 0; i < H.title().size(); i++) {
            labels.add(new int[]{bd.tx(), yy, CloverTexelSurface.measure(H.title().get(i), branchTitleFont), branchTitleH - 2});
            yy += branchTitleH + (i == H.title().size() - 1 ? 1 : 0);
         }

         for (String ln : H.purpose()) {
            labels.add(new int[]{bd.tx(), yy, CloverTexelSurface.measure(ln, branchFont), branchLineH - 2});
            yy += branchLineH;
         }

         for (int i = 0; i < H.gateRows(); i++) {
            labels.add(new int[]{bd.tx(), yy, H.sw(), branchLineH - 2});
            yy += branchLineH;
         }

         labels.add(new int[]{bd.tx(), yy + 2, CloverTexelSurface.measure(text.count(0, 0).toUpperCase(Locale.ROOT), branchFont), branchLineH - 2});
         bands.add(
            new SkillTreeLayout.BandLayout(
               bd.branch(),
               bd.x(),
               bd.y(),
               bd.w(),
               bd.h(),
               bd.startW(),
               bd.origin(),
               bd.tx(),
               bd.ty(),
               H.title(),
               H.purpose(),
               H.gateRows(),
               H.tw(),
               H.sw(),
               branchTitleFont,
               branchFont,
               branchW,
               branchTitleH,
               branchLineH,
               H.th(),
               List.copyOf(labels)
            )
         );
      }

      List<SkillTreeLayout.LinkLayout> links = new ArrayList<>();

      for (SkillTreeLayout.NodeLayout Nx : nodes.values()) {
         SkillTreeLayout.NodeLayout px = Nx.n().parent() != null ? nodes.get(Nx.n().parent()) : null;
         int[] origin = bands.get(Nx.branch()).origin();
         int x0 = cols.get(Nx.branch())[Nx.depth()][0];
         int[] from;
         if (px == null) {
            from = new int[]{origin[0] + 14, origin[1]};
         } else {
            int maxW = 0;

            for (String l : px.lines()) {
               maxW = Math.max(maxW, CloverTexelSurface.measure(l, "text", null, 1));
            }

            from = new int[]{px.lx() + maxW + 3, px.cy()};
         }

         int fanX = px != null ? px.lx() + px.lw() + 3 : V.x() + startW;
         List<int[]> pts = new ArrayList<>();
         pts.add(from);
         int lead = 0;
         int fan = 0;
         int[][] waypoints = new int[][]{{fanX, from[1]}, {x0 - 6, Nx.cy()}, {Nx.cx() - Nx.left() - 2, Nx.cy()}};

         for (int[] wp : waypoints) {
            int tx = wp[0];
            int ty = wp[1];
            int[] last = pts.getLast();
            int xx = last[0];
            int y = last[1];
            int steps = Math.max(Math.abs(tx - xx), Math.abs(ty - y));
            if (tx == fanX) {
               lead = px != null ? steps : 0;
               fan = steps;
            }

            for (int i = 1; i <= steps; i++) {
               int pxx = (int)Math.round(xx + (double)(tx - xx) * i / steps);
               int py = (int)Math.round(y + (double)(ty - y) * i / steps);
               pts.add(new int[]{pxx, py});
            }
         }

         links.add(new SkillTreeLayout.LinkLayout(Nx.n().parent(), Nx.n().id(), Nx.branch(), List.copyOf(pts), lead, fan));
      }

      return new SkillTreeLayout.TreeLayout(
         V.y(),
         V.h(),
         pass.contentH(),
         pass.contentH() <= V.h(),
         List.copyOf(bands),
         Collections.unmodifiableMap(nodes),
         List.copyOf(groups),
         List.copyOf(links)
      );
   }

   public static List<SkillTreeLayout.CardRow> cardRows(SkillTreeLayout.CardDetail d, SkillTreeText text, int width) {
      SkillTreeData.Node n = d.node();
      List<SkillTreeLayout.CardRow> rows = new ArrayList<>();
      String copy = !n.summary().isEmpty() ? n.summary() : n.shortEffect();
      addWrapped(rows, copy, "line", null, width);
      if (!n.compare().isEmpty()) {
         rows.add(new SkillTreeLayout.CardRow("head", null, text.beforeAfter().toUpperCase(Locale.ROOT), null, false, null, 12, 0));

         for (SkillTreeData.CompareRow r : n.compare()) {
            addFact(rows, r.label(), r.text(), true, r.gain(), width);
         }
      }

      if (n.compare().isEmpty() && !n.params().isEmpty()) {
         Set<String> unique = new HashSet<>();

         for (SkillTreeData.ParamRow p : n.params()) {
            String key = p.label() + " " + p.text();
            if (unique.add(key)) {
               addFact(rows, p.label(), p.text(), false, null, width);
            }
         }
      }

      if (d.barLine() != null) {
         addWrapped(rows, d.barLine(), "heading", null, width);
      }

      return rows;
   }

   private static void addWrapped(List<SkillTreeLayout.CardRow> rows, @Nullable String str, String kind, @Nullable Integer colour, int width) {
      if (str != null && !str.isEmpty()) {
         for (String line : StatSheetPaint.wrapWords(str, "text", width, null)) {
            rows.add(new SkillTreeLayout.CardRow(kind, null, line, colour, false, null, 10, 0));
         }
      }
   }

   private static void addFact(List<SkillTreeLayout.CardRow> rows, String label, String valText, boolean compare, @Nullable Boolean gain, int width) {
      int valueW = CloverTexelSurface.measure(valText, "text", null, 1);
      int labelWidth = width - valueW - 8;
      if (CloverTexelSurface.measure(label, "text", null, 1) <= labelWidth) {
         rows.add(new SkillTreeLayout.CardRow("fact", label, valText, null, compare, gain, 10, 0));
      } else {
         addWrapped(rows, label, "label", null, width);
         rows.add(new SkillTreeLayout.CardRow("fact", "", valText, null, compare, gain, 10, 0));
      }
   }

   private static SkillTreeLayout.Conditions cardConditions(SkillTreeLayout.CardDetail d, SkillTreeLayout.TreeLayout L, int width, SkillTreeText text) {
      List<String> gates = new ArrayList<>();

      for (SkillTreeRules.NeedRow r : d.needs()) {
         if (!r.done() && !"replaces".equals(r.kind())) {
            if ("prereq".equals(r.kind())) {
               String name = r.name();
               if (name == null && r.id() != null && L.nodes().containsKey(r.id())) {
                  name = L.nodes().get(r.id()).n().name();
               }

               if (name == null) {
                  name = r.text().replaceFirst("^Take (.+) first$", "$1");
               }

               gates.add(text.cardLearn(name));
            } else {
               gates.add(r.text());
            }
         }
      }

      List<String> alternatives = new ArrayList<>();
      if (d.node().exclusive() != null) {
         for (SkillTreeLayout.NodeLayout nl : L.nodes().values()) {
            if (!nl.n().id().equals(d.node().id()) && d.node().exclusive().equals(nl.n().exclusive())) {
               alternatives.add(nl.n().name());
            }
         }
      }

      SkillTreeRules.NeedRow replaced = null;

      for (SkillTreeRules.NeedRow rx : d.needs()) {
         if ("replaces".equals(rx.kind())) {
            replaced = rx;
            break;
         }
      }

      String choice;
      if (replaced != null) {
         String nm = replaced.name() != null ? replaced.name() : replaced.text().replaceFirst("(?i)^Replaces ", "");
         choice = text.cardReplaces(nm);
      } else if (!alternatives.isEmpty()) {
         choice = text.cardThisOr(String.join(text.cardOr(), alternatives));
      } else {
         choice = d.replacement();
      }

      List<SkillTreeLayout.FixedRow> fixedRows = new ArrayList<>();
      String gateLine = !gates.isEmpty() ? String.join(". ", gates) + "." : "";
      if (!gateLine.isEmpty()) {
         for (String ln : StatSheetPaint.wrapWords(gateLine, "text", width, null)) {
            fixedRows.add(new SkillTreeLayout.FixedRow("gate", ln, 10, 0));
         }
      }

      if (choice != null && !choice.isEmpty()) {
         for (String ln : StatSheetPaint.wrapWords(choice, "text", width, null)) {
            fixedRows.add(new SkillTreeLayout.FixedRow("choice", ln, 10, 0));
         }
      }

      return new SkillTreeLayout.Conditions(List.copyOf(gates), List.copyOf(alternatives), fixedRows);
   }

   private static List<SkillTreeLayout.Obstacle> cardObstacles(
      SkillTreeLayout.TreeLayout L, SkillTreeLayout.NodeLayout N, int up, SkillTreeLayout.CardDetail d, boolean wholeLabels
   ) {
      List<SkillTreeLayout.Obstacle> obstacles = new ArrayList<>();
      int[] nb = N.box();
      addObstacle(obstacles, nb[0], nb[1], nb[2], nb[3], up, true);

      for (SkillTreeLayout.NodeLayout other : L.nodes().values()) {
         boolean fixed = other == N || N.n().requires().contains(other.n().id());
         if (!wholeLabels && !fixed) {
            for (SkillTreeLayout.TextLine tl : other.textLines()) {
               int[] b = tl.box();
               addObstacle(obstacles, b[0], b[1], b[2], b[3], up, false);
            }
         } else {
            int right = Integer.MIN_VALUE;
            int bottom = Integer.MIN_VALUE;

            for (SkillTreeLayout.TextLine tl : other.textLines()) {
               int[] b = tl.box();
               right = Math.max(right, b[0] + b[2]);
               bottom = Math.max(bottom, b[1] + b[3]);
            }

            addObstacle(obstacles, other.lx(), other.ty(), right - other.lx(), bottom - other.ty(), up, fixed);
         }

         if (fixed) {
            int halo = other.glow();
            int reachX = Math.max(other.left(), Math.max(other.r() + halo + 1, other.r() + 2));
            addObstacle(obstacles, other.cx() - reachX, other.cy() - other.up() - halo, 2 * reachX + 1, other.up() + other.down() + 1 + 2 * halo, up, true);
            if (other == N) {
               int[] fs = focusSpan(sealType(roleOf(N.n())));
               addObstacle(obstacles, N.cx() - fs[0], N.cy() - fs[1], 2 * fs[0] + 2, 2 * fs[1] + 2, up, true);
            }
         }
      }

      if (d.headingBoxes() != null) {
         for (int[] box : d.headingBoxes()) {
            addObstacle(obstacles, box[0], box[1], box[2], box[3], up, false);
         }
      } else {
         for (SkillTreeLayout.BandLayout bd : L.bands()) {
            addObstacle(obstacles, bd.tx(), bd.ty(), bd.branchW() + 2, bd.th() + 2, up, false);
         }

         for (SkillTreeLayout.GroupLayout g : L.groups()) {
            addObstacle(obstacles, g.tag()[0], g.tag()[1] - 2, g.tag()[2] + 18, g.tag()[3] + 5, up, false);
         }
      }

      for (SkillTreeLayout.LinkLayout link : L.links()) {
         if (N.n().id().equals(link.from()) || N.n().id().equals(link.to())) {
            SkillTreeLayout.NodeLayout parent = link.from() != null ? L.nodes().get(link.from()) : null;
            int start = parent != null ? parent.lx() + parent.lw() + 3 : Integer.MIN_VALUE;
            int left = 0;
            int right = 0;
            Integer lastY = null;

            for (int[] pt : link.pts()) {
               int x = pt[0];
               int y = pt[1];
               if (x >= start) {
                  if (lastY == null || y != lastY) {
                     if (lastY != null) {
                        addObstacle(obstacles, left - 1, lastY - 1, right - left + 4, 4, up, true);
                     }

                     left = x;
                     lastY = y;
                  }

                  right = x;
               }
            }

            if (lastY != null) {
               addObstacle(obstacles, left - 1, lastY - 1, right - left + 4, 4, up, true);
            }

            int[] end = link.pts().getLast();
            addObstacle(obstacles, end[0] - 2, end[1] - 3, 4, 8, up, true);
         }
      }

      obstacles.sort(Comparator.comparingInt(SkillTreeLayout.Obstacle::y));
      return obstacles;
   }

   private static void addObstacle(List<SkillTreeLayout.Obstacle> out, int x, int y, int w, int h, int up, boolean fixed) {
      if (w > 0 && h > 0) {
         out.add(new SkillTreeLayout.Obstacle(x, y - up, x + w, y - up + h, fixed));
      }
   }

   @Nullable
   private static SkillTreeLayout.CardPlace placeCard(
      SkillTreeLayout.Rect V,
      SkillTreeLayout.NodeLayout N,
      int up,
      int[] anchor,
      List<SkillTreeLayout.Obstacle> obstacles,
      SkillTreeLayout.CardShape shape,
      int maxGap
   ) {
      int scale = shape.scale();
      int width = shape.width();
      int desiredH = shape.maxH() * scale;
      int minH = shape.minH() * scale;
      int maxH = Math.min(desiredH + 48 * scale, Math.max(desiredH, (int)Math.floor(V.h() * 0.67)));
      int nx = anchor[0];
      int ny = anchor[1];
      int nw = anchor[2];
      int nh = anchor[3];
      int ux = N.cx();
      int uy = N.cy() - up;
      int rowRight = N.lx() + N.lw();
      int xMin = Math.max(V.x() + 2, nx - width - maxGap);
      int xMax = Math.min(V.x() + V.w() - width - 3, nx + nw + maxGap);
      int yMin = Math.max(V.y() + 2, ny - maxH - maxGap);
      int zMax = V.y() + V.h() - 4;
      int yMax = Math.min(zMax - minH, ny + nh + maxGap);
      if (xMin <= xMax && yMin <= yMax) {
         int cut = 3 * scale;
         LinkedHashSet<Integer> xs = new LinkedHashSet<>();
         int[] baseXs = new int[]{xMin, xMax, nx - width - 8, nx + nw + 8, ux - width + 8, ux - 8, rowRight - width + 8, rowRight - 8};

         for (int x : baseXs) {
            xs.add(clamp(x, xMin, xMax));
         }

         List<SkillTreeLayout.Obstacle> nearby = new ArrayList<>();

         for (SkillTreeLayout.Obstacle o : obstacles) {
            if (o.right() > xMin && o.x() < xMax + width + 3 && o.bottom() > yMin && o.y() < zMax + 4) {
               nearby.add(o);
               xs.add(clamp(o.x() - width - 3, xMin, xMax));
               xs.add(clamp(o.right(), xMin, xMax));
               if (!o.fixed()) {
                  xs.add(clamp(o.x() - cut, xMin, xMax));
                  xs.add(clamp(o.right() + cut - width, xMin, xMax));
               }
            }
         }

         short[] hard = new short[zMax + 2];
         short[] topCut = new short[zMax + 2];
         short[] bottomCut = new short[zMax + 2];
         short[] prevBottom = new short[zMax + 2];
         short[] nextBottom = new short[zMax + 2];
         SkillTreeLayout.CardPlace best = null;

         for (int x : xs) {
            int possibleTop = yMin;

            for (SkillTreeLayout.Obstacle ox : nearby) {
               if (ox.y() - minH - 3 > possibleTop) {
                  break;
               }

               if (ox.right() > x && ox.x() < x + width + 3 && ox.bottom() > possibleTop && (ox.fixed() || x + cut > ox.x() || ox.right() > x + width - cut)) {
                  possibleTop = ox.bottom();
               }
            }

            if (possibleTop <= yMax) {
               Arrays.fill(hard, (short)0);
               Arrays.fill(topCut, (short)0);
               Arrays.fill(bottomCut, (short)0);
               int ceiling = zMax;

               for (SkillTreeLayout.Obstacle ox : nearby) {
                  if (ox.right() > x && ox.x() < x + width + 3) {
                     if (!ox.fixed() && x + cut <= ox.x() && ox.right() <= x + width - cut) {
                        mark(topCut, ox.y() - cut + 1, ox.bottom() - 1, yMin, zMax);
                        mark(bottomCut, ox.y() - 3, ox.bottom() + cut - 1, yMin, zMax);
                     } else {
                        mark(hard, ox.y(), ox.bottom() - 1, yMin, zMax);
                        if (ox.y() > zMax) {
                           ceiling = Math.min(ceiling, ox.y() - 4);
                        }
                     }
                  }
               }

               for (int y = yMin; y <= zMax; y++) {
                  hard[y] += hard[y - 1];
                  topCut[y] += topCut[y - 1];
                  bottomCut[y] += bottomCut[y - 1];
                  prevBottom[y] = bottomCut[y] == 0 ? (short)y : (y - scale >= yMin ? prevBottom[y - scale] : -1);
               }

               int dx = Math.max(0, Math.max(nx - x - width, x - nx - nw));
               int allowedDy = (int)Math.floor(Math.sqrt(Math.max(0.0, (double)maxGap * maxGap - (double)dx * dx)));

               for (int y = zMax; y >= yMin; y--) {
                  nextBottom[y] = bottomCut[y] == 0 ? (short)y : (y + scale <= zMax ? nextBottom[y + scale] : (short)(zMax + scale));
                  if (hard[y] != 0) {
                     ceiling = y - 4;
                  }

                  if (y <= yMax && topCut[y] == 0 && y - ny - nh <= allowedDy) {
                     int smallest = Math.max(y + minH, ny - allowedDy);
                     int largest = Math.min(y + maxH, Math.min(ceiling, zMax));
                     if (smallest <= largest) {
                        int low = y + scale * (int)Math.ceil((double)(smallest - y) / scale);
                        int high = y + scale * (int)Math.floor((double)(largest - y) / scale);
                        if (low <= high) {
                           int ideal = clamp(y + desiredH, low, high);
                           int before = prevBottom[ideal];
                           int after = nextBottom[ideal];
                           int z = before < low || after <= high && ideal - before > after - ideal ? after : before;
                           if (z >= low && z <= high) {
                              int right = x + width - 1;
                              int bottom = z - 1;
                              int ax = clamp(ux, x + 7, right - 7);
                              int ay = clamp(uy, y + 7, bottom - 7);
                              int x1;
                              int y1;
                              int x2;
                              int y2;
                              if (bottom >= uy - N.up() && y <= uy + N.down()) {
                                 x1 = x > ux ? rowRight + 2 : ux - N.left() - 3;
                                 x2 = x > ux ? x : right;
                                 y1 = uy;
                                 y2 = ay;
                              } else {
                                 x1 = clamp(ax, ux, rowRight);
                                 x2 = ax;
                                 if (bottom < uy) {
                                    y1 = x1 > N.lx() ? ny - 1 : uy - N.up() - 3;
                                    y2 = bottom;
                                 } else {
                                    y1 = x1 > N.lx() ? ny + nh : uy + N.down() + 4;
                                    y2 = y;
                                 }
                              }

                              double gap = StatSheetPaint.hypot(dx, Math.max(0, Math.max(ny - z, y - ny - nh)));
                              double distance = StatSheetPaint.hypot(x2 - x1, y2 - y1);
                              double score = Math.max(0.0, gap - 18.0) * 32.0
                                 + Math.max(0.0, distance - 37.0) * 4.0
                                 + Math.abs(gap - 8.0) * 2.0
                                 + distance
                                 + Math.abs(z - y - desiredH) * 2.0;
                              if (best == null || score < best.score()) {
                                 best = new SkillTreeLayout.CardPlace(score, new int[]{x, y, width, z - y}, new int[][]{{x1, y1}, {x2, y2}});
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static void mark(short[] counts, int start, int end, int yMin, int zMax) {
      int s = Math.max(yMin, start);
      int e = Math.min(zMax, end);
      if (s <= e) {
         counts[s]++;
         counts[e + 1]--;
      }
   }

   @Nullable
   public static SkillTreeLayout.CardLayout cardLayout(
      SkillTreeLayout.Frame F, SkillTreeLayout.TreeLayout L, int up, @Nullable SkillTreeLayout.CardDetail d, SkillTreeText text
   ) {
      if (d == null) {
         return null;
      } else {
         SkillTreeLayout.NodeLayout N = L.nodes().get(d.node().id());
         SkillTreeLayout.Rect V = F.view();
         if (N != null && N.cy() - up >= V.y() && N.cy() - up < V.y() + V.h()) {
            int[] nb = N.box();
            int top = Math.max(nb[1] - up, V.y());
            int[] anchor = new int[]{nb[0], top, nb[2], Math.min(nb[1] - up + nb[3], V.y() + V.h()) - top};
            List<SkillTreeLayout.Obstacle> wholeLabels = cardObstacles(L, N, up, d, true);
            List<SkillTreeLayout.Obstacle> separateLines = cardObstacles(L, N, up, d, false);
            SkillTreeLayout.CardShape[] chosenBox = new SkillTreeLayout.CardShape[]{null};
            SkillTreeLayout.CardPlace[] bestBox = new SkillTreeLayout.CardPlace[]{null};
            searchCard(V, N, up, anchor, L, d, text, 1, wholeLabels, 24, false, chosenBox, bestBox);
            if (bestBox[0] == null) {
               searchCard(V, N, up, anchor, L, d, text, 1, separateLines, 24, false, chosenBox, bestBox);
            }

            int maxSpan = Math.max(V.w(), V.h());

            for (int gap = 32; bestBox[0] == null; gap = (int)Math.ceil(gap * 1.5)) {
               int limit = Math.min(gap, maxSpan);
               searchCard(V, N, up, anchor, L, d, text, 1, separateLines, limit, false, chosenBox, bestBox);
               if (limit == maxSpan) {
                  break;
               }
            }

            if (bestBox[0] == null) {
               List<SkillTreeLayout.Obstacle> own = List.of(
                  new SkillTreeLayout.Obstacle(anchor[0], anchor[1], anchor[0] + anchor[2], anchor[1] + anchor[3], true)
               );
               searchCard(V, N, up, anchor, L, d, text, 1, own, maxSpan, false, chosenBox, bestBox);
            }

            if (bestBox[0] == null) {
               return null;
            } else {
               SkillTreeLayout.CardShape chosen = chosenBox[0];
               SkillTreeLayout.CardPlace best = bestBox[0];
               int scale = chosen.scale();
               int logicalW = chosen.logicalW();
               int logicalHeader = chosen.logicalHeader();
               int x = best.box()[0];
               int y = best.box()[1];
               int height = best.box()[3];
               int logicalH = height / scale;
               int fixedH = chosen.fixedH();
               int[] body = new int[]{8, logicalHeader, logicalW - 16, logicalH - logicalHeader - 24 - fixedH};
               List<SkillTreeLayout.CardRow> rows = new ArrayList<>(chosen.rows().size());
               int rowY = logicalHeader;

               for (SkillTreeLayout.CardRow r : chosen.rows()) {
                  rows.add(r.withTop(rowY));
                  rowY += r.h();
               }

               List<SkillTreeLayout.FixedRow> fixedRows = new ArrayList<>(chosen.conditions().fixedRows().size());
               int fixedTop = logicalH - 24 - fixedH + 5;

               for (int i = 0; i < chosen.conditions().fixedRows().size(); i++) {
                  fixedRows.add(chosen.conditions().fixedRows().get(i).withTop(fixedTop + i * 10));
               }

               List<ScrollRail.Row> railRows = new ArrayList<>(rows.size());

               for (SkillTreeLayout.CardRow r : rows) {
                  railRows.add(new ScrollRail.Row(r.top(), r.h()));
               }

               ScrollRail rail = new ScrollRail(logicalW - 7, body[1], body[3], railRows);
               int[] close = new int[]{logicalW - 17, 4, 13, 12};
               int[] action = new int[]{8, logicalH - 20, logicalW - 16, 15};
               SkillTreeLayout.CardLocal local = new SkillTreeLayout.CardLocal(
                  new int[]{0, 0, logicalW, logicalH}, body, chosen.title(), chosen.heading(), List.copyOf(rows), List.copyOf(fixedRows), rail, close, action
               );
               return new SkillTreeLayout.CardLayout(
                  best.box(),
                  anchor,
                  onSheet(x, y, scale, body),
                  onSheet(x, y, scale, close),
                  onSheet(x, y, scale, action),
                  best.connector(),
                  chosen.title(),
                  chosen.heading(),
                  List.copyOf(rows),
                  List.copyOf(fixedRows),
                  chosen.conditions().gates(),
                  chosen.conditions().alternatives(),
                  rail,
                  scale,
                  local
               );
            }
         } else {
            return null;
         }
      }
   }

   private static void searchCard(
      SkillTreeLayout.Rect V,
      SkillTreeLayout.NodeLayout N,
      int up,
      int[] anchor,
      SkillTreeLayout.TreeLayout L,
      SkillTreeLayout.CardDetail d,
      SkillTreeText text,
      int scale,
      List<SkillTreeLayout.Obstacle> obstacles,
      int maxGap,
      boolean fitColumns,
      SkillTreeLayout.CardShape[] chosenBox,
      SkillTreeLayout.CardPlace[] bestBox
   ) {
      for (int width : candidateWidths(V, L, scale, fitColumns)) {
         SkillTreeLayout.CardShape v = makeCardShape(V, L, d, text, scale, width);
         SkillTreeLayout.CardPlace position = placeCard(V, N, up, anchor, obstacles, v, maxGap);
         if (position != null) {
            if (position.box()[3] >= v.explanationH() * scale) {
               chosenBox[0] = v;
               bestBox[0] = position;
               return;
            }

            if (bestBox[0] == null) {
               chosenBox[0] = v;
               bestBox[0] = position;
            }

            if (Math.abs(chosenBox[0].logicalW() - width) >= 24) {
               return;
            }
         }
      }
   }

   private static SkillTreeLayout.CardShape makeCardShape(
      SkillTreeLayout.Rect V, SkillTreeLayout.TreeLayout L, SkillTreeLayout.CardDetail d, SkillTreeText text, int scale, int logicalW
   ) {
      int width = logicalW * scale;
      int inner = logicalW - 22;
      List<String> title = StatSheetPaint.wrapWords(d.node().name(), "text", logicalW - 47, null);
      String headingSrc = (d.heading() != null && !d.heading().isEmpty() ? d.heading() : text.type(d.node().type())).toUpperCase(Locale.ROOT);
      List<String> heading = StatSheetPaint.wrapWords(headingSrc, "micro", logicalW - 31, 1);
      int logicalHeader = 24 + heading.size() * 7 + Math.max(19, title.size() * 10);
      List<SkillTreeLayout.CardRow> rows = cardRows(d, text, inner);
      SkillTreeLayout.Conditions conditions = cardConditions(d, L, inner, text);
      int fixedH = !conditions.fixedRows().isEmpty() ? conditions.fixedRows().size() * 10 + 5 : 0;
      int baseH = logicalHeader + 24 + fixedH;
      int content = 0;
      int lastFact = -1;
      int lastLine = -1;

      for (int i = 0; i < rows.size(); i++) {
         content += rows.get(i).h();
         if ("fact".equals(rows.get(i).kind())) {
            lastFact = i;
         }

         if ("line".equals(rows.get(i).kind())) {
            lastLine = i;
         }
      }

      int facts = 0;

      for (int i = 0; i <= lastFact; i++) {
         facts += rows.get(i).h();
      }

      int explanation = 0;

      for (int i = 0; i <= lastLine; i++) {
         explanation += rows.get(i).h();
      }

      int minH = baseH + Math.max(38, explanation);
      int maxH = Math.max(minH, Math.min(baseH + content + 9, Math.min(239, (int)Math.floor(V.h() * 0.67 / scale))));
      return new SkillTreeLayout.CardShape(
         scale, logicalW, width, title, heading, logicalHeader, rows, conditions, fixedH, minH, maxH, baseH + Math.max(explanation, facts)
      );
   }

   private static List<Integer> candidateWidths(SkillTreeLayout.Rect V, SkillTreeLayout.TreeLayout L, int scale, boolean fitColumns) {
      LinkedHashSet<Integer> sizes = new LinkedHashSet<>();
      int preferred = clamp((int)Math.round((double)V.w() / scale * 0.265), 202, 246);
      int minimum = 122;
      int widest = Math.min(410, (int)Math.floor(V.w() * 0.62 / scale));

      for (int offset = 0; preferred - offset >= minimum || preferred + offset <= widest; offset += 12) {
         if (preferred - offset >= minimum) {
            sizes.add(preferred - offset);
         }

         if (offset > 0 && preferred + offset <= widest) {
            sizes.add(preferred + offset);
         }
      }

      if (fitColumns) {
         int cut = 3 * scale;
         LinkedHashSet<Integer> left = new LinkedHashSet<>();
         LinkedHashSet<Integer> right = new LinkedHashSet<>();
         left.add(V.x() + 2);
         right.add(V.x() + V.w() - 3);

         for (SkillTreeLayout.NodeLayout n : L.nodes().values()) {
            int x = n.lx();
            int end = Integer.MIN_VALUE;

            for (SkillTreeLayout.TextLine tl : n.textLines()) {
               end = Math.max(end, tl.box()[0] + tl.box()[2]);
            }

            left.add(end);
            left.add(x - cut);
            right.add(x - 3);
            right.add(end + cut);
            right.add(n.cx() - n.left() - 4);
            left.add(n.cx() + n.r() + 3);
         }

         LinkedHashSet<Integer> fitted = new LinkedHashSet<>();

         for (int a : left) {
            for (int b : right) {
               double w = (double)(b - a) / scale;
               if (w >= minimum && w <= widest) {
                  fitted.add((int)Math.floor(w));
                  fitted.add((int)Math.ceil(w));
               }
            }
         }

         List<Integer> sortedFitted = new ArrayList<>(fitted);
         sortedFitted.sort(Comparator.comparingInt(ax -> Math.abs(ax - preferred)));
         sizes.addAll(sortedFitted);
      }

      sizes.add(minimum);
      return new ArrayList<>(sizes);
   }

   private static int[] onSheet(int x, int y, int scale, int[] r) {
      return new int[]{x + r[0] * scale, y + r[1] * scale, r[2] * scale, r[3] * scale};
   }

   public static SkillTreeLayout.AskLayout askLayout(int[] room, int[] anchor, String name, int lines) {
      int w = 168;
      List<String> wrapped = StatSheetPaint.wrapWords(name, "text", w - 16, null);
      int h = 20 + wrapped.size() * 10 + lines * 7 + 24;
      int x = clamp(anchor[0] - 14, room[0] + 2, room[0] + room[2] - w - 5);
      int y = anchor[2] + 4 + h <= room[1] + room[3] - 5 ? anchor[2] + 4 : Math.max(room[1] + 2, anchor[1] - 4 - h);
      int bw = w - 20 >> 1;
      return new SkillTreeLayout.AskLayout(new int[]{x, y, w, h}, wrapped, new int[]{x + 8, y + h - 20, bw, 15}, new int[]{x + 12 + bw, y + h - 20, bw, 15});
   }

   public static int[] askAnchor(SkillTreeLayout.NodeLayout N, int up) {
      int top = N.cy() - N.up();
      int bottom = N.cy() + N.down();

      for (SkillTreeLayout.TextLine tl : N.textLines()) {
         top = Math.min(top, tl.box()[1]);
         bottom = Math.max(bottom, tl.box()[1] + tl.box()[3] - 1);
      }

      return new int[]{N.cx(), top - up - 2, bottom - up + 2};
   }

   public static SkillTreeLayout.AskLayout resetAskLayout(SkillTreeLayout.Frame F, String name, int lines) {
      int[] e = F.eraseAll();
      return askLayout(new int[]{F.tree().x(), 0, F.tree().w(), F.h()}, new int[]{e[0] + 14, e[1] - 10, F.h()}, name, lines);
   }

   public static List<SkillTreeLayout.NoteLine> noteLines(SkillTreeLayout.Frame F, String line) {
      List<String> lines = StatSheetPaint.wrapWords(line, "text", F.eraseAll()[0] - 10 - 31, null);
      int top = F.h() - 20 - Math.max(0, lines.size() - 1) * 8;
      List<SkillTreeLayout.NoteLine> out = new ArrayList<>(lines.size());

      for (int i = 0; i < lines.size(); i++) {
         out.add(new SkillTreeLayout.NoteLine(lines.get(i), top + i * 9));
      }

      return out;
   }

   private static List<String> wrapBranch(String str, CloverTexelSurface.Text font, int branchW) {
      return StatSheetPaint.wrapWords(str.toUpperCase(Locale.ROOT), font.face(), branchW / font.scale(), font.tracking());
   }

   @Nullable
   private static String groupKey(SkillTreeData.Node n, SkillTreeData.Branch branch) {
      return n.improves() == null || branch.origin() != null && branch.origin().pages().contains(n.improves()) ? null : n.improves();
   }

   private static boolean homogeneous(
      SkillTreeData.Node n, String id, SkillTreeData.Branch branch, int b, BiFunction<Integer, String, List<SkillTreeData.Node>> kids
   ) {
      if (!id.equals(groupKey(n, branch))) {
         return false;
      } else {
         for (SkillTreeData.Node c : kids.apply(b, n.id())) {
            if (!homogeneous(c, id, branch, b, kids)) {
               return false;
            }
         }

         return true;
      }
   }

   private static void assignContext(
      SkillTreeData.Node n,
      @Nullable String inherited,
      SkillTreeData.Branch branch,
      int b,
      BiFunction<Integer, String, List<SkillTreeData.Node>> kids,
      Map<String, String> contexts
   ) {
      String key = groupKey(n, branch);
      List<SkillTreeData.Node> ch = kids.apply(b, n.id());
      String ctx = key != null && !ch.isEmpty() && homogeneous(n, key, branch, b, kids) ? key : inherited;
      contexts.put(n.id(), ctx);

      for (SkillTreeData.Node c : ch) {
         assignContext(c, ctx, branch, b, kids, contexts);
      }
   }

   private static void walkDepth(SkillTreeData.Node n, int d, int b, BiFunction<Integer, String, List<SkillTreeData.Node>> kids, Map<String, Integer> depth) {
      depth.put(n.id(), d);

      for (SkillTreeData.Node k : kids.apply(b, n.id())) {
         walkDepth(k, d + 1, b, kids, depth);
      }
   }

   private static int computeTall(
      SkillTreeData.Node n,
      boolean inGroup,
      int b,
      SkillTreeData.Branch branch,
      Map<String, Integer> depth,
      Map<String, SkillTreeLayout.Cell> cells,
      int[] cw,
      BiFunction<Integer, String, List<SkillTreeData.Node>> kids,
      SkillTreeText text,
      CloverTexelSurface.Text groupFont,
      int groupH,
      int pad,
      Map<String, int[]> sizeMap,
      Map<String, String> tagMap
   ) {
      SkillTreeLayout.Cell c = cells.get(n.id());
      List<SkillTreeData.Node> ks = kids.apply(b, n.id());
      String k = groupKey(n, branch);
      boolean g = !inGroup && k != null && !ks.isEmpty() && homogeneous(n, k, branch, b, kids);
      int kidsSum = 0;

      for (SkillTreeData.Node q : ks) {
         kidsSum += computeTall(q, inGroup || g, b, branch, depth, cells, cw, kids, text, groupFont, groupH, pad, sizeMap, tagMap);
      }

      int inner = Math.max(c.h() + (ks.isEmpty() ? pad : 0), kidsSum);
      String tag = g ? text.group(n.improvesName()) : null;
      int strip = tag == null || inner >= c.h() + 2 * groupH && CloverTexelSurface.measure(tag, groupFont) <= cw[depth.get(n.id())] - 8 ? 0 : groupH;
      int all = inner + strip + (g ? 2 : 0);
      sizeMap.put(n.id(), new int[]{inner, strip, all});
      tagMap.put(n.id(), tag);
      return all;
   }

   private static SkillTreeLayout.NodeDraft placeNode(
      SkillTreeData.Node n,
      int y0,
      int b,
      Map<String, Integer> depth,
      Map<String, SkillTreeLayout.Cell> cells,
      BiFunction<Integer, String, List<SkillTreeData.Node>> kids,
      Map<String, int[]> sizeMap,
      Map<String, String> tagMap,
      int pad,
      Map<String, SkillTreeLayout.NodeDraft> nodes
   ) {
      SkillTreeLayout.Cell c = cells.get(n.id());
      int[] z = sizeMap.get(n.id());
      List<SkillTreeData.Node> ks = kids.apply(b, n.id());
      int top = y0 + z[1];
      int h = c.h() + (ks.isEmpty() ? pad : 0);
      int kidsAll = 0;

      for (SkillTreeData.Node q : ks) {
         kidsAll += ((int[])sizeMap.get(q.id()))[2];
      }

      int yy = top + (z[0] - kidsAll >> 1);
      List<SkillTreeLayout.NodeDraft> placed = new ArrayList<>(ks.size());

      for (SkillTreeData.Node q : ks) {
         placed.add(placeNode(q, yy, b, depth, cells, kids, sizeMap, tagMap, pad, nodes));
         yy += ((int[])sizeMap.get(q.id()))[2];
      }

      int mid = !placed.isEmpty() ? placed.getFirst().cy() + placed.getLast().cy() >> 1 : top + (h - (c.up() + c.down()) >> 1) + c.up();
      int cy = Math.max(top + c.up() + 1, Math.min(top + z[0] - c.down() - 1, mid));
      int left = "active".equals(n.type()) ? 10 : c.r() + 1;
      int nodeTop = Math.max(top, Math.min(top + z[0] - h, cy - c.up() - (h - (c.up() + c.down() + 1) >> 1)));
      SkillTreeLayout.NodeDraft nd = new SkillTreeLayout.NodeDraft(
         n,
         b,
         depth.get(n.id()),
         cy,
         c.r(),
         c.up(),
         c.down(),
         left,
         nodeTop,
         h,
         cy - (c.th() - 2 >> 1),
         c.lw(),
         c.slw(),
         c.lines(),
         c.scan(),
         c.scanLines(),
         c.label(),
         c.labelLines(),
         c.stacked(),
         c.tagH(),
         c.context(),
         c.nameInkW(),
         c.roleW(),
         c.sl(),
         new int[]{y0, z[2]},
         tagMap.get(n.id())
      );
      nodes.put(n.id(), nd);
      return nd;
   }

   private static List<SkillTreeLayout.TextLine> buildNodeTextLines(
      int lx,
      int ty,
      List<String> lines,
      String label,
      List<String> labelLines,
      boolean stacked,
      int tagH,
      List<String> scanLines,
      CloverTexelSurface.Text nameFont,
      CloverTexelSurface.Text roleFont,
      CloverTexelSurface.Text scanFont,
      int lineH,
      int scanH
   ) {
      List<SkillTreeLayout.TextLine> out = new ArrayList<>();

      for (int i = 0; i < lines.size(); i++) {
         String t = lines.get(i);
         int[] box = new int[]{lx, ty + i * lineH, CloverTexelSurface.measure(t, nameFont) + nameFont.scale(), CloverTexelSurface.inkHeight(t, nameFont, true)};
         out.add(new SkillTreeLayout.TextLine("name", t, nameFont, box));
      }

      if (!label.isEmpty()) {
         int last = lines.size() - 1;
         int x = stacked ? lx : lx + CloverTexelSurface.measure(lines.get(last), nameFont) + 7;
         int y = ty + (stacked ? lines.size() * lineH : last * lineH + 1);
         int spacing = roleFont.scale() == 2 ? 12 : 7;

         for (int i = 0; i < labelLines.size(); i++) {
            String t = labelLines.get(i);
            int[] box = new int[]{
               x, y + i * spacing, CloverTexelSurface.measure(t, roleFont) + roleFont.scale(), CloverTexelSurface.inkHeight(t, roleFont, true)
            };
            out.add(new SkillTreeLayout.TextLine("role", t, roleFont, box));
         }
      }

      int scanTop = ty + lines.size() * lineH + tagH;

      for (int i = 0; i < scanLines.size(); i++) {
         String t = scanLines.get(i);
         int[] box = new int[]{
            lx, scanTop + i * scanH, CloverTexelSurface.measure(t, scanFont) + scanFont.scale(), CloverTexelSurface.inkHeight(t, scanFont, true)
         };
         out.add(new SkillTreeLayout.TextLine("effect", t, scanFont, box));
      }

      return out;
   }

   private static void collectSubtree(String id, List<SkillTreeData.Node> allNodes, List<String> out) {
      out.add(id);

      for (SkillTreeData.Node x : allNodes) {
         if (id.equals(x.parent())) {
            collectSubtree(x.id(), allNodes, out);
         }
      }
   }

   private static int sum(int[] xs) {
      int s = 0;

      for (int x : xs) {
         s += x;
      }

      return s;
   }

   private static int clamp(int v, int lo, int hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   public record AskLayout(int[] box, List<String> name, int[] yes, int[] no) {
   }

   private record BandDraft(int branch, int x, int y, int w, int h, int startW, int[] origin, int tx, int ty, SkillTreeLayout.HeadMetrics head) {
   }

   public record BandLayout(
      int branch,
      int x,
      int y,
      int w,
      int h,
      int startW,
      int[] origin,
      int tx,
      int ty,
      List<String> title,
      List<String> purpose,
      int gateRows,
      int tw,
      int sw,
      CloverTexelSurface.Text branchTitleFont,
      CloverTexelSurface.Text branchFont,
      int branchW,
      int branchTitleH,
      int branchLineH,
      int th,
      List<int[]> labels
   ) {
   }

   private record BranchPlan(int b, Map<String, Integer> depth, Map<String, SkillTreeLayout.Cell> cells, int[] cw, SkillTreeData.Branch branch) {
   }

   private record BuildPass(Map<String, SkillTreeLayout.NodeDraft> nodes, List<SkillTreeLayout.BandDraft> bands, int contentH) {
   }

   public record CardAction(String label, boolean enabled, boolean hover) {
   }

   public record CardDetail(
      SkillTreeData.Node node,
      String state,
      String heading,
      @Nullable List<int[]> headingBoxes,
      List<SkillTreeRules.NeedRow> needs,
      @Nullable String barLine,
      @Nullable String replacement,
      SkillTreePaint.SealView seal,
      SkillTreeLayout.CardAction action,
      boolean closeHover,
      boolean preview
   ) {
   }

   public record CardLayout(
      int[] box,
      int[] anchor,
      int[] body,
      int[] close,
      int[] action,
      int[][] connector,
      List<String> title,
      List<String> heading,
      List<SkillTreeLayout.CardRow> rows,
      List<SkillTreeLayout.FixedRow> fixedRows,
      List<String> gates,
      List<String> alternatives,
      ScrollRail rail,
      int scale,
      SkillTreeLayout.CardLocal local
   ) {
   }

   public record CardLocal(
      int[] box,
      int[] body,
      List<String> title,
      List<String> heading,
      List<SkillTreeLayout.CardRow> rows,
      List<SkillTreeLayout.FixedRow> fixedRows,
      ScrollRail rail,
      int[] close,
      int[] action
   ) {
   }

   private record CardPlace(double score, int[] box, int[][] connector) {
   }

   public record CardRow(String kind, @Nullable String label, String text, @Nullable Integer colour, boolean compare, @Nullable Boolean gain, int h, int top) {
      SkillTreeLayout.CardRow withTop(int t) {
         return new SkillTreeLayout.CardRow(this.kind, this.label, this.text, this.colour, this.compare, this.gain, this.h, t);
      }
   }

   private record CardShape(
      int scale,
      int logicalW,
      int width,
      List<String> title,
      List<String> heading,
      int logicalHeader,
      List<SkillTreeLayout.CardRow> rows,
      SkillTreeLayout.Conditions conditions,
      int fixedH,
      int minH,
      int maxH,
      int explanationH
   ) {
   }

   private record Cell(
      SkillTreeData.Node n,
      int r,
      int up,
      int down,
      List<String> lines,
      int sl,
      int slw,
      int lw,
      int th,
      String scan,
      List<String> scanLines,
      String label,
      @Nullable String context,
      int nameInkW,
      int roleW,
      boolean stacked,
      List<String> labelLines,
      int tagH,
      int h
   ) {
   }

   private record Conditions(List<String> gates, List<String> alternatives, List<SkillTreeLayout.FixedRow> fixedRows) {
   }

   public record FixedRow(String kind, String text, int h, int top) {
      SkillTreeLayout.FixedRow withTop(int t) {
         return new SkillTreeLayout.FixedRow(this.kind, this.text, this.h, t);
      }
   }

   public record Frame(
      int w, int h, SkillTreeLayout.Rect tree, SkillTreeLayout.Rect view, int[] back, int[] books, int foot, int[] zoom, int[] eraseAll, int note
   ) {
      SkillTreeLayout.Frame withView(SkillTreeLayout.Rect v) {
         return new SkillTreeLayout.Frame(this.w, this.h, this.tree, v, this.back, this.books, this.foot, this.zoom, this.eraseAll, this.note);
      }
   }

   public record GroupLayout(int branch, @Nullable String move, int x, int y, int w, int h, String label, CloverTexelSurface.Text font, int[] tag) {
   }

   private record HeadMetrics(List<String> title, List<String> purpose, int gateRows, int tw, int sw, int th) {
   }

   public record LinkLayout(@Nullable String from, String to, int branch, List<int[]> pts, int lead, int fan) {
   }

   private record NodeDraft(
      SkillTreeData.Node n,
      int branch,
      int depth,
      int cy,
      int r,
      int up,
      int down,
      int left,
      int top,
      int h,
      int ty,
      int lw,
      int slw,
      List<String> lines,
      String scan,
      List<String> scanLines,
      String label,
      List<String> labelLines,
      boolean stacked,
      int tagH,
      @Nullable String context,
      int nameInkW,
      int roleW,
      int sl,
      int[] span,
      @Nullable String tag
   ) {
   }

   public record NodeLayout(
      SkillTreeData.Node n,
      int branch,
      int depth,
      int cx,
      int cy,
      int r,
      int up,
      int down,
      int left,
      int top,
      int h,
      int ty,
      int lx,
      int lw,
      int slw,
      int[] box,
      int glow,
      List<String> lines,
      String scan,
      List<String> scanLines,
      String label,
      List<String> labelLines,
      boolean stacked,
      int tagH,
      @Nullable String context,
      CloverTexelSurface.Text nameFont,
      CloverTexelSurface.Text roleFont,
      CloverTexelSurface.Text scanFont,
      int lineH,
      int scanH,
      int nameInkW,
      int roleW,
      int sl,
      int[] span,
      @Nullable String tag,
      List<int[]> boxes,
      List<SkillTreeLayout.TextLine> textLines
   ) {
   }

   public record NoteLine(String text, int y) {
   }

   private record Obstacle(int x, int y, int right, int bottom, boolean fixed) {
   }

   public record Overview(String title, @Nullable String move, @Nullable String inheritedTarget, @Nullable String icon, String line) {
   }

   public record Rect(int x, int y, int w, int h) {
      public int[] asArray() {
         return new int[]{this.x, this.y, this.w, this.h};
      }
   }

   public record TextLine(String kind, String text, CloverTexelSurface.Text font, int[] box) {
   }

   public record TreeLayout(
      int top,
      int rowsH,
      int contentH,
      boolean fits,
      List<SkillTreeLayout.BandLayout> bands,
      Map<String, SkillTreeLayout.NodeLayout> nodes,
      List<SkillTreeLayout.GroupLayout> groups,
      List<SkillTreeLayout.LinkLayout> links
   ) {
   }

   public record TreeWindow(int zoom, int maxPan, int[] box, SkillTreeLayout.Frame F) {
   }
}
