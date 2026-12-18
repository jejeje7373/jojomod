package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveCoreVfxSource;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.magic.vfx.CloverYunoShowerSource;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverYunoScore;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientYunoSound {
   private static final String SPIRIT = "yuno_spirit_dive";
   private static final LinkedHashMap<ClientYunoSound.CastKey, ClientYunoSound.Attack> ATTACKS = new LinkedHashMap<>();
   private static final Map<Integer, ClientYunoSound.Phase> MODES = new HashMap<>();
   @Nullable
   private static ClientLevel level;

   private ClientYunoSound() {
   }

   static void register() {
      ClientCasts.addListener(cast -> {
         CloverYunoScore score = CloverYunoScore.BANK.scores().get(cast.moveId());
         if (score != null && !score.cues().isEmpty()) {
            syncLevel();
            ClientYunoSound.Attack old = ATTACKS.put(new ClientYunoSound.CastKey(cast.entityId(), cast.startTick()), new ClientYunoSound.Attack(cast, score));
            if (old != null) {
               old.stop();
            }

            if (ATTACKS.size() > 32) {
               ATTACKS.pollFirstEntry().getValue().stop();
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientYunoSound.Voice voice) {
            if (!voice.cancelled) {
               voice.decoded.incrementAndGet();
            }

            CloverCastSound.seek(e, voice.cancelled, voice.offset);
         }
      });
   }

   public static int decoded(int entityId, long start) {
      ClientYunoSound.Attack run = ATTACKS.get(new ClientYunoSound.CastKey(entityId, start));
      int count = run != null ? run.decoded.get() : 0;
      ClientYunoSound.Phase mode = MODES.get(entityId);
      return count + (mode != null && mode.start == start ? mode.decoded.get() : 0);
   }

   private static void reset(@Nullable ClientLevel next) {
      ATTACKS.values().forEach(ClientYunoSound.Attack::stop);
      MODES.values().forEach(ClientYunoSound.Phase::stop);
      ATTACKS.clear();
      MODES.clear();
      level = next;
   }

   private static void syncLevel() {
      ClientLevel current = Minecraft.getInstance().level;
      if (current != level) {
         reset(current);
      }
   }

   private static void frame() {
      syncLevel();
      Minecraft mc = Minecraft.getInstance();
      if (level != null && !mc.isPaused()) {
         double now = (float)level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         ATTACKS.values().removeIf(run -> !run.frame(now));
         MODES.entrySet()
            .removeIf(
               entryx -> {
                  ClientModes.Mode modex = ClientModes.get((Integer)entryx.getKey(), now);
                  if (modex != null
                     && modex.state().startTick() == ((ClientYunoSound.Phase)entryx.getValue()).start
                     && "yuno_spirit_dive".equals(modex.state().moveId())) {
                     return false;
                  } else {
                     ((ClientYunoSound.Phase)entryx.getValue()).stop();
                     return true;
                  }
               }
            );

         for (Entry<Integer, ClientModes.Mode> entry : ClientModes.all().entrySet()) {
            ClientModes.Mode mode = entry.getValue();
            if ("yuno_spirit_dive".equals(mode.state().moveId()) && !(now < mode.state().startTick())) {
               Entity caster = level.getEntity(entry.getKey());
               if (caster != null) {
                  ClientModes.Phase kind = mode.phase(now);
                  ClientYunoSound.Phase old = MODES.get(entry.getKey());
                  if (old != null && old.kind == kind) {
                     old.voice.update(now, caster.getEyePosition());
                  } else {
                     AtomicInteger decoded = old == null ? new AtomicInteger() : old.decoded;
                     ClientYunoSound.Voice fade = null;
                     if (old != null) {
                        if (old.kind == ClientModes.Phase.HELD && kind == ClientModes.Phase.END) {
                           fade = old.voice;
                        } else {
                           old.stop();
                        }
                     }
                     String part = switch (kind) {
                        case ACTIVATION -> "on";
                        case HELD -> "held";
                        case END -> "off";
                     };

                     double when = switch (kind) {
                        case ACTIVATION -> mode.state().startTick();
                        case HELD -> mode.state().startTick() + mode.def().mode().hold();
                        case END -> mode.state().endTick();
                     };
                     String sound = CloverYunoScore.BANK.scores().get("yuno_spirit_dive").phases().get(part);
                     ClientYunoSound.Voice voice = new ClientYunoSound.Voice(caster, sound, when, 1.0F, 1.0F, kind == ClientModes.Phase.HELD, decoded);
                     old = new ClientYunoSound.Phase(mode.state().startTick(), kind, voice, decoded, fade, when);
                     MODES.put(entry.getKey(), old);
                     voice.play(now, caster.getEyePosition());
                  }

                  if (old.fade != null && !old.fade.cancelled) {
                     old.fade.fadeOut(now, old.transition, caster.getEyePosition());
                  }
               }
            }
         }
      }
   }

   private static final class Attack {
      final CastStartPayload start;
      final List<CloverYunoScore.Cue> cues;
      final List<ClientYunoSound.Voice> voices = new ArrayList<>();
      final List<CloverYunoScore.Cue> waiting = new ArrayList<>();
      final Map<String, CloverMoveDef.Layer> layers = new HashMap<>();
      final AtomicInteger decoded = new AtomicInteger();
      CastStartPayload lastAim;
      int next;

      Attack(CastStartPayload cast, CloverYunoScore score) {
         this.start = cast;
         this.lastAim = cast;
         this.cues = score.cues();
      }

      void stop() {
         this.voices.forEach(ClientYunoSound.Voice::cancel);
      }

      boolean frame(double now) {
         CastStartPayload aimed = ClientCasts.current(this.start.entityId(), this.start.startTick(), this.start.moveId());
         Entity caster = ClientYunoSound.level.getEntity(this.start.entityId());
         CloverActiveCasts.Cast active = CloverActiveCasts.get(this.start.entityId(), this.start.startTick(), this.start.moveId());
         if (caster != null && (aimed != null || active != null)) {
            if (aimed != null) {
               this.lastAim = aimed;
            }

            double age = now - this.start.startTick();
            if (active != null && active.source() instanceof CloverMoveCoreVfxSource visual && visual.env() instanceof CloverCastRig rig) {
               rig.beginFrame();
            }

            while (this.next < this.cues.size() && this.cues.get(this.next).tick() <= age) {
               CloverYunoScore.Cue cue = this.cues.get(this.next++);
               if (cue.contact() != null) {
                  this.waiting.add(cue);
               } else {
                  String key = cue.sound();
                  if (caster instanceof CloverPerson person && person.look().equals("yuno")) {
                     if (key.equals("yuno/hawk_talon")) {
                        continue;
                     }

                     if (key.equals("yuno/tornado_land")) {
                        key = "yuno/tornado_npc_clods";
                     }
                  }

                  ClientYunoSound.Voice voice = new ClientYunoSound.Voice(
                     caster, key, this.start.startTick() + cue.tick(), cue.gain(), cue.pitch(), false, this.decoded
                  );
                  if (voice.play(now, this.position(voice, age, caster, active))) {
                     this.voices.add(voice);
                  }
               }
            }

            this.waiting
               .removeIf(
                  cuex -> {
                     int struck = -1;
                     boolean open = false;

                     for (int n : cuex.contact()) {
                        int contact = CloverYunoCrescentSource.contact(this.start.entityId(), this.start.startTick(), n);
                        if (contact == 1) {
                           struck = n;
                        } else if (contact < 0 || contact == 4 || (contact == 0 || contact == 2) && age <= cuex.contactBeat() + 3.0) {
                           open = true;
                        }
                     }

                     if (struck >= 0) {
                        ClientYunoSound.Voice voicex = new ClientYunoSound.Voice(
                           caster, cuex.sound(), Math.max(this.start.startTick() + cuex.tick(), now), cuex.gain(), cuex.pitch(), false, this.decoded
                        );
                        voicex.at = CloverYunoCrescentSource.end(this.start.entityId(), this.start.startTick(), struck);
                        if (voicex.play(now, voicex.at != null ? voicex.at : caster.getEyePosition())) {
                           this.voices.add(voicex);
                        }

                        return true;
                     } else {
                        return !open || age > cuex.contactBeat() + 12.0;
                     }
                  }
               );
            this.voices.removeIf(v -> {
               if (!v.expired(now)) {
                  return false;
               } else {
                  v.cancel();
                  return true;
               }
            });

            for (ClientYunoSound.Voice voice : this.voices) {
               voice.update(now, this.position(voice, age, caster, active));
            }

            return true;
         } else {
            this.stop();
            return false;
         }
      }

      Vec3 position(ClientYunoSound.Voice voice, double age, Entity caster, @Nullable CloverActiveCasts.Cast active) {
         if (voice.at != null) {
            return voice.at;
         } else {
            String sound = voice.name;
            if (active != null && active.source() instanceof CloverYunoShowerSource shower) {
               int index = switch (sound) {
                  case "yuno/blades_break" -> 59;
                  case "yuno/blades_close", "yuno/blades_fork", "yuno/blades_across", "yuno/blades_far" -> {
                     int launch = (int)(voice.when - this.start.startTick() - shower.travelTick());
                     yield Math.clamp((long)((3 * launch + 1) / 2), 0, 59);
                  }
                  default -> -1;
               };
               if (index >= 0) {
                  Vec3 knife = shower.knifeSoundPosition(index, age);
                  if (knife != null) {
                     return knife;
                  }
               }
            }
            String layerId = switch (sound) {
               case "yuno/hawk_dive", "yuno/hawk_wings" -> "hawk";
               case "yuno/hawk_talon" -> "rake";
               case "yuno/tornado_palm" -> "palm_wind";
               case "yuno/tornado_column", "yuno/tornado_earth", "yuno/tornado_throw", "yuno/tornado_land", "yuno/tornado_npc_clods" -> "tornado";
               default -> "";
            };
            if (sound.equals("yuno/blades_break")) {
               return this.lastAim.aim();
            } else if (layerId.isEmpty()) {
               return caster.getEyePosition();
            } else {
               if (active != null && active.source() instanceof CloverMoveCoreVfxSource visual) {
                  if (this.layers.isEmpty()) {
                     for (CloverMoveDef.Layer layer : visual.move().layers()) {
                        this.layers.put(layer.id(), layer);
                     }
                  }

                  CloverMoveDef.Layer layer = this.layers.get(layerId);
                  if (layer != null && age >= layer.start()) {
                     double[] local = CloverMoveCore.positionAt(visual.move(), layer, Math.min(age, layer.end()), visual.env(), visual.motion());
                     if (local == null && "tornado".equals(layerId)) {
                        CloverMoveDef.Layer wide = this.layers.get("yw_wide_tornado");
                        if (wide != null && age >= wide.start()) {
                           local = CloverMoveCore.positionAt(visual.move(), wide, Math.min(age, wide.end()), visual.env(), visual.motion());
                        }
                     }

                     if (local != null) {
                        CloverMoveSpace space = new CloverMoveSpace(
                           this.lastAim.origin().x, this.lastAim.groundY(), this.lastAim.origin().z, this.lastAim.yaw()
                        );
                        double[] world = space.toWorld(local);
                        return new Vec3(world[0], world[1], world[2]);
                     }
                  }
               }

               return !layerId.equals("rake") && !layerId.equals("tornado") ? caster.getEyePosition() : this.lastAim.aim();
            }
         }
      }
   }

   private record CastKey(int entity, long tick) {
   }

   private record Phase(
      long start, ClientModes.Phase kind, ClientYunoSound.Voice voice, AtomicInteger decoded, @Nullable ClientYunoSound.Voice fade, double transition
   ) {
      void stop() {
         this.voice.cancel();
         if (this.fade != null && !this.fade.cancelled) {
            this.fade.cancel();
         }
      }
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final String name;
      final double when;
      final double seconds;
      final AtomicInteger decoded;
      final boolean owner;
      volatile float offset;
      volatile boolean cancelled;
      @Nullable
      Vec3 at;

      Voice(Entity caster, String sound, double when, float gain, float rate, boolean loop, AtomicInteger decoded) {
         super(CloverSounds.move(sound), caster instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
         this.name = sound;
         this.when = when;
         this.decoded = decoded;
         this.owner = CloverLocalAudio.isLocalPlayer(caster);
         this.seconds = CloverYunoScore.BANK.clips().get(sound).seconds();
         this.volume = gain;
         this.pitch = rate;
         this.looping = loop;
         if (this.owner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         }
      }

      boolean expired(double now) {
         return !this.looping && (now - this.when) * this.pitch >= this.seconds * 20.0;
      }

      boolean play(double now, Vec3 at) {
         if (this.expired(now)) {
            return false;
         } else {
            this.update(now, at);
            Minecraft.getInstance().getSoundManager().play(this);
            return true;
         }
      }

      void update(double now, Vec3 at) {
         double s = Math.max(0.0, now - this.when) * this.pitch / 20.0;
         this.offset = (float)(this.looping ? s % this.seconds : s);
         if (!this.owner) {
            this.x = at.x;
            this.y = at.y;
            this.z = at.z;
         }
      }

      void cancel() {
         this.cancelled = true;
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      void fadeOut(double now, double start, Vec3 at) {
         this.volume = (float)Math.clamp(1.0 - (now - start) / 1.2, 0.0, 1.0);
         if (this.volume <= 0.0F) {
            this.cancel();
         } else {
            this.update(now, at);
         }
      }

      public void tick() {
      }
   }
}
