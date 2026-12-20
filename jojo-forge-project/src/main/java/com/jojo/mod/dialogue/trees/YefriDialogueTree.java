package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueCondition;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.quest.CompanionAffinityManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Items;

/**
 * Interactive dialogue tree for Yefri (Soft & Wet): quests, bubble blessing, follow orders,
 * companion mood chat, beer rage trigger, and SBL reputation branches.
 */
public final class YefriDialogueTree {
   private YefriDialogueTree() {
   }

   public static DialogueTree build() {
      DialogueTree.Builder tree = DialogueTree.builder("yefri", "root");

      tree.add(
         DialogueNode.dynamic("root", ctx -> {
            if (ctx.reputation() <= -25) {
               return "«Tch... {player}. Todavía me acuerdo de tu actitud. Habla rápido antes de que pierda la paciencia.»";
            }
            if (ctx.raceActive()) {
               return "«¡Qué onda, {player}! Dicen que {race_leader} va adelante rumbo a {checkpoint}. Con Soft & Wet y tú al lado, nadie nos detiene.»";
            }
            if (ctx.reputation() >= 30) {
               return "«¡Ey, mi socio {player}! Siempre es un gusto charlar contigo antes de quemar herraduras en la pista.»";
            }
            return "«¿Qué pasa, {player}? Aquí ando con Soft & Wet observando a los jinetes bajo este {weather}. ¿Qué se arma hoy?»";
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();

            opts.add(
               DialogueOption.builder("yefri_quests_menu", "Encargos, Bendición y Misiones SBR")
                  .style(DialogueOption.STYLE_QUEST)
                  .next("yefri_quests")
                  .build()
            );

            opts.add(
               DialogueOption.builder("yefri_talk_menu", "Charlar sobre la carrera y Soft & Wet")
                  .style(DialogueOption.STYLE_NORMAL)
                  .next("yefri_talk")
                  .build()
            );

            opts.add(
               DialogueOption.builder("yefri_personality", "Conversar para subir ánimo (Alegría)")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .next("yefri_personality")
                  .build()
            );

            opts.add(
               DialogueOption.builder("yefri_low_hp", "Pedir un respiro (Estás herido: {health})")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.playerLowHealth().and(DialogueCondition.minReputation(-15)))
                  .oncePerSession()
                  .next("root")
                  .action(DialogueActions.compose(
                     DialogueActions.giveItem(Items.COOKED_BEEF, 2),
                     DialogueActions.modifyReputation(2),
                     c -> DialogueActionResult.message("«¡Eh, no te caigas ahora, {player}! Toma 2 filetes bien cargados y sigue en pie.»")
                  ))
                  .build()
            );

            opts.add(
               DialogueOption.builder("yefri_horse_cheer", "Presumir tu montura de la Steel Ball Run")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.playerRidingHorse())
                  .oncePerSession()
                  .next("root")
                  .action(DialogueActions.compose(
                     DialogueActions.giveItem(Items.APPLE, 2),
                     DialogueActions.modifyReputation(3),
                     c -> DialogueActionResult.message("«¡Buen caballo, socio! Dale estas 2 Manzanas y quememos la pista rumbo a {checkpoint}.»")
                  ))
                  .build()
            );

            DialogueBuiltinInjectors.appendYefriRootGameplay(ctx, opts);

            opts.add(
               DialogueOption.builder("yefri_provoke", "Burlarse de sus burbujas (Provocar)")
                  .style(DialogueOption.STYLE_DANGER)
                  .reputation(-15)
                  .oncePerSession()
                  .next("yefri_angry")
                  .build()
            );

            opts.add(DialogueTreeRegistry.closeOption("Nos vemos luego"));
            return opts;
         })
         .build()
      );

      // YEFRI QUESTS & BLESSING
      tree.add(
         DialogueNode.dynamic("yefri_quests", DialogueBuiltinInjectors::resolveYefriQuestsText)
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            DialogueBuiltinInjectors.appendYefriQuestsOptions(ctx, opts);
            opts.add(DialogueTreeRegistry.backOption("root", "Volver al menú principal"));
            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // YEFRI CHAT BRANCH
      tree.add(
         DialogueNode.builder("yefri_talk", "«Las burbujas de Soft & Wet pueden robar fricción o energía de golpe... ¡Úsalo como ejemplo si vas por el desierto contra rivales!»")
         .option(
            DialogueOption.builder("yefri_hype", "Chocar los puños y asegurar que ganarán la Stage 1")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(8)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«¡ASÍ SE HABLA, {player}! ¡Cuando arranquemos al galope no nos alcanzan ni las flechas!»"))
               .build()
         )
         .option(
            DialogueOption.builder("yefri_rivals", "Preguntar qué opina de Gyro, Diego y Silas")
               .style(DialogueOption.STYLE_NORMAL)
               .next("yefri_talk")
               .action(c -> DialogueActionResult.message("«Gyro es buena onda con sus bolas giratorias, Diego parece un depredador en la pista... y ese Silas me da mala espina cuando sonríe.»"))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver al inicio"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      // PERSONALITY AFFINITY CHAT
      tree.add(
         DialogueNode.dynamic("yefri_personality", ctx -> {
            CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.YEFRI)
               [CompanionAffinityManager.getTopicIndex(ctx.player(), CompanionAffinityManager.Companion.YEFRI)];
            return topic.prompt();
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.YEFRI, "yefri_personality", opts);
            opts.add(DialogueTreeRegistry.backOption("root", "Volver al menú principal"));
            return opts;
         })
         .build()
      );

      // ANGRY BRANCH
      tree.add(
         DialogueNode.builder("yefri_angry", "«¿Perdón, {player}? Te estás buscando problemas con Soft & Wet... mejor bájale dos rayitas.»")
         .option(
            DialogueOption.builder("yefri_apologize", "Decir que era broma y pedir disculpas")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(6)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«Mmm... vale, paso por alto esa broma pesada, socio.»"))
               .build()
         )
         .option(
            DialogueOption.builder("yefri_push_hard", "Insistir: «Eres puro ruido y cero velocidad»")
               .style(DialogueOption.STYLE_DANGER)
               .reputation(-20)
               .action(c -> {
                  if (c.reputation() <= -35) {
                     return DialogueActions.makeNpcAngry(1200, "«¡YA ME COLMASTE LA PACIENCIA, {player}! ¡SOFT & WET!»").execute(c);
                  }
                  return DialogueActionResult.closeWithBubble("«Lárgate de mi vista antes de que suelte las burbujas, {player}.»");
               })
               .build()
         )
         .option(DialogueTreeRegistry.closeOption("Cortar la charla"))
         .build()
      );

      return tree.build();
   }
}
