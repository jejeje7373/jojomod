package com.blockclover.skill;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;

public final class SkillEngine {
   public static final long COMBAT_QUIET_TICKS = 200L;
   static final int CONFIRM_INTERVAL_TICKS = 5;
   public static final int MAX_CAST_SNAPSHOTS = 16;
   public static final int MAX_CUES_PER_CASTER = 32;
   public static final String REFUSE_DISABLED = "blockclover.command.skill.refuse.disabled";
   public static final String REFUSE_STALE = "blockclover.command.skill.refuse.stale";
   public static final String REFUSE_EQUIP = "blockclover.command.skill.refuse.equip";
   public static final String REFUSE_COMBAT = "blockclover.command.skill.refuse.combat";
   public static final String REFUSE_ILLEGAL = "blockclover.command.skill.refuse.illegal";
   private final Map<UUID, SkillEngine.LastConfirm> lastConfirms = new HashMap<>();
   private final Map<UUID, LinkedHashMap<Integer, SkillBuild>> castSnapshots = new HashMap<>();
   private final Map<UUID, List<SkillCueState>> activeCues = new HashMap<>();
   private final Map<UUID, Long> lastCombatTick = new HashMap<>();
   private final Map<UUID, Long> lastConfirmRequest = new HashMap<>();
   private final Map<UUID, Long> lastMoveRequest = new HashMap<>();

   boolean admitConfirm(UUID id, long now) {
      return admit(this.lastConfirmRequest, id, now, 5);
   }

   boolean admitMove(UUID id, long now) {
      return admit(this.lastMoveRequest, id, now, 2);
   }

   private static boolean admit(Map<UUID, Long> previous, UUID id, long now, int interval) {
      Long last = previous.get(id);
      if (last != null && now >= last && now - last < interval) {
         return false;
      } else {
         previous.put(id, now);
         return true;
      }
   }

   public SkillBuild resolveActive(SkillSave save, @Nullable String equippedBook, SkillTreeRules.BuildContext ctx, boolean enabled) {
      if (enabled && equippedBook != null && !equippedBook.isEmpty()) {
         SkillTreeDef.Tree tree = SkillTrees.get(equippedBook);
         if (tree == null) {
            return SkillBuild.EMPTY;
         } else {
            List<String> raw = save.nodesOf(equippedBook);
            if (raw.isEmpty()) {
               return SkillBuild.EMPTY;
            } else {
               SkillTreeRules.BuildState clean = SkillTreeRules.sanitize(tree, raw, ctx);
               return SkillTreeRules.resolve(tree, clean);
            }
         }
      } else {
         return SkillBuild.EMPTY;
      }
   }

   public Map<String, List<String>> legalBooksMap(SkillSave save, Map<String, SkillTreeRules.BuildContext> contexts) {
      Map<String, List<String>> out = new LinkedHashMap<>();

      for (Entry<String, List<String>> e : save.books().entrySet()) {
         SkillTreeDef.Tree tree = SkillTrees.get(e.getKey());
         if (tree != null) {
            SkillTreeRules.BuildContext ctx = contexts.get(e.getKey());
            if (ctx != null) {
               List<String> clean = SkillTreeRules.sanitize(tree, e.getValue(), ctx).selected();
               if (!clean.isEmpty()) {
                  out.put(e.getKey(), clean);
               }
            }
         }
      }

      return Collections.unmodifiableMap(out);
   }

   public SkillEngine.ConfirmOutcome confirm(
      UUID playerId,
      SkillSave save,
      @Nullable String equippedBook,
      SkillTreeRules.BuildContext ctx,
      boolean enabled,
      boolean inCombat,
      boolean castInProgress,
      String requestedBook,
      List<String> requestedNodes,
      int clientRevision,
      long worldTick
   ) {
      if (!enabled) {
         return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.disabled");
      } else {
         String book = requestedBook == null ? "" : requestedBook;
         SkillTreeDef.Tree tree = SkillTrees.get(book);
         List<String> candidate = requestedNodes == null ? List.of() : requestedNodes;
         SkillEngine.LastConfirm prev = this.lastConfirms.get(playerId);
         if (prev != null && tree != null && prev.clientRevision() == clientRevision && prev.resultRevision() == save.revision() && prev.book().equals(book)) {
            List<String> normalized = canonicalIfKnown(tree, candidate);
            if (normalized != null && normalized.equals(prev.nodes())) {
               return new SkillEngine.ConfirmOutcome(SkillEngine.Status.IDEMPOTENT, save, List.of(), "");
            }
         }

         if (clientRevision != save.revision()) {
            return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.stale");
         } else if (equippedBook == null || equippedBook.isEmpty() || !equippedBook.equals(book)) {
            return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.equip");
         } else if (tree != null && SkillTreeRules.isValidSet(tree, candidate, ctx)) {
            List<String> currentLegal = SkillTreeRules.sanitize(tree, save.nodesOf(book), ctx).selected();
            List<String> nextNodes = SkillTreeRules.sanitize(tree, candidate, ctx).selected();
            boolean removesAny = false;

            for (String existing : currentLegal) {
               if (!nextNodes.contains(existing)) {
                  removesAny = true;
                  break;
               }
            }

            if (!removesAny || !inCombat && !castInProgress) {
               if (nextNodes.equals(currentLegal)) {
                  SkillSave pruned = save.pruneCooldowns(worldTick);
                  this.lastConfirms.put(playerId, new SkillEngine.LastConfirm(clientRevision, pruned.revision(), book, nextNodes));
                  return new SkillEngine.ConfirmOutcome(SkillEngine.Status.IDEMPOTENT, pruned, List.of(), "");
               } else {
                  List<String> newlyAdded = new ArrayList<>();

                  for (String id : nextNodes) {
                     if (!currentLegal.contains(id)) {
                        newlyAdded.add(id);
                     }
                  }

                  if (save.nodesOf(book).stream().anyMatch(idx -> tree.node(idx) != null && !currentLegal.contains(idx))) {
                     return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.illegal");
                  } else {
                     SkillSave updated = save.withBook(book, nextNodes).pruneCooldowns(worldTick);
                     this.lastConfirms.put(playerId, new SkillEngine.LastConfirm(clientRevision, updated.revision(), book, nextNodes));
                     return new SkillEngine.ConfirmOutcome(SkillEngine.Status.ACCEPTED, updated, newlyAdded, "");
                  }
               }
            } else {
               return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.combat");
            }
         } else {
            return new SkillEngine.ConfirmOutcome(SkillEngine.Status.REJECTED, save, List.of(), "blockclover.command.skill.refuse.illegal");
         }
      }
   }

   @Nullable
   private static List<String> canonicalIfKnown(SkillTreeDef.Tree tree, List<String> nodes) {
      Set<String> set = new HashSet<>();

      for (String id : nodes) {
         if (id == null || tree.node(id) == null || !set.add(id)) {
            return null;
         }
      }

      List<String> out = new ArrayList<>(set.size());

      for (SkillTreeDef.Node n : tree.nodes()) {
         if (set.contains(n.id())) {
            out.add(n.id());
         }
      }

      return List.copyOf(out);
   }

   public void snapshotCast(UUID playerId, int castId, SkillBuild build) {
      LinkedHashMap<Integer, SkillBuild> map = this.castSnapshots.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>());
      map.remove(castId);
      map.put(castId, build == null ? SkillBuild.EMPTY : build);

      while (map.size() > 16) {
         Iterator<Integer> it = map.keySet().iterator();
         if (!it.hasNext()) {
            break;
         }

         it.next();
         it.remove();
      }
   }

   public SkillBuild ofCast(UUID playerId, int castId, boolean enabled) {
      if (!enabled) {
         return SkillBuild.EMPTY;
      } else {
         Map<Integer, SkillBuild> map = this.castSnapshots.get(playerId);
         return map == null ? SkillBuild.EMPTY : map.getOrDefault(castId, SkillBuild.EMPTY);
      }
   }

   public void endCast(UUID playerId, int castId) {
      Map<Integer, SkillBuild> map = this.castSnapshots.get(playerId);
      if (map != null) {
         map.remove(castId);
         if (map.isEmpty()) {
            this.castSnapshots.remove(playerId);
         }
      }
   }

   public Map<Integer, SkillBuild> activeCasts(UUID playerId) {
      Map<Integer, SkillBuild> map = this.castSnapshots.get(playerId);
      return map != null && !map.isEmpty() ? Collections.unmodifiableMap(new LinkedHashMap<>(map)) : Map.of();
   }

   @Nullable
   public SkillCueState addCue(UUID casterId, int subjectId, String kind, long from, SkillCue cue) {
      return this.addCue(casterId, subjectId, kind, from, cue, ignored -> {});
   }

   @Nullable
   SkillCueState addCue(UUID casterId, int subjectId, String kind, long from, SkillCue cue, Consumer<SkillCueState> evicted) {
      if (kind != null && !kind.isEmpty() && cue != null && cue.ticks() > 0) {
         SkillCueState state = new SkillCueState(subjectId, kind, from, cue.ticks(), cue.pos(), cue.yaw(), cue.own(), cue.data());
         List<SkillCueState> list = this.activeCues.computeIfAbsent(casterId, ignored -> new ArrayList<>());
         list.removeIf(c -> !c.activeAt(from));

         while (list.size() >= 32) {
            evicted.accept(list.removeFirst());
         }

         list.add(state);
         return state;
      } else {
         return null;
      }
   }

   public List<SkillCueState> endCue(UUID casterId, String kind, int subjectId) {
      List<SkillCueState> list = this.activeCues.get(casterId);
      if (list != null && !list.isEmpty()) {
         List<SkillCueState> removed = new ArrayList<>();
         Iterator<SkillCueState> it = list.iterator();

         while (it.hasNext()) {
            SkillCueState row = it.next();
            if (row.kind().equals(kind) && row.id() == subjectId) {
               removed.add(row);
               it.remove();
            }
         }

         if (list.isEmpty()) {
            this.activeCues.remove(casterId);
         }

         return List.copyOf(removed);
      } else {
         return List.of();
      }
   }

   public List<SkillCueState> clearCues(UUID casterId) {
      List<SkillCueState> removed = this.activeCues.remove(casterId);
      return removed != null && !removed.isEmpty() ? List.copyOf(removed) : List.of();
   }

   public List<SkillCueState> cuesForViewer(UUID casterId, boolean viewerIsOwner, long now) {
      return this.cuesForViewer(casterId, 0, viewerIsOwner ? 0 : 1, viewerIsOwner, now);
   }

   public List<SkillCueState> cuesForViewer(UUID casterId, int casterEntityId, int viewerEntityId, boolean viewerIsAlly, long now) {
      List<SkillCueState> list = this.activeCues.get(casterId);
      if (list != null && !list.isEmpty()) {
         list.removeIf(c -> !c.activeAt(now));
         if (list.isEmpty()) {
            this.activeCues.remove(casterId);
            return List.of();
         } else {
            List<SkillCueState> out = new ArrayList<>(list.size());

            for (SkillCueState row : list) {
               if (cueVisibleTo(row, casterEntityId, viewerEntityId, viewerIsAlly)) {
                  out.add(row);
               }
            }

            return List.copyOf(out);
         }
      } else {
         return List.of();
      }
   }

   public static boolean cueVisibleTo(SkillCueState row, int casterEntityId, int viewerEntityId, boolean viewerIsAlly) {
      boolean viewerIsOwner = viewerEntityId == casterEntityId;
      String recipient = row.text("recipient", "");
      if (!recipient.isEmpty()) {
         return recipient.equals(String.valueOf(viewerEntityId));
      } else {
         String visibleTo = row.text("visibleTo", "");
         if ("wearer".equals(visibleTo)) {
            return viewerEntityId == row.id();
         } else if ("observers".equals(visibleTo)) {
            return !viewerIsOwner;
         } else if (row.own()) {
            return viewerIsOwner;
         } else {
            String visibility = row.text("visibility", "");
            if (!"true".equals(row.text("friendly", "")) && !"party".equals(visibility)) {
               return "others".equals(visibility) ? !viewerIsOwner : true;
            } else {
               return viewerIsOwner || viewerIsAlly;
            }
         }
      }
   }

   public void pruneCues(long now) {
      this.pruneCues(id -> now);
   }

   void pruneCues(ToLongFunction<UUID> casterClock) {
      Iterator<Entry<UUID, List<SkillCueState>>> it = this.activeCues.entrySet().iterator();

      while (it.hasNext()) {
         Entry<UUID, List<SkillCueState>> entry = it.next();
         long now = casterClock.applyAsLong(entry.getKey());
         List<SkillCueState> list = entry.getValue();
         list.removeIf(c -> !c.activeAt(now));
         if (list.isEmpty()) {
            it.remove();
         }
      }
   }

   public void markCombat(UUID playerId, long now) {
      this.lastCombatTick.put(playerId, now);
   }

   public boolean inCombat(UUID playerId, long now) {
      Long last = this.lastCombatTick.get(playerId);
      return last != null && now >= last && now - last < 200L;
   }

   public void clearCombat(UUID playerId) {
      this.lastCombatTick.remove(playerId);
   }

   void pruneCombat(long now) {
      this.lastCombatTick.values().removeIf(last -> now < last || now - last >= 200L);
   }

   public void onBookSwap(UUID playerId) {
      this.activeCues.remove(playerId);
      this.lastConfirms.remove(playerId);
   }

   public void onDeath(UUID playerId) {
      this.castSnapshots.remove(playerId);
      this.activeCues.remove(playerId);
   }

   public void onLogout(UUID playerId) {
      this.lastConfirms.remove(playerId);
      this.castSnapshots.remove(playerId);
      this.activeCues.remove(playerId);
      this.lastConfirmRequest.remove(playerId);
      this.lastMoveRequest.remove(playerId);
   }

   public void clearAll() {
      this.lastConfirms.clear();
      this.castSnapshots.clear();
      this.activeCues.clear();
      this.lastCombatTick.clear();
      this.lastConfirmRequest.clear();
      this.lastMoveRequest.clear();
   }

   public Map<String, Integer> diagnosticSizes() {
      int snapshotEntries = 0;

      for (Map<Integer, SkillBuild> m : this.castSnapshots.values()) {
         snapshotEntries += m.size();
      }

      int cueEntries = 0;

      for (List<SkillCueState> l : this.activeCues.values()) {
         cueEntries += l.size();
      }

      Map<String, Integer> out = new LinkedHashMap<>();
      out.put("lastConfirms", this.lastConfirms.size());
      out.put("castSnapshotCasters", this.castSnapshots.size());
      out.put("castSnapshotEntries", snapshotEntries);
      out.put("activeCueCasters", this.activeCues.size());
      out.put("activeCueEntries", cueEntries);
      out.put("lastCombatTick", this.lastCombatTick.size());
      return out;
   }

   public record ConfirmOutcome(SkillEngine.Status status, SkillSave save, List<String> newlyAdded, String refusal) {
      public ConfirmOutcome(SkillEngine.Status status, SkillSave save, List<String> newlyAdded, String refusal) {
         newlyAdded = newlyAdded != null && !newlyAdded.isEmpty() ? List.copyOf(newlyAdded) : List.of();
         refusal = refusal == null ? "" : refusal;
         this.status = status;
         this.save = save;
         this.newlyAdded = newlyAdded;
         this.refusal = refusal;
      }

      public boolean ok() {
         return this.status == SkillEngine.Status.ACCEPTED || this.status == SkillEngine.Status.IDEMPOTENT;
      }
   }

   private record LastConfirm(int clientRevision, int resultRevision, String book, List<String> nodes) {
   }

   public static enum Status {
      ACCEPTED,
      IDEMPOTENT,
      REJECTED;
   }
}
