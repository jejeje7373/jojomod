package net.arna.jcraft.common.events;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.minecraft.server.level.ServerPlayer;

public interface JServerPlayerInputEvent {
   Event<JServerPlayerInputEvent> EVENT = EventFactory.createEventResult(new JServerPlayerInputEvent[0]);

   EventResult onPlayerInput(ServerPlayer var1, MoveInputType var2, boolean var3, boolean var4);
}
