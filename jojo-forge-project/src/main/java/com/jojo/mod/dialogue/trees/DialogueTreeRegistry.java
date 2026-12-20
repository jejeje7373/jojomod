package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.DialogueAction;
import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.dialogue.data.DialogueJsonLoader;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.network.S2COpenNpcDialoguePacket;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.SbrCorpseMysteryManager;
import java.util.ArrayList;
import java.util.List;

/**
 * Central registry resolving data-driven JSON character trees first, with compiled Java trees as fallbacks,
 * plus shared quest option bridges.
 */
public final class DialogueTreeRegistry {
   private static final DialogueTree HABITANT_TREE = HabitantDialogueTree.build();
   private static final DialogueTree YEFRI_TREE = YefriDialogueTree.build();
   private static final DialogueTree FUKO_TREE = FukoDialogueTree.build();
   private static final DialogueTree SILAS_TREE = SilasDialogueTree.build();

   private DialogueTreeRegistry() {
   }

   public static DialogueTree treeFor(AbstractSmartNpcEntity npc) {
      return switch (npc.getNpcIdentity()) {
         case YEFRI -> {
            DialogueTree json = DialogueJsonLoader.getTree("yefri");
            yield json != null ? json : YEFRI_TREE;
         }
         case FUKO -> {
            DialogueTree json = DialogueJsonLoader.getTree("fuko");
            yield json != null ? json : FUKO_TREE;
         }
         case SILAS -> {
            DialogueTree json = DialogueJsonLoader.getTree("silas");
            yield json != null ? json : SILAS_TREE;
         }
         case HABITANT -> {
            DialogueTree json = DialogueJsonLoader.getTree("habitant");
            yield json != null ? json : HABITANT_TREE;
         }
      };
   }

   static DialogueOption closeOption(String label) {
      return DialogueOption.builder(com.jojo.mod.dialogue.network.C2SDialogueActionPacket.ACTION_CLOSE, label)
         .style(DialogueOption.STYLE_CLOSE)
         .build();
   }

   static DialogueOption backOption(String targetNodeId, String label) {
      return DialogueOption.builder("back_" + targetNodeId, label)
         .style(DialogueOption.STYLE_NORMAL)
         .next(targetNodeId)
         .build();
   }

   static void addCheckpointQuestOption(
      DialogueContext ctx,
      CompanionAffinityManager.Companion comp,
      String returnNodeId,
      List<DialogueOption> out
   ) {
      List<S2COpenNpcDialoguePacket.Option> tmp = new ArrayList<>();
      CompanionAffinityManager.appendCheckpointQuestOption(ctx.player(), comp, tmp);
      for (S2COpenNpcDialoguePacket.Option legacy : tmp) {
         out.add(
            DialogueOption.builder(legacy.id(), legacy.label())
               .style(legacy.style())
               .next(returnNodeId)
               .action(c -> DialogueActionResult.message(CompanionAffinityManager.handleCheckpointQuestChoice(c.player(), comp, c.npc())))
               .build()
         );
      }
   }

   static void addCorpseMysteryOption(DialogueContext ctx, String returnNodeId, List<DialogueOption> out) {
      List<S2COpenNpcDialoguePacket.Option> tmp = new ArrayList<>();
      SbrCorpseMysteryManager.appendCorpseQuestOption(ctx.player(), tmp);
      for (S2COpenNpcDialoguePacket.Option legacy : tmp) {
         out.add(
            DialogueOption.builder(legacy.id(), legacy.label())
               .style(legacy.style())
               .next(returnNodeId)
               .action(c -> DialogueActionResult.message(SbrCorpseMysteryManager.handleCorpseQuestChoice(c.player())))
               .build()
         );
      }
   }

   static void addPersonalityChatOptions(
      DialogueContext ctx,
      CompanionAffinityManager.Companion comp,
      String returnNodeId,
      List<DialogueOption> out
   ) {
      List<S2COpenNpcDialoguePacket.Option> tmp = new ArrayList<>();
      CompanionAffinityManager.buildPersonalityDialogueOptions(ctx.player(), comp, tmp);
      for (int i = 0; i < tmp.size(); i++) {
         S2COpenNpcDialoguePacket.Option legacy = tmp.get(i);
         final int choiceIdx = i;
         DialogueAction act = c -> {
            boolean ready = CompanionAffinityManager.canChangeMoodWithChat(c.player(), comp);
            String msg = CompanionAffinityManager.handlePersonalityAnswer(c.player(), comp, c.npc(), choiceIdx);
            if (ready) {
               int repDelta = choiceIdx == 0 ? 8 : (choiceIdx == 1 ? 2 : -8);
               c.npc().modifyReputation(c.player().getUUID(), repDelta);
            }
            return DialogueActionResult.message(msg);
         };
         out.add(
            DialogueOption.builder(legacy.id(), legacy.label())
               .style(choiceIdx == 0 ? DialogueOption.STYLE_FRIENDLY : legacy.style())
               .next(returnNodeId)
               .action(act)
               .build()
         );
      }
   }
}
