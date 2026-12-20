package com.jojo.mod.dialogue;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/**
 * A selectable player response inside a DialogueNode with visibility condition, reputation delta, and action.
 */
public final class DialogueOption {
   public static final byte STYLE_NORMAL = 0;
   public static final byte STYLE_QUEST = 1;
   public static final byte STYLE_DANGER = 2;
   public static final byte STYLE_CLOSE = 3;
   public static final byte STYLE_FRIENDLY = 4;

   private final String id;
   private final Function<DialogueContext, String> labelProvider;
   private final byte style;
   @Nullable
   private final String nextNodeId;
   private final int reputationDelta;
   private final boolean oncePerSession;
   private final Predicate<DialogueContext> condition;
   @Nullable
   private final DialogueAction action;

   private DialogueOption(Builder builder) {
      this.id = Objects.requireNonNull(builder.id, "option id");
      this.labelProvider = Objects.requireNonNull(builder.labelProvider, "labelProvider");
      this.style = builder.style;
      this.nextNodeId = builder.nextNodeId;
      this.reputationDelta = builder.reputationDelta;
      this.oncePerSession = builder.oncePerSession;
      this.condition = builder.condition;
      this.action = builder.action;
   }

   public static Builder builder(String id, String labelTemplate) {
      return new Builder(id, ctx -> ctx.format(labelTemplate));
   }

   public static Builder dynamic(String id, Function<DialogueContext, String> labelProvider) {
      return new Builder(id, labelProvider);
   }

   public String id() {
      return this.id;
   }

   public String resolveLabel(DialogueContext ctx) {
      return ctx.format(this.labelProvider.apply(ctx));
   }

   public byte style() {
      return this.style;
   }

   @Nullable
   public String nextNodeId() {
      return this.nextNodeId;
   }

   public int reputationDelta() {
      return this.reputationDelta;
   }

   public boolean oncePerSession() {
      return this.oncePerSession;
   }

   public boolean isVisible(DialogueContext ctx) {
      return this.condition == null || this.condition.test(ctx);
   }

   @Nullable
   public DialogueAction action() {
      return this.action;
   }

   public static final class Builder {
      private final String id;
      private final Function<DialogueContext, String> labelProvider;
      private byte style = STYLE_NORMAL;
      @Nullable
      private String nextNodeId;
      private int reputationDelta = 0;
      private boolean oncePerSession = false;
      private Predicate<DialogueContext> condition = ctx -> true;
      @Nullable
      private DialogueAction action;

      private Builder(String id, Function<DialogueContext, String> labelProvider) {
         this.id = id;
         this.labelProvider = labelProvider;
      }

      public Builder style(byte style) {
         this.style = style;
         return this;
      }

      public Builder next(@Nullable String nextNodeId) {
         this.nextNodeId = nextNodeId;
         return this;
      }

      public Builder reputation(int delta) {
         this.reputationDelta = delta;
         return this;
      }

      public Builder oncePerSession() {
         this.oncePerSession = true;
         return this;
      }

      public Builder condition(Predicate<DialogueContext> condition) {
         this.condition = condition == null ? ctx -> true : condition;
         return this;
      }

      public Builder action(@Nullable DialogueAction action) {
         this.action = action;
         return this;
      }

      public DialogueOption build() {
         return new DialogueOption(this);
      }
   }
}
