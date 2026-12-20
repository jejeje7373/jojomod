package com.jojo.mod.dialogue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import javax.annotation.Nullable;

/**
 * Represents one state/turn in a branching NPC conversation tree with optional entry condition,
 * fallback node, entry action, and DialogueLine metadata.
 */
public final class DialogueNode {
   private final String id;
   private final DialogueLine line;
   private final List<DialogueOption> staticOptions;
   @Nullable
   private final Function<DialogueContext, List<DialogueOption>> dynamicOptionsProvider;
   @Nullable
   private final DialogueCondition condition;
   @Nullable
   private final String fallbackNodeId;
   @Nullable
   private final DialogueAction onEnterAction;

   private DialogueNode(Builder builder) {
      this.id = Objects.requireNonNull(builder.id, "node id");
      this.line = Objects.requireNonNull(builder.line, "line");
      this.staticOptions = List.copyOf(builder.staticOptions);
      this.dynamicOptionsProvider = builder.dynamicOptionsProvider;
      this.condition = builder.condition;
      this.fallbackNodeId = builder.fallbackNodeId;
      this.onEnterAction = builder.onEnterAction;
   }

   public static Builder builder(String id, String textTemplate) {
      return new Builder(id, DialogueLine.of(textTemplate));
   }

   public static Builder dynamic(String id, Function<DialogueContext, String> textProvider) {
      return new Builder(id, DialogueLine.dynamic(textProvider));
   }

   public static Builder of(String id, DialogueLine line) {
      return new Builder(id, line);
   }

   public String id() {
      return this.id;
   }

   public DialogueLine line() {
      return this.line;
   }

   public boolean isAllowed(DialogueContext ctx) {
      return this.condition == null || this.condition.test(ctx);
   }

   @Nullable
   public String fallbackNodeId() {
      return this.fallbackNodeId;
   }

   @Nullable
   public DialogueAction onEnterAction() {
      return this.onEnterAction;
   }

   public String resolveText(DialogueContext ctx) {
      return this.line.resolveText(ctx);
   }

   public List<DialogueOption> resolveOptions(DialogueContext ctx) {
      List<DialogueOption> result = new ArrayList<>();
      if (this.dynamicOptionsProvider != null) {
         List<DialogueOption> dynamic = this.dynamicOptionsProvider.apply(ctx);
         if (dynamic != null) {
            for (DialogueOption opt : dynamic) {
               if (opt != null && opt.isVisible(ctx)) {
                  result.add(opt);
               }
            }
         }
      }
      for (DialogueOption opt : this.staticOptions) {
         if (opt != null && opt.isVisible(ctx)) {
            result.add(opt);
         }
      }
      return Collections.unmodifiableList(result);
   }

   public static final class Builder {
      private final String id;
      private DialogueLine line;
      private final List<DialogueOption> staticOptions = new ArrayList<>();
      @Nullable
      private Function<DialogueContext, List<DialogueOption>> dynamicOptionsProvider;
      @Nullable
      private DialogueCondition condition;
      @Nullable
      private String fallbackNodeId;
      @Nullable
      private DialogueAction onEnterAction;

      private Builder(String id, DialogueLine line) {
         this.id = id;
         this.line = line;
      }

      public Builder speed(float charsPerTick) {
         this.line = this.line.withSpeed(charsPerTick);
         return this;
      }

      public Builder speaker(@Nullable DialogueSpeaker speaker) {
         this.line = this.line.withSpeaker(speaker);
         return this;
      }

      public Builder condition(@Nullable DialogueCondition condition, @Nullable String fallbackNodeId) {
         this.condition = condition;
         this.fallbackNodeId = fallbackNodeId;
         return this;
      }

      public Builder onEnter(@Nullable DialogueAction onEnterAction) {
         this.onEnterAction = onEnterAction;
         return this;
      }

      public Builder option(DialogueOption option) {
         if (option != null) {
            this.staticOptions.add(option);
         }
         return this;
      }

      public Builder dynamicOptions(@Nullable Function<DialogueContext, List<DialogueOption>> provider) {
         this.dynamicOptionsProvider = provider;
         return this;
      }

      public DialogueNode build() {
         return new DialogueNode(this);
      }
   }
}
