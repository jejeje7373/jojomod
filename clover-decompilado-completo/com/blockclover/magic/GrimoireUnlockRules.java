package com.blockclover.magic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class GrimoireUnlockRules {
   public static final Set<String> MODE_SLOT = Set.of("asta");

   private GrimoireUnlockRules() {
   }

   public static List<GrimoireUnlockRules.StepState> pathState(List<GrimoirePathRules.Step> path, int level, Predicate<String> done) {
      return pathState(path, level, done, Set.of());
   }

   public static List<GrimoireUnlockRules.StepState> pathState(List<GrimoirePathRules.Step> path, int level, Predicate<String> done, Set<String> written) {
      List<GrimoireUnlockRules.StepState> out = new ArrayList<>(path.size());
      boolean before = true;

      for (int i = 0; i < path.size(); i++) {
         GrimoirePathRules.Step step = path.get(i);
         boolean levelDone = level >= step.level();
         boolean questDone = step.quest() != null && done.test(step.quest());
         boolean open = i == 0 || written.contains(step.move()) || before && levelDone && questDone;
         before = open;
         out.add(new GrimoireUnlockRules.StepState(step, levelDone, questDone, step.quest() == null, open));
      }

      return List.copyOf(out);
   }

   @Nullable
   public static GrimoireUnlockRules.StepState nextStep(List<GrimoireUnlockRules.StepState> steps) {
      return steps.stream().filter(s -> !s.open()).findFirst().orElse(null);
   }

   public static List<String> open(List<GrimoireUnlockRules.StepState> steps) {
      return steps.stream().filter(GrimoireUnlockRules.StepState::open).map(GrimoireUnlockRules.StepState::move).toList();
   }

   @Nullable
   public static GrimoireUnlockRules.StepState of(List<GrimoireUnlockRules.StepState> steps, String move) {
      return steps.stream().filter(s -> s.move().equals(move)).findFirst().orElse(null);
   }

   public static List<String> newlyOpen(List<GrimoireUnlockRules.StepState> now, Set<String> known) {
      return now.stream().filter(s -> s.open() && !known.contains(s.move())).map(GrimoireUnlockRules.StepState::move).toList();
   }

   public static List<String> append(List<String> list, List<String> moves) {
      List<String> out = new ArrayList<>(list);
      moves.stream().filter(m -> !out.contains(m)).forEach(out::add);
      return List.copyOf(out);
   }

   public static List<String> remove(List<String> list, String move) {
      return list.stream().filter(m -> !m.equals(move)).toList();
   }

   public static int slotOfPage(String book, int page) {
      return page + (MODE_SLOT.contains(book) ? 1 : 0);
   }

   public static int pageOfSlot(String book, int slot) {
      return MODE_SLOT.contains(book) ? slot - 1 : slot;
   }

   public record StepState(GrimoirePathRules.Step step, boolean levelDone, boolean questDone, boolean later, boolean open) {
      public String move() {
         return this.step.move();
      }
   }
}
