package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.Action;

public class JCraftHelpCommand {
   private static final Style trelloStyle = Style.EMPTY
      .withColor(ChatFormatting.BLUE)
      .withUnderlined(true)
      .withClickEvent(new ClickEvent(Action.OPEN_URL, "https://trello.com/b/B5Q7ZthB/jcraft-eyes-of-ender-community-trello"));

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("jcraft")
            .then(((LiteralArgumentBuilder)Commands.literal("help").requires(JPerms.HELP.require())).executes(JCraftHelpCommand::run))
      );
   }

   public static int run(CommandContext<CommandSourceStack> ctx) {
      ((CommandSourceStack)ctx.getSource())
         .sendSuccess(
            () -> Component.literal(
                  "§c/stand about§r\nDisplays all relevant Stand information, if your stand is SUMMONED\n§c/stand set§r\nSets your stand (and optionally skin)\n§c/stand clear§r\nClears your stand (also see /stand set ? NONE\n§c/stand skin§r\nSets your stand's skin (0-3)\n§c/stand block§r\nMakes the target block or unblock with their stand\n§c/spec about§r\nDisplays all relevant Spec information\n§c/spec clear§r\nClears your current spec\n§c/spec reset§r\nResets spec data\n§c/spec set§r\nSets your spec\n§c/spec unlock§r\nFully progresses your current spec (only if it has a progression system)\n§c/attack§r\nCauses targets to start a spec/stand attack, which IGNORES COOLDOWNS\n§c/framedata§r\nDisplays information about moves your stand or spec did after starting the command\n§c/jgravity§r\nSets your gravity direction\n§c/jwiki§r\nSends a link to the OFFICIAL Jcraft:EoE Wiki\n"
               ),
            false
         );
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.translatable("jcraft.trello.link").withStyle(trelloStyle), false);
      return 1;
   }
}
