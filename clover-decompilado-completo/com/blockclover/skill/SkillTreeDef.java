package com.blockclover.skill;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class SkillTreeDef {
   private SkillTreeDef() {
   }

   public record Branch(String id, String name, @Nullable SkillTreeDef.Origin origin, @Nullable String purpose) {
   }

   public record Brief(String purpose, String visual, String audio, String animation, String geometry, String timing, String telegraph) {
   }

   public record Compare(String label, double before, double after, String unit, String better) {
   }

   public record Effect(String hook, Map<String, Double> params, String rule, @Nullable Map<String, SkillTreeDef.ParamDisplay> paramDisplay) {
      public Effect(String hook, Map<String, Double> params, String rule, @Nullable Map<String, SkillTreeDef.ParamDisplay> paramDisplay) {
         params = Map.copyOf(params);
         paramDisplay = paramDisplay == null ? null : Map.copyOf(paramDisplay);
         this.hook = hook;
         this.params = params;
         this.rule = rule;
         this.paramDisplay = paramDisplay;
      }
   }

   public record Node(
      String id,
      String name,
      String branch,
      String type,
      int level,
      String milestone,
      List<String> requires,
      List<String> pages,
      @Nullable String exclusive,
      String summary,
      String playerSummary,
      @Nullable String modifies,
      List<SkillTreeDef.Compare> compare,
      List<SkillTreeDef.Effect> effects,
      @Nullable SkillTreeDef.Brief brief
   ) {
      public Node(
         String id,
         String name,
         String branch,
         String type,
         int level,
         String milestone,
         List<String> requires,
         List<String> pages,
         @Nullable String exclusive,
         String summary,
         String playerSummary,
         @Nullable String modifies,
         List<SkillTreeDef.Compare> compare,
         List<SkillTreeDef.Effect> effects,
         @Nullable SkillTreeDef.Brief brief
      ) {
         requires = List.copyOf(requires);
         pages = List.copyOf(pages);
         compare = List.copyOf(compare);
         effects = List.copyOf(effects);
         this.id = id;
         this.name = name;
         this.branch = branch;
         this.type = type;
         this.level = level;
         this.milestone = milestone;
         this.requires = requires;
         this.pages = pages;
         this.exclusive = exclusive;
         this.summary = summary;
         this.playerSummary = playerSummary;
         this.modifies = modifies;
         this.compare = compare;
         this.effects = effects;
         this.brief = brief;
      }

      public boolean isActiveMove() {
         return "active".equals(this.type);
      }

      @Nullable
      public String activeMoveId(String book) {
         return this.isActiveMove() ? book + "_" + this.id : null;
      }
   }

   public record Origin(String name, List<String> pages) {
      public Origin(String name, List<String> pages) {
         pages = List.copyOf(pages);
         this.name = name;
         this.pages = pages;
      }
   }

   public record ParamDisplay(String label, boolean visible, String unit) {
   }

   public record Preset(String name, List<String> order) {
      public Preset(String name, List<String> order) {
         order = List.copyOf(order);
         this.name = name;
         this.order = order;
      }
   }

   public record Retired(String id, String name, @Nullable String replacedBy) {
   }

   public record Tree(
      int version,
      String book,
      String role,
      List<SkillTreeDef.Branch> branches,
      List<SkillTreeDef.Node> nodes,
      List<SkillTreeDef.Preset> builds,
      Map<String, Integer> index,
      List<SkillTreeDef.Retired> retired
   ) {
      public Tree(
         int version,
         String book,
         String role,
         List<SkillTreeDef.Branch> branches,
         List<SkillTreeDef.Node> nodes,
         List<SkillTreeDef.Preset> builds,
         Map<String, Integer> index
      ) {
         this(version, book, role, branches, nodes, builds, index, List.of());
      }

      public Tree(
         int version,
         String book,
         String role,
         List<SkillTreeDef.Branch> branches,
         List<SkillTreeDef.Node> nodes,
         List<SkillTreeDef.Preset> builds,
         Map<String, Integer> index,
         List<SkillTreeDef.Retired> retired
      ) {
         branches = List.copyOf(branches);
         nodes = List.copyOf(nodes);
         builds = List.copyOf(builds);
         index = Map.copyOf(index);
         retired = retired != null && !retired.isEmpty() ? List.copyOf(retired) : List.of();
         this.version = version;
         this.book = book;
         this.role = role;
         this.branches = branches;
         this.nodes = nodes;
         this.builds = builds;
         this.index = index;
         this.retired = retired;
      }

      @Nullable
      public SkillTreeDef.Retired retired(@Nullable String id) {
         if (id == null) {
            return null;
         } else {
            for (SkillTreeDef.Retired r : this.retired) {
               if (r.id().equals(id)) {
                  return r;
               }
            }

            return null;
         }
      }

      @Nullable
      public SkillTreeDef.Node node(@Nullable String id) {
         if (id == null) {
            return null;
         } else {
            Integer pos = this.index.get(id);
            return pos == null ? null : this.nodes.get(pos);
         }
      }

      @Nullable
      public SkillTreeDef.Preset build(@Nullable String name) {
         if (name == null) {
            return null;
         } else {
            for (SkillTreeDef.Preset preset : this.builds) {
               if (preset.name().equals(name)) {
                  return preset;
               }
            }

            return null;
         }
      }

      public List<SkillTreeDef.Node> activeNodes() {
         return this.nodes.stream().filter(SkillTreeDef.Node::isActiveMove).toList();
      }
   }
}
