package com.blockclover.quest;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class QuestCommands {
   private QuestCommands() {
   }

   static void register(RegisterCommandsEvent event) {
      Function<QuestData, List<String>> quests = d -> d.quests.stream().map(q -> q.id).toList();
      event.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("clover").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
               .then(
                  ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                                   "quest"
                                                )
                                                .then(
                                                   named("start", quests, QuestQa::start)
                                                      .executes(c -> reply((CommandSourceStack)c.getSource(), player -> QuestService.begin(player)))
                                                ))
                                             .then(named("complete", quests, QuestQa::complete)))
                                          .then(named("step", quests, QuestQa::step)))
                                       .then(named("goto", d -> d.places.stream().map(p -> p.id).toList(), QuestQa::goTo)))
                                    .then(named("month", d -> d.months.stream().map(m -> m.id).toList(), QuestQa::month)))
                                 .then(
                                    ((LiteralArgumentBuilder)Commands.literal("day")
                                          .executes(c -> reply((CommandSourceStack)c.getSource(), p -> QuestQa.day(p, 1))))
                                       .then(
                                          Commands.argument("days", IntegerArgumentType.integer(1, 400))
                                             .executes(
                                                c -> reply((CommandSourceStack)c.getSource(), p -> QuestQa.day(p, IntegerArgumentType.getInteger(c, "days")))
                                             )
                                       )
                                 ))
                              .then(Commands.literal("reset").executes(c -> reply((CommandSourceStack)c.getSource(), QuestQa::reset))))
                           .then(Commands.literal("show").executes(c -> reply((CommandSourceStack)c.getSource(), p -> true))))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("skip")
                                 .executes(c -> skip((CommandSourceStack)c.getSource(), ((CommandSourceStack)c.getSource()).getPlayerOrException(), 1)))
                              .then(
                                 ((RequiredArgumentBuilder)Commands.argument("count", IntegerArgumentType.integer(1))
                                       .executes(
                                          c -> skip(
                                             (CommandSourceStack)c.getSource(),
                                             ((CommandSourceStack)c.getSource()).getPlayerOrException(),
                                             IntegerArgumentType.getInteger(c, "count")
                                          )
                                       ))
                                    .then(
                                       Commands.argument("player", EntityArgument.player())
                                          .executes(
                                             c -> skip(
                                                (CommandSourceStack)c.getSource(),
                                                EntityArgument.getPlayer(c, "player"),
                                                IntegerArgumentType.getInteger(c, "count")
                                             )
                                          )
                                    )
                              )
                        ))
                     .then(
                        ((LiteralArgumentBuilder)Commands.literal("status")
                              .executes(c -> status((CommandSourceStack)c.getSource(), ((CommandSourceStack)c.getSource()).getPlayerOrException())))
                           .then(
                              Commands.argument("player", EntityArgument.player())
                                 .executes(c -> status((CommandSourceStack)c.getSource(), EntityArgument.getPlayer(c, "player")))
                           )
                     )
               )
         );
   }

   private static int skip(CommandSourceStack source, ServerPlayer player, int count) {
      int done = 0;
      int skips = QuestSkipRules.clamp(count);

      for (int i = 0; i < skips; i++) {
         QuestQa.Skipped s = QuestQa.skip(player);
         if (s == null) {
            break;
         }

         if (s.held()) {
            source.sendFailure(Component.translatable("blockclover.command.quest.skip_ceremony", new Object[]{Component.translatable(s.step())}));
            return done;
         }

         Component quest = Component.translatable(s.questTitle());
         Component line = s.next() == null
            ? Component.translatable("blockclover.command.quest.skipped_done", new Object[]{Component.translatable(s.step()), quest})
            : Component.translatable(
               "blockclover.command.quest.skipped", new Object[]{Component.translatable(s.step()), quest, Component.translatable(s.next())}
            );
         source.sendSuccess(() -> line, true);
         done++;
      }

      if (done == 0) {
         source.sendFailure(Component.translatable("blockclover.command.quest.skip_none", new Object[]{player.getDisplayName()}));
      }

      return done;
   }

   private static int status(CommandSourceStack source, ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      QuestRules.Ctx ctx = QuestService.ctx();
      if (state != null && data != null && ctx != null && state.started) {
         List<QuestData.Quest> open = new ArrayList<>(QuestRules.activeQuests(data, state));
         QuestData.Quest target = QuestSkipRules.target(state.tracked, open);
         if (target != null) {
            open.remove(target);
            open.addFirst(target);
         }

         source.sendSuccess(() -> Component.translatable("blockclover.command.quest.status", new Object[]{player.getDisplayName(), open.size()}), false);

         for (QuestData.Quest q : open) {
            QuestState.Progress qs = state.quests.get(q.id);
            QuestData.Step st = QuestRules.currentStep(data, state, q.id);
            if (st != null) {
               Component line = Component.translatable(
                  q == target ? "blockclover.command.quest.status_skip" : "blockclover.command.quest.status_line",
                  new Object[]{
                     Component.translatable(q.title),
                     qs.step + 1,
                     q.steps.size(),
                     Component.translatable(QuestRules.textOf(ctx, state, st.alt, st.text)),
                     QuestRules.countOf(state, qs, st),
                     st.displayGoal()
                  }
               );
               source.sendSuccess(() -> line, false);
            }
         }

         return 1;
      } else {
         source.sendFailure(Component.translatable("blockclover.command.quest.skip_none", new Object[]{player.getDisplayName()}));
         return 0;
      }
   }

   private static LiteralArgumentBuilder<CommandSourceStack> named(String name, Function<QuestData, List<String>> ids, BiPredicate<ServerPlayer, String> action) {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal(name)
         .then(
            Commands.argument("id", StringArgumentType.greedyString())
               .suggests((c, b) -> QuestLoader.data() == null ? b.buildFuture() : SharedSuggestionProvider.suggest(ids.apply(QuestLoader.data()), b))
               .executes(c -> reply((CommandSourceStack)c.getSource(), p -> action.test(p, StringArgumentType.getString(c, "id"))))
         );
   }

   private static int reply(CommandSourceStack source, Predicate<ServerPlayer> action) throws CommandSyntaxException {
      ServerPlayer player = source.getPlayerOrException();
      if (!action.test(player)) {
         source.sendFailure(Component.translatable("blockclover.command.quest.failed"));
         return 0;
      } else {
         source.sendSuccess(() -> Component.literal(QuestQa.show(player)), false);
         return 1;
      }
   }
}
