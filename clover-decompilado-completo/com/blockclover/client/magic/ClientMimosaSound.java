package com.blockclover.client.magic;

import com.blockclover.audio.CloverLocalAudioRules;
import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.qa.scenario.MimosaSkillQaDriver;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverMimosaScore;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.SkillCueState;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.jspecify.annotations.Nullable;

public final class ClientMimosaSound {
   private static final String TOUCH = "mimosa_healing_flower_touch";
   private static final String BASKET = "mimosa_dream_healing_flower_basket";
   private static final String ROBE = "mimosa_princess_healing_flower_robe";
   private static final String GUIDEPOST = "mimosa_magic_flower_guidepost";
   private static final long UNSET = Long.MAX_VALUE;
   private static final Map<ClientMimosaSound.Key, ClientMimosaSound.Cast> CASTS = new HashMap<>();
   @Nullable
   private static ClientLevel level;
   private static int pageIndex;

   private ClientMimosaSound() {
   }

   static void register() {
      MimosaSkillQaDriver.register();
      ClientCasts.addListener(ClientMimosaSound::start);
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, e -> {
         if (level != null && e.getLevel() == level) {
            CASTS.values().removeIf(c -> c.key.caster == e.getEntity().getId() && c.ownerLeft());
         }
      });
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientMimosaSound.Voice voice) {
            CloverCastSound.seek(e, voice.cancelled, voice.offset);
         }
      });
   }

   private static void reset(@Nullable ClientLevel next) {
      CASTS.values().forEach(ClientMimosaSound.Cast::dispose);
      CASTS.clear();
      pageIndex = 0;
      level = next;
   }

   @Nullable
   private static ClientMimosaSound.Cast cast(int id, String move, long start, Vec3 origin) {
      ClientLevel current = Minecraft.getInstance().level;
      if (level != current) {
         reset(current);
      }

      CloverMimosaScore score = CloverMimosaScore.BANK.scores().get(move);
      if (level != null && score != null) {
         ClientMimosaSound.Key key = new ClientMimosaSound.Key(id, move, start);
         return CASTS.computeIfAbsent(key, k -> new ClientMimosaSound.Cast(k, score, origin));
      } else {
         return null;
      }
   }

   private static void start(CastStartPayload p) {
      ClientMimosaSound.Cast state = cast(p.entityId(), p.moveId(), p.startTick(), p.origin());
      if (state != null && !state.focusKnown) {
         if ("mimosa_magic_flower_guidepost".equals(p.moveId())) {
            List<Double> d = CloverMimosaKit.guidepostOffset();
            CloverMoveSpace space = new CloverMoveSpace(p.origin().x, p.origin().y, p.origin().z, p.yaw());
            double[] seed = space.toWorld(new double[]{d.get(0), d.get(1), d.get(2)});
            state.focus = new Vec3(seed[0], seed[1], seed[2]);
         } else if ("mimosa_flower_of_truth".equals(p.moveId())) {
            state.focus = new Vec3(p.aim().x, p.groundY(), p.aim().z);
         }
      }
   }

   static void mode(ModeStatePayload p) {
      if ("mimosa_princess_healing_flower_robe".equals(p.moveId())) {
         ClientMimosaSound.Cast c = cast(p.entityId(), p.moveId(), p.startTick(), p.origin());
         if (c != null && !p.held()) {
            if (!p.stopped()) {
               c.end = Math.min(c.end, p.endTick());
            } else if (c.end == Long.MAX_VALUE) {
               c.end = level.getGameTime();
            }
         }
      }
   }

   public static void accept(CloverMimosaEventPayload p) {
      String c = p.event();
      switch (c) {
         case "place":
         case "plant":
         case "heal":
         case "shelter":
         case "wear":
         case "bind":
         case "sprout_bind":
         case "pulse":
         case "tell":
         case "end":
         case "break":
         case "miss":
         case "field_open":
         case "field_steer":
            ClientMimosaSound.Cast cx = cast(p.casterId(), p.move(), p.start(), p.pos());
            if (cx == null) {
               return;
            } else {
               String var7 = p.event();
               switch (var7) {
                  case "field_open":
                     cx.fieldOrigin = p.pos();
                     cx.fieldDirection = MimosaFlowerfieldMotion.direction(p.value());
                     cx.planted = p.tick();
                     cx.fieldSteers.clear();

                     for (CloverMimosaEventPayload s : ClientMimosaEffects.events(p.casterId(), p.start(), p.move()).all("field_steer")) {
                        MimosaFlowerfieldMotion.insertSteer(cx.fieldSteers, (int)Math.max(0L, s.tick() - cx.planted), s.pos());
                     }

                     cx.fieldStates.clear();
                     break;
                  case "field_steer":
                     if (cx.planted != Long.MAX_VALUE) {
                        int steerAge = (int)Math.max(0L, p.tick() - cx.planted);
                        MimosaFlowerfieldMotion.insertSteer(cx.fieldSteers, steerAge, p.pos());
                        if (steerAge <= 0) {
                           cx.fieldStates.clear();
                        } else if (cx.fieldStates.size() > steerAge) {
                           cx.fieldStates.subList(steerAge, cx.fieldStates.size()).clear();
                        }
                     }
                     break;
                  case "place":
                     cx.placed = true;
                     cx.cut("on");
                     break;
                  case "plant":
                     cx.planted = Math.min(cx.planted, p.tick());
                     if ("mimosa_dream_healing_flower_basket".equals(p.move())) {
                        cx.placed = true;
                        cx.cut("on");
                     }
                     break;
                  case "heal":
                     cx.patient = p.targetId();
                     if (p.value() == 1) {
                        cx.autoPatients.add(p.targetId());
                     }

                     cx.held = p.start() + cx.score.hold();
                     break;
                  case "shelter":
                     cx.placed = p.value() == 1;
                     cx.held = cx.placed ? p.tick() : p.start() + cx.score.hold();
                     break;
                  case "wear":
                     cx.held = p.start() + cx.score.hold();
                     break;
                  case "bind":
                  case "sprout_bind":
                     cx.bound = Math.min(cx.bound, p.tick());
                     break;
                  case "pulse":
                     cx.pulse = Math.min(cx.pulse, p.tick());
                     break;
                  case "end":
                  case "break":
                  case "miss":
                     cx.end = Math.min(cx.end, p.tick());
                     if ("mimosa_flowerbud_shot".equals(p.move()) && p.tick() < p.start() + cx.score.dissipate()) {
                        cx.voices.stream().filter(v -> !v.part.equals("page")).forEach(ClientMimosaSound.Voice::release);
                     }
               }

               cx.focus = p.pos();
               cx.focusKnown = true;
               return;
            }
      }
   }

   static void conceal(int caster) {
      CASTS.values().removeIf(c -> c.key.caster == caster && c.dispose());
   }

   static void cancel(int caster, long start) {
      if (level != null) {
         for (ClientMimosaSound.Cast c : CASTS.values()) {
            if (c.key.caster == caster && c.key.start == start) {
               c.end = Math.min(c.end, level.getGameTime());
            }
         }
      }
   }

   private static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused() && !CASTS.isEmpty()) {
         double now = (float)level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         CASTS.values().removeIf(c -> c.update(now));
      }
   }

   public static boolean playing(int caster, String move, String phase) {
      for (ClientMimosaSound.Cast c : CASTS.values()) {
         if (c.key.caster == caster && c.key.move.equals(move)) {
            for (ClientMimosaSound.Voice v : c.voices) {
               if (v.part.equals(phase) && Minecraft.getInstance().getSoundManager().isActive(v)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static final class Cast {
      final ClientMimosaSound.Key key;
      final CloverMimosaScore score;
      final long staleAt;
      final List<ClientMimosaSound.Voice> voices = new ArrayList<>();
      final Set<String> played = new HashSet<>();
      final Set<Integer> autoPatients = new HashSet<>();
      final Map<String, Vec3> skillAnchors = new HashMap<>();
      final Map<String, Integer> skillSubjects = new HashMap<>();
      Vec3 focus;
      Vec3 fieldOrigin;
      Vec3 fieldDirection;
      final List<MimosaFlowerfieldMotion.Steer> fieldSteers = new ArrayList<>();
      final List<MimosaFlowerfieldMotion.State> fieldStates = new ArrayList<>();
      final Long2DoubleOpenHashMap fieldSoil = new Long2DoubleOpenHashMap();
      long fieldSoilTick = Long.MIN_VALUE;
      boolean focusKnown;
      boolean placed;
      int patient = -1;
      long held = Long.MAX_VALUE;
      long planted = Long.MAX_VALUE;
      long bound = Long.MAX_VALUE;
      long pulse = Long.MAX_VALUE;
      long end = Long.MAX_VALUE;

      Cast(ClientMimosaSound.Key key, CloverMimosaScore score, Vec3 origin) {
         this.key = key;
         this.score = score;
         this.focus = origin;
         CloverMimosaKit.Page page = CloverMimosaKit.page(key.move);
         long lifetime = page.castAt() + page.ticks();
         if ("mimosa_dream_healing_flower_basket".equals(key.move)) {
            CloverMimosaKit.Page bed = CloverMimosaKit.placed();
            lifetime += bed.growTicks() + bed.ticks();
         }

         this.staleAt = "mimosa_princess_healing_flower_robe".equals(key.move) ? Long.MAX_VALUE : key.start + Math.max((long)score.end(), lifetime) + 60L;
      }

      void cut(String part) {
         for (ClientMimosaSound.Voice v : this.voices) {
            if (v.part.equals(part)) {
               v.release();
            }
         }
      }

      boolean dispose() {
         this.voices.forEach(ClientMimosaSound.Voice::cancel);
         return true;
      }

      boolean ownerLeft() {
         if (!this.autoPatients.isEmpty()
            && ClientMimosaSound.level != null
            && !this.autoPatients.stream().noneMatch(id -> ClientMimosaSound.level.getEntity(id) != null)) {
            CloverMimosaKit.Page touch = CloverMimosaKit.page("mimosa_healing_flower_touch");
            this.end = Math.min(this.end, this.key.start + touch.castAt() + touch.ticks());
            return false;
         } else {
            return this.dispose();
         }
      }

      @Nullable
      private Double cachedFieldGround(double x, double z, double hintY) {
         if (ClientMimosaSound.level == null) {
            return hintY;
         } else {
            long tick = ClientMimosaSound.level.getGameTime();
            if (this.fieldSoilTick != tick) {
               this.fieldSoil.clear();
               this.fieldSoilTick = tick;
            }

            long sx = (long)Math.floor(x * 16.0) & 67108863L;
            long sz = (long)Math.floor(z * 16.0) & 67108863L;
            long sy = (long)Math.floor(hintY * 4.0) & 4095L;
            long key = sx << 38 | sz << 12 | sy;
            if (this.fieldSoil.containsKey(key)) {
               double cached = this.fieldSoil.get(key);
               return cached == Double.POSITIVE_INFINITY ? null : cached;
            } else {
               Double h = MimosaFlowerfieldMotion.groundHeight(ClientMimosaSound.level, x, z, hintY);
               this.fieldSoil.put(key, h == null ? Double.POSITIVE_INFINITY : h);
               return h;
            }
         }
      }

      Vec3 position(String part, double now) {
         if (part.startsWith("skill:")) {
            Integer subjectId = this.skillSubjects.get(part);
            Entity subject = ClientMimosaSound.level != null && subjectId != null ? ClientMimosaSound.level.getEntity(subjectId) : null;
            if (subject != null && subject.isAlive()) {
               return subject.position().add(0.0, subject.getBbHeight() * 0.62, 0.0);
            }

            Vec3 saved = this.skillAnchors.get(part);
            if (saved != null) {
               return saved.add(0.0, 0.65, 0.0);
            }
         }

         if (this.fieldOrigin != null && !part.equals("page")) {
            double fieldAge = Math.clamp(now - this.planted, 0.0, (double)CloverMimosaKit.page("mimosa_flowerbud_shot").duration());
            int need = (int)Math.ceil(fieldAge);
            if (this.fieldStates.size() <= need) {
               MimosaFlowerfieldMotion.advanceStates(
                  this.fieldStates, this.fieldOrigin, this.fieldDirection, this.fieldSteers, Math.max(need, 1), (x, z, y) -> this.cachedFieldGround(x, z, y)
               );
            }

            int idx = Math.clamp((long)((int)Math.floor(fieldAge)), 0, this.fieldStates.size() - 1);
            Vec3 a = this.fieldStates.get(idx).point();
            Vec3 p = idx + 1 < this.fieldStates.size() ? a.lerp(this.fieldStates.get(idx + 1).point(), fieldAge - idx) : a;
            return p.add(0.0, 0.45, 0.0);
         } else {
            Entity caster = ClientMimosaSound.level == null ? null : ClientMimosaSound.level.getEntity(this.key.caster);
            if (ClientMimosaSound.level != null && !this.autoPatients.isEmpty() && !part.equals("page") && !part.equals("on")) {
               Vec3 sum = Vec3.ZERO;
               int count = 0;

               for (int id : this.autoPatients) {
                  Entity target = ClientMimosaSound.level.getEntity(id);
                  if (target != null && target.isAlive()) {
                     sum = sum.add(target.position()).add(0.0, target.getBbHeight() * 0.62, 0.0);
                     count++;
                  }
               }

               if (count > 0) {
                  return sum.scale(1.0 / count);
               }
            }

            if (caster == null) {
               return this.focus.add(0.0, 0.65, 0.0);
            } else {
               Vec3 chest = caster.position().add(0.0, caster.getBbHeight() * 0.64, 0.0);
               if (part.equals("page") || this.key.move.equals("mimosa_princess_healing_flower_robe")) {
                  return chest;
               } else if (this.key.move.equals("mimosa_healing_flower_touch")) {
                  Entity target = ClientMimosaSound.level.getEntity(this.patient);
                  return target != null && !part.equals("on") ? chest.lerp(target.position().add(0.0, target.getBbHeight() * 0.62, 0.0), 0.5) : chest;
               } else {
                  return this.key.move.equals("mimosa_dream_healing_flower_basket") && !this.placed ? chest : this.focus.add(0.0, 0.55, 0.0);
               }
            }
         }
      }

      void play(String part, String sound, double when, double now, float gain, boolean loop) {
         if (!(when > now) && this.played.add(part)) {
            double length = CloverMimosaScore.BANK.clips().get(sound).ticks();
            if (loop || !(now - when >= length)) {
               ClientMimosaSound.Voice voice = new ClientMimosaSound.Voice(this, part, sound, when, now, length, gain, loop);
               this.voices.add(voice);
               Minecraft.getInstance().getSoundManager().play(voice);
            }
         }
      }

      void heal(double now) {
         Map<String, String> phases = this.score.phases();
         if (now < this.end) {
            if (!this.placed) {
               this.play("on", phases.get("on"), this.key.start, now, 1.0F, false);
            } else if (this.planted != Long.MAX_VALUE) {
               this.play("place", phases.get("place"), this.planted, now, 1.0F, false);
            }

            if (this.held != Long.MAX_VALUE) {
               this.play("held", phases.get("held"), this.held, now, 1.0F, true);
            }
         } else {
            this.cut("on");
            this.cut("place");
            this.cut("held");
            if (!this.placed || this.planted != Long.MAX_VALUE) {
               long off = this.placed ? this.end : Math.max(this.end, this.key.start + this.score.hold());
               this.play("off", phases.get("off"), off, now, 1.0F, false);
            }
         }
      }

      void cues(double now) {
         for (CloverMimosaScore.Cue cue : this.score.cues()) {
            if (!cue.isSkillEvent()) {
               double when = this.key.start + cue.tick();
               if (this.key.move.equals("mimosa_flowerbud_shot")) {
                  if (this.fieldOrigin == null) {
                     continue;
                  }

                  when = this.planted + cue.tick() - this.score.impact();
               }

               if (cue.contact()) {
                  if (this.bound == Long.MAX_VALUE) {
                     continue;
                  }

                  when = this.bound + Math.max(0.0, cue.tick() - this.score.impact());
               }

               if (this.key.move.equals("mimosa_magic_flower_guidepost") && cue.tick() >= this.score.impact()) {
                  if (this.pulse == Long.MAX_VALUE) {
                     continue;
                  }

                  when = this.pulse + cue.tick() - this.score.impact();
               }

               String part = cue.sound().substring(cue.sound().indexOf(47) + 1);
               if (!this.key.move.equals("mimosa_magic_flower_guidepost") && cue.tick() >= this.score.dissipate()) {
                  when = Math.min(this.end, this.key.start + this.score.dissipate()) + cue.tick() - this.score.dissipate();
               } else if (when >= this.end) {
                  continue;
               }

               if (cue.contact() && now >= this.end) {
                  this.cut(part);
               } else {
                  this.play(part, cue.sound(), when, now, cue.gain(), false);
               }
            }
         }
      }

      @Nullable
      private ClientMimosaSound.Cast.ResolvedCue resolveSkillCue(String node) {
         String eventName = "leaf_" + node;

         for (CloverMimosaScore.Cue cue : this.score.cues()) {
            if (eventName.equals(cue.event()) && CloverMimosaScore.BANK.clips().containsKey(cue.sound())) {
               return new ClientMimosaSound.Cast.ResolvedCue(cue.sound(), cue.gain());
            }
         }

         String bloom = CloverMimosaScore.BANK.clips().containsKey("mimosa/leaf_bloom") ? "mimosa/leaf_bloom" : "mimosa/guide_open";

         ClientMimosaSound.Cast.ResolvedCue fallback = switch (node) {
            case "first_petal" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/flowerbud_release", 0.2F);
            case "six_petals" -> new ClientMimosaSound.Cast.ResolvedCue(bloom, 0.3F);
            case "seed_scratch" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/leaf_scratch", 0.26F);
            case "burr_at_the_hem" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/leaf_scratch", 0.4F);
            case "little_wayside_bloom" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/guide_open", 0.3F);
            case "tender_hands" -> new ClientMimosaSound.Cast.ResolvedCue(bloom, 0.2F);
            case "stay_with_me" -> new ClientMimosaSound.Cast.ResolvedCue(bloom, 0.3F);
            case "one_patient" -> new ClientMimosaSound.Cast.ResolvedCue(bloom, 0.4F);
            case "root_after_rain" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/truth_bind_knot", 0.35F);
            case "briar_mouth" -> new ClientMimosaSound.Cast.ResolvedCue("mimosa/truth_lip_flex_last", 0.45F);
            default -> null;
         };
         return fallback != null && CloverMimosaScore.BANK.clips().containsKey(fallback.sound()) ? fallback : null;
      }

      void skillCues(double now) {
         String startText = Long.toString(this.key.start);

         for (SkillCueState cue : ClientSkills.cues(this.key.caster)) {
            if ("1".equals(cue.text("sound", "")) && this.key.move.equals(cue.text("move", "")) && startText.equals(cue.text("start", ""))) {
               String part = "skill:" + cue.kind() + ":" + cue.from() + ":" + cue.id();
               if (!this.played.contains(part)) {
                  ClientMimosaSound.Cast.ResolvedCue resolved = this.resolveSkillCue(cue.kind());
                  if (resolved != null) {
                     this.skillSubjects.put(part, cue.id());
                     this.skillAnchors.put(part, cue.pos());
                     this.play(part, resolved.sound(), cue.from(), now, resolved.gain(), false);
                  }
               }
            }
         }
      }

      boolean update(double now) {
         double flip = this.key.start + this.score.flip();
         if (now >= flip && flip < this.end && !this.played.contains("page")) {
            List<String> turns = CloverMimosaScore.BANK.pageTurns();
            String sound = turns.get(ClientMimosaSound.pageIndex);
            if (now - flip < CloverMimosaScore.BANK.clips().get(sound).ticks()) {
               ClientMimosaSound.pageIndex = (ClientMimosaSound.pageIndex + 1) % turns.size();
            }

            this.play("page", sound, flip, now, 0.58F, false);
         }

         if (this.score.phases().isEmpty()) {
            this.cues(now);
         } else {
            this.heal(now);
         }

         this.skillCues(now);
         this.voices.removeIf(v -> {
            if (v.finished(now)) {
               return true;
            } else {
               v.update(now);
               return false;
            }
         });
         long keepUntil = Math.max(this.end + 60L, this.key.start + this.score.hold() + 60L);
         if ("mimosa_magic_flower_guidepost".equals(this.key.move) && this.pulse != Long.MAX_VALUE) {
            keepUntil = Math.max(keepUntil, this.pulse + 165L);
         }

         boolean over = this.end == Long.MAX_VALUE ? now > this.staleAt : now > keepUntil;
         return over && this.dispose();
      }

      private record ResolvedCue(String sound, float gain) {
      }
   }

   private record Key(int caster, String move, long start) {
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final ClientMimosaSound.Cast cast;
      final String part;
      final String soundKey;
      final boolean owner;
      final double when;
      final double length;
      final float authoredGain;
      final double created;
      volatile float offset;
      volatile boolean cancelled;
      double fadeAt = Double.NaN;

      Voice(ClientMimosaSound.Cast cast, String part, String sound, double when, double now, double length, float gain, boolean loop) {
         super(CloverSounds.move(sound), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.cast = cast;
         this.part = part;
         this.soundKey = sound;
         this.owner = CloverLocalAudio.isLocalPlayerId(cast.key.caster);
         this.when = when;
         this.length = length;
         this.created = now;
         this.authoredGain = gain;
         this.looping = loop;
         this.volume = gain;
         if (this.owner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         }

         this.update(now);
      }

      void update(double now) {
         double age = Math.max(0.0, now - this.when);
         this.offset = (float)((this.looping ? age % this.length : age) / 20.0);
         Vec3 pos = this.cast.position(this.part, now);
         float distanceGain = 1.0F;
         if (this.owner) {
            if (("mimosa_dream_healing_flower_basket".equals(this.cast.key.move) && this.cast.placed || "mimosa_flowerbud_shot".equals(this.cast.key.move))
               && !this.part.equals("page")
               && !this.part.equals("place")) {
               LocalPlayer local = Minecraft.getInstance().player;
               if (local != null) {
                  distanceGain = CloverLocalAudioRules.stationaryFade(
                     local.getEyePosition().distanceTo(pos), 4.0, CloverMimosaScore.BANK.clips().get(this.soundKey).range()
                  );
               }
            }
         } else {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
         }

         float fade = Double.isNaN(this.fadeAt) ? 1.0F : (float)Math.clamp(1.0 - (now - this.fadeAt) / 0.8, 0.0, 1.0);
         this.volume = this.authoredGain * distanceGain * fade;
         if (!Double.isNaN(this.fadeAt) && fade <= 0.0F) {
            this.cancel();
         }
      }

      void release() {
         if (Double.isNaN(this.fadeAt) && ClientMimosaSound.level != null) {
            this.fadeAt = (float)ClientMimosaSound.level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
         }
      }

      boolean finished(double now) {
         return this.cancelled || now - this.created > 4.0 && !Minecraft.getInstance().getSoundManager().isActive(this);
      }

      void cancel() {
         if (!this.cancelled) {
            this.cancelled = true;
            this.stop();
            Minecraft.getInstance().getSoundManager().stop(this);
         }
      }

      public void tick() {
         if (ClientMimosaSound.level == null) {
            this.cancel();
         }
      }
   }
}
