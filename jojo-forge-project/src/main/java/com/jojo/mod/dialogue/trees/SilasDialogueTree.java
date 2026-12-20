package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueCondition;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.NpcQuestManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Items;

/**
 * Interactive dialogue tree for Silas Vance before betrayal: preserves his 4-stage trust sidequest,
 * companion follow toggle, checkpoint quests, Corpse Mystery, and sharp reputation branches.
 */
public final class SilasDialogueTree {
   private SilasDialogueTree() {
   }

   public static DialogueTree build() {
      DialogueTree.Builder tree = DialogueTree.builder("silas", "root");

      tree.add(
         DialogueNode.dynamic("root", DialogueBuiltinInjectors::resolveSilasRootText)
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            int stage = NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE);

            DialogueBuiltinInjectors.appendSilasRootGameplay(ctx, opts);

            if (stage < 7) {
               opts.add(
                  DialogueOption.builder("silas_talk_menu", "Conversar sobre la carrera y la estrategia")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("silas_talk")
                     .build()
               );

               opts.add(
                  DialogueOption.builder("silas_horse_eval", "Preguntar qué opina de tu montura")
                     .style(DialogueOption.STYLE_NORMAL)
                     .condition(DialogueCondition.playerRidingHorse())
                     .oncePerSession()
                     .next("root")
                     .action(DialogueActions.compose(
                        DialogueActions.modifyReputation(2),
                        c -> DialogueActionResult.message("«Un jinete veloz es un blanco interesante... digo, un competidor formidable, {player}. Buena elección de montura.»")
                     ))
                     .build()
               );

               opts.add(
                  DialogueOption.builder("silas_secret_supply", "Pedir suministros discretos (Confianza)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .condition(DialogueCondition.minReputation(20))
                     .oncePerSession()
                     .next("root")
                     .action(DialogueActions.compose(
                        DialogueActions.giveItem(Items.GOLDEN_APPLE, 1),
                        c -> DialogueActionResult.message("«Toma esta Manzana Dorada, {player}. Mantente vivo hasta que nos volvamos a encontrar en la ruta.»")
                     ))
                     .build()
               );

               opts.add(
                  DialogueOption.builder("silas_personality_menu", "Conversación privada (Alegría)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .next("silas_personality")
                     .build()
               );

               opts.add(
                  DialogueOption.builder("silas_confront", "Acusarlo de ocultar sus verdaderas intenciones")
                     .style(DialogueOption.STYLE_DANGER)
                     .reputation(-15)
                     .oncePerSession()
                     .next("silas_cold")
                     .build()
               );
            }

            opts.add(DialogueTreeRegistry.closeOption("Alejarse"));
            return opts;
         })
         .build()
      );

      // SILAS STRATEGY TALK
      tree.add(
         DialogueNode.dynamic("silas_talk", ctx -> ctx.raceActive()
            ? "«Veo que {race_leader} encabeza el tramo hacia {checkpoint}, {player}. Quien controla la información en una carrera tan larga sobrevive (reputación: {reputation}).»"
            : "«Todos en esta aldea aplauden a los corredores... pero nadie sobrevive al trayecto si baja la guardia ante una cara amable.»")
         .option(
            DialogueOption.builder("silas_agree_pragmatic", "Coincidir en que la estrategia decide la victoria")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(8)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«Heh... Sabía que eras más agudo que los demás jinetes, {player}.»"))
               .build()
         )
         .option(
            DialogueOption.builder("silas_ask_rivals", "Preguntar qué sabe de Yefri, Fuko y Gyro")
               .style(DialogueOption.STYLE_NORMAL)
               .next("silas_talk")
               .action(c -> DialogueActionResult.message("«Gyro domina el Spin mejor de lo que aparenta. Fuko confía demasiado en su Stand curativo, y Yefri es un cañón suelto.»"))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver al menú principal"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      // PERSONALITY CHAT
      tree.add(
         DialogueNode.dynamic("silas_personality", ctx -> {
            CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.SILAS)
               [CompanionAffinityManager.getTopicIndex(ctx.player(), CompanionAffinityManager.Companion.SILAS)];
            return topic.prompt();
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.SILAS, "silas_personality", opts);
            opts.add(DialogueTreeRegistry.backOption("root", "Volver al menú principal"));
            return opts;
         })
         .build()
      );

      // COLD / CONFRONT BRANCH
      tree.add(
         DialogueNode.builder("silas_cold", "«Qué acusación tan imprudente, {player}... En la Steel Ball Run, hacer preguntas equivocadas suele acortar el viaje.»")
         .option(
            DialogueOption.builder("silas_back_down", "Decir que solo fue una corazonada sin importancia")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(5)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«Más te vale mantener tus corazonadas bajo control.»"))
               .build()
         )
         .option(
            DialogueOption.builder("silas_press_on", "Advertirle que vigilarás cada paso suyo")
               .style(DialogueOption.STYLE_DANGER)
               .reputation(-18)
               .action(c -> DialogueActionResult.closeWithBubble("«Haz lo que quieras, {player}... Nos veremos cuando caiga el telón en la pista.»"))
               .build()
         )
         .option(DialogueTreeRegistry.closeOption("Retirarse"))
         .build()
      );

      return tree.build();
   }
}
