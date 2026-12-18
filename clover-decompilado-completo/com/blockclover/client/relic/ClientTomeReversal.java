package com.blockclover.client.relic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.magic.vfx.TomeReversalSource;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.net.TomeReversalPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientTomeReversal {
   private static final long FORGET_AFTER = 240L;
   private static final float HUM_GAIN = 0.79433F;
   private static final Map<ClientTomeReversal.Key, TomeReversalPayload> STATES = new HashMap<>();
   private static final Map<ClientTomeReversal.Key, ClientTomeReversal.HumSound> HUMS = new HashMap<>();

   private ClientTomeReversal() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(TomeReversalPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   @Nullable
   public static TomeReversalPayload state(int caster, long castStart) {
      return STATES.get(new ClientTomeReversal.Key(caster, castStart));
   }

   public static boolean hasTail(int caster, long castStart) {
      TomeReversalPayload p = state(caster, castStart);
      return p != null && !p.gone() && p.releasedAt() >= 0;
   }

   private static void receive(TomeReversalPayload p) {
      ClientTomeReversal.Key key = new ClientTomeReversal.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         stopHum(key);
         TomeReversalSource.drop(p.caster(), p.castStart());
      } else {
         STATES.put(key, p);
         if (p.eventKind() == 1) {
            startHum(key, p.caster());
         } else if (p.releasedAt() >= 0 || p.eventKind() == 2 || p.eventKind() == 3) {
            stopHum(key);
         }

         TomeReversalSource.sync(p);
      }
   }

   private static void startHum(ClientTomeReversal.Key key, int casterId) {
      stopHum(key);
      SoundEvent sound = CloverSounds.move("road/tome_rev_hum");
      if (sound != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null) {
            Entity caster = mc.level.getEntity(casterId);
            SoundSource cat = caster instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
            ClientTomeReversal.HumSound hum = new ClientTomeReversal.HumSound(sound, cat, casterId, caster);
            HUMS.put(key, hum);
            mc.getSoundManager().play(hum);
         }
      }
   }

   private static void stopHum(ClientTomeReversal.Key key) {
      ClientTomeReversal.HumSound hum = HUMS.remove(key);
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
               if (now - entry.getValue().castStart() > 240L) {
                  stopHum(entry.getKey());
                  return true;
               } else {
                  return false;
               }
            });
            STATES.values().forEach(TomeReversalSource::sync);
         }
      }
   }

   private static void clear() {
      for (ClientTomeReversal.HumSound hum : HUMS.values()) {
         hum.cancel();
      }

      HUMS.clear();
      STATES.clear();
   }

   private static final class HumSound extends AbstractTickableSoundInstance {
      private final int casterId;
      private final boolean localOwner;

      HumSound(SoundEvent sound, SoundSource category, int casterId, @Nullable Entity caster) {
         super(sound, category, SoundInstance.createUnseededRandom());
         this.casterId = casterId;
         this.localOwner = CloverLocalAudio.isLocalPlayerId(casterId);
         this.volume = 0.79433F;
         this.pitch = 1.0F;
         if (this.localOwner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         } else if (caster != null) {
            this.x = caster.getX();
            this.y = caster.getY() + 1.1;
            this.z = caster.getZ();
         }
      }

      void cancel() {
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      public void tick() {
         ClientLevel level = Minecraft.getInstance().level;
         if (level == null) {
            this.stop();
         } else {
            Entity caster = level.getEntity(this.casterId);
            if (caster != null && caster.isAlive()) {
               if (!this.localOwner) {
                  this.x = caster.getX();
                  this.y = caster.getY() + 1.1;
                  this.z = caster.getZ();
               }
            } else {
               this.stop();
            }
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
