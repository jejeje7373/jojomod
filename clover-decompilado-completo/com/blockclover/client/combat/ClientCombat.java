package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.combat.ControlLockPayload;
import com.blockclover.combat.EnemyBarPayload;
import com.blockclover.combat.TellPayload;
import com.blockclover.network.CastWavePayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

public final class ClientCombat {
   private ClientCombat() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientCombat::handlers);
      ClientControlLock.register();
      BindNotice.register(modBus);
      ClientWarnings.register();
      ClientTells.register(modBus);
      BoarDust.register(modBus);
      EnemyBars.register(modBus);
   }

   private static void handlers(RegisterClientPayloadHandlersEvent event) {
      event.register(ControlLockPayload.TYPE, (payload, context) -> ClientControlLock.receive(payload));
      event.register(CastWavePayload.TYPE, (payload, context) -> ClientCasts.wave(payload));
      event.register(TellPayload.TYPE, (payload, context) -> ClientTells.receive(payload));
      event.register(EnemyBarPayload.TYPE, (payload, context) -> EnemyBars.receive(payload));
   }
}
