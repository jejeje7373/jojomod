package com.blockclover.client.character;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Arrays;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

final class CharacterRenderCommand {
   private CharacterRenderCommand() {
   }

   static void register(RegisterClientCommandsEvent event) {
      event.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("clover_render")
                     .executes(
                        context -> {
                           ((CommandSourceStack)context.getSource())
                              .sendSuccess(() -> Component.translatable("blockclover.command.render.mode", new Object[]{CharacterRenderMode.get().id()}), false);
                           ((CommandSourceStack)context.getSource())
                              .sendSuccess(() -> Component.translatable("blockclover.command.render.path", new Object[]{CharacterRenderPath.get().id()}), false);
                           return 1;
                        }
                     ))
                  .then(
                     Commands.literal("path")
                        .then(
                           Commands.argument("path", StringArgumentType.word())
                              .suggests(
                                 (context, builder) -> SharedSuggestionProvider.suggest(
                                    Arrays.stream(CharacterRenderPath.values()).map(CharacterRenderPath::id), builder
                                 )
                              )
                              .executes(context -> {
                                 String id = StringArgumentType.getString(context, "path");
                                 CharacterRenderPath path = CharacterRenderPath.parse(id);
                                 CommandSourceStack source = (CommandSourceStack)context.getSource();
                                 if (path == null) {
                                    source.sendFailure(Component.translatable("blockclover.command.render.unknown_path", new Object[]{id}));
                                    return 0;
                                 } else {
                                    CharacterRenderPath.set(path);
                                    source.sendSuccess(() -> Component.translatable("blockclover.command.render.path", new Object[]{path.id()}), false);
                                    return 1;
                                 }
                              })
                        )
                  ))
               .then(
                  Commands.literal("mode")
                     .then(
                        Commands.argument("mode", StringArgumentType.word())
                           .suggests(
                              (context, builder) -> SharedSuggestionProvider.suggest(
                                 Arrays.stream(CharacterRenderMode.values()).map(CharacterRenderMode::id), builder
                              )
                           )
                           .executes(context -> {
                              String id = StringArgumentType.getString(context, "mode");
                              CharacterRenderMode mode = CharacterRenderMode.parse(id);
                              CommandSourceStack source = (CommandSourceStack)context.getSource();
                              if (mode == null) {
                                 source.sendFailure(Component.translatable("blockclover.command.render.unknown", new Object[]{id}));
                                 return 0;
                              } else {
                                 CharacterRenderMode.set(mode);
                                 source.sendSuccess(() -> Component.translatable("blockclover.command.render.mode", new Object[]{mode.id()}), false);
                                 return 1;
                              }
                           })
                     )
               )
         );
   }
}
