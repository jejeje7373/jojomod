package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveCoreVfxSource;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.mixin.CastSoundChannelAccessor;
import com.blockclover.network.CastStartPayload;
import com.mojang.blaze3d.audio.Channel;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.openal.AL10;

final class CloverCastSound extends AbstractTickableSoundInstance {
   private final CastStartPayload cast;
   private final boolean magna;
   private final boolean owner;
   @Nullable
   private List<CloverMoveDef.Layer> emitters;
   private volatile float offsetSeconds;
   private volatile boolean cancelled;

   CloverCastSound(CastStartPayload cast, CloverMoveSounds.CastMaster master, SoundSource category, long now) {
      super(master.sound(), category, SoundInstance.createUnseededRandom());
      this.cast = cast;
      this.magna = CloverMagnaKit.PAGES.contains(cast.moveId());
      this.owner = CloverLocalAudio.isLocalPlayerId(cast.entityId());
      this.volume = master.gain();
      this.pitch = master.pitch();
      if (this.owner) {
         this.relative = true;
         this.attenuation = Attenuation.NONE;
      } else {
         this.x = cast.origin().x;
         this.y = cast.origin().y + 1.0;
         this.z = cast.origin().z;
      }

      this.offsetSeconds = (float)(now - cast.startTick()) / 20.0F;
   }

   void cancel() {
      this.cancelled = true;
      this.stop();
      Minecraft.getInstance().getSoundManager().stop(this);
   }

   static void onDecoded(PlaySoundSourceEvent event) {
      if (event.getSound() instanceof CloverCastSound cast) {
         seek(event, cast.cancelled, cast.offsetSeconds);
      }
   }

   static void seek(PlaySoundSourceEvent event, boolean cancelled, float seconds) {
      Channel channel = event.getChannel();
      if (cancelled) {
         channel.stop();
      } else if (!(seconds <= 0.0F)) {
         int source = ((CastSoundChannelAccessor)channel).blockclover$source();
         int buffer = AL10.alGetSourcei(source, 4105);
         if (buffer != 0) {
            int frameBytes = AL10.alGetBufferi(buffer, 8195) * AL10.alGetBufferi(buffer, 8194) / 8;
            int bytesPerSecond = frameBytes * AL10.alGetBufferi(buffer, 8193);
            if (bytesPerSecond > 0 && seconds * bytesPerSecond >= AL10.alGetBufferi(buffer, 8196)) {
               channel.stop();
            } else if (bytesPerSecond > 0) {
               AL10.alSourcef(source, 4132, seconds);
            }
         }
      }
   }

   private static boolean numbered(String id, String prefix) {
      return id.startsWith(prefix) && id.length() > prefix.length() && Character.isDigit(id.charAt(prefix.length()));
   }

   public void tick() {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && (!this.magna || level.getEntity(this.cast.entityId()) != null)) {
         double age = level.getGameTime() - this.cast.startTick();
         this.offsetSeconds = (float)(age / 20.0);
         if (!this.owner) {
            CloverActiveCasts.Cast active = CloverActiveCasts.get(this.cast.entityId(), this.cast.startTick(), this.cast.moveId());
            if (active != null && active.startTick() == this.cast.startTick() && active.source() instanceof CloverMoveCoreVfxSource visual) {
               if (this.emitters == null) {
                  this.emitters = visual.move().layers().stream().filter(l -> {
                     String s0$ = this.cast.moveId();

                     return switch (s0$) {
                        case "yuno_swift_white_hawk" -> l.id().equals("hawk") || l.id().equals("rake");
                        case "yuno_towering_tornado" -> l.id().equals("palm_wind") || l.id().equals("tornado");
                        case "yuno_wind_blades_shower" -> l.anchor().equals("path:blade");
                        case "magna_exploding_fireball" -> l.id().equals("ball") || l.id().equals("comet") || l.id().equals("plume");
                        case "magna_exploding_buckshot" -> l.id().equals("clutch") || numbered(l.id(), "shot_") || numbered(l.id(), "pop_");
                        case "magna_flame_rope_binding" -> l.id().equals("knot") || l.id().equals("link_20") || l.id().equals("coil");
                        case "magna_grand_slam" -> l.id().equals("bat") || l.id().equals("drive") || l.id().equals("slam");
                        case "magna_prison_kill_buckshot" -> l.id().equals("charge") || numbered(l.id(), "seeker_") || l.id().equals("cage");
                        default -> false;
                     };
                  }).toList();
               }

               if (visual.env() instanceof CloverCastRig rig) {
                  rig.beginFrame();
               }

               double lx = 0.0;
               double ly = 0.0;
               double lz = 0.0;
               int count = 0;

               for (CloverMoveDef.Layer layer : this.emitters) {
                  if (!(age < layer.start())
                     && (!this.magna || !(age >= layer.end()))
                     && (!layer.id().equals("bat") && !layer.id().equals("charge") || !(age >= visual.move().beat("travel")))
                     && (!layer.id().equals("link_20") || !(age >= 31.0))
                     && (!layer.id().startsWith("seeker_") || !(age >= visual.move().beat("impact")))
                     && (!layer.id().equals("hawk") || !(age >= visual.move().beat("impact")))
                     && (!layer.id().equals("palm_wind") || !(age >= visual.move().beat("travel")))) {
                     double[] pos = CloverMoveCore.positionAt(visual.move(), layer, Math.min(age, layer.end()), visual.env(), visual.motion());
                     if (pos != null) {
                        lx += pos[0];
                        ly += pos[1];
                        lz += pos[2];
                        count++;
                     }
                  }
               }

               if (count > 0) {
                  CastStartPayload aim = ClientCasts.current(this.cast.entityId(), this.cast.startTick(), this.cast.moveId());
                  CloverMoveSpace space = aim == null
                     ? new CloverMoveSpace(active.x(), active.groundY(), active.z(), active.yaw())
                     : new CloverMoveSpace(aim.origin().x, aim.groundY(), aim.origin().z, aim.yaw());
                  double[] world = space.toWorld(new double[]{lx / count, ly / count, lz / count});
                  this.x = world[0];
                  this.y = world[1];
                  this.z = world[2];
               }
            }
         }
      } else {
         this.stop();
      }
   }
}
