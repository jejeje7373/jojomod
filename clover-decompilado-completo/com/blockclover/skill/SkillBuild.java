package com.blockclover.skill;

import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record SkillBuild(String book, Set<String> nodes) {
   public static final SkillBuild EMPTY = new SkillBuild("", Set.of());

   public SkillBuild(String book, Set<String> nodes) {
      book = book == null ? "" : book;
      nodes = nodes != null && !nodes.isEmpty() ? Set.copyOf(nodes) : Set.of();
      this.book = book;
      this.nodes = nodes;
   }

   public boolean isEmpty() {
      return this.nodes.isEmpty();
   }

   public boolean active(@Nullable String node) {
      return node != null && !node.isEmpty() && this.nodes.contains(node);
   }

   public double param(String hook, String key) {
      if (!this.book.isEmpty() && !this.nodes.isEmpty() && hook != null && key != null) {
         SkillTreeDef.Tree tree = SkillTrees.get(this.book);
         if (tree == null) {
            return 0.0;
         } else {
            double sum = 0.0;

            for (SkillTreeDef.Node node : tree.nodes()) {
               if (this.nodes.contains(node.id())) {
                  for (SkillTreeDef.Effect effect : node.effects()) {
                     if (hook.equals(effect.hook())) {
                        Double value = effect.params().get(key);
                        if (value != null && Double.isFinite(value)) {
                           sum += value;
                        }
                     }
                  }
               }
            }

            return sum;
         }
      } else {
         return 0.0;
      }
   }

   public double param(String hook, String key, double base) {
      return base + this.param(hook, key);
   }

   public double maxParam(String hook, String key, double fallback) {
      if (!this.book.isEmpty() && !this.nodes.isEmpty() && hook != null && key != null) {
         SkillTreeDef.Tree tree = SkillTrees.get(this.book);
         if (tree == null) {
            return fallback;
         } else {
            boolean found = false;
            double best = fallback;

            for (SkillTreeDef.Node node : tree.nodes()) {
               if (this.nodes.contains(node.id())) {
                  for (SkillTreeDef.Effect effect : node.effects()) {
                     if (hook.equals(effect.hook())) {
                        Double value = effect.params().get(key);
                        if (value != null && Double.isFinite(value)) {
                           best = found ? Math.max(best, value) : value;
                           found = true;
                        }
                     }
                  }
               }
            }

            return best;
         }
      } else {
         return fallback;
      }
   }

   public boolean has(String hook) {
      if (!this.book.isEmpty() && !this.nodes.isEmpty() && hook != null) {
         SkillTreeDef.Tree tree = SkillTrees.get(this.book);
         if (tree == null) {
            return false;
         } else {
            for (SkillTreeDef.Node node : tree.nodes()) {
               if (this.nodes.contains(node.id())) {
                  for (SkillTreeDef.Effect effect : node.effects()) {
                     if (hook.equals(effect.hook())) {
                        return true;
                     }
                  }
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   public List<SkillTreeRules.ActiveEffect> effects(String hook) {
      return !this.book.isEmpty() && !this.nodes.isEmpty() && hook != null
         ? SkillTreeRules.activeEffects(SkillTrees.get(this.book), this.nodes, hook)
         : List.of();
   }
}
