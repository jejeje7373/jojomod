package com.jojo.mod.dialogue;

/**
 * Server-side side effect triggered when a player picks a dialogue option.
 */
@FunctionalInterface
public interface DialogueAction {
   DialogueActionResult execute(DialogueContext context);
}
