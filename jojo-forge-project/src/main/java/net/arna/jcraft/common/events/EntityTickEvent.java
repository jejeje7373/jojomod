package net.arna.jcraft.common.events;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.events.common.TickEvent;

public interface EntityTickEvent<T> {
   Event<EntityTickEvent.Entity> ENTITY_PRE = EventFactory.createLoop(new EntityTickEvent.Entity[0]);

   void tick(T var1);

   public interface Entity extends TickEvent<net.minecraft.world.entity.Entity> {
   }
}
