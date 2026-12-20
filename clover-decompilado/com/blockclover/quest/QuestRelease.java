package com.blockclover.quest;

import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

record QuestRelease(Set<String> locked, List<QuestData.Quest> frontier, String message) {
   static final QuestRelease OPEN = new QuestRelease(Set.of(), List.of(), "");

   static QuestRelease at(QuestData data, int stage, ToIntFunction<String> required, String message) {
      Set<String> held = data.quests.stream().map(q -> q.id).filter(id -> required.applyAsInt(id) > stage).collect(Collectors.toUnmodifiableSet());
      if (held.isEmpty()) {
         return OPEN;
      } else {
         List<QuestData.Quest> next = data.quests
            .stream()
            .filter(q -> held.contains(q.id) && "main".equals(q.kind) && !q.prereqs().isEmpty() && q.prereqs().stream().noneMatch(held::contains))
            .toList();
         return new QuestRelease(held, next, message);
      }
   }

   boolean allows(String quest) {
      return quest == null || !this.locked.contains(quest);
   }

   boolean pending(QuestState state) {
      for (QuestData.Quest next : this.frontier) {
         if (next.prereqs().stream().allMatch(id -> QuestRules.isDone(state, id))) {
            return true;
         }
      }

      return false;
   }

   String notice(QuestState state) {
      return state.montage == null && this.pending(state) ? this.message : "";
   }

   void bind(QuestState state) {
      state.release = this;
      if (this.pending(state)) {
         state.roadPersonalTicks = -1L;
      }
   }
}
