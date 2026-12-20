package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.dialogue.HabitantNarrativeBank;
import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.NarrativeArchetype;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;

/**
 * Registers the opening narrative conversation nodes for regular village Habitantes:
 * Priority 1: Domino reactions (death, hurt/provocation, high-rep help),
 * Priority 2: Village social bond dialogues,
 * Priority 3: 12-archetype verbatim scripts (5 per archetype),
 * with exact player replies first and secondary topics behind "• Preguntar otra cosa...".
 */
public final class HabitantGreetingReplyBuilder {
   public static final String NODE_ID = "greeting_reply";
   public static final String FOLLOWUP_POS_ID = "greeting_followup_pos";
   public static final String FOLLOWUP_NEU_ID = "greeting_followup_neu";
   public static final String FOLLOWUP_END_ID = "greeting_followup_end";
   public static final String TOPICS_MENU_ID = "topics_menu";
   public static final String ASK_MORE_LABEL = "• Preguntar otra cosa...";

   private sealed interface ActiveScene permits ScriptScene, BondScene, DominoScene, DeathByPlayerScene {
      String npcLine();
   }

   private record ScriptScene(HabitantNarrativeBank.NarrativeScript script) implements ActiveScene {
      @Override
      public String npcLine() {
         return this.script.npcLine();
      }
   }

   private record BondScene(HabitantNarrativeBank.BondDialogue bond) implements ActiveScene {
      @Override
      public String npcLine() {
         return this.bond.npcLine();
      }
   }

   private record DominoScene(
      HabitantNarrativeBank.DominoDialogue domino,
      VillageSocialNetwork.DominoReaction reaction
   ) implements ActiveScene {
      @Override
      public String npcLine() {
         return this.domino.npcLine();
      }
   }

   private record DeathByPlayerScene(
      String npcLine,
      boolean combative
   ) implements ActiveScene {
   }

   private static final Map<String, ActiveScene> ACTIVE_SCENES = new ConcurrentHashMap<>();
   private static final Map<String, Integer> VISIT_COUNTERS = new ConcurrentHashMap<>();

   private HabitantGreetingReplyBuilder() {
   }

   private static String sessionKey(UUID playerUuid, UUID npcUuid) {
      return playerUuid + ":" + npcUuid;
   }

   public static void registerNodes(DialogueTree.Builder tree) {
      tree.add(
         DialogueNode.dynamic(NODE_ID, ctx -> getOrSelectScene(ctx, false).npcLine())
            .onEnter(ctx -> {
               getOrSelectScene(ctx, true);
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildSceneOptions(ctx, getOrSelectScene(ctx, false)))
            .build()
      );

      tree.add(
         DialogueNode.builder(
            FOLLOWUP_END_ID,
            "«¿Necesitas algo más mientras sigas en el pueblo?»"
         )
            .option(
               DialogueOption.builder("greet_end_more_topics", ASK_MORE_LABEL)
                  .style(DialogueOption.STYLE_NORMAL)
                  .next(TOPICS_MENU_ID)
                  .build()
            )
            .option(DialogueTreeRegistry.closeOption("Despedirse"))
            .build()
      );
   }

   private static ActiveScene getOrSelectScene(DialogueContext ctx, boolean refresh) {
      String key = sessionKey(ctx.player().getUUID(), ctx.npc().getUUID());
      if (!refresh) {
         ActiveScene existing = ACTIVE_SCENES.get(key);
         if (existing != null) {
            return existing;
         }
      }

      ActiveScene chosen = selectScene(ctx, key);
      ACTIVE_SCENES.put(key, chosen);
      return chosen;
   }

   private static ActiveScene selectScene(DialogueContext ctx, String key) {
      HabitantEntity hab = ctx.npc() instanceof HabitantEntity h ? h : null;
      NarrativeArchetype arch = hab != null ? hab.getNarrativeArchetype() : NarrativeArchetype.HOMBRE_CORRIENTE;
      ServerLevel level = ctx.level();

      // Priority 1: Domino reactions from VillageSocialNetwork
      if (hab != null && level != null) {
         VillageSocialNetwork net = VillageSocialNetwork.get(level);
         VillageSocialNetwork.DominoReaction reaction = net.findActiveDominoReaction(level, hab, ctx.player());
         if (reaction != null) {
            switch (reaction.kind()) {
               case DEATH_BY_PLAYER -> {
                  return new DeathByPlayerScene(HabitantNarrativeBank.DOMINO_DEATH_BY_PLAYER, arch.isCombative());
               }
               case DEATH_EXTERNAL -> {
                  return new DominoScene(HabitantNarrativeBank.DOMINO_DEATH_EXTERNAL, reaction);
               }
               case DEATH_RIVAL -> {
                  return new DominoScene(HabitantNarrativeBank.DOMINO_DEATH_RIVAL, reaction);
               }
               case HURT_OR_PROVOKED -> {
                  HabitantNarrativeBank.DominoDialogue dlg = arch.isProtectiveDominoTone()
                     ? HabitantNarrativeBank.DOMINO_HURT_PROTECTIVE
                     : HabitantNarrativeBank.DOMINO_HURT_SORROW;
                  return new DominoScene(dlg, reaction);
               }
               case HELPED_HIGH_REP -> {
                  HabitantNarrativeBank.DominoDialogue dlg = arch.isFriendlyDominoTone()
                     ? HabitantNarrativeBank.DOMINO_HELPED_FRIENDLY
                     : HabitantNarrativeBank.DOMINO_HELPED_RESERVED;
                  return new DominoScene(dlg, reaction);
               }
            }
         }
      }

      int visit = VISIT_COUNTERS.merge(key, 1, Integer::sum) - 1;

      // Priority 2: Shared village bond dialogue (when a matching bond exists in the same village_id)
      if (hab != null && level != null && visit % 4 == 1) {
         HabitantNarrativeBank.BondDialogue bondDlg = HabitantNarrativeBank.bondDialogueFor(arch);
         if (bondDlg != null && hasCanonicalBond(level, hab)) {
            return new BondScene(bondDlg);
         }
      }

      // Priority 3: 12-archetype verbatim scripts
      List<HabitantNarrativeBank.NarrativeScript> scripts = HabitantNarrativeBank.scriptsFor(arch);
      if ((ctx.isNight() || level != null && (level.isRaining() || level.isThundering())) && visit % 2 == 0) {
         return new ScriptScene(scripts.get(3));
      }
      if (ctx.raceActive() && visit % 2 == 0) {
         return new ScriptScene(scripts.get(1));
      }
      return new ScriptScene(scripts.get(Math.floorMod(visit, scripts.size())));
   }

   private static boolean hasCanonicalBond(ServerLevel level, HabitantEntity hab) {
      VillageSocialNetwork net = VillageSocialNetwork.get(level);
      net.ensureBondsForVillage(level, hab);
      VillageSocialNetwork.BondType needed = switch (hab.getNarrativeArchetype()) {
         case GOBERNANTE -> VillageSocialNetwork.BondType.VIEJA_RIVALIDAD;
         case CUIDADOR -> VillageSocialNetwork.BondType.CUIDADO_PROTECTOR;
         case BUFON -> VillageSocialNetwork.BondType.DEUDA_PENDIENTE;
         case INOCENTE -> VillageSocialNetwork.BondType.FAVOR_SILENCIOSO;
         default -> null;
      };
      if (needed == null) {
         return false;
      }
      for (VillageSocialNetwork.VillageBond b : net.bondsFor(hab.getVillageId(), hab.getUUID())) {
         if (b.type() == needed) {
            return true;
         }
      }
      return false;
   }

   private static List<DialogueOption> buildSceneOptions(DialogueContext ctx, ActiveScene scene) {
      List<DialogueOption> opts = new ArrayList<>();

      if (scene instanceof DeathByPlayerScene death) {
         opts.add(
            DialogueOption.builder("dom_death_leave", "Alejarse")
               .style(DialogueOption.STYLE_CLOSE)
               .action(c -> {
                  if (death.combative() && c.npc() instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
                     hab.startProvokedBrawl(c.player(), 480);
                  }
                  return DialogueActionResult.closeSilent();
               })
               .build()
         );
         return opts;
      }

      if (scene instanceof DominoScene dom) {
         for (HabitantNarrativeBank.Choice ch : dom.domino().choices()) {
            opts.add(buildChoiceOption(ch, dom.reaction()));
         }
         opts.add(
            DialogueOption.builder("greet_dom_more_topics", ASK_MORE_LABEL)
               .style(DialogueOption.STYLE_NORMAL)
               .next(TOPICS_MENU_ID)
               .build()
         );
         opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
         return opts;
      }

      if (scene instanceof BondScene bond) {
         for (HabitantNarrativeBank.Choice ch : bond.bond().choices()) {
            opts.add(buildChoiceOption(ch, null));
         }
         opts.add(
            DialogueOption.builder("greet_bond_more_topics", ASK_MORE_LABEL)
               .style(DialogueOption.STYLE_NORMAL)
               .next(TOPICS_MENU_ID)
               .build()
         );
         opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
         return opts;
      }

      if (scene instanceof ScriptScene sc) {
         for (HabitantNarrativeBank.Choice ch : sc.script().choices()) {
            opts.add(buildChoiceOption(ch, null));
         }
         opts.add(
            DialogueOption.builder("greet_more_topics", ASK_MORE_LABEL)
               .style(DialogueOption.STYLE_NORMAL)
               .next(TOPICS_MENU_ID)
               .build()
         );
         opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
         return opts;
      }

      opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
      return opts;
   }

   private static DialogueOption buildChoiceOption(
      HabitantNarrativeBank.Choice choice,
      @Nullable VillageSocialNetwork.DominoReaction dominoReaction
   ) {
      byte style = choice.hostile()
         ? DialogueOption.STYLE_DANGER
         : (choice.repDelta() >= 4 ? DialogueOption.STYLE_FRIENDLY : DialogueOption.STYLE_NORMAL);

      return DialogueOption.builder(choice.id(), choice.playerLabel())
         .style(style)
         .oncePerSession()
         .next(choice.triggersCombat() ? null : FOLLOWUP_END_ID)
         .action(c -> {
            if (dominoReaction != null && dominoReaction.kind() == VillageSocialNetwork.DominoKind.HELPED_HIGH_REP) {
               VillageSocialNetwork.get(c.level()).markGoodDominoShown(
                  c.npc().getUUID(),
                  c.player().getUUID(),
                  dominoReaction.subjectUuid()
               );
            }
            if (choice.repDelta() != 0) {
               DialogueActions.modifyReputation(choice.repDelta()).execute(c);
            }
            if (choice.triggersCombat()) {
               if (c.npc() instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
                  VillageSocialNetwork.get(c.level()).recordPlayerHurtOrProvoked(c.level(), hab, c.player());
                  if (hab.getNarrativeArchetype().isCombative()) {
                     hab.startProvokedBrawl(c.player(), 480);
                     return DialogueActionResult.closeWithBubble(choice.npcReply());
                  }
               }
               return DialogueActionResult.redirect(FOLLOWUP_END_ID, choice.npcReply());
            }
            if (choice.hostile() && c.npc() instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
               VillageSocialNetwork.get(c.level()).recordPlayerHurtOrProvoked(c.level(), hab, c.player());
            }
            return DialogueActionResult.redirect(FOLLOWUP_END_ID, choice.npcReply());
         })
         .build();
   }
}
