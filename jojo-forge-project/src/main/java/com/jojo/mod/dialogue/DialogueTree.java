package com.jojo.mod.dialogue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;

/**
 * Immutable collection of interconnected DialogueNodes forming a character's conversation graph,
 * with optional default speaker profile and conditional entry triggers.
 */
public final class DialogueTree {
   public record EntryTrigger(DialogueCondition condition, String nodeId) {
   }

   public record NarrativeProfile(
      String archetype,
      String motivation,
      String flaw,
      String speechStyle,
      List<String> unlockedLoreFlags
   ) {
      public NarrativeProfile {
         archetype = archetype == null ? "" : archetype;
         motivation = motivation == null ? "" : motivation;
         flaw = flaw == null ? "" : flaw;
         speechStyle = speechStyle == null ? "" : speechStyle;
         unlockedLoreFlags = unlockedLoreFlags == null ? List.of() : List.copyOf(unlockedLoreFlags);
      }
   }

   private final String id;
   private final String rootNodeId;
   private final Map<String, DialogueNode> nodes;
   private final List<EntryTrigger> entryTriggers;
   @Nullable
   private final DialogueSpeaker defaultSpeaker;
   @Nullable
   private final NarrativeProfile narrativeProfile;

   private DialogueTree(
      String id,
      String rootNodeId,
      Map<String, DialogueNode> nodes,
      List<EntryTrigger> entryTriggers,
      @Nullable DialogueSpeaker defaultSpeaker,
      @Nullable NarrativeProfile narrativeProfile
   ) {
      this.id = Objects.requireNonNull(id, "tree id");
      this.rootNodeId = Objects.requireNonNull(rootNodeId, "rootNodeId");
      this.nodes = Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
      this.entryTriggers = List.copyOf(entryTriggers);
      this.defaultSpeaker = defaultSpeaker;
      this.narrativeProfile = narrativeProfile;
   }

   public static Builder builder(String id, String rootNodeId) {
      return new Builder(id, rootNodeId);
   }

   public String id() {
      return this.id;
   }

   public String rootNodeId() {
      return this.rootNodeId;
   }

   @Nullable
   public DialogueSpeaker defaultSpeaker() {
      return this.defaultSpeaker;
   }

   @Nullable
   public NarrativeProfile narrativeProfile() {
      return this.narrativeProfile;
   }

   public List<EntryTrigger> entryTriggers() {
      return this.entryTriggers;
   }

   public String resolveEntryNodeId(DialogueContext ctx) {
      if (ctx != null) {
         for (EntryTrigger trigger : this.entryTriggers) {
            if (trigger != null
               && trigger.condition() != null
               && trigger.nodeId() != null
               && this.nodes.containsKey(trigger.nodeId())
               && trigger.condition().test(ctx)) {
               return trigger.nodeId();
            }
         }
      }
      return this.rootNodeId;
   }

   @Nullable
   public DialogueNode node(@Nullable String nodeId) {
      if (nodeId == null) {
         return this.nodes.get(this.rootNodeId);
      }
      return this.nodes.get(nodeId);
   }

   public static final class Builder {
      private final String id;
      private final String rootNodeId;
      private final Map<String, DialogueNode> nodes = new LinkedHashMap<>();
      private final List<EntryTrigger> entryTriggers = new ArrayList<>();
      @Nullable
      private DialogueSpeaker defaultSpeaker;
      @Nullable
      private NarrativeProfile narrativeProfile;

      private Builder(String id, String rootNodeId) {
         this.id = id;
         this.rootNodeId = rootNodeId;
      }

      public Builder speaker(@Nullable DialogueSpeaker speaker) {
         this.defaultSpeaker = speaker;
         return this;
      }

      public Builder narrativeProfile(@Nullable NarrativeProfile narrativeProfile) {
         this.narrativeProfile = narrativeProfile;
         return this;
      }

      public Builder entryTrigger(DialogueCondition condition, String nodeId) {
         if (condition != null && nodeId != null && !nodeId.isEmpty()) {
            this.entryTriggers.add(new EntryTrigger(condition, nodeId));
         }
         return this;
      }

      public Builder add(DialogueNode node) {
         if (node != null) {
            this.nodes.put(node.id(), node);
         }
         return this;
      }

      public DialogueTree build() {
         return new DialogueTree(this.id, this.rootNodeId, this.nodes, this.entryTriggers, this.defaultSpeaker, this.narrativeProfile);
      }
   }
}
