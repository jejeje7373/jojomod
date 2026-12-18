package com.blockclover.client.ui.skilltree;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class SkillTreeRules {
   private final SkillTreeData.Tree tree;
   private final Map<String, SkillTreeData.Node> byId = new HashMap<>();
   public static final int ASK_NEAR = 3;

   public SkillTreeRules(SkillTreeData.Tree tree) {
      this.tree = tree;

      for (SkillTreeData.Node n : tree.nodes()) {
         this.byId.put(n.id(), n);
      }
   }

   public int total(SkillTreeRules.PlayerView p) {
      return Math.min(p.level(), 10) + Math.max(0, p.bankedPoints());
   }

   public SkillTreeRules.Points points(SkillTreeRules.PlayerView p, List<String> set) {
      int t = this.total(p);
      return new SkillTreeRules.Points(t, set.size(), t - set.size());
   }

   public boolean story(SkillTreeRules.PlayerView p, String milestone) {
      return "grimoire".equals(milestone) || p.milestones().contains(milestone);
   }

   public boolean pageOpen(SkillTreeRules.PlayerView p, String pageId) {
      if (p.openPages() != null) {
         return p.openPages().contains(pageId);
      } else {
         SkillTreeData.Page pg = this.tree.page(pageId);
         return pg != null && p.level() >= pg.level() && this.story(p, pg.milestone());
      }
   }

   public List<String> twins(SkillTreeData.Node n, List<String> set) {
      if (n.exclusive() == null) {
         return List.of();
      } else {
         List<String> out = new ArrayList<>();

         for (String id : set) {
            if (!id.equals(n.id())) {
               SkillTreeData.Node other = this.byId.get(id);
               if (other != null && n.exclusive().equals(other.exclusive())) {
                  out.add(id);
               }
            }
         }

         return out;
      }
   }

   public List<String> settle(List<String> set) {
      List<String> cur = new ArrayList<>(set);

      while (true) {
         Set<String> present = new HashSet<>(cur);
         List<String> keep = new ArrayList<>();

         for (String id : cur) {
            SkillTreeData.Node n = this.byId.get(id);
            if (n != null && present.containsAll(n.requires())) {
               keep.add(id);
            }
         }

         if (keep.size() == cur.size()) {
            return List.copyOf(keep);
         }

         cur = keep;
      }
   }

   public List<String> missing(SkillTreeData.Node n, List<String> draft) {
      List<String> out = new ArrayList<>();
      if (n.parent() != null && !draft.contains(n.parent())) {
         out.add(n.parent());
      }

      for (String id : n.also()) {
         if (id != null && !draft.contains(id)) {
            out.add(id);
         }
      }

      return out;
   }

   public List<SkillTreeRules.Need> needs(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft) {
      List<String> swap = this.twins(n, draft);
      List<SkillTreeRules.Need> out = new ArrayList<>();
      if (!p.equipped()) {
         out.add(new SkillTreeRules.Need("equip", false, null));
      }

      if (p.combat()) {
         for (String id : swap) {
            if (p.written().contains(id)) {
               out.add(new SkillTreeRules.Need("combat", false, null));
               break;
            }
         }
      }

      out.add(new SkillTreeRules.Need("level", p.level() >= n.level(), null));
      if (!"grimoire".equals(n.milestone())) {
         out.add(new SkillTreeRules.Need("story", this.story(p, n.milestone()), null));
      }

      for (String pg : n.pages()) {
         out.add(new SkillTreeRules.Need("page", this.pageOpen(p, pg), pg));
      }

      for (String req : n.requires()) {
         out.add(new SkillTreeRules.Need("prereq", draft.contains(req), req));
      }

      for (String sw : swap) {
         out.add(new SkillTreeRules.Need("replaces", true, sw));
      }

      out.add(new SkillTreeRules.Need("point", this.points(p, draft).left() > 0 || !swap.isEmpty(), null));
      return out;
   }

   public String stateOf(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft) {
      if (draft.contains(n.id())) {
         return "written";
      } else {
         for (SkillTreeRules.Need r : this.needs(n, p, draft)) {
            if (!r.done()) {
               return "locked";
            }
         }

         return "available";
      }
   }

   public boolean storyGate(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft) {
      return !this.story(p, n.milestone()) && this.missing(n, draft).isEmpty();
   }

   public String line(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft, SkillTreeText T) {
      String st = this.stateOf(n, p, draft);
      if (!"locked".equals(st)) {
         return T.state(st);
      } else {
         List<SkillTreeRules.Need> open = this.needs(n, p, draft).stream().filter(r -> !r.done()).toList();
         List<String> items = new ArrayList<>();
         List<String> miss = this.missing(n, draft);
         if (!miss.isEmpty()) {
            items.add(this.byId.get(miss.getFirst()).name());
         }

         if (hasKind(open, "level")) {
            items.add(T.onLevel(n.level()));
         }

         if (this.storyGate(n, p, draft)) {
            items.add(T.onStory());
         }

         if (!items.isEmpty()) {
            return T.onNeeds(String.join(T.onPlus(), items));
         } else {
            for (String k : List.of("page", "equip", "combat", "point")) {
               if (hasKind(open, k)) {
                  return T.on(k);
               }
            }

            return T.state("locked");
         }
      }
   }

   private String pageName(String id) {
      SkillTreeData.Page pg = this.tree.page(id);
      return pg != null ? pg.name() : id;
   }

   public SkillTreeRules.NeedRow needText(SkillTreeData.Node n, SkillTreeRules.Need r, SkillTreeRules.PlayerView p, SkillTreeText T) {
      String note = r.kind();

      String txt = switch (note) {
         case "level" -> T.needLevel(n.level());
         case "story" -> T.needStory(n.milestoneName());
         case "page" -> T.needPage(this.pageName(r.id()));
         case "prereq" -> T.needPrereq(this.byId.get(r.id()).name());
         case "replaces" -> T.needReplaces(this.byId.get(r.id()).name());
         default -> T.need(r.kind());
      };
      note = "level".equals(r.kind()) && !r.done() ? T.needYouAre(p.level()) : null;
      String name = r.id() == null
         ? null
         : (this.byId.containsKey(r.id()) ? this.byId.get(r.id()).name() : (this.tree.page(r.id()) != null ? this.tree.page(r.id()).name() : null));
      return new SkillTreeRules.NeedRow(r.kind(), r.done(), r.id(), txt, note, name);
   }

   @Nullable
   public String sentence(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft, SkillTreeText T, boolean brief) {
      List<SkillTreeRules.Need> open = this.needs(n, p, draft).stream().filter(r -> !r.done()).toList();
      if (open.isEmpty()) {
         return null;
      } else {
         List<String> chain = new ArrayList<>();

         for (SkillTreeData.Node q = n.parent() != null ? this.byId.get(n.parent()) : null;
            q != null;
            q = q.parent() != null ? this.byId.get(q.parent()) : null
         ) {
            if (!draft.contains(q.id())) {
               chain.addFirst(q.name());
            }
         }

         boolean order = chain.size() > 1;
         if (order && brief) {
            return T.sayFirst(chain.getFirst()) + ".";
         } else {
            List<String> items = new ArrayList<>();

            for (String id : this.missing(n, draft)) {
               if (!order || !id.equals(n.parent())) {
                  items.add(this.byId.get(id).name());
               }
            }

            for (SkillTreeRules.Need r : open) {
               if ("page".equals(r.kind())) {
                  items.add(T.sayPage(this.pageName(r.id())));
               }
            }

            if (hasKind(open, "level")) {
               items.add(T.sayLevel(n.level()));
            }

            List<String> out = new ArrayList<>();
            if (order) {
               StringBuilder sb = new StringBuilder(T.sayFirst(chain.getFirst()));

               for (int i = 1; i < chain.size(); i++) {
                  sb.append(T.sayThen(chain.get(i)));
               }

               sb.append('.');
               out.add(sb.toString());
            }

            if (!items.isEmpty()) {
               String joined = items.size() > 1 ? String.join(", ", items.subList(0, items.size() - 1)) + T.sayAnd() + items.getLast() : items.getFirst();
               out.add(T.sayNeeds(joined));
            }

            if (hasKind(open, "story")) {
               out.add(T.sayStory(n.milestoneName()));
            }

            if (hasKind(open, "equip")) {
               out.add(T.foot("other"));
            } else if (hasKind(open, "combat")) {
               out.add(T.foot("combat"));
            }

            return !out.isEmpty() ? String.join(" ", out) : T.sayPoint();
         }
      }
   }

   public List<SkillTreeRules.SayLine> say(SkillTreeData.Node n, SkillTreeRules.PlayerView p, List<String> draft, SkillTreeText T) {
      String st = this.stateOf(n, p, draft);
      List<String> others = new ArrayList<>();
      if (n.exclusive() != null) {
         for (SkillTreeData.Node x : this.tree.nodes()) {
            if (n.exclusive().equals(x.exclusive()) && !x.id().equals(n.id())) {
               others.add(x.name());
            }
         }
      }

      List<SkillTreeRules.SayLine> out = new ArrayList<>();
      if ("available".equals(st)) {
         out.add(new SkillTreeRules.SayLine(T.sayReady(), "up"));
      } else if ("locked".equals(st)) {
         String s = this.sentence(n, p, draft, T, false);
         if (s != null) {
            out.add(new SkillTreeRules.SayLine(s, "down"));
         }
      }

      if (!others.isEmpty()) {
         out.add(new SkillTreeRules.SayLine(T.sayEither(String.join(", ", others)), !this.twins(n, draft).isEmpty() ? "down" : "head"));
      }

      return out;
   }

   public String startLine(SkillTreeData.Branch b, SkillTreeRules.PlayerView p, SkillTreeText T, @Nullable String key) {
      List<SkillTreeData.Page> shut = new ArrayList<>();
      if (b.origin() != null) {
         for (String id : b.origin().pages()) {
            if (!this.pageOpen(p, id)) {
               SkillTreeData.Page pg = this.tree.page(id);
               if (pg != null) {
                  shut.add(pg);
               }
            }
         }
      }

      String name = b.origin() != null ? b.origin().name() : T.grimoire();
      return shut.isEmpty() ? T.start(name) : SkillTreeData.closedPageText(shut, p.level(), idx -> this.story(p, idx), T, key);
   }

   public SkillTreeRules.ToggleResult toggle(SkillTreeRules.PlayerView p, List<String> draft, String id) {
      SkillTreeData.Node n = this.byId.get(id);
      if (n == null) {
         return new SkillTreeRules.ToggleResult(draft, "locked");
      } else if (!p.equipped()) {
         return new SkillTreeRules.ToggleResult(draft, "equip");
      } else {
         List<String> next;
         if (draft.contains(id)) {
            List<String> without = new ArrayList<>();

            for (String x : draft) {
               if (!x.equals(id)) {
                  without.add(x);
               }
            }

            next = this.settle(without);
         } else {
            List<SkillTreeRules.Need> open = this.needs(n, p, draft).stream().filter(r -> !r.done()).toList();
            if (!open.isEmpty()) {
               boolean onlyCombat = open.stream().allMatch(r -> "combat".equals(r.kind()));
               return new SkillTreeRules.ToggleResult(draft, onlyCombat ? "combat" : "locked");
            }

            List<String> swap = this.twins(n, draft);
            List<String> base = new ArrayList<>();

            for (String xx : draft) {
               if (!swap.contains(xx)) {
                  base.add(xx);
               }
            }

            List<String> settled = new ArrayList<>(this.settle(base));
            settled.add(id);
            next = List.copyOf(settled);
         }

         if (p.combat()) {
            for (String w : p.written()) {
               if (draft.contains(w) && !next.contains(w)) {
                  return new SkillTreeRules.ToggleResult(draft, "combat");
               }
            }
         }

         return new SkillTreeRules.ToggleResult(next, null);
      }
   }

   public SkillTreeRules.ToggleResult eraseAll(SkillTreeRules.PlayerView p, List<String> draft) {
      if (!p.equipped()) {
         return new SkillTreeRules.ToggleResult(draft, "equip");
      } else {
         if (p.combat()) {
            for (String w : p.written()) {
               if (draft.contains(w)) {
                  return new SkillTreeRules.ToggleResult(draft, "combat");
               }
            }
         }

         return new SkillTreeRules.ToggleResult(List.of(), null);
      }
   }

   public SkillTreeRules.Diff diff(SkillTreeRules.PlayerView p, List<String> draft) {
      List<String> add = new ArrayList<>();

      for (String id : draft) {
         if (!p.written().contains(id)) {
            add.add(id);
         }
      }

      List<String> erase = new ArrayList<>();

      for (String idx : p.written()) {
         if (!draft.contains(idx)) {
            erase.add(idx);
         }
      }

      return new SkillTreeRules.Diff(List.copyOf(add), List.copyOf(erase));
   }

   public SkillTreeRules.Ask ask(SkillTreeRules.PlayerView p, @Nullable String id) {
      List<String> own = p.written();
      SkillTreeRules.ToggleResult r = id != null
         ? this.toggle(p, own, id)
         : (!own.isEmpty() ? this.eraseAll(p, own) : new SkillTreeRules.ToggleResult(own, "locked"));
      if (r.refused() != null) {
         return new SkillTreeRules.Ask(null, id, own, 0, List.of(), r.refused());
      } else {
         List<String> gone = new ArrayList<>();

         for (String x : own) {
            if (!x.equals(id) && !r.draft().contains(x)) {
               gone.add(x);
            }
         }

         String kind = id == null ? "reset" : (own.contains(id) ? "refund" : "unlock");
         return new SkillTreeRules.Ask(kind, id, r.draft(), this.total(p) - r.draft().size(), List.copyOf(gone), null);
      }
   }

   public static boolean yesReady(double shown, boolean key) {
      return key || shown >= 0.7;
   }

   public static boolean samePress(@Nullable int[] opened, @Nullable int[] at) {
      return opened != null && at != null && Math.abs(at[0] - opened[0]) <= 3 && Math.abs(at[1] - opened[1]) <= 3;
   }

   public static String askClick(@Nullable String id, double shown, boolean same) {
      if ("ask.yes".equals(id)) {
         return "yes";
      } else if ("ask.no".equals(id)) {
         return "no";
      } else if (!yesReady(shown, false) && same) {
         return "wait";
      } else {
         return "ask".equals(id) ? "" : "no";
      }
   }

   public static boolean emptySpace(@Nullable String target) {
      return target == null || "view".equals(target);
   }

   @Nullable
   public static String preview(@Nullable String selected, boolean asking, @Nullable String over) {
      return selected == null && !asking ? over : null;
   }

   private boolean gates(SkillTreeData.Node n, SkillTreeRules.PlayerView p) {
      if (p.level() >= n.level() && this.story(p, n.milestone())) {
         for (String pg : n.pages()) {
            if (!this.pageOpen(p, pg)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public List<String> legal(SkillTreeRules.PlayerView p, List<String> set) {
      List<String> keep = new ArrayList<>();
      int cap = this.total(p);

      while (keep.size() < cap) {
         SkillTreeData.Node pick = null;

         for (SkillTreeData.Node x : this.tree.nodes()) {
            if (set.contains(x.id()) && !keep.contains(x.id()) && this.gates(x, p) && keep.containsAll(x.requires()) && this.twins(x, keep).isEmpty()) {
               pick = x;
               break;
            }
         }

         if (pick == null) {
            break;
         }

         keep.add(pick.id());
      }

      List<String> out = new ArrayList<>();

      for (String id : set) {
         if (keep.contains(id)) {
            out.add(id);
         }
      }

      return List.copyOf(out);
   }

   public boolean valid(SkillTreeRules.PlayerView p, List<String> set) {
      return new LinkedHashSet<>(set).size() == set.size() && this.legal(p, set).size() == set.size();
   }

   public SkillTreeRules.PlayerView confirm(SkillTreeRules.PlayerView p, List<String> draft) {
      return !p.equipped() || !this.valid(p, draft) || p.combat() && !this.diff(p, draft).erase().isEmpty()
         ? p
         : new SkillTreeRules.PlayerView(p.level(), p.milestones(), List.copyOf(draft), p.combat(), p.equipped(), p.bankedPoints(), p.openPages());
   }

   public List<SkillTreeRules.BarSlot> bar(SkillTreeRules.PlayerView p, List<String> set) {
      List<SkillTreeRules.BarSlot> slots = new ArrayList<>(9);

      for (SkillTreeData.Page pg : this.tree.pages()) {
         if (pg.numbered() && slots.size() < 9) {
            slots.add(new SkillTreeRules.BarSlot("page", pg.id(), pg.id(), this.pageOpen(p, pg.id())));
         }
      }

      for (SkillTreeData.Node n : this.tree.nodes()) {
         if ("active".equals(n.type()) && set.contains(n.id()) && slots.size() < 9) {
            slots.add(new SkillTreeRules.BarSlot("tree", n.id(), n.move(), true));
         }
      }

      while (slots.size() < 9) {
         slots.add(new SkillTreeRules.BarSlot("free", null, null, false));
      }

      return List.copyOf(slots);
   }

   private static boolean hasKind(List<SkillTreeRules.Need> open, String kind) {
      for (SkillTreeRules.Need r : open) {
         if (kind.equals(r.kind())) {
            return true;
         }
      }

      return false;
   }

   public record Ask(@Nullable String kind, @Nullable String id, List<String> set, int left, List<String> gone, @Nullable String refused) {
   }

   public record BarSlot(String kind, @Nullable String id, @Nullable String move, boolean open) {
   }

   public record Diff(List<String> add, List<String> erase) {
   }

   public record Need(String kind, boolean done, @Nullable String id) {
   }

   public record NeedRow(String kind, boolean done, @Nullable String id, String text, @Nullable String note, @Nullable String name) {
   }

   public record PlayerView(
      int level, Set<String> milestones, List<String> written, boolean combat, boolean equipped, int bankedPoints, @Nullable Set<String> openPages
   ) {
      public PlayerView(int level, Set<String> milestones, List<String> written, boolean combat, boolean equipped) {
         this(level, milestones, written, combat, equipped, 0, null);
      }
   }

   public record Points(int total, int spent, int left) {
   }

   public record SayLine(String text, String tone) {
   }

   public record ToggleResult(List<String> draft, @Nullable String refused) {
   }
}
