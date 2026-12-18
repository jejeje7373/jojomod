package com.blockclover.client.magic.anim;

import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.magic.CloverCastCommit;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import net.minecraft.world.entity.LivingEntity;

final class CloverCastRecovery {
   private CloverCastRecovery() {
   }

   static double release(LivingEntity entity, CastStartPayload cast, double now) {
      String id = cast.moveId();
      if (CloverHeathKit.page(id) != null && CloverHeathStatus.of(entity).stunEnd() > now) {
         return Double.POSITIVE_INFINITY;
      } else if (id.equals("lotus_bustling_lazy_vehicle") && CloverLotusStatus.of(entity).riding()) {
         return Double.POSITIVE_INFINITY;
      } else {
         CloverSekkeKit.Page sekke = CloverSekkeKit.page(id);
         if (sekke != null && sekke.ride() != null) {
            for (CloverSekkeEventPayload event : ClientSekkeEffects.events(cast.entityId(), cast.startTick())) {
               if (event.event().equals("land")) {
                  return event.tick() - cast.startTick();
               }
            }

            return Double.POSITIVE_INFINITY;
         } else if (!id.equals("mars_nemean_armor") && !id.equals("mars_laevateinn") && !id.equals("mars_heavy_armored_titan")) {
            CloverMimosaKit.Page mimosa = CloverMimosaKit.page(id);
            if (mimosa != null) {
               ClientMimosaEffects.Events events = ClientMimosaEffects.events(cast.entityId(), cast.startTick(), id);
               if (id.equals("mimosa_dream_healing_flower_basket") && events.last("place") != null) {
                  return mimosa.castAt();
               }

               if (id.equals("mimosa_dream_healing_flower_basket") || id.equals("mimosa_healing_flower_touch")) {
                  CloverMimosaEventPayload end = events.ended();
                  return end == null ? Double.POSITIVE_INFINITY : end.tick() - cast.startTick();
               }
            }

            if (id.equals("yuno_wind_blades_shower")) {
               ClientModes.Mode mode = ClientModes.get(cast.entityId(), now);
               CloverGrimoires.Move move = CloverGrimoires.move(id);
               if (move != null && mode != null && mode.state().moveId().equals("yuno_spirit_dive")) {
                  return move.endTick();
               }
            }

            return CloverCastCommit.ticks(id, CloverPlayerAnimations.rig(cast));
         } else {
            ClientMarsEffects.Run run = ClientMarsEffects.run(cast.entityId(), cast.startTick(), id);
            return run != null && run.off != null ? run.off.tick() - cast.startTick() : Double.POSITIVE_INFINITY;
         }
      }
   }
}
