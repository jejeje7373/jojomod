package com.jojo.mod.dialogue;

import java.util.Objects;
import java.util.function.Function;
import javax.annotation.Nullable;

/**
 * Represents a single spoken line in a dialogue node, supporting dynamic text templates,
 * optional typewriter speed override, and optional speaker override.
 */
public final class DialogueLine {
   private final Function<DialogueContext, String> textProvider;
   private final float typewriterSpeedOverride;
   @Nullable
   private final DialogueSpeaker speakerOverride;

   private DialogueLine(
      Function<DialogueContext, String> textProvider,
      float typewriterSpeedOverride,
      @Nullable DialogueSpeaker speakerOverride
   ) {
      this.textProvider = Objects.requireNonNull(textProvider, "textProvider");
      this.typewriterSpeedOverride = typewriterSpeedOverride;
      this.speakerOverride = speakerOverride;
   }

   public static DialogueLine of(String template) {
      return new DialogueLine(ctx -> ctx.format(template), 0.0F, null);
   }

   public static DialogueLine of(String template, float charsPerTick) {
      return new DialogueLine(ctx -> ctx.format(template), charsPerTick, null);
   }

   public static DialogueLine dynamic(Function<DialogueContext, String> textProvider) {
      return new DialogueLine(textProvider, 0.0F, null);
   }

   public static DialogueLine dynamic(Function<DialogueContext, String> textProvider, float charsPerTick) {
      return new DialogueLine(textProvider, charsPerTick, null);
   }

   public DialogueLine withSpeed(float charsPerTick) {
      return new DialogueLine(this.textProvider, charsPerTick, this.speakerOverride);
   }

   public DialogueLine withSpeaker(@Nullable DialogueSpeaker speaker) {
      return new DialogueLine(this.textProvider, this.typewriterSpeedOverride, speaker);
   }

   public String resolveText(DialogueContext ctx) {
      return ctx.format(this.textProvider.apply(ctx));
   }

   public float typewriterSpeedOverride() {
      return this.typewriterSpeedOverride;
   }

   @Nullable
   public DialogueSpeaker speakerOverride() {
      return this.speakerOverride;
   }
}
