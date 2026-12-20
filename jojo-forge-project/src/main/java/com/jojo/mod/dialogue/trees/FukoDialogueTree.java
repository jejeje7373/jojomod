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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

/**
 * Interactive dialogue tree for Fuko (Gold Experience): life-protection quests, healing,
 * quick flower alliance, follow orders, companion mood chat, and empathy-driven reputation branches.
 */
public final class FukoDialogueTree {
   private FukoDialogueTree() {
   }

   public static DialogueTree build() {
      DialogueTree.Builder tree = DialogueTree.builder("fuko", "root");

      tree.add(
         DialogueNode.dynamic("root", ctx -> {
            if (ctx.reputation() <= -25) {
               return "«{player}... me entristece cómo has tratado a quienes nos rodean. Prefiero hablar lo justo hasta que demuestres respeto por la vida.»";
            }
            if (ctx.raceActive()) {
               return "«¡Ánimo, {player}! Ahora mismo {race_leader} lidera rumbo a {checkpoint}. Gold Experience cuidará tu energía vital durante la carrera.»";
            }
            if (ctx.reputation() >= 30) {
               return "«¡Hola, {player}! Siento una luz muy cálida cuando viajo contigo y Gold Experience florece cerca.»";
            }
            return "«¡Hola, {player}! Soy Fuko, usuaria de Gold Experience. A pesar de este {weather}, siempre intento proteger la vida en el camino.»";
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();

            opts.add(
               DialogueOption.builder("fuko_quests_menu", "Misiones, Curación y Cadáver Santo")
                  .style(DialogueOption.STYLE_QUEST)
                  .next("fuko_quests")
                  .build()
            );

            opts.add(
               DialogueOption.builder("fuko_talk_menu", "Conversar sobre Gold Experience y la ruta")
                  .style(DialogueOption.STYLE_NORMAL)
                  .next("fuko_talk")
                  .build()
            );

            opts.add(
               DialogueOption.builder("fuko_personality_menu", "Charlar sobre valores y esperanza (Alegría)")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .next("fuko_personality")
                  .build()
            );

            opts.add(
               DialogueOption.builder("fuko_emergency_heal", "Recibir primeros auxilios de Gold Experience ({health})")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.playerLowHealth().and(DialogueCondition.minReputation(-10)))
                  .oncePerSession()
                  .next("root")
                  .action(DialogueActions.healPlayer(
                     8.0F, 4, 0.4F, 4,
                     "«¡No puedes seguir con esas heridas, {player}! Gold Experience restaurará parte de tu energía vital.»"
                  ))
                  .build()
            );

            opts.add(
               DialogueOption.builder("fuko_heal_horse", "Pedirle que revise la salud de tu caballo")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.playerRidingHorse())
                  .oncePerSession()
                  .next("root")
                  .action(c -> {
                     if (c.player().getVehicle() instanceof AbstractHorse horse) {
                        horse.heal(10.0F);
                        c.level().sendParticles(ParticleTypes.HEART, horse.getX(), horse.getY() + 1.2, horse.getZ(), 8, 0.35, 0.4, 0.35, 0.02);
                     }
                     DialogueActions.modifyReputation(3).execute(c);
                     return DialogueActionResult.message("«Tu caballo tiene un corazón valiente, {player}. Gold Experience le devolvió fuerzas para galopar.»");
                  })
                  .build()
            );

            DialogueBuiltinInjectors.appendFukoRootGameplay(ctx, opts);

            opts.add(
               DialogueOption.builder("fuko_provoke", "Decir que cuidar vidas en la carrera es estúpido")
                  .style(DialogueOption.STYLE_DANGER)
                  .reputation(-15)
                  .oncePerSession()
                  .next("fuko_hurt")
                  .build()
            );

            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // FUKO QUESTS & HEAL
      tree.add(
         DialogueNode.dynamic("fuko_quests", DialogueBuiltinInjectors::resolveFukoQuestsText)
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            DialogueBuiltinInjectors.appendFukoQuestsOptions(ctx, opts);
            opts.add(DialogueTreeRegistry.backOption("root", "Volver al menú principal"));
            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // FUKO TALK BRANCH
      tree.add(
         DialogueNode.builder("fuko_talk", "«Steven Steel parecía muy tenso antes de partir, {player}. Entre los participantes hay tanto héroes como cazadores ocultos...»")
         .option(
            DialogueOption.builder("fuko_protect_promise", "Prometer cuidar de los caballos y habitantes en la ruta")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(8)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«¡Sabía que podía confiar en tu corazón, {player}! Gold Experience y yo te respaldaremos.»"))
               .build()
         )
         .option(
            DialogueOption.builder("fuko_silas_warn", "Preguntarle qué opina de Silas Vance y Yefri")
               .style(DialogueOption.STYLE_NORMAL)
               .next("fuko_talk")
               .action(c -> DialogueActionResult.message("«Yefri es impulsivo pero tiene buen fondo cuando no bebe cerveza. En cambio Silas... siento algo frío detrás de su sonrisa, ten cuidado.»"))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver al inicio"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      // PERSONALITY CHAT
      tree.add(
         DialogueNode.dynamic("fuko_personality", ctx -> {
            CompanionAffinityManager.ChatTopic topic = CompanionAffinityManager.topicsFor(CompanionAffinityManager.Companion.FUKO)
               [CompanionAffinityManager.getTopicIndex(ctx.player(), CompanionAffinityManager.Companion.FUKO)];
            return topic.prompt();
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            DialogueTreeRegistry.addPersonalityChatOptions(ctx, CompanionAffinityManager.Companion.FUKO, "fuko_personality", opts);
            opts.add(DialogueTreeRegistry.backOption("root", "Volver al menú principal"));
            return opts;
         })
         .build()
      );

      // HURT / COLD RESPONSE
      tree.add(
         DialogueNode.builder("fuko_hurt", "«¿De verdad piensas así, {player}? Ningún premio merece pisar la vida de otros...»")
         .option(
            DialogueOption.builder("fuko_apologize", "Rectificar y pedir disculpas sinceramente")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(7)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«Me alegra oír eso... espero que el camino no endurezca tu corazón.»"))
               .build()
         )
         .option(
            DialogueOption.builder("fuko_cold_end", "Reiterar que solo importa ganar cueste lo que cueste")
               .style(DialogueOption.STYLE_DANGER)
               .reputation(-15)
               .action(c -> DialogueActionResult.closeWithBubble("«No quiero seguir escuchando eso, {player}. Vuelve cuando cambies de actitud.»"))
               .build()
         )
         .option(DialogueTreeRegistry.closeOption("Alejarse"))
         .build()
      );

      return tree.build();
   }
}
