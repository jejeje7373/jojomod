package net.arna.jcraft.client.registry;

import com.mojang.brigadier.CommandDispatcher;
import dev.architectury.event.events.client.ClientCommandRegistrationEvent.ClientCommandSourceStack;
import net.arna.jcraft.client.command.JPoseCommand;
import net.arna.jcraft.client.command.JWikiCommand;

public interface JClientCommandRegistry {
   static void registerCommands(CommandDispatcher<ClientCommandSourceStack> dispatcher) {
      JPoseCommand.register(dispatcher);
      JWikiCommand.register(dispatcher);
   }
}
