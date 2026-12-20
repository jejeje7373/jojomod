package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueCondition;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.dialogue.TopicConversation;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.SbrRaceManager;
import com.jojo.mod.mob.lore.HabitantLoreProfile;
import com.jojo.mod.mob.lore.HabitantPersonality;
import com.jojo.mod.mob.lore.HabitantProgressiveLoreBank;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.registry.ModItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Interactive dialogue tree for regular village Habitantes, integrating SBR persona, village role services,
 * Steel Ball Run live status, Corpse Mystery clues, gossip, and reputation consequences.
 */
public final class HabitantDialogueTree {
   private HabitantDialogueTree() {
   }

   public static DialogueTree build() {
      DialogueTree.Builder tree = DialogueTree.builder("habitant", "root");
      HabitantGreetingReplyBuilder.registerNodes(tree);
      HabitantTopicConversationBuilder.registerNodes(tree);
      tree.entryTrigger(
         ctx -> ctx.npc() instanceof HabitantEntity hab
            && !hab.hasBuildingStation()
            && !hab.isSecretEnemy()
            && (ctx.reputation() > -25
               || (ctx.level() != null && VillageSocialNetwork.get(ctx.level()).findActiveDominoReaction(ctx.level(), hab, ctx.player()) != null)),
         HabitantGreetingReplyBuilder.NODE_ID
      );

      // ROOT (compact hub: station services for building NPCs, or concise fallback/reconcile for regular habitants)
      tree.add(
         DialogueNode.dynamic("root", ctx -> {
            if (ctx.reputation() <= -25) {
               return "«¿Qué quieres ahora, {player}? Después de cómo te portaste con la aldea, no estoy de humor para charlar mucho.»";
            }
            if (ctx.reputation() >= 30) {
               return buildFriendlyGreeting(ctx);
            }
            return buildStandardGreeting(ctx);
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            HabitantEntity hab = ctx.npc() instanceof HabitantEntity h ? h : null;

            if (hab != null && hab.hasBuildingStation()) {
               appendRoleServices(ctx, hab, opts);
               opts.add(
                  DialogueOption.builder("root_station_topics", HabitantGreetingReplyBuilder.ASK_MORE_LABEL)
                     .style(DialogueOption.STYLE_NORMAL)
                     .next(HabitantGreetingReplyBuilder.TOPICS_MENU_ID)
                     .build()
               );
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            }

            if (ctx.reputation() <= -25) {
               opts.add(
                  DialogueOption.builder("root_reconcile", "«Siento cómo te hablé antes. Empecemos de nuevo.»")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .reputation(8)
                     .oncePerSession()
                     .next("root")
                     .build()
               );
               opts.add(
                  DialogueOption.builder("root_hostile_topics", HabitantGreetingReplyBuilder.ASK_MORE_LABEL)
                     .style(DialogueOption.STYLE_NORMAL)
                     .next(HabitantGreetingReplyBuilder.TOPICS_MENU_ID)
                     .build()
               );
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            }

            opts.add(
               DialogueOption.builder("hab_low_hp_aid", "Pedir comida y primeros auxilios (Herido)")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.playerLowHealth(0.55F).and(DialogueCondition.minReputation(-24)))
                  .oncePerSession()
                  .next("root")
                  .action(DialogueActions.compose(
                     DialogueActions.giveItem(Items.BREAD, 2),
                     DialogueActions.healPlayer(6.0F, 6, 0.5F, 4, "«¡Vaya heridas traes, {player}! Toma estos 2 panes y descansa un momento; ¡aún queda carrera!»")
                  ))
                  .build()
            );

            if (hab != null) {
               DialogueOption loreHelp = com.jojo.mod.mob.lore.HabitantHelpActions.createHelpOption(ctx, hab);
               if (loreHelp != null) {
                  opts.add(loreHelp);
               }
               if (hab.hasLoreProfile()) {
                  opts.add(
                     DialogueOption.builder("lore_story", "Conocer su historia ({profession})")
                        .style(DialogueOption.STYLE_NORMAL)
                        .next("lore_story")
                        .build()
                  );
               }
            }

            opts.add(
               DialogueOption.builder("root_more_topics", HabitantGreetingReplyBuilder.ASK_MORE_LABEL)
                  .style(DialogueOption.STYLE_NORMAL)
                  .next(HabitantGreetingReplyBuilder.TOPICS_MENU_ID)
                  .build()
            );

            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // COMPACT GENERAL TOPICS MENU
      tree.add(
         DialogueNode.dynamic(
            HabitantGreetingReplyBuilder.TOPICS_MENU_ID,
            ctx -> TopicConversation.topicsMenuGreeting(
               personalityOf(ctx),
               ctx.npc().getUUID().getLeastSignificantBits() + ctx.conversationCount()
            )
         )
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            HabitantEntity hab = ctx.npc() instanceof HabitantEntity h ? h : null;

            HabitantTopicConversationBuilder.appendSubtopicMenuOptions(ctx, 0, 3, opts);

            opts.add(
               DialogueOption.builder("topics_more_subtopics", "Más temas de conversación...")
                  .style(DialogueOption.STYLE_NORMAL)
                  .next(HabitantTopicConversationBuilder.ARCHETYPE_MORE_ID)
                  .build()
            );

            if (hab != null && hab.hasLoreProfile()) {
               opts.add(
                  DialogueOption.builder("topics_lore_story", "Conocer su historia ({profession})")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("lore_story")
                     .build()
               );
            }

            opts.add(
               DialogueOption.builder("topics_extra_actions", "Más acciones y servicios...")
                  .style(DialogueOption.STYLE_NORMAL)
                  .next("extra_actions_menu")
                  .build()
            );

            if (hab != null && hab.hasBuildingStation()) {
               opts.add(DialogueTreeRegistry.backOption("root", "Volver al mostrador"));
            }
            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // SECONDARY ACTIONS & SERVICES SUB-MENU
      tree.add(
         DialogueNode.dynamic(
            "extra_actions_menu",
            ctx -> TopicConversation.topicsMenuGreeting(
               personalityOf(ctx),
               ctx.npc().getUUID().getMostSignificantBits() + ctx.conversationCount()
            )
         )
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            HabitantEntity hab = ctx.npc() instanceof HabitantEntity h ? h : null;

            if (ctx.reputation() > -25) {
               opts.add(
                  DialogueOption.builder("greet_kind", "«Solo pasaba a saludar y animar al pueblo.»")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .reputation(8)
                     .oncePerSession()
                     .next("friendly_branch")
                     .build()
               );
            }

            opts.add(
               DialogueOption.builder("hab_horse_check", "«¿Qué opinas de mi caballo para la carrera?»")
                  .style(DialogueOption.STYLE_NORMAL)
                  .condition(DialogueCondition.playerRidingHorse())
                  .oncePerSession()
                  .next("extra_actions_menu")
                  .action(DialogueActions.compose(
                     DialogueActions.giveItem(Items.APPLE, 2),
                     DialogueActions.modifyReputation(2),
                     ctx2 -> DialogueActionResult.message("«¡Qué magnífico ejemplar montas, {player}! Toma 2 Manzanas para mantener su energía hacia {checkpoint}.»")
                  ))
                  .build()
            );

            if (ctx.persona() == HabitantSbrPersona.VENDEDOR) {
               opts.add(
                  DialogueOption.builder("persona_tea", "Comprar Té Herbal de ruta (2 Esmeraldas)")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("extra_actions_menu")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 2)) {
                           NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.HERBAL_TEA.get(), 1));
                           c.npc().modifyReputation(c.player().getUUID(), 4);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.05F);
                           return DialogueActionResult.message("«¡Excelente elección, {player}! Este Té Herbal calma la fatiga tras cabalgar horas bajo el sol.»");
                        }
                        return DialogueActionResult.message("«Necesitas 2 Esmeraldas para llevarte un Té Herbal fresco.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("persona_open_shop", "Abrir puesto de comercio")
                     .style(DialogueOption.STYLE_QUEST)
                     .action(DialogueActions.openTrade("Provisiones de la Steel Ball Run", HabitantDialogueTree::buildRouteOffers))
                     .build()
               );
            } else if (ctx.persona() == HabitantSbrPersona.APOSTADOR) {
               opts.add(
                  DialogueOption.builder("persona_bet_tip", "Apostar 1 Esmeralda por tu propia victoria")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.hasItem(Items.EMERALD, 1))
                     .oncePerSession()
                     .next("extra_actions_menu")
                     .action(DialogueActions.tradeItem(
                        Items.EMERALD, 1, ModItems.HERBAL_TEA.get(), 1, 5,
                        "«¡Me gusta tu confianza, {player}! Registro tu boleto y te invito un Té Herbal de cortesía.»",
                        "«Necesitas 1 Esmeralda para registrar la apuesta.»"
                     ))
                     .build()
               );
            }

            if (hab != null) {
               DialogueOption loreHelp = com.jojo.mod.mob.lore.HabitantHelpActions.createHelpOption(ctx, hab);
               if (loreHelp != null) {
                  opts.add(loreHelp);
               }
               appendGiftOption(ctx, hab, opts);
               if (!hab.hasBuildingStation()) {
                  appendRoleServices(ctx, hab, opts);
               }
            }

            opts.add(
               DialogueOption.builder("hab_follow_brief", ctx.npc().isTemporaryFollowing() ? "«Ya puedes volver a tus asuntos.»" : "«¿Me acompañas un tramo por la aldea?»")
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .condition(DialogueCondition.minReputation(25))
                  .next("extra_actions_menu")
                  .action(DialogueActions.setFollowPlayer(
                     !ctx.npc().isTemporaryFollowing(),
                     "«¡Por supuesto, {player}! Caminaré contigo un tramo por la aldea.»",
                     "«Perfecto, regreso a mi rutina habitual.»"
                  ))
                  .build()
            );

            opts.add(
               DialogueOption.builder("provoke", "«Hablar contigo es perder el tiempo.» (Provocar)")
                  .style(DialogueOption.STYLE_DANGER)
                  .oncePerSession()
                  .next("provoked")
                  .action(DialogueActions.insultHabitant(false))
                  .build()
            );

            opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, HabitantTopicConversationBuilder.OTHER_TOPIC_LABEL));
            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      // PROGRESSIVE FIRST-PERSON STORY DISCOVERY (STAGES 0-3)
      tree.add(
         DialogueNode.dynamic("lore_story", ctx -> {
            String profileId = (ctx.npc() instanceof HabitantEntity hab && hab.hasLoreProfile())
               ? hab.getLoreProfile().id()
               : "";
            return HabitantProgressiveLoreBank.stageFor(profileId, effectiveLoreStage(ctx)).npcLine();
         })
         .dynamicOptions(ctx -> {
            List<DialogueOption> opts = new ArrayList<>();
            String profileId = (ctx.npc() instanceof HabitantEntity hab && hab.hasLoreProfile())
               ? hab.getLoreProfile().id()
               : "";
            int currentStage = effectiveLoreStage(ctx);
            HabitantProgressiveLoreBank.StoryStage stage = HabitantProgressiveLoreBank.stageFor(profileId, currentStage);

            opts.add(
               DialogueOption.builder("lore_stage_opt_a", stage.optionALabel())
                  .style(DialogueOption.STYLE_FRIENDLY)
                  .reputation(5)
                  .oncePerSession()
                  .next("lore_story_followup")
                  .action(c -> {
                     int nextTarget = nextLoreTargetForOptionA(c, currentStage);
                     if (nextTarget > c.loreStage()) {
                        DialogueActions.advanceLoreStage(nextTarget).execute(c);
                     }
                     return DialogueActionResult.redirect("lore_story_followup", stage.replyA());
                  })
                  .build()
            );
            opts.add(
               DialogueOption.builder("lore_stage_opt_b", stage.optionBLabel())
                  .style(DialogueOption.STYLE_NORMAL)
                  .reputation(3)
                  .oncePerSession()
                  .next("lore_story_followup")
                  .action(c -> {
                     if (currentStage == 0 && c.conversationCount() >= 2 && c.loreStage() < 1) {
                        DialogueActions.advanceLoreStage(1).execute(c);
                     }
                     return DialogueActionResult.redirect("lore_story_followup", stage.replyB());
                  })
                  .build()
            );
            opts.add(
               DialogueOption.builder("lore_story_topics", HabitantGreetingReplyBuilder.ASK_MORE_LABEL)
                  .style(DialogueOption.STYLE_NORMAL)
                  .next(HabitantGreetingReplyBuilder.TOPICS_MENU_ID)
                  .build()
            );
            opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
            return opts;
         })
         .build()
      );

      tree.add(
         DialogueNode.builder("lore_story_followup", "«En fin, así son las cosas por aquí, {player}.»")
         .option(
            DialogueOption.builder("lore_followup_topics", HabitantGreetingReplyBuilder.ASK_MORE_LABEL)
               .style(DialogueOption.STYLE_NORMAL)
               .next(HabitantGreetingReplyBuilder.TOPICS_MENU_ID)
               .build()
         )
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      // FRIENDLY FOLLOW-UP
      tree.add(
         DialogueNode.builder("friendly_branch", "«¡Gracias por esas palabras, {player}! La gente del pueblo valora muchísimo a los corredores que respetan nuestra aldea.»")
         .option(
            DialogueOption.builder("friendly_protect", "Prometer defender la aldea de monstruos y cazadores")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(6)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«¡Así se habla, {player}! Con gente como tú por el camino dormimos mucho más tranquilos.»"))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver al tema principal"))
         .option(DialogueTreeRegistry.closeOption("Seguir viaje"))
         .build()
      );

      // PROVOKED BRANCH
      tree.add(
         DialogueNode.builder("provoked", "«¿Disculpa, {player}? Cuida mucho ese tono si quieres seguir siendo bienvenido en este pueblo.»")
         .option(
            DialogueOption.builder("apologize", "Disculparse por el mal tono")
               .style(DialogueOption.STYLE_FRIENDLY)
               .reputation(6)
               .oncePerSession()
               .next("root")
               .action(c -> DialogueActionResult.redirect("root", "«Está bien... los nervios de la carrera afectan a cualquiera. Empecemos de nuevo.»"))
               .build()
         )
         .option(
            DialogueOption.builder("insult_more", "Insistir en que los aldeanos solo estorban")
               .style(DialogueOption.STYLE_DANGER)
               .action(DialogueActions.insultHabitant(true))
               .build()
         )
         .option(DialogueTreeRegistry.closeOption("Retirarse sin decir más"))
         .build()
      );

      // EXCLUSIVE BUILDING DIALOGUE NODES
      tree.add(
         DialogueNode.builder("building_hotel_info", "«Tenemos una cama rápida en planta baja junto a la recepción y cuatro habitaciones privadas en el segundo piso subiendo por la escalera del fondo. Si necesitas descansar por la etapa, puedes usar las camas de arriba o alquilar cuarto completo conmigo.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver a recepción"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.dynamic("building_sbr_reg_how", ctx -> {
            if (SbrRaceManager.isPlayerEnrolled(ctx.player())) {
               return "«Tu nombre ya consta en el libro de inscritos, {player}. Si aún no tienes montura de carrera, lleva tu ticket al Encargado del Establo y después busca a Steven Steel en el partidor.»";
            }
            return "«El Oficial de Inscripción que está aquí mismo detrás del mostrador te entrega el ticket oficial de la Steel Ball Run por 32 esmeraldas. Cuando lo tengas, pasa por el establo si necesitas caballo y sal hacia el partidor.»";
         })
         .option(DialogueTreeRegistry.backOption("root", "Volver al mostrador"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_sbr_reg_start", "«Sales por las puertas dobles hacia el camino principal y caminas unos pasos a la derecha hasta el gran arco con rayas rojas y blancas. Ahí te espera Steven Steel para dar la salida rumbo a {checkpoint}.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver al mostrador"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_bank_info", "«Detrás de mí está la bóveda reforzada con acero y piedra profunda. Guardamos los premios de etapa, el oro de los terratenientes y el cambio de los corredores. Todo movimiento queda anotado a pluma y tinta.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver a la ventanilla"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.dynamic("building_sheriff_dangers", ctx -> {
            if (ctx.raceActive()) {
               return "«La carrera atrae a la peor calaña de la frontera, {player}. Hay bandidos y cazadores de recompensa acechando entre los cañones rumbo a {checkpoint}. Lleva agua, revisa la montura y no cabalgues de noche sin farol.»";
            }
            return "«Más allá de la aldea empiezan las Badlands secas y la Palma del Diablo. Si cae la noche, los senderos se llenan de muertos y pistoleros; mantén tu arma a mano.»";
         })
         .option(DialogueTreeRegistry.backOption("root", "Volver con el Sheriff"))
         .option(DialogueTreeRegistry.closeOption("Salir de la comisaría"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_stable_info", "«Dejé la entrada bien ancha para que puedas entrar montado sin golpearte la cabeza con las vigas. Adentro tienes boxes con heno fresco y agua limpia; si tu caballo viene reventado de galopar, lo dejo como nuevo en un momento.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver al mostrador"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_store_info", "«Cada carreta de provisiones trae pan recién horneado, manzanas para los caballos, monturas, linternas y Té Herbal. Todo corredor inteligente pasa por el General Store antes de adentrarse en las Badlands.»")
         .option(
            DialogueOption.builder("store_info_open", "Abrir mostrador del General Store")
               .style(DialogueOption.STYLE_QUEST)
               .condition(DialogueCondition.minReputation(-34))
               .action(DialogueActions.openTrade("General Store — Almacén General", HabitantDialogueTree::buildGeneralStoreOffers))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_sheriff_bounty", "«El tablón de \"Se Busca\" no para de llenarse desde que empezó la Steel Ball Run. Si limpiaste el desierto de monstruos y traes pruebas, te pago en esmeraldas al instante.»")
         .option(
            DialogueOption.builder("bounty_rotten", "Entregar 8 Carne Podrida (2 Esmeraldas)")
               .style(DialogueOption.STYLE_QUEST)
               .next("building_sheriff_bounty")
               .action(DialogueActions.tradeItem(
                  Items.ROTTEN_FLESH, 8, Items.EMERALD, 2, 5,
                  "«Buen trabajo manteniendo los caminos limpios de infectados, {player}. Aquí tienes 2 Esmeraldas.»",
                  "«Necesitas 8 de Carne Podrida para cobrar esta recompensa.»"
               ))
               .build()
         )
         .option(
            DialogueOption.builder("bounty_bones", "Entregar 6 Huesos (2 Esmeraldas)")
               .style(DialogueOption.STYLE_QUEST)
               .next("building_sheriff_bounty")
               .action(DialogueActions.tradeItem(
                  Items.BONE, 6, Items.EMERALD, 2, 5,
                  "«Esqueletos fuera de circulación, {player}. Toma tus 2 Esmeraldas de recompensa.»",
                  "«Tráeme 6 Huesos para reclamar esta recompensa.»"
               ))
               .build()
         )
         .option(
            DialogueOption.builder("bounty_gunpowder", "Entregar 4 Pólvora (3 Esmeraldas)")
               .style(DialogueOption.STYLE_QUEST)
               .next("building_sheriff_bounty")
               .action(DialogueActions.tradeItem(
                  Items.GUNPOWDER, 4, Items.EMERALD, 3, 6,
                  "«¡Excelente captura, {player}! Menos pólvora suelta en la frontera. Toma 3 Esmeraldas.»",
                  "«Necesitas 4 de Pólvora para cobrar la recompensa mayor.»"
               ))
               .build()
         )
         .option(DialogueTreeRegistry.backOption("root", "Volver con el Sheriff"))
         .option(DialogueTreeRegistry.closeOption("Salir de la oficina"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_sheriff_law", "«En nuestras dos celdas reforzadas con barrotes de hierro han pasado la noche varios tramposos y ladrones de caballos. Mientras mi ayudante y yo vigilemos la torre con la campana, ningún cazador saqueará el pueblo.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_deputy_info", "«Reviso las cerraduras de las celdas cada hora y vigilo los senderos junto al Sheriff. De noche casi todos los vecinos van al Saloon o a dormir, pero nosotros mantenemos la guardia armada.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_saloon_gossip", "«Entre vaso y vaso de cerveza, los jinetes hablan de todo: apuestas en el partidor, el misterioso Silas Vance y luces extrañas sobre la Palma del Diablo. Cuando cae la tarde, el pueblo entero viene aquí a bailar.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver a la barra"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      tree.add(
         DialogueNode.builder("building_smithy_info", "«Mi yunque y mi alto horno no se apagan nunca. Aquí puedes comprar espadas, armaduras y herraduras, o venderme lingotes de hierro, oro, diamantes, carbón y equipo que ya no necesites.»")
         .option(DialogueTreeRegistry.backOption("root", "Volver a la forja"))
         .option(DialogueTreeRegistry.closeOption("Despedirse"))
         .build()
      );

      return tree.build();
   }

   private static HabitantPersonality personalityOf(DialogueContext ctx) {
      if (ctx.npc() instanceof HabitantEntity hab && hab.hasLoreProfile()) {
         return hab.getPersonality();
      }
      return HabitantPersonality.NEUTRAL;
   }

   private static void appendGiftOption(DialogueContext ctx, HabitantEntity hab, List<DialogueOption> opts) {
      GiftChoice gift = resolveAvailableGift(ctx);
      if (gift == null) {
         return;
      }
      opts.add(
         DialogueOption.builder("hab_give_gift", "Ofrecer regalo: " + gift.label() + " (+" + gift.repGain() + " rep)")
            .style(DialogueOption.STYLE_FRIENDLY)
            .oncePerSession()
            .next("root")
            .action(c -> {
               if (NpcQuestManager.consumeItem(c.player().getInventory(), gift.item(), 1)) {
                  DialogueActions.modifyReputation(gift.repGain()).execute(c);
                  c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.95F, 1.1F);
                  if (hab.hasLoreProfile() && hab.getPersonality() == HabitantPersonality.ANTIPATICO) {
                     return DialogueActionResult.message("«Hmph... bueno, acepto el detalle, {player}. Quizá no seas tan insoportable como otros.»");
                  }
                  return DialogueActionResult.message("«¡Muchas gracias por el gesto, {player}! La gente del pueblo recuerda estos detalles.»");
               }
               return DialogueActionResult.message("«Parece que ya no llevas ese objeto encima, {player}.»");
            })
            .build()
      );
   }

   @Nullable
   private static GiftChoice resolveAvailableGift(DialogueContext ctx) {
      if (ctx.hasItem(ModItems.HERBAL_TEA.get(), 1)) {
         return new GiftChoice(ModItems.HERBAL_TEA.get(), "1 Té Herbal", 16);
      }
      if (ctx.hasItem(Items.EMERALD, 1)) {
         return new GiftChoice(Items.EMERALD, "1 Esmeralda", 12);
      }
      if (ctx.hasItem(Items.APPLE, 1)) {
         return new GiftChoice(Items.APPLE, "1 Manzana", 10);
      }
      if (ctx.hasItem(Items.BREAD, 1)) {
         return new GiftChoice(Items.BREAD, "1 Pan", 8);
      }
      return null;
   }

   private record GiftChoice(Item item, String label, int repGain) {
   }

   private static void appendRoleServices(DialogueContext ctx, HabitantEntity hab, List<DialogueOption> opts) {
      if (hab.hasBuildingStation()) {
         switch (hab.getBuildingStation()) {
            case "hotel" -> {
               int roomCost = ctx.reputation() >= 25 ? 2 : 3;
               opts.add(
                  DialogueOption.builder("hotel_rent_room", "Rentar habitación y descansar (" + roomCost + " Esmeraldas)")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("root")
                     .action(c -> {
                        if (c.reputation() <= -35) {
                           return DialogueActionResult.message("«Lo siento, {player}, pero con esa reputación no alquilamos habitaciones.»");
                        }
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, roomCost)) {
                           c.player().setHealth(c.player().getMaxHealth());
                           c.player().getFoodData().eat(20, 1.0F);
                           c.player().addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1));
                           c.player().addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 0));
                           NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.HERBAL_TEA.get(), 1));
                           c.player().setRespawnPosition(c.level().dimension(), hab.blockPosition(), c.player().getYRot(), true, false);
                           long dayTime = c.level().getDayTime() % 24000L;
                           boolean passedNight = dayTime >= 12500L && dayTime <= 23500L;
                           if (passedNight) {
                              c.level().setDayTime(c.level().getDayTime() - dayTime + 24000L);
                           }
                           c.npc().modifyReputation(c.player().getUUID(), 5);
                           c.level().playSound(null, c.player().getX(), c.player().getY(), c.player().getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.15F);
                           c.level().sendParticles(ParticleTypes.HEART, c.player().getX(), c.player().getY() + 1.2, c.player().getZ(), 10, 0.4, 0.4, 0.4, 0.02);
                           return DialogueActionResult.message(passedNight
                              ? "«Te preparé una habitación tranquila arriba, {player}. Pasaste bien la noche, dejé tu equipaje anotado aquí y te guardo un té caliente para el camino.»"
                              : "«Cuarto listo en el segundo piso, {player}. Descansaste un buen rato y ya recuperaste fuerzas junto con un té caliente.»");
                        }
                        return DialogueActionResult.message("«La habitación cuesta " + roomCost + " esmeraldas. Pasa cuando las tengas.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("hotel_quick_heal", "Curación rápida y té en recepción (1 Esmeralda)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .next("root")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 1)) {
                           c.player().heal(10.0F);
                           c.player().getFoodData().eat(8, 0.6F);
                           c.player().addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                           c.npc().modifyReputation(c.player().getUUID(), 3);
                           c.level().sendParticles(ParticleTypes.HEART, c.player().getX(), c.player().getY() + 1.2, c.player().getZ(), 6, 0.3, 0.3, 0.3, 0.02);
                           return DialogueActionResult.message("«Siéntate un minuto junto al mostrador y bebe esto despacio, {player}. Se te ve mejor color.»");
                        }
                        return DialogueActionResult.message("«Son 1 esmeralda por el té y las vendas limpias.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("hotel_info", "Preguntar por las habitaciones de arriba")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_hotel_info")
                     .build()
               );
               return;
            }
            case "sbr_registration" -> {
               opts.add(
                  DialogueOption.builder("sbr_reg_how", "Preguntar cómo inscribirse a la carrera")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("building_sbr_reg_how")
                     .build()
               );
               opts.add(
                  DialogueOption.builder("sbr_reg_directions", "Preguntar dónde queda el partidor")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_sbr_reg_start")
                     .build()
               );
               return;
            }
            case "bank" -> {
               opts.add(
                  DialogueOption.builder("bank_open_exchange", "Cambiar esmeraldas y objetos de valor")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("Banco del Pueblo — Ventanilla", HabitantDialogueTree::buildBankOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("bank_place_bet", "Registrar una apuesta de etapa (2 Esmeraldas)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .oncePerSession()
                     .next("root")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 2)) {
                           NpcQuestManager.giveItem(c.player(), new ItemStack(Items.GOLDEN_CARROT, 2));
                           c.npc().modifyReputation(c.player().getUUID(), 6);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 1.0F, 1.1F);
                           return DialogueActionResult.message("«Boleto sellado a tu favor sobre el tramo hacia {checkpoint}, {player}. Muchos apuestan por {race_leader}, así que tu cuota promete. Llévate estas zanahorias doradas por la cortesía de la casa.»");
                        }
                        return DialogueActionResult.message("«El registro mínimo en ventanilla es de 2 esmeraldas.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("bank_info", "Preguntar por la bóveda trasera")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_bank_info")
                     .build()
               );
               return;
            }
            case "stable" -> {
               opts.add(
                  DialogueOption.builder("stable_heal_horse", "Curar y preparar mi caballo cercano (1 Esmeralda)")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("root")
                     .action(c -> {
                        AbstractHorse targetHorse = findNearestPlayerHorse(c.player(), hab);
                        if (targetHorse == null) {
                           return DialogueActionResult.message("«No veo tu caballo cerca de los corrales, {player}. Tráelo hasta la entrada del establo y lo atiendo enseguida.»");
                        }
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 1)) {
                           targetHorse.setHealth(targetHorse.getMaxHealth());
                           targetHorse.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1200, 0));
                           targetHorse.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                           c.npc().modifyReputation(c.player().getUUID(), 5);
                           c.level().playSound(null, targetHorse.getX(), targetHorse.getY(), targetHorse.getZ(), SoundEvents.HORSE_EAT, SoundSource.NEUTRAL, 1.1F, 1.0F);
                           c.level().sendParticles(ParticleTypes.HEART, targetHorse.getX(), targetHorse.getY() + 1.4, targetHorse.getZ(), 10, 0.5, 0.4, 0.5, 0.03);
                           return DialogueActionResult.message("«Listo, {player}. Le limpié los cascos, le di avena fresca y ya recuperó todo el aliento; saldrá como un rayo por la ruta.»");
                        }
                        return DialogueActionResult.message("«El cuidado completo y la ración de avena cuestan 1 esmeralda.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("stable_open_shop", "Comprar suministros para caballos")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("Establo — Suministros Equinos", HabitantDialogueTree::buildStableOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("stable_info", "Preguntar por los boxes del establo")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_stable_info")
                     .build()
               );
               return;
            }
            case "store" -> {
               opts.add(
                  DialogueOption.builder("store_open_shop", "Abrir mostrador del General Store")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("General Store — Almacén General", HabitantDialogueTree::buildGeneralStoreOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("store_info", "Preguntar qué mercadería llegó de la frontera")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_store_info")
                     .build()
               );
               return;
            }
            case "sheriff" -> {
               opts.add(
                  DialogueOption.builder("sheriff_pay_bail", "Pagar fianza para limpiar historial (5 Esmeraldas)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .condition(c -> c.reputation() < 0)
                     .next("root")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 5)) {
                           int delta = Math.max(1, -c.reputation());
                           c.npc().modifyReputation(c.player().getUUID(), delta);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 0.9F, 1.0F);
                           return DialogueActionResult.message("«De acuerdo, {player}. Queda saldada la multa en el libro de la comisaría, pero no vuelvas a buscar pleito en mis calles.»");
                        }
                        return DialogueActionResult.message("«Tu fianza es de 5 esmeraldas exactas. Sin eso, no limpias tu nombre.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("sheriff_bounty", "Ver carteles de \"Se Busca\" y cobrar recompensas")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-19))
                     .next("building_sheriff_bounty")
                     .build()
               );
               opts.add(
                  DialogueOption.builder("sheriff_dangers", "Preguntar por los peligros del próximo tramo")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_sheriff_dangers")
                     .build()
               );
               opts.add(
                  DialogueOption.builder("sheriff_law", "Hablar sobre la cárcel y el orden del pueblo")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_sheriff_law")
                     .build()
               );
               return;
            }
            case "deputy" -> {
               opts.add(
                  DialogueOption.builder("deputy_cells", "Preguntar por las celdas y rondas nocturnas")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_deputy_info")
                     .build()
               );
               opts.add(
                  DialogueOption.builder("deputy_patrol_tip", "Pedir consejo táctico de patrulla (+Resistencia)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .oncePerSession()
                     .next("root")
                     .action(c -> {
                        c.player().addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 900, 0));
                        c.npc().modifyReputation(c.player().getUUID(), 3);
                        c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 0.9F, 1.0F);
                        return DialogueActionResult.message("«Cubre siempre tus flancos y mantén firme la guardia, {player}. ¡Ahí llevas mi consejo de patrulla (+Resistencia)!»");
                     })
                     .build()
               );
               return;
            }
            case "saloon" -> {
               opts.add(
                  DialogueOption.builder("saloon_hot_meal", "Pedir un trago y guiso caliente (1 Esmeralda)")
                     .style(DialogueOption.STYLE_QUEST)
                     .next("root")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 1)) {
                           c.player().heal(6.0F);
                           c.player().getFoodData().eat(8, 0.8F);
                           c.player().addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 400, 0));
                           c.player().addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
                           c.npc().modifyReputation(c.player().getUUID(), 3);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 1.0F, 1.05F);
                           return DialogueActionResult.message("«Aquí tienes un plato bien servido y una jarra helada, {player}. Con esto aguantas otras diez leguas de polvo.»");
                        }
                        return DialogueActionResult.message("«La jarra y el plato del día van por 1 esmeralda, {player}.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("saloon_open_bar", "Abrir Barra del Saloon (Cerveza y comida)")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("Barra del Saloon", HabitantDialogueTree::buildSaloonOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("saloon_buy_round", "Invitar una ronda a todo el Saloon (3 Esmeraldas)")
                     .style(DialogueOption.STYLE_FRIENDLY)
                     .next("root")
                     .action(c -> {
                        if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 3)) {
                           NpcQuestManager.giveItem(c.player(), new ItemStack(ModItems.BEER.get(), 1));
                           c.npc().modifyReputation(c.player().getUUID(), 10);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.3F, 1.15F);
                           c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 1.0F, 1.0F);
                           List<HabitantEntity> nearby = c.level().getEntitiesOfClass(HabitantEntity.class, hab.getBoundingBox().inflate(18.0));
                           int dancers = 0;
                           for (HabitantEntity other : nearby) {
                              if (other.isAlive() && !other.isSecretEnemy()) {
                                 other.setDancing(true, 360);
                                 other.modifyReputation(c.player().getUUID(), 4);
                                 c.level().sendParticles(ParticleTypes.NOTE, other.getX(), other.getY() + 2.1, other.getZ(), 4, 0.3, 0.2, 0.3, 0.4);
                                 dancers++;
                              }
                           }
                           return DialogueActionResult.message("«¡Salud por {player}! ¡Una ronda para los " + dancers + " presentes en el Saloon! ¡Que siga la música y el baile!»");
                        }
                        return DialogueActionResult.message("«Invitar la ronda completa cuesta 3 Esmeraldas, {player}.»");
                     })
                     .build()
               );
               opts.add(
                  DialogueOption.builder("saloon_gossip", "Escuchar chismes de la barra")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_saloon_gossip")
                     .build()
               );
               return;
            }
            case "smithy" -> {
               opts.add(
                  DialogueOption.builder("smithy_buy", "Comprar equipo y armas (Herrería)")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("Herrería — Comprar Equipo y Armas", HabitantDialogueTree::buildBlacksmithBuyOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("smithy_sell", "Vender materiales y equipo a la Herrería")
                     .style(DialogueOption.STYLE_QUEST)
                     .condition(DialogueCondition.minReputation(-34))
                     .action(DialogueActions.openTrade("Herrería — Vender Materiales", HabitantDialogueTree::buildBlacksmithSellOffers))
                     .build()
               );
               opts.add(
                  DialogueOption.builder("smithy_info", "Hablar sobre la forja y los metales")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next("building_smithy_info")
                     .build()
               );
               return;
            }
         }
      }

      if (hab.getRole() == HabitantRole.MERCHANT) {
         int cost = ctx.reputation() >= 25 ? 1 : 2;
         opts.add(
            DialogueOption.builder("service_bread", "Comprar 4 Panes (" + cost + (cost == 1 ? " Esmeralda · Descuento" : " Esmeraldas") + ")")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  if (c.reputation() <= -35) {
                     return DialogueActionResult.message("«No hago negocios con quien trata mal a los vecinos.»");
                  }
                  if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, cost)) {
                     NpcQuestManager.giveItem(c.player(), new ItemStack(Items.BREAD, 4));
                     c.npc().modifyReputation(c.player().getUUID(), 3);
                     c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
                     return DialogueActionResult.message("«¡Trato hecho, {player}! Aquí tienes 4 panes recién horneados.»");
                  }
                  return DialogueActionResult.message("«Necesitas " + cost + " Esmeralda(s) para llevarte los 4 panes.»");
               })
               .build()
         );
         opts.add(
            DialogueOption.builder("service_open_merchant", "Abrir tienda de provisiones")
               .style(DialogueOption.STYLE_QUEST)
               .condition(DialogueCondition.minReputation(-34))
               .action(DialogueActions.openTrade("Mercado de la Aldea SBR", HabitantDialogueTree::buildRouteOffers))
               .build()
         );
      } else if (hab.getRole() == HabitantRole.HERBALIST) {
         opts.add(
            DialogueOption.builder("service_heal", "Curar heridas con hierbas (1 Esmeralda)")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  if (NpcQuestManager.consumeItem(c.player().getInventory(), Items.EMERALD, 1)) {
                     c.player().heal(10.0F);
                     c.player().getFoodData().eat(6, 0.5F);
                     c.npc().modifyReputation(c.player().getUUID(), 3);
                     c.level().sendParticles(ParticleTypes.HEART, c.player().getX(), c.player().getY() + 1.2, c.player().getZ(), 8, 0.35, 0.4, 0.35, 0.02);
                     return DialogueActionResult.message("«Listo, {player}. Estas hierbas restaurarán tus fuerzas para seguir cabalgando.»");
                  }
                  return DialogueActionResult.message("«Tráeme 1 Esmeralda para cubrir los ungüentos y te curaré enseguida.»");
               })
               .build()
         );
      } else if (hab.getRole() == HabitantRole.MUSICIAN) {
         opts.add(
            DialogueOption.builder("service_music", "Escuchar canción motivadora (Velocidad)")
               .style(DialogueOption.STYLE_QUEST)
               .next("root")
               .action(c -> {
                  c.player().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1200, 0));
                  c.npc().modifyReputation(c.player().getUUID(), 2);
                  c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.2F, 1.15F);
                  c.level().sendParticles(ParticleTypes.NOTE, c.npc().getX(), c.npc().getY() + 2.0, c.npc().getZ(), 6, 0.4, 0.3, 0.4, 0.05);
                  return DialogueActionResult.message("«¡Que este ritmo acompañe tu galope hacia {checkpoint}, {player}!»");
               })
               .build()
         );
      }

      opts.add(
         DialogueOption.builder("hab_dance_now", "¡Anímate a bailar un poco!")
            .style(DialogueOption.STYLE_FRIENDLY)
            .condition(DialogueCondition.minReputation(0))
            .oncePerSession()
            .action(c -> {
               hab.setDancing(true, 260);
               c.npc().modifyReputation(c.player().getUUID(), 3);
               c.level().playSound(null, c.npc().getX(), c.npc().getY(), c.npc().getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.0F, 1.25F);
               c.level().sendParticles(ParticleTypes.NOTE, c.npc().getX(), c.npc().getY() + 2.1, c.npc().getZ(), 6, 0.35, 0.25, 0.35, 0.5);
               return DialogueActionResult.closeWithBubble("«¡Yeehaw! ¡Así se baila en el Viejo Oeste, {player}!»");
            })
            .build()
      );
   }

   private static MerchantOffers buildGeneralStoreOffers(DialogueContext ctx) {
      int discount = ctx.reputation() >= 25 ? 1 : 0;
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(Items.BREAD, 5), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.APPLE, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(Items.COOKED_BEEF, 4), 14, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(2, 3 - discount)), new ItemStack(Items.GOLDEN_CARROT, 4), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(ModItems.HERBAL_TEA.get(), 1), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(ModItems.BEER.get(), 2), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 4 - discount)), new ItemStack(Items.SADDLE, 1), 6, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.LEAD, 2), 12, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.HAY_BLOCK, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.LANTERN, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.TORCH, 16), 16, 1, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.CAMPFIRE, 2), 12, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.ARROW, 16), 20, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(4, 6 - discount)), new ItemStack(Items.IRON_HORSE_ARMOR, 1), 4, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(6, 8 - discount)), new ItemStack(Items.GOLDEN_HORSE_ARMOR, 1), 4, 5, 0.05F));
      return offers;
   }

   private static MerchantOffers buildBankOffers(DialogueContext ctx) {
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.GOLD_INGOT, 2), new ItemStack(Items.EMERALD, 3), 24, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 2), new ItemStack(Items.GOLD_INGOT, 1), 24, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.EMERALD, 6), 16, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 7), new ItemStack(Items.DIAMOND, 1), 12, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.IRON_INGOT, 6), new ItemStack(Items.EMERALD, 2), 20, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD_BLOCK, 1), new ItemStack(Items.EMERALD, 9), 16, 1, 0.0F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 9), new ItemStack(Items.EMERALD_BLOCK, 1), 16, 1, 0.0F));
      return offers;
   }

   private static MerchantOffers buildStableOffers(DialogueContext ctx) {
      int discount = ctx.reputation() >= 25 ? 1 : 0;
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.HAY_BLOCK, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.WHEAT, 12), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.APPLE, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(Items.GOLDEN_CARROT, 4), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.LEAD, 2), 12, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 4 - discount)), new ItemStack(Items.SADDLE, 1), 6, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(4, 6 - discount)), new ItemStack(Items.IRON_HORSE_ARMOR, 1), 4, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(6, 8 - discount)), new ItemStack(Items.GOLDEN_HORSE_ARMOR, 1), 4, 5, 0.05F));
      return offers;
   }

   @Nullable
   private static AbstractHorse findNearestPlayerHorse(net.minecraft.server.level.ServerPlayer player, HabitantEntity stablehand) {
      if (player.getVehicle() instanceof AbstractHorse ridden && ridden.isAlive()) {
         return ridden;
      }
      return stablehand.level()
         .getEntitiesOfClass(
            AbstractHorse.class,
            stablehand.getBoundingBox().inflate(18.0, 6.0, 18.0),
            h -> h.isAlive() && (h.isTamed() || player.getUUID().equals(h.getOwnerUUID()))
         )
         .stream()
         .min(Comparator.comparingDouble(h -> h.distanceToSqr(player)))
         .orElse(null);
   }

   private static MerchantOffers buildSaloonOffers(DialogueContext ctx) {
      int discount = ctx.reputation() >= 25 ? 1 : 0;
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(ModItems.BEER.get(), 2), 20, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(2, 3 - discount)), new ItemStack(ModItems.BEER.get(), 6), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(ModItems.HERBAL_TEA.get(), 1), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(Items.COOKED_BEEF, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.BAKED_POTATO, 6), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.PUMPKIN_PIE, 3), 12, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(4, 5 - discount)), new ItemStack(Items.GOLDEN_APPLE, 1), 6, 5, 0.05F));
      return offers;
   }

   private static MerchantOffers buildBlacksmithBuyOffers(DialogueContext ctx) {
      int discount = ctx.reputation() >= 25 ? 1 : 0;
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 5 - discount)), new ItemStack(Items.IRON_SWORD, 1), 8, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 5 - discount)), new ItemStack(Items.IRON_AXE, 1), 8, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(2, 3 - discount)), new ItemStack(Items.SHIELD, 1), 8, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 4 - discount)), new ItemStack(Items.BOW, 1), 8, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.ARROW, 16), 20, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(4, 6 - discount)), new ItemStack(Items.CROSSBOW, 1), 6, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(2, 4 - discount)), new ItemStack(ModItems.THROWING_KNIFE.get(), 1), 8, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 5 - discount)), new ItemStack(Items.IRON_HELMET, 1), 6, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(6, 8 - discount)), new ItemStack(Items.IRON_CHESTPLATE, 1), 6, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(5, 7 - discount)), new ItemStack(Items.IRON_LEGGINGS, 1), 6, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 4 - discount)), new ItemStack(Items.IRON_BOOTS, 1), 6, 4, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(10, 14 - discount * 2)), new ItemStack(Items.DIAMOND_SWORD, 1), 3, 8, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(5, 6 - discount)), new ItemStack(Items.IRON_HORSE_ARMOR, 1), 4, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(10, 12 - discount * 2)), new ItemStack(Items.DIAMOND_HORSE_ARMOR, 1), 2, 8, 0.05F));
      return offers;
   }

   private static MerchantOffers buildBlacksmithSellOffers(DialogueContext ctx) {
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.EMERALD, 1), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.COAL, 12), new ItemStack(Items.EMERALD, 1), 20, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.COPPER_INGOT, 8), new ItemStack(Items.EMERALD, 1), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.GOLD_INGOT, 3), new ItemStack(Items.EMERALD, 2), 16, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.EMERALD, 5), 12, 5, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.LEATHER, 6), new ItemStack(Items.EMERALD, 1), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.REDSTONE, 16), new ItemStack(Items.EMERALD, 1), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.IRON_SWORD, 1), new ItemStack(Items.EMERALD, 2), 8, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.IRON_CHESTPLATE, 1), new ItemStack(Items.EMERALD, 4), 8, 4, 0.05F));
      return offers;
   }

   private static MerchantOffers buildRouteOffers(DialogueContext ctx) {
      int discount = ctx.reputation() >= 25 ? 1 : 0;
      MerchantOffers offers = new MerchantOffers();
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(Items.BREAD, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(1, 2 - discount)), new ItemStack(ModItems.HERBAL_TEA.get(), 1), 12, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(2, 3 - discount)), new ItemStack(Items.GOLDEN_CARROT, 3), 10, 3, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 1), new ItemStack(Items.APPLE, 4), 16, 2, 0.05F));
      offers.add(new MerchantOffer(new ItemStack(Items.EMERALD, Math.max(3, 5 - discount)), new ItemStack(Items.SADDLE, 1), 4, 5, 0.05F));
      return offers;
   }

   private static String buildFriendlyGreeting(DialogueContext ctx) {
      if (ctx.npc() instanceof HabitantEntity hab && hab.hasBuildingStation()) {
         return switch (hab.getBuildingStation()) {
            case "hotel" -> "«¡Qué alegría tenerte en nuestro Hotel, {player}! Hay habitaciones listas arriba por si necesitas descansar de verdad.»";
            case "sbr_registration" -> "«¡Bienvenido al Saloon de Inscripciones, {player}! El registro para la carrera funciona sin descanso aquí en el mostrador.»";
            case "store" -> "«¡Bienvenido de vuelta al General Store, {player}! Tengo los estantes llenos y precios especiales para amigos del pueblo.»";
            case "saloon" -> "«¡Pasen y brinden! Hoy la barra del Saloon tiene cerveza helada, guiso caliente y música para {player}.»";
            case "bank" -> "«Siempre es un gusto atender a alguien de confianza en la ventanilla, {player}. ¿Cambio de piezas o apuesta de etapa?»";
            case "sheriff" -> "«Siempre es un alivio contar con alguien de fiar como tú en las calles, {player}. ¿Traes recompensas o novedades?»";
            case "deputy" -> "«¡A la orden, {player}! El Sheriff y yo sabemos que contigo el pueblo está mucho más seguro.»";
            case "smithy" -> "«¡El mejor acero de la frontera para el mejor jinete, {player}! ¿Vienes a equiparte o a vender mineral en la forja?»";
            case "stable" -> "«¡Qué bueno verte por los corrales, {player}! Trae tu caballo cuando quieras para dejarlo descansado y listo.»";
            default -> "«¡Bienvenido siempre, {player}! ¿En qué te ayudamos?»";
         };
      }
      if (ctx.raceActive()) {
         return "«¡Qué gusto verte, {player}! La aldea entera comenta la carrera; ahora mismo lidera {race_leader} hacia {checkpoint}. ¿En qué te ayudamos?»";
      }
      return "«¡Bienvenido siempre, {player}! Todos por aquí te respetan mucho. ¿Buscas noticias de la carrera, suministros o chismes del pueblo?»";
   }

   private static String buildStandardGreeting(DialogueContext ctx) {
      if (ctx.npc() instanceof HabitantEntity hab) {
         if (hab.hasBuildingStation()) {
            return switch (hab.getBuildingStation()) {
               case "hotel" -> "«¡Bienvenido al Hotel, {player}! Tengo camas arriba en las cuatro habitaciones y agua tibia si buscas descanso.»";
               case "sbr_registration" -> "«Este es el Saloon de Inscripciones de la Steel Ball Run, {player}. El Oficial atiende aquí al lado en el mostrador.»";
               case "store" -> "«¡Pasa al General Store, {player}! Tengo provisiones, agua, flechas, riendas y equipo para no quedarte tirado.»";
               case "saloon" -> "«¡Bienvenido al Saloon del pueblo, {player}! Tengo bebida fría, guiso caliente y chismes frescos de la ruta.»";
               case "bank" -> "«Buenas, {player}. Tras esta ventanilla cambiamos esmeraldas, oro y registramos apuestas de la etapa.»";
               case "sheriff" -> ctx.reputation() < 0
                  ? "«Alto ahí, {player}. Ya me enteré de tus problemas con la gente del pueblo. O pagas fianza, o no esperes favores en mi comisaría.»"
                  : "«Soy el Sheriff, {player}. Mantengo los caminos limpios y las celdas ocupadas; si traes botines o preguntas por la ruta, dime.»";
               case "deputy" -> "«Soy el Ayudante del Sheriff, {player}. Vigilo las celdas de la cárcel y apoyo la ronda nocturna.»";
               case "smithy" -> "«¡Bienvenido a la Herrería y Forja, {player}! Aquí puedes comprar armas y armaduras o venderme hierro, carbón, oro y equipo.»";
               case "stable" -> "«Pasa al establo, {player}. Cuido caballos cansados, vendo avena, monturas y herrajes para la carrera.»";
               default -> "«¡Hola, {player}! ¿En qué puedo ayudarte hoy?»";
            };
         }
         if (ctx.isNight() && hab.getRole().isLawEnforcement()) {
            return "«Mantengo la guardia junto a las farolas, {player}. Hay atacantes rondando los caminos de la Steel Ball Run.»";
         }
         if (hab.hasLoreProfile()) {
            String customGreeting = hab.getLoreProfile().greeting();
            if (!customGreeting.isEmpty()) {
               return customGreeting;
            }
         }
         if (!"cielo despejado".equals(ctx.weatherLabel())) {
            return "«Con este clima de {weather} el camino se vuelve traicionero para los caballos. Ten cuidado al galopar, {player}.»";
         }
         return switch (hab.getRole()) {
            case RANCHER -> "«¡Bienvenido, {player}! Cuidamos los corrales para que los jinetes y sus caballos descansen bien.»";
            case BLACKSMITH -> "«Forjo herraduras y refuerzos desde el alba. Un caballo bien herrado gana etapas.»";
            case GUARD -> "«Todo en orden por estas calles, aunque no le quito el ojo de encima a los forasteros.»";
            case MERCHANT -> "«Tengo provisiones frescas de la frontera. Si necesitas pan para la ruta, dime.»";
            case INNKEEPER -> "«La posada tiene camas listas. Si estás corriendo la etapa, descansa en una antes de seguir.»";
            case MUSICIAN -> "«Una buena melodía levanta el ánimo antes de cruzar la Palma del Diablo.»";
            case HERBALIST -> "«Preparo infusiones con hierbas del valle. Nadie sigue herido bajo mi techo.»";
            default -> "«¡Qué espectáculo ver pasar la Steel Ball Run por nuestra aldea, {player}! ¿Qué te trae por aquí?»";
         };
      }
      return "«¡Hola, {player}! ¿En qué puedo ayudarte hoy?»";
   }

   private static int effectiveLoreStage(DialogueContext ctx) {
      int stored = ctx.loreStage();
      if (stored >= 3 && (ctx.reputation() >= 10 || ctx.conversationCount() >= 4)) {
         return 3;
      }
      if (stored >= 2 && (ctx.reputation() >= 6 || ctx.conversationCount() >= 3)) {
         return 2;
      }
      if (stored >= 1 && (ctx.conversationCount() >= 2 || ctx.reputation() >= 5)) {
         return 1;
      }
      return 0;
   }

   private static int nextLoreTargetForOptionA(DialogueContext ctx, int currentStage) {
      return switch (currentStage) {
         case 0 -> 1;
         case 1 -> 2;
         case 2 -> (ctx.reputation() >= 8 || ctx.conversationCount() >= 3) ? 3 : 2;
         default -> 3;
      };
   }
}
