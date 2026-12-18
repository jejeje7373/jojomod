package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.TomeConfinementSource;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.net.TomeConfinementPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientTomeConfinement {
   private static final long FORGET_AFTER = 420L;
   private static final float HUM_GAIN = 0.65313F;
   private static final Map<ClientTomeConfinement.Key, TomeConfinementPayload> STATES = new HashMap<>();
   private static final Map<ClientTomeConfinement.Key, ClientTomeConfinement.ArenaHum> HUMS = new HashMap<>();

   private ClientTomeConfinement() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(TomeConfinementPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   @Nullable
   public static TomeConfinementPayload state(int caster, long castStart) {
      return STATES.get(new ClientTomeConfinement.Key(caster, castStart));
   }

   public static boolean hasTail(int caster, long castStart) {
      TomeConfinementPayload p = state(caster, castStart);
      return p != null && !p.gone() && p.eventKind() >= 1;
   }

   private static void receive(TomeConfinementPayload p) {
      ClientTomeConfinement.Key key = new ClientTomeConfinement.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         stopHum(key);
         TomeConfinementSource.drop(p.caster(), p.castStart());
      } else {
         STATES.put(key, p);
         if (p.eventKind() == 1) {
            startHum(key, p.centerX(), p.centerY() + 1.5, p.centerZ());
         } else if (p.eventKind() == 4) {
            stopHum(key);
         }

         TomeConfinementSource.sync(p);
      }
   }

   private static void startHum(ClientTomeConfinement.Key key, double x, double y, double z) {
      stopHum(key);
      SoundEvent sound = CloverSounds.move("road/tome_conf_hum");
      if (sound != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null) {
            ClientTomeConfinement.ArenaHum hum = new ClientTomeConfinement.ArenaHum(sound, x, y, z);
            HUMS.put(key, hum);
            mc.getSoundManager().play(hum);
         }
      }
   }

   private static void stopHum(ClientTomeConfinement.Key key) {
      ClientTomeConfinement.ArenaHum hum = HUMS.remove(key);
      if (hum != null) {
         hum.cancel();
      }
   }

   private static void tick() {
      if (!STATES.isEmpty() || !HUMS.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level == null) {
            clear();
         } else {
            long now = level.getGameTime();
            STATES.entrySet().removeIf(entry -> {
               if (now - entry.getValue().castStart() > 420L) {
                  stopHum(entry.getKey());
                  return true;
               } else {
                  return false;
               }
            });
            STATES.values().forEach(TomeConfinementSource::sync);
         }
      }
   }

   private static void clear() {
      for (ClientTomeConfinement.ArenaHum hum : HUMS.values()) {
         hum.cancel();
      }

      HUMS.clear();
      STATES.clear();
   }

   private static final class ArenaHum extends AbstractTickableSoundInstance {
      ArenaHum(SoundEvent sound, double x, double y, double z) {
         super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.x = x;
         this.y = y;
         this.z = z;
         this.volume = 0.65313F;
         this.pitch = 1.0F;
         this.looping = true;
      }

      void cancel() {
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      public void tick() {
         if (Minecraft.getInstance().level == null) {
            this.stop();
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
