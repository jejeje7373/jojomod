package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.qa.scenario.HeathSkillQaDriver;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverHeathScore;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientHeathEffects {
   private static final int MAX_RUNS = 64;
   private static final Map<ClientHeathEffects.Key, ClientHeathEffects.Run> RUNS = new LinkedHashMap<>();
   private static ClientLevel level;

   private ClientHeathEffects() {
   }

   public static void register(IEventBus bus) {
      HeathSkillQaDriver.register();
      bus.addListener(RegisterClientPayloadHandlersEvent.class, e -> e.register(CloverHeathEventPayload.TYPE, (p, context) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(ComputeFovModifierEvent.class, ClientHeathEffects::onComputeFov);
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientHeathEffects.Voice v) {
            if (!v.cancelled) {
               v.run.decoded.incrementAndGet();
               v.run.audible.add(v.play.cue.sound());
            }

            CloverCastSound.seek(e, v.cancelled, v.offset);
         }
      });
   }

   public static List<CloverHeathEventPayload> events(int caster, long start) {
      ClientHeathEffects.Run run = RUNS.get(new ClientHeathEffects.Key(caster, start));
      return run == null ? List.of() : run.view;
   }

   public static int decodedCues(int caster, long start) {
      ClientHeathEffects.Run run = RUNS.get(new ClientHeathEffects.Key(caster, start));
      return run == null ? 0 : run.decoded.get();
   }

   public static int submittedCues(int caster, long start) {
      ClientHeathEffects.Run run = RUNS.get(new ClientHeathEffects.Key(caster, start));
      return run == null ? 0 : run.submitted;
   }

   public static boolean decoded(int caster, long start, String sound) {
      ClientHeathEffects.Run run = RUNS.get(new ClientHeathEffects.Key(caster, start));
      return run != null && run.audible.contains(sound);
   }

   @Nullable
   public static Vec3 playedPos(int caster, long start, String sound) {
      ClientHeathEffects.Run run = RUNS.get(new ClientHeathEffects.Key(caster, start));
      return run == null ? null : run.playedPos.get(sound);
   }

   public static void receive(CloverHeathEventPayload e) {
      ClientLevel world = Minecraft.getInstance().level;
      if (world != level) {
         reset(world);
      }

      List<CloverHeathScore.Cue> score = CloverHeathScore.BANK.scores().getOrDefault(e.move(), List.of());
      if (level != null && level.getGameTime() - e.start() <= 200L) {
         ClientHeathEffects.Run run = RUNS.computeIfAbsent(new ClientHeathEffects.Key(e.casterId(), e.start()), k -> new ClientHeathEffects.Run());

         while (RUNS.size() > 64) {
            Entry<ClientHeathEffects.Key, ClientHeathEffects.Run> oldest = RUNS.entrySet().iterator().next();
            oldest.getValue().silence();
            RUNS.remove(oldest.getKey());
         }

         if (!run.history.contains(e)) {
            boolean shorterFreeze = e.event().equals("freeze")
               && run.history.stream().anyMatch(first -> first.event().equals("freeze") && first.targetId() == e.targetId());
            run.history.add(e);
            if (e.event().equals("cast") || e.event().equals("cancel")) {
               ClientCasts.heath(e);
            }

            if (e.event().equals("cancel")) {
               run.cancelled = true;
               run.silence();
            } else if (!run.cancelled) {
               if (e.event().equals("cast")) {
                  CloverHeathKit.Page page = CloverHeathKit.page(e.move());
                  run.liveAim = page != null && page.aimLive() != null;
                  run.livePos = e.pos();
                  run.liveOrigin = e.origin();
               } else if (e.event().equals("aim") || e.event().equals("lock")) {
                  run.livePos = e.pos();
                  run.liveOrigin = e.origin();

                  for (ClientHeathEffects.Play p : run.pending) {
                     if (p.cue.trigger().equals("cast")) {
                        if (p.cue.anchor().equals("ground")) {
                           p.pos = e.pos();
                        } else if (p.cue.anchor().equals("origin")) {
                           p.pos = e.origin();
                        }
                     }
                  }

                  if (e.event().equals("aim")) {
                     return;
                  }
               }

               if (shorterFreeze) {
                  run.pending.removeIf(px -> px.target == e.targetId() && px.cue.trigger().equals("freeze") && px.tick >= e.value());
               } else {
                  String trigger = e.event();
                  if (trigger.equals("intercept")) {
                     trigger = trigger + run.interceptions++ % 2;
                  }

                  if (!trigger.equals("release") || e.value() != 0.0) {
                     if (trigger.equals("thaw")) {
                        run.pending.removeIf(px -> px.target == e.targetId() && px.cue.trigger().equals("freeze"));
                     }

                     double base = trigger.equals("cast") ? e.start() : e.tick();
                     if (trigger.equals("impact") || trigger.equals("launch")) {
                        base += e.value();
                     }

                     for (CloverHeathScore.Cue cue : score) {
                        if (cue.trigger().equals(trigger)) {
                           double tick = base + cue.offset();
                           if (!trigger.equals("freeze") || !(tick >= e.value())) {
                              double end = tick + CloverHeathScore.BANK.clips().get(cue.sound()).ticks();
                              if (!(end <= level.getGameTime())) {
                                 String var15 = cue.anchor();

                                 Vec3 position = switch (var15) {
                                    case "owner", "origin" -> e.origin();
                                    case "wall" -> e.origin().add(Vec3.directionFromRotation(0.0F, e.yaw()).scale(2.2));
                                    default -> e.pos();
                                 };
                                 run.pending.add(new ClientHeathEffects.Play(cue, e.targetId(), tick, end, position));
                                 run.times.computeIfAbsent(cue, k -> new ArrayList<>()).add(tick);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused()) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double now = (float)level.getGameTime() + partial;
         RUNS.entrySet().removeIf(entry -> {
            ClientHeathEffects.Run run = entry.getValue();
            Entity caster = level.getEntity(entry.getKey().caster);
            Vec3 owner = caster == null ? null : caster.getEyePosition(partial);
            run.voices.removeIf(v -> {
               if (now >= v.play.end) {
                  v.cancel();
                  return true;
               } else {
                  v.update(now, owner);
                  return false;
               }
            });
            boolean localOwner = CloverLocalAudio.isLocalPlayerId(entry.getKey().caster);
            run.pending.removeIf(p -> {
               if (now < p.tick) {
                  return false;
               } else {
                  if (now < p.end) {
                     ClientHeathEffects.Voice voice = new ClientHeathEffects.Voice(run, p, localOwner);
                     voice.update(now, owner);
                     run.voices.add(voice);
                     run.submitted++;
                     mc.getSoundManager().play(voice);
                  }

                  return true;
               }
            });
            return now - entry.getKey().start > 200.0 && run.voices.isEmpty() && run.pending.isEmpty();
         });
      }
   }

   private static void reset(ClientLevel next) {
      RUNS.values().forEach(ClientHeathEffects.Run::silence);
      RUNS.clear();
      level = next;
   }

   static void conceal(int owner) {
      RUNS.entrySet().removeIf(entry -> {
         if (entry.getKey().caster() != owner) {
            return false;
         } else {
            entry.getValue().silence();
            return true;
         }
      });
   }

   private static void onComputeFov(ComputeFovModifierEvent event) {
      Player player = event.getPlayer();
      CloverHeathStatus status = CloverHeathStatus.of(player);
      if (!(status.castSpeed() >= 1.0F)) {
         long now = player.level().getGameTime();
         if (status.frozenEnd() <= now && status.stunEnd() <= now) {
            AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attr != null) {
               AttributeModifier mod = attr.getModifier(CloverHeathCombat.SPEED);
               if (mod != null && !(mod.amount() >= 0.0)) {
                  float walk = player.getAbilities().getWalkingSpeed();
                  if (!(walk <= 1.0E-6F)) {
                     double actualSpeed = attr.getValue();
                     double base = attr.getBaseValue();

                     for (AttributeModifier m : attr.getModifiers()) {
                        if (m.operation() == Operation.ADD_VALUE) {
                           base += m.amount();
                        }
                     }

                     double addBase = 0.0;

                     for (AttributeModifier mx : attr.getModifiers()) {
                        if (mx.operation() == Operation.ADD_MULTIPLIED_BASE) {
                           addBase += mx.amount();
                        }
                     }

                     double speedNoHeath = base * (1.0 + addBase);

                     for (AttributeModifier mxx : attr.getModifiers()) {
                        if (mxx.operation() == Operation.ADD_MULTIPLIED_TOTAL && !mxx.id().equals(CloverHeathCombat.SPEED)) {
                           speedNoHeath *= 1.0 + mxx.amount();
                        }
                     }

                     double frostSlow = status.frost() > 0 && now < status.frostEnd() ? status.frost() * CloverHeathKit.DATA.rime().slow() : 0.0;
                     double targetSpeed = Math.max(0.0, speedNoHeath * Math.max(0.0, 1.0 - frostSlow));
                     double ratioWith = (actualSpeed / walk + 1.0) / 2.0;
                     double ratioWithout = (targetSpeed / walk + 1.0) / 2.0;
                     if (ratioWith > 1.0E-4 && ratioWithout > ratioWith) {
                        float fixedRaw = (float)(event.getFovModifier() * (ratioWithout / ratioWith));
                        event.setNewFovModifier(Mth.lerp(event.getFovScale(), 1.0F, fixedRaw));
                     }
                  }
               }
            }
         }
      }
   }

   private record Key(int caster, long start) {
   }

   private static final class Play {
      final CloverHeathScore.Cue cue;
      final int target;
      final double tick;
      final double end;
      Vec3 pos;

      Play(CloverHeathScore.Cue cue, int target, double tick, double end, Vec3 pos) {
         this.cue = cue;
         this.target = target;
         this.tick = tick;
         this.end = end;
         this.pos = pos;
      }
   }

   private static final class Run {
      final List<CloverHeathEventPayload> history = new ArrayList<>();
      final List<CloverHeathEventPayload> view = Collections.unmodifiableList(this.history);
      final List<ClientHeathEffects.Play> pending = new ArrayList<>();
      final List<ClientHeathEffects.Voice> voices = new ArrayList<>();
      final Map<CloverHeathScore.Cue, List<Double>> times = new HashMap<>();
      final AtomicInteger decoded = new AtomicInteger();
      final Set<String> audible = ConcurrentHashMap.newKeySet();
      final Map<String, Vec3> playedPos = new ConcurrentHashMap<>();
      boolean liveAim;
      Vec3 livePos;
      Vec3 liveOrigin;
      boolean cancelled;
      int interceptions;
      int submitted;

      void silence() {
         this.pending.clear();
         this.voices.forEach(ClientHeathEffects.Voice::cancel);
         this.voices.clear();
      }
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final ClientHeathEffects.Play play;
      final ClientHeathEffects.Run run;
      final boolean localOwner;
      int knownTriggers;
      volatile float offset;
      volatile boolean cancelled;

      Voice(ClientHeathEffects.Run run, ClientHeathEffects.Play play, boolean localOwner) {
         super(CloverSounds.move(play.cue.sound()), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.run = run;
         this.play = play;
         this.localOwner = localOwner;
         if (localOwner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         }
      }

      void update(double now, Vec3 owner) {
         this.offset = (float)Math.max(0.0, (now - this.play.tick) / 20.0);
         List<Double> times = this.run.times.get(this.play.cue);
         if (this.knownTriggers != times.size()) {
            int nearby = 0;

            for (double at : times) {
               if (Math.abs(at - this.play.tick) <= 3.0) {
                  nearby++;
               }
            }

            this.volume = this.play.cue.gain() / Math.max(1, nearby);
            this.knownTriggers = times.size();
         }

         String var10 = this.play.cue.anchor();

         Vec3 atx = switch (var10) {
            case "owner" -> owner != null ? owner : this.play.pos;
            case "ground" -> this.run.liveAim && this.play.cue.trigger().equals("cast") && this.run.livePos != null ? this.run.livePos : this.play.pos;
            case "origin" -> this.run.liveAim && this.play.cue.trigger().equals("cast") && this.run.liveOrigin != null ? this.run.liveOrigin : this.play.pos;
            default -> this.play.pos;
         };
         this.run.playedPos.put(this.play.cue.sound(), atx);
         if (!this.localOwner) {
            this.x = atx.x;
            this.y = atx.y;
            this.z = atx.z;
         }
      }

      void cancel() {
         this.cancelled = true;
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      public void tick() {
      }
   }
}
