package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.TomeBindingSource;
import com.blockclover.relic.net.TomeBindingPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientTomeBinding {
   private static final long FORGET_AFTER = 300L;
   private static final Map<ClientTomeBinding.Key, TomeBindingPayload> STATES = new HashMap<>();

   private ClientTomeBinding() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(TomeBindingPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            STATES.clear();
         }
      });
   }

   @Nullable
   public static TomeBindingPayload state(int caster, long castStart) {
      return STATES.get(new ClientTomeBinding.Key(caster, castStart));
   }

   public static boolean hasTail(int caster, long castStart) {
      TomeBindingPayload p = state(caster, castStart);
      if (p == null || p.gone()) {
         return false;
      } else if (p.chains().isEmpty() && p.finishedAt() < 0) {
         ClientLevel level = Minecraft.getInstance().level;
         return level != null && level.getGameTime() - castStart >= p.slamTick();
      } else {
         return true;
      }
   }

   private static void receive(TomeBindingPayload p) {
      ClientTomeBinding.Key key = new ClientTomeBinding.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         TomeBindingSource.drop(p.caster(), p.castStart());
      } else {
         STATES.put(key, p);
         TomeBindingSource.sync(p);
      }
   }

   private static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level == null) {
            STATES.clear();
         } else {
            long now = level.getGameTime();
            STATES.values().removeIf(p -> now - p.castStart() > 300L);
            STATES.values().forEach(TomeBindingSource::sync);
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
