package com.jojo.mod.dialogue;

import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/**
 * Outcome returned by a DialogueAction indicating whether to stay on the node, jump, override text,
 * close with a speech bubble, or run a server callback right after closing (e.g. opening a MerchantScreen).
 */
public record DialogueActionResult(
   boolean forceClose,
   @Nullable String overrideNextNodeId,
   @Nullable String overrideText,
   @Nullable String closingSpeechBubble,
   @Nullable Consumer<ServerPlayer> postCloseCallback
) {
   public static DialogueActionResult none() {
      return new DialogueActionResult(false, null, null, null, null);
   }

   public static DialogueActionResult message(String overrideText) {
      return new DialogueActionResult(false, null, overrideText, null, null);
   }

   public static DialogueActionResult redirect(String nextNodeId, @Nullable String overrideText) {
      return new DialogueActionResult(false, nextNodeId, overrideText, null, null);
   }

   public static DialogueActionResult closeWithBubble(@Nullable String bubbleText) {
      return new DialogueActionResult(true, null, null, bubbleText, null);
   }

   public static DialogueActionResult closeSilent() {
      return new DialogueActionResult(true, null, null, null, null);
   }

   public static DialogueActionResult closeAndRun(Consumer<ServerPlayer> postCloseCallback) {
      return new DialogueActionResult(true, null, null, null, postCloseCallback);
   }
}
