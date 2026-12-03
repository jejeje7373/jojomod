package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

public class AboutSpecCommand {
   private static final Component newLine = Component.literal("\n");

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("spec")
            .then(((LiteralArgumentBuilder)Commands.literal("about").requires(JPerms.SPEC_ABOUT.require())).executes(AboutSpecCommand::run))
      );
   }

   public static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
      JSpec<?, ?> spec = JUtils.getSpec(player);
      if (spec == null) {
         player.displayClientMessage(Component.translatable("jcraft.commands.error.nospec"), false);
         return 0;
      } else {
         SpecType specType = spec.getType();
         SpecData data = spec.getSpecData();
         MutableComponent text = Component.empty();
         text.append(
            Component.empty().append(Component.literal("Name: ")).append(data.getName().copy().withStyle(ChatFormatting.YELLOW)).append(newLine)
         );
         text.append(data.getDescription().copy().withStyle(ChatFormatting.GREEN));
         text.append(Component.empty().append(newLine).append(newLine));
         MutableComponent moves = Component.empty()
            .append(Component.literal("MOVES:").withStyle(ChatFormatting.DARK_GREEN))
            .append(Component.literal("\n"));
         MoveMap<?, ?> moveMap = spec.getMoveMap();

         for (MoveClass type : MoveClass.values()) {
            for (MoveMap.Entry<?, ?> entry : moveMap.getEntries(type)) {
               AboutStandCommand.appendMove(entry, moves, Component.literal("● ").withStyle(ChatFormatting.GREEN), false);
               if (entry.getCrouchingVariant() != null) {
                  AboutStandCommand.appendMove(
                     entry.getCrouchingVariant(), moves, Component.literal("  ● CROUCHING ").withStyle(ChatFormatting.DARK_AQUA), true
                  );
               }

               if (entry.getAerialVariant() != null) {
                  AboutStandCommand.appendMove(entry.getAerialVariant(), moves, Component.literal("  ● AERIAL ").withStyle(ChatFormatting.GOLD), true);
               }
            }
         }

         text.append(moves);
         text.append(Component.literal("\n"));
         text.append(data.getDetails());
         player.sendSystemMessage(text);
         return 1;
      }
   }
}
