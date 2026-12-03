package net.arna.jcraft.common.events;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;

public interface JEntityEvents {
   Event<JEntityEvents.PostAdd> POST_ADD = EventFactory.createEventResult(new JEntityEvents.PostAdd[0]);
   Event<JEntityEvents.Remove> REMOVE = EventFactory.createEventResult(new JEntityEvents.Remove[0]);

   public interface PostAdd {
      EventResult add(Entity var1, boolean var2);
   }

   public interface Remove {
      void remove(Entity var1, RemovalReason var2);
   }
}
