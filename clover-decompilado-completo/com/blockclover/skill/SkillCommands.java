package com.blockclover.skill;

import com.blockclover.BlockClover;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class SkillCommands {
   private SkillCommands() {
   }

   public static LiteralArgumentBuilder<CommandSourceStack> skill() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                 "skill"
                              )
                              .then(
                                 ((LiteralArgumentBuilder)Commands.literal("show").executes(ctx -> show(ctx, resolveDefaultPlayer(ctx))))
                                    .then(
                                       Commands.argument("player", EntityArgument.player()).executes(ctx -> show(ctx, EntityArgument.getPlayer(ctx, "player")))
                                    )
                              ))
                           .then(
                              Commands.literal("give")
                                 .then(
                                    ((RequiredArgumentBuilder)Commands.argument("points", IntegerArgumentType.integer(-20, 20))
                                          .executes(ctx -> give(ctx, resolveDefaultPlayer(ctx), IntegerArgumentType.getInteger(ctx, "points"))))
                                       .then(
                                          Commands.argument("player", EntityArgument.player())
                                             .executes(ctx -> give(ctx, EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "points")))
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("learn")
                              .then(
                                 ((RequiredArgumentBuilder)Commands.argument("node", StringArgumentType.word())
                                       .suggests((ctx, builder) -> suggestNodes(ctx, builder))
                                       .executes(ctx -> learn(ctx, resolveDefaultPlayer(ctx), StringArgumentType.getString(ctx, "node"))))
                                    .then(
                                       Commands.argument("player", EntityArgument.player())
                                          .executes(ctx -> learn(ctx, EntityArgument.getPlayer(ctx, "player"), StringArgumentType.getString(ctx, "node")))
                                    )
                              )
                        ))
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("reset")
                                 .executes(ctx -> reset(ctx, resolveDefaultPlayer(ctx), null)))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(ctx -> reset(ctx, EntityArgument.getPlayer(ctx, "player"), null))
                              ))
                           .then(
                              Commands.literal("book")
                                 .then(
                                    ((RequiredArgumentBuilder)Commands.argument("book", StringArgumentType.word())
                                          .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SkillTrees.BOOKS, builder))
                                          .executes(ctx -> reset(ctx, resolveDefaultPlayer(ctx), StringArgumentType.getString(ctx, "book"))))
                                       .then(
                                          Commands.argument("player", EntityArgument.player())
                                             .executes(ctx -> reset(ctx, EntityArgument.getPlayer(ctx, "player"), StringArgumentType.getString(ctx, "book")))
                                       )
                                 )
                           )
                     ))
                  .then(
                     Commands.literal("preset")
                        .then(
                           ((RequiredArgumentBuilder)Commands.argument("name", StringArgumentType.string())
                                 .suggests((ctx, builder) -> suggestPresets(ctx, builder))
                                 .executes(ctx -> preset(ctx, resolveDefaultPlayer(ctx), StringArgumentType.getString(ctx, "name"))))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(ctx -> preset(ctx, EntityArgument.getPlayer(ctx, "player"), StringArgumentType.getString(ctx, "name")))
                              )
                        )
                  ))
               .then(Commands.literal("on").executes(ctx -> toggle(ctx, Boolean.TRUE))))
            .then(Commands.literal("off").executes(ctx -> toggle(ctx, Boolean.FALSE))))
         .then(Commands.literal("default").executes(ctx -> toggle(ctx, null)));
   }

   private static ServerPlayer resolveDefaultPlayer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
      CommandSourceStack source = (CommandSourceStack)ctx.getSource();
      if (source.getEntity() instanceof ServerPlayer player) {
         return player;
      } else {
         List<ServerPlayer> online = source.getServer().getPlayerList().getPlayers();
         return online.size() == 1 ? online.getFirst() : source.getPlayerOrException();
      }
   }

   private static CompletableFuture<Suggestions> suggestNodes(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
      if (((CommandSourceStack)ctx.getSource()).getEntity() instanceof ServerPlayer player) {
         SkillTreeDef.Tree tree = SkillTrees.get(CloverSkills.equippedBookId(player));
         if (tree != null) {
            return SharedSuggestionProvider.suggest(tree.nodes().stream().map(SkillTreeDef.Node::id), builder);
         }
      }

      return SharedSuggestionProvider.suggest(Stream.empty(), builder);
   }

   private static CompletableFuture<Suggestions> suggestPresets(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
      if (((CommandSourceStack)ctx.getSource()).getEntity() instanceof ServerPlayer player) {
         SkillTreeDef.Tree tree = SkillTrees.get(CloverSkills.equippedBookId(player));
         if (tree != null) {
            return SharedSuggestionProvider.suggest(tree.builds().stream().map(b -> "\"" + b.name() + "\""), builder);
         }
      }

      return SharedSuggestionProvider.suggest(Stream.empty(), builder);
   }

   private static int show(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
      String book = CloverSkills.equippedBookId(target);
      if (book.isEmpty()) {
         ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.no_book", new Object[]{target.getDisplayName()}));
         return 0;
      } else {
         SkillSave save = CloverSkills.saveOf(target);
         SkillTreeRules.BuildContext bctx = CloverSkills.contextOf(target, book, save.bankedPoints());
         SkillTreeDef.Tree tree = SkillTrees.get(book);
         List<String> active = tree == null ? List.of() : SkillTreeRules.sanitize(tree, save.nodesOf(book), bctx).selected();
         int total = SkillTreeRules.pointsAt(bctx.level(), save.bankedPoints());
         String milestone = SkillTreeRules.highestMilestone(bctx.milestones());
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.skill.show_header",
                  new Object[]{
                     target.getDisplayName(),
                     book,
                     CloverSkills.enabled(),
                     save.revision(),
                     active.size(),
                     total,
                     save.bankedPoints(),
                     milestone.isEmpty() ? "none" : milestone
                  }
               ),
               false
            );
         if (active.isEmpty()) {
            ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.translatable("blockclover.command.skill.show_none"), false);
         } else {
            ((CommandSourceStack)ctx.getSource())
               .sendSuccess(() -> Component.translatable("blockclover.command.skill.show_nodes", new Object[]{active.size(), String.join(", ", active)}), false);
         }

         return 1;
      }
   }

   private static int give(CommandContext<CommandSourceStack> ctx, ServerPlayer target, int delta) {
      SkillSave updated = CloverSkills.giveBankedPoints(target, delta);
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(
            () -> Component.translatable("blockclover.command.skill.give_points", new Object[]{delta, target.getDisplayName(), updated.bankedPoints()}), false
         );
      return 1;
   }

   private static int learn(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String nodeId) {
      if (!CloverSkills.enabled()) {
         ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.refuse.disabled"));
         return 0;
      } else {
         String book = CloverSkills.equippedBookId(target);
         if (book.isEmpty()) {
            ((CommandSourceStack)ctx.getSource())
               .sendFailure(Component.translatable("blockclover.command.skill.no_book", new Object[]{target.getDisplayName()}));
            return 0;
         } else {
            SkillTreeDef.Tree tree = SkillTrees.get(book);
            if (tree == null) {
               ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.unknown_book", new Object[]{book}));
               return 0;
            } else if (tree.node(nodeId) == null) {
               ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.unknown_node", new Object[]{nodeId, book}));
               return 0;
            } else {
               SkillTreeRules.CheckResult result = CloverSkills.adminLearn(target, nodeId);
               if (!result.ok()) {
                  SkillSave save = CloverSkills.saveOf(target);
                  SkillTreeRules.BuildContext bctx = CloverSkills.contextOf(target, book, save.bankedPoints());
                  SkillTreeRules.BuildState state = SkillTreeRules.sanitize(tree, save.nodesOf(book), bctx);
                  String plain = SkillTreeRules.plainAllocationFailure(tree, state, nodeId);
                  if (plain.isEmpty()) {
                     plain = result.reason() == null ? "not allowed right now" : result.reason();
                  }

                  ((CommandSourceStack)ctx.getSource())
                     .sendFailure(Component.translatable("blockclover.command.skill.learn_fail", new Object[]{nodeId, book, plain}));
                  return 0;
               } else {
                  SkillSave save = CloverSkills.saveOf(target);
                  SkillTreeRules.BuildContext bctx = CloverSkills.contextOf(target, book, save.bankedPoints());
                  int total = SkillTreeRules.pointsAt(bctx.level(), save.bankedPoints());
                  ((CommandSourceStack)ctx.getSource())
                     .sendSuccess(
                        () -> Component.translatable(
                           "blockclover.command.skill.learn_ok", new Object[]{nodeId, target.getDisplayName(), book, save.nodesOf(book).size(), total}
                        ),
                        false
                     );
                  return 1;
               }
            }
         }
      }
   }

   private static int reset(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String explicitBook) {
      String book = explicitBook != null ? explicitBook : CloverSkills.equippedBookId(target);
      if (book.isEmpty()) {
         ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.no_book", new Object[]{target.getDisplayName()}));
         return 0;
      } else if (SkillTrees.get(book) == null) {
         ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.unknown_book", new Object[]{book}));
         return 0;
      } else {
         CloverSkills.adminReset(target, book);
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(() -> Component.translatable("blockclover.command.skill.reset", new Object[]{book, target.getDisplayName()}), false);
         return 1;
      }
   }

   private static int preset(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String presetName) {
      String book = CloverSkills.equippedBookId(target);
      if (book.isEmpty()) {
         ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.no_book", new Object[]{target.getDisplayName()}));
         return 0;
      } else {
         SkillTreeDef.Tree tree = SkillTrees.get(book);
         if (tree == null) {
            ((CommandSourceStack)ctx.getSource()).sendFailure(Component.translatable("blockclover.command.skill.unknown_book", new Object[]{book}));
            return 0;
         } else {
            String resolvedName = presetName;
            if (tree.build(presetName) == null) {
               try {
                  int idx = Integer.parseInt(presetName) - 1;
                  if (idx >= 0 && idx < tree.builds().size()) {
                     resolvedName = tree.builds().get(idx).name();
                  }
               } catch (NumberFormatException var9) {
                  for (SkillTreeDef.Preset p : tree.builds()) {
                     if (p.name().equalsIgnoreCase(presetName)) {
                        resolvedName = p.name();
                        break;
                     }
                  }
               }
            }

            List<String> applied = CloverSkills.adminApplyPreset(target, book, resolvedName);
            if (applied == null) {
               String names = String.join(", ", tree.builds().stream().map(SkillTreeDef.Preset::name).toList());
               ((CommandSourceStack)ctx.getSource())
                  .sendFailure(Component.translatable("blockclover.command.skill.unknown_preset", new Object[]{presetName, book, names}));
               return 0;
            } else {
               String finalName = resolvedName;
               ((CommandSourceStack)ctx.getSource())
                  .sendSuccess(
                     () -> Component.translatable("blockclover.command.skill.preset_ok", new Object[]{finalName, target.getDisplayName(), book, applied.size()}),
                     false
                  );
               return 1;
            }
         }
      }
   }

   private static int toggle(CommandContext<CommandSourceStack> ctx, Boolean value) throws CommandSyntaxException {
      CloverSkills.setRuntimeOverride(value);
      CloverSkills.syncAllOnline(((CommandSourceStack)ctx.getSource()).getServer());
      String state = CloverSkills.enabled() ? "ON" : "OFF";
      String mode = value == null ? "config default" : "override";
      BlockClover.LOGGER.info("Skill trees switched {} ({})", state, mode);
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.literal("Skill trees: " + state + " (" + mode + ")"), false);
      return 1;
   }
}
