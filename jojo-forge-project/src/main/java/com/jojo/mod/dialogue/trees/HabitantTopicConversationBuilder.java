package com.jojo.mod.dialogue.trees;

import com.jojo.mod.dialogue.ArchetypeSubtopicBank;
import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.dialogue.TopicConversation;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.mob.lore.HabitantPersonality;
import com.jojo.mod.mob.lore.NarrativeArchetype;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.quest.SbrCorpseMysteryManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

/**
 * Registers 2-to-3 turn thematic mini-conversations for village gossip/advice,
 * Steel Ball Run status, and separated delicate subtopics (Saint's Corpse, Silas Vance, Stands).
 */
public final class HabitantTopicConversationBuilder {
   public static final String GOSSIP_NODE_ID = "town_gossip";
   public static final String RACE_NODE_ID = "race_status";
   public static final String DELICATE_MENU_ID = "delicate_topics_menu";
   public static final String SUBTOPIC_CORPSE_ID = "subtopic_corpse";
   public static final String SUBTOPIC_SILAS_ID = "subtopic_silas";
   public static final String SUBTOPIC_STANDS_ID = "subtopic_stands";
   public static final String TURN2_NODE_ID = "topic_turn2";
   public static final String TURN3_NODE_ID = "topic_turn3";
   public static final String ARCHETYPE_MORE_ID = "archetype_topics_more";
   public static final String ARCHETYPE_TURN1_ID = "archetype_subtopic_turn1";
   public static final String ARCHETYPE_TURN2_ID = "archetype_subtopic_turn2";
   public static final String OTHER_TOPIC_LABEL = "Hablar de otra cosa...";

   private record ActiveTopicState(
      TopicConversation.TopicDialogue conversation,
      @Nullable TopicConversation.Turn2Branch branch,
      @Nullable String turn3Text,
      boolean triggersCorpseClue
   ) {
   }

   private record ActiveSubtopicState(
      ArchetypeSubtopicBank.Subtopic subtopic,
      @Nullable String turn2Reply
   ) {
   }

   private static final Map<String, ActiveTopicState> ACTIVE_TOPICS = new ConcurrentHashMap<>();
   private static final Map<String, ActiveSubtopicState> ACTIVE_SUBTOPICS = new ConcurrentHashMap<>();
   private static final Map<String, Integer> TOPIC_COUNTERS = new ConcurrentHashMap<>();

   private HabitantTopicConversationBuilder() {
   }

   private static String sessionKey(UUID playerUuid, UUID npcUuid) {
      return playerUuid + ":" + npcUuid;
   }

   private static int nextVisit(String category, DialogueContext ctx) {
      String key = category + ":" + ctx.player().getUUID() + ":" + ctx.npc().getUUID();
      return TOPIC_COUNTERS.merge(key, 1, Integer::sum) - 1;
   }

   public static void registerNodes(DialogueTree.Builder tree) {
      // 1. CONSEJOS Y CHISMES DEL PUEBLO
      tree.add(
         DialogueNode.dynamic(GOSSIP_NODE_ID, ctx -> getOrSelect(ctx, GOSSIP_NODE_ID, false).conversation().turn1NpcText())
            .onEnter(ctx -> {
               selectGossip(ctx);
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildTurn1Options(getOrSelect(ctx, GOSSIP_NODE_ID, false)))
            .build()
      );

      // 2. CÓMO VA LA STEEL BALL RUN
      tree.add(
         DialogueNode.dynamic(RACE_NODE_ID, ctx -> getOrSelect(ctx, RACE_NODE_ID, false).conversation().turn1NpcText())
            .onEnter(ctx -> {
               selectRace(ctx);
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildTurn1Options(getOrSelect(ctx, RACE_NODE_ID, false)))
            .build()
      );

      // 3. SUBMENÚ DE TEMAS DELICADOS / RUMORES
      tree.add(
         DialogueNode.dynamic(
            DELICATE_MENU_ID,
            ctx -> TopicConversation.topicsMenuGreeting(personalityOf(ctx), ctx.npc().getUUID().getLeastSignificantBits() + ctx.conversationCount())
         )
            .dynamicOptions(ctx -> {
               List<DialogueOption> opts = new ArrayList<>();
               opts.add(
                  DialogueOption.builder("delicate_corpse", "Preguntar sobre el Cadáver Santo")
                     .style(DialogueOption.STYLE_QUEST)
                     .next(SUBTOPIC_CORPSE_ID)
                     .build()
               );
               opts.add(
                  DialogueOption.builder("delicate_silas", "Preguntar si conocen a Silas Vance")
                     .style(DialogueOption.STYLE_NORMAL)
                     .next(SUBTOPIC_SILAS_ID)
                     .build()
               );
               if (ctx.npc() instanceof HabitantEntity hab && hab.hasStand() && ctx.playerHasStand()) {
                  opts.add(
                     DialogueOption.builder("delicate_stands", "Hablar en voz baja sobre vuestros Stands")
                        .style(DialogueOption.STYLE_QUEST)
                        .next(SUBTOPIC_STANDS_ID)
                        .build()
                  );
               }
               opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL));
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            })
            .build()
      );

      // 3A. SUBTEMA — CADÁVER SANTO
      tree.add(
         DialogueNode.dynamic(SUBTOPIC_CORPSE_ID, ctx -> getOrSelect(ctx, SUBTOPIC_CORPSE_ID, false).conversation().turn1NpcText())
            .onEnter(ctx -> {
               ACTIVE_TOPICS.put(
                  sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()),
                  new ActiveTopicState(TopicConversation.SUBTOPIC_CORPSE, null, null, true)
               );
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildTurn1Options(getOrSelect(ctx, SUBTOPIC_CORPSE_ID, false)))
            .build()
      );

      // 3B. SUBTEMA — SILAS VANCE
      tree.add(
         DialogueNode.dynamic(SUBTOPIC_SILAS_ID, ctx -> getOrSelect(ctx, SUBTOPIC_SILAS_ID, false).conversation().turn1NpcText())
            .onEnter(ctx -> {
               int stage = NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE);
               TopicConversation.TopicDialogue dlg = stage >= 7
                  ? TopicConversation.SUBTOPIC_SILAS_POST_BETRAYAL
                  : TopicConversation.SUBTOPIC_SILAS;
               ACTIVE_TOPICS.put(
                  sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()),
                  new ActiveTopicState(dlg, null, null, false)
               );
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildTurn1Options(getOrSelect(ctx, SUBTOPIC_SILAS_ID, false)))
            .build()
      );

      // 3C. SUBTEMA — STANDS
      tree.add(
         DialogueNode.dynamic(SUBTOPIC_STANDS_ID, ctx -> getOrSelect(ctx, SUBTOPIC_STANDS_ID, false).conversation().turn1NpcText())
            .onEnter(ctx -> {
               ACTIVE_TOPICS.put(
                  sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()),
                  new ActiveTopicState(TopicConversation.SUBTOPIC_STANDS, null, null, false)
               );
               return DialogueActionResult.none();
            })
            .dynamicOptions(ctx -> buildTurn1Options(getOrSelect(ctx, SUBTOPIC_STANDS_ID, false)))
            .build()
      );

      // TURNO 2 (RÉPLICA DEL NPC + RESPUESTAS DE TURNO 3)
      tree.add(
         DialogueNode.dynamic(TURN2_NODE_ID, ctx -> {
            ActiveTopicState state = ACTIVE_TOPICS.get(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()));
            if (state != null && state.branch() != null) {
               return state.branch().npcReply();
            }
            return "«En fin, así corren las cosas por esta calle, {player}.»";
         })
            .dynamicOptions(ctx -> {
               List<DialogueOption> opts = new ArrayList<>();
               ActiveTopicState state = ACTIVE_TOPICS.get(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()));
               if (state != null && state.branch() != null) {
                  for (TopicConversation.Turn3Choice followup : state.branch().followups()) {
                     byte style = followup.repDelta() > 0
                        ? DialogueOption.STYLE_FRIENDLY
                        : (followup.repDelta() < 0 ? DialogueOption.STYLE_DANGER : DialogueOption.STYLE_NORMAL);
                     opts.add(
                        DialogueOption.builder(followup.id(), followup.playerLabel())
                           .style(style)
                           .oncePerSession()
                           .next(TURN3_NODE_ID)
                           .action(c -> {
                              if (followup.repDelta() != 0) {
                                 DialogueActions.modifyReputation(followup.repDelta()).execute(c);
                              }
                              ACTIVE_TOPICS.put(
                                 sessionKey(c.player().getUUID(), c.npc().getUUID()),
                                 new ActiveTopicState(state.conversation(), state.branch(), followup.npcFinalReply(), false)
                              );
                              return DialogueActionResult.redirect(TURN3_NODE_ID, followup.npcFinalReply());
                           })
                           .build()
                     );
                  }
               }
               opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL));
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            })
            .build()
      );

      // TURNO 3 (CIERRE NATURAL)
      tree.add(
         DialogueNode.dynamic(TURN3_NODE_ID, ctx -> {
            ActiveTopicState state = ACTIVE_TOPICS.get(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()));
            if (state != null && state.turn3Text() != null) {
               return state.turn3Text();
            }
            return "«Cuídate allá afuera, {player}.»";
         })
            .option(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL))
            .option(DialogueTreeRegistry.closeOption("Despedirse"))
            .build()
      );

      // 4. SUBTEMAS EXCLUSIVOS POR ARQUETIPO (8 por arquetipo)
      tree.add(
         DialogueNode.dynamic(
            ARCHETYPE_MORE_ID,
            ctx -> TopicConversation.topicsMenuGreeting(
               personalityOf(ctx),
               ctx.npc().getUUID().getMostSignificantBits() + ctx.conversationCount() + 7L
            )
         )
            .dynamicOptions(ctx -> {
               List<DialogueOption> opts = new ArrayList<>();
               appendSubtopicMenuOptions(ctx, 3, 8, opts);
               opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL));
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            })
            .build()
      );

      tree.add(
         DialogueNode.dynamic(ARCHETYPE_TURN1_ID, ctx -> {
            ActiveSubtopicState active = ACTIVE_SUBTOPICS.get(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()));
            if (active != null) {
               return active.subtopic().npcTurn1();
            }
            NarrativeArchetype arch = archetypeOf(ctx);
            return ArchetypeSubtopicBank.subtopicsFor(arch).get(0).npcTurn1();
         })
            .dynamicOptions(ctx -> {
               List<DialogueOption> opts = new ArrayList<>();
               String key = sessionKey(ctx.player().getUUID(), ctx.npc().getUUID());
               ActiveSubtopicState active = ACTIVE_SUBTOPICS.get(key);
               ArchetypeSubtopicBank.Subtopic sub = active != null
                  ? active.subtopic()
                  : ArchetypeSubtopicBank.subtopicsFor(archetypeOf(ctx)).get(0);

               opts.add(buildSubtopicReplyOption(sub, true));
               opts.add(buildSubtopicReplyOption(sub, false));
               opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL));
               opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
               return opts;
            })
            .build()
      );

      tree.add(
         DialogueNode.dynamic(ARCHETYPE_TURN2_ID, ctx -> {
            ActiveSubtopicState active = ACTIVE_SUBTOPICS.get(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()));
            if (active != null && active.turn2Reply() != null) {
               return active.turn2Reply();
            }
            return "«Cuídate allá afuera, {player}.»";
         })
            .option(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL))
            .option(DialogueTreeRegistry.closeOption("Despedirse"))
            .build()
      );
   }

   public static void appendSubtopicMenuOptions(
      DialogueContext ctx,
      int fromIndex,
      int toExclusive,
      List<DialogueOption> out
   ) {
      List<ArchetypeSubtopicBank.Subtopic> subtopics = ArchetypeSubtopicBank.subtopicsFor(archetypeOf(ctx));
      int start = Math.max(0, fromIndex);
      int end = Math.min(subtopics.size(), toExclusive);
      for (int i = start; i < end; i++) {
         ArchetypeSubtopicBank.Subtopic sub = subtopics.get(i);
         out.add(
            DialogueOption.builder("subtopic_" + sub.id(), sub.menuLabel())
               .style(sub.triggersCorpseClue() ? DialogueOption.STYLE_QUEST : DialogueOption.STYLE_NORMAL)
               .next(ARCHETYPE_TURN1_ID)
               .action(c -> {
                  ACTIVE_SUBTOPICS.put(
                     sessionKey(c.player().getUUID(), c.npc().getUUID()),
                     new ActiveSubtopicState(sub, null)
                  );
                  return DialogueActionResult.redirect(ARCHETYPE_TURN1_ID, sub.npcTurn1());
               })
               .build()
         );
      }
   }

   private static DialogueOption buildSubtopicReplyOption(ArchetypeSubtopicBank.Subtopic sub, boolean firstOption) {
      String optId = firstOption ? sub.id() + "_a" : sub.id() + "_b";
      String label = firstOption ? sub.optALabel() : sub.optBLabel();
      String reply = firstOption ? sub.npcReplyA() : sub.npcReplyB();
      int repDelta = firstOption ? sub.repA() : sub.repB();
      byte style = repDelta >= 3
         ? DialogueOption.STYLE_FRIENDLY
         : (repDelta < 0 ? DialogueOption.STYLE_DANGER : DialogueOption.STYLE_NORMAL);

      return DialogueOption.builder(optId, label)
         .style(style)
         .oncePerSession()
         .next(ARCHETYPE_TURN2_ID)
         .action(c -> {
            if (sub.triggersCorpseClue()) {
               SbrCorpseMysteryManager.handleHabitantClue(c.player());
            }
            if (repDelta != 0) {
               DialogueActions.modifyReputation(repDelta).execute(c);
            }
            ACTIVE_SUBTOPICS.put(
               sessionKey(c.player().getUUID(), c.npc().getUUID()),
               new ActiveSubtopicState(sub, reply)
            );
            return DialogueActionResult.redirect(ARCHETYPE_TURN2_ID, reply);
         })
         .build();
   }

   private static NarrativeArchetype archetypeOf(DialogueContext ctx) {
      if (ctx.npc() instanceof HabitantEntity hab) {
         return hab.getNarrativeArchetype();
      }
      return NarrativeArchetype.HOMBRE_CORRIENTE;
   }

   private static ActiveTopicState getOrSelect(DialogueContext ctx, String nodeId, boolean force) {
      String key = sessionKey(ctx.player().getUUID(), ctx.npc().getUUID());
      if (!force) {
         ActiveTopicState existing = ACTIVE_TOPICS.get(key);
         if (existing != null) {
            return existing;
         }
      }
      return switch (nodeId) {
         case RACE_NODE_ID -> selectRace(ctx);
         case SUBTOPIC_CORPSE_ID -> {
            ActiveTopicState s = new ActiveTopicState(TopicConversation.SUBTOPIC_CORPSE, null, null, true);
            ACTIVE_TOPICS.put(key, s);
            yield s;
         }
         case SUBTOPIC_SILAS_ID -> {
            int stage = NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE);
            ActiveTopicState s = new ActiveTopicState(
               stage >= 7 ? TopicConversation.SUBTOPIC_SILAS_POST_BETRAYAL : TopicConversation.SUBTOPIC_SILAS,
               null, null, false
            );
            ACTIVE_TOPICS.put(key, s);
            yield s;
         }
         case SUBTOPIC_STANDS_ID -> {
            ActiveTopicState s = new ActiveTopicState(TopicConversation.SUBTOPIC_STANDS, null, null, false);
            ACTIVE_TOPICS.put(key, s);
            yield s;
         }
         default -> selectGossip(ctx);
      };
   }

   private static ActiveTopicState selectGossip(DialogueContext ctx) {
      int visit = nextVisit("gossip", ctx);
      List<TopicConversation.TopicDialogue> pool = new ArrayList<>();
      if (ctx.level() != null) {
         var box = ctx.npc().getBoundingBox().inflate(96.0);
         boolean hasFuko = !ctx.level().getEntitiesOfClass(FukoEntity.class, box, e -> e.isAlive()).isEmpty();
         boolean hasYefri = !ctx.level().getEntitiesOfClass(YefriEntity.class, box, e -> e.isAlive()).isEmpty();
         if (hasFuko) {
            pool.add(TopicConversation.GOSSIP_FUKO);
         }
         if (hasYefri) {
            pool.add(TopicConversation.GOSSIP_YEFRI);
         }
      }
      if (ctx.isNight()) {
         pool.add(TopicConversation.GOSSIP_NIGHT);
         pool.add(TopicConversation.GOSSIP_SURVIVAL);
      } else {
         pool.add(TopicConversation.GOSSIP_SURVIVAL);
         pool.add(TopicConversation.GOSSIP_NIGHT);
      }
      TopicConversation.TopicDialogue chosen = pool.get(Math.floorMod(visit, pool.size()));
      ActiveTopicState state = new ActiveTopicState(chosen, null, null, false);
      ACTIVE_TOPICS.put(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()), state);
      return state;
   }

   private static ActiveTopicState selectRace(DialogueContext ctx) {
      int visit = nextVisit("race", ctx);
      List<TopicConversation.TopicDialogue> pool = ctx.raceActive()
         ? List.of(TopicConversation.RACE_LEADER, TopicConversation.RACE_DANGER, TopicConversation.RACE_BUSINESS)
         : List.of(TopicConversation.RACE_DANGER, TopicConversation.RACE_BUSINESS, TopicConversation.RACE_LEADER);
      TopicConversation.TopicDialogue chosen = pool.get(Math.floorMod(visit, pool.size()));
      ActiveTopicState state = new ActiveTopicState(chosen, null, null, false);
      ACTIVE_TOPICS.put(sessionKey(ctx.player().getUUID(), ctx.npc().getUUID()), state);
      return state;
   }

   private static List<DialogueOption> buildTurn1Options(ActiveTopicState state) {
      List<DialogueOption> opts = new ArrayList<>();
      TopicConversation.TopicDialogue conv = state.conversation();
      for (TopicConversation.Turn2Branch branch : conv.branches()) {
         byte style = branch.repDelta() > 0
            ? DialogueOption.STYLE_FRIENDLY
            : (branch.repDelta() < 0 ? DialogueOption.STYLE_DANGER : DialogueOption.STYLE_NORMAL);
         opts.add(
            DialogueOption.builder(branch.id(), branch.playerLabel())
               .style(style)
               .oncePerSession()
               .next(TURN2_NODE_ID)
               .action(c -> {
                  if (state.triggersCorpseClue()) {
                     SbrCorpseMysteryManager.handleHabitantClue(c.player());
                  }
                  if (branch.repDelta() != 0) {
                     DialogueActions.modifyReputation(branch.repDelta()).execute(c);
                  }
                  ACTIVE_TOPICS.put(
                     sessionKey(c.player().getUUID(), c.npc().getUUID()),
                     new ActiveTopicState(conv, branch, null, false)
                  );
                  return DialogueActionResult.redirect(TURN2_NODE_ID, branch.npcReply());
               })
               .build()
         );
      }
      opts.add(DialogueTreeRegistry.backOption(HabitantGreetingReplyBuilder.TOPICS_MENU_ID, OTHER_TOPIC_LABEL));
      opts.add(DialogueTreeRegistry.closeOption("Despedirse"));
      return opts;
   }

   private static HabitantPersonality personalityOf(DialogueContext ctx) {
      if (ctx.npc() instanceof HabitantEntity hab && hab.hasLoreProfile()) {
         return hab.getLoreProfile().personality();
      }
      return HabitantPersonality.NEUTRAL;
   }
}
