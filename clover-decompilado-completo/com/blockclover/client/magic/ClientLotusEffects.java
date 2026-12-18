package com.blockclover.client.magic;

import com.blockclover.BlockClover;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.qa.scenario.LotusSkillQaDriver;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.magic.CloverLotusScore;
import com.blockclover.magic.motion.LotusLeafMotion;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.network.LotusBoardPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.SkillCueState;
import com.google.common.reflect.TypeToken;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class ClientLotusEffects {
   private static final Map<ClientLotusEffects.Key, ClientLotusEffects.Cast> CASTS = new HashMap<>();
   private static final Map<Integer, ClientLotusEffects.Key> SENSED = new HashMap<>();
   private static final Map<ClientLotusEffects.Target, CloverLotusEventPayload> TARGETS = new HashMap<>();
   private static final Map<ClientLotusEffects.Key, Vec3> AUDIT_CENTERS = new HashMap<>();
   private static final Set<ClientLotusEffects.SkillAudioKey> PLAYED_SKILL_AUDIO = new HashSet<>();
   private static final ContextKey<Boolean> CONCEALED = new ContextKey(BlockClover.id("lotus_concealed"));
   private static ClientLevel level;
   static final float STRUGGLE_GAIN = 0.6F;
   private static float veil;
   private static final float VEIL_EDGE = 0.24F;
   private static final int VEIL_BANDS = 6;
   private static final int VEIL_SMOKE = 10263958;
   private static final boolean CLIENT_AUDIT = Boolean.getBoolean("blockclover.clientAudit");

   private ClientLotusEffects() {
   }

   public static void register(IEventBus bus) {
      ClientLotusLeafBridge.install();
      LotusSkillQaDriver.register();
      bus.addListener(RegisterClientPayloadHandlersEvent.class, event -> event.register(CloverLotusEventPayload.TYPE, (p, ctx) -> accept(p)));
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, e -> input());
      NeoForge.EVENT_BUS.addListener(Post.class, e -> ClientLotusLeafBridge.tick());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            reset(null);
         }
      });
      bus.addListener(
         RegisterGuiLayersEvent.class, e -> e.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, BlockClover.id("lotus_smoke_veil"), ClientLotusEffects::veil)
      );
      bus.addListener(
         RegisterRenderStateModifiersEvent.class,
         e -> e.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, ClientLotusEffects::appearance)
      );
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, net.neoforged.neoforge.client.event.RenderLivingEvent.Pre.class, e -> {
         if (concealed(e.getRenderState()) && !e.getRenderState().appearsGlowing()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer != null && cloaked(viewer)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientLotusEffects.Voice v) {
            if (!v.ended) {
               v.decoded.incrementAndGet();
            }

            CloverCastSound.seek(e, v.ended, v.offset);
         }
      });
   }

   public static List<CloverLotusEventPayload> events(int casterId, long start) {
      ClientLotusEffects.Cast cast = CASTS.get(new ClientLotusEffects.Key(casterId, start));
      return cast == null ? List.of() : cast.view;
   }

   public static double arrival(int casterId, long start, CloverLotusEventPayload event, double fallback) {
      ClientLotusEffects.Cast cast = CASTS.get(new ClientLotusEffects.Key(casterId, start));
      if (cast == null) {
         return fallback;
      } else {
         Double at = cast.arrivals.get(event);
         return at != null && Double.isFinite(at) ? at : fallback;
      }
   }

   public static void recordAuditCenter(int casterId, long start, Vec3 center) {
      if (CLIENT_AUDIT) {
         AUDIT_CENTERS.put(new ClientLotusEffects.Key(casterId, start), center);
      }
   }

   @Nullable
   public static Vec3 auditDrawnCenter(int casterId, long start) {
      return AUDIT_CENTERS.get(new ClientLotusEffects.Key(casterId, start));
   }

   public static int decodedCues(int casterId, long start) {
      ClientLotusEffects.Cast cast = CASTS.get(new ClientLotusEffects.Key(casterId, start));
      return cast == null ? 0 : cast.decoded.get();
   }

   public static int submittedCues(int casterId, long start) {
      ClientLotusEffects.Cast cast = CASTS.get(new ClientLotusEffects.Key(casterId, start));
      return cast == null ? 0 : cast.submitted;
   }

   @Nullable
   public static CloverLotusEventPayload forTarget(int id, String event) {
      return TARGETS.get(new ClientLotusEffects.Target(id, event));
   }

   public static void accept(CloverLotusEventPayload p) {
      ClientLevel current = Minecraft.getInstance().level;
      if (level != current) {
         reset(current);
      }

      if (level != null) {
         if (!p.event().equals("struggle") && !p.event().equals("resist") || p.targetId() >= 0) {
            ClientLotusEffects.Key key = new ClientLotusEffects.Key(p.casterId(), p.start());
            String viewer = p.event();

            String previous = switch (viewer) {
               case "bind" -> "free";
               case "free" -> "bind";
               case "board" -> "dismount";
               case "dismount" -> "board";
               default -> null;
            };
            if (previous != null && p.targetId() >= 0) {
               ClientLotusEffects.Target old = new ClientLotusEffects.Target(p.targetId(), previous);
               CloverLotusEventPayload previousEvent = TARGETS.get(old);
               if (previousEvent == null || previousEvent.tick() <= p.tick()) {
                  TARGETS.remove(old);
                  TARGETS.merge(new ClientLotusEffects.Target(p.targetId(), p.event()), p, (a, b) -> (CloverLotusEventPayload)(a.tick() > b.tick() ? a : b));
               }
            }

            LocalPlayer viewer = Minecraft.getInstance().player;
            if (viewer != null && p.casterId() == viewer.getId()) {
               if (p.event().equals("sense")) {
                  if (p.value() == 1) {
                     SENSED.put(p.targetId(), key);
                  } else {
                     SENSED.remove(p.targetId(), key);
                  }
               } else if (p.event().equals("endField") || p.event().equals("drop")) {
                  SENSED.values().removeIf(key::equals);
               }
            }

            double arrivedAt = ClientWarnings.now();
            CASTS.computeIfAbsent(key, k -> new ClientLotusEffects.Cast()).accept(p, arrivedAt);
         }
      }
   }

   public static boolean cloaked(LivingEntity entity) {
      return CloverLotusStatus.of(entity).cloakUntil() > entity.level().getGameTime();
   }

   public static boolean concealed(EntityRenderState state) {
      return (Boolean)state.getRenderDataOrDefault(CONCEALED, false);
   }

   private static void appearance(Entity entity, EntityRenderState state) {
      if (entity instanceof LivingEntity actor && state instanceof LivingEntityRenderState body) {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer != null) {
            if (cloaked(actor)) {
               state.setRenderData(CONCEALED, true);
               state.isInvisible = true;
               body.isInvisibleToPlayer = true;
               state.shadowPieces.clear();
               state.leashStates = null;
               state.displayFireAnimation = false;
               state.nameTag = null;
               state.scoreText = null;
               state.outlineColor = CloverLotusCombat.ally(viewer, actor) ? -2631214 : 0;
            } else if (SENSED.containsKey(actor.getId()) && !state.appearsGlowing()) {
               state.outlineColor = -3882051;
            }
         }
      }
   }

   private static void reset(ClientLevel next) {
      for (ClientLotusEffects.Cast cast : CASTS.values()) {
         for (ClientLotusEffects.Voice v : cast.voices) {
            v.cancel();
         }
      }

      CASTS.clear();
      SENSED.clear();
      TARGETS.clear();
      AUDIT_CENTERS.clear();
      PLAYED_SKILL_AUDIO.clear();
      ClientLotusLeafBridge.clear();
      level = next;
   }

   static void conceal(int owner) {
      CASTS.entrySet().removeIf(entry -> {
         if (entry.getKey().caster() != owner) {
            return false;
         } else {
            entry.getValue().voices.forEach(ClientLotusEffects.Voice::cancel);
            return true;
         }
      });
      SENSED.values().removeIf(key -> key.caster() == owner);
      TARGETS.values().removeIf(effect -> effect.casterId() == owner);
      AUDIT_CENTERS.keySet().removeIf(k -> k.caster == owner);
   }

   public static LotusLeafMotion.HumanoidCoughSample humanoidCoughPose(LivingEntity entity, double now) {
      if (level != null && ClientSkills.enabled() && entity.isAlive()) {
         double age = activeCoughAge(entity.getId(), now);
         return age < 0.0 ? LotusLeafMotion.HumanoidCoughSample.NONE : LotusLeafMotion.humanoidCough(age);
      } else {
         return LotusLeafMotion.HumanoidCoughSample.NONE;
      }
   }

   public static boolean coughHeadOnly(LivingEntity entity, double now) {
      CloverLotusStatus status = CloverLotusStatus.of(entity);
      return status.bindUntil() > now || status.riding();
   }

   public static double beastCoughJaw(CloverBeast beast, double now, DoubleUnaryOperator jawRotXAtSeconds) {
      if (level != null && ClientSkills.enabled() && beast.isAlive()) {
         double age = activeCoughAge(beast.getId(), now);
         if (age < 0.0) {
            return 0.0;
         } else {
            String species = BuiltInRegistries.ENTITY_TYPE.getKey(beast.getType()).getPath();
            return LotusLeafMotion.creatureJawOpening(species, age, jawRotXAtSeconds);
         }
      } else {
         return 0.0;
      }
   }

   private static double activeCoughAge(int targetId, double now) {
      if (level == null) {
         return -1.0;
      } else {
         double best = -1.0;

         for (AbstractClientPlayer player : level.players()) {
            for (SkillCueState cue : ClientSkills.cues(player.getId())) {
               if (cue.id() == targetId && "coughing_fit".equals(cue.kind())) {
                  double age = now - cue.from();
                  if (age >= 0.0 && age < 27.0 && (best < 0.0 || age < best)) {
                     best = age;
                  }
               }
            }
         }

         return best;
      }
   }

   public static Vec2 applyLotusMovementInput(LocalPlayer player, Vec2 input) {
      if (ClientSkills.enabled() && !player.isSprinting() && player.onGround() && !(Math.abs(input.x) < 1.0E-6F) && !(Math.abs(input.y) < 1.0E-6F)) {
         long now = player.level().getGameTime();
         double walk = 0.0;
         double strafe = 0.0;

         for (SkillCueState cue : ClientSkills.cues(player.getId())) {
            if (cue.id() == player.getId()) {
               long from = parseLong(cue.text("fromTick", ""), cue.from() + 1L);
               long until = parseLong(cue.text("untilTick", ""), cue.until());
               if (now >= from && now < until) {
                  if ("soot_ribbon".equals(cue.kind())) {
                     walk = Math.max(walk, cue.number("pct", 20.0) / 100.0);
                  } else if ("crosswind".equals(cue.kind())) {
                     strafe = Math.max(strafe, cue.number("pct", 12.0) / 100.0);
                  }
               }
            }
         }

         double extra = Math.max(0.0, strafe - walk);
         if (extra <= 0.0) {
            return input;
         } else {
            double origLen = Math.hypot(input.x, input.y);
            double bx = input.x * (1.0 + extra / (1.0 + walk));
            double by = input.y;
            double newLen = Math.hypot(bx, by);
            if (newLen < 1.0E-6) {
               return input;
            } else {
               double scale = origLen / newLen;
               return new Vec2((float)(bx * scale), (float)(by * scale));
            }
         }
      } else {
         return input;
      }
   }

   private static long parseLong(String raw, long fallback) {
      if (raw != null && !raw.isEmpty()) {
         try {
            return Long.parseLong(raw);
         } catch (NumberFormatException var4) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private static void pollSkillAudio(Minecraft mc, long tick) {
      if (level != null && ClientSkills.enabled()) {
         PLAYED_SKILL_AUDIO.removeIf(k -> tick - k.from() > 100L);
         LocalPlayer listener = mc.player;
         if (listener != null) {
            for (AbstractClientPlayer caster : level.players()) {
               int casterId = caster.getId();

               for (SkillCueState cue : ClientSkills.cues(casterId)) {
                  String kind = cue.kind();
                  if ("coughing_fit".equals(kind) && tick - cue.from() <= 4L) {
                     ClientLotusEffects.SkillAudioKey key = new ClientLotusEffects.SkillAudioKey(casterId, cue.id(), kind, cue.from());
                     if (PLAYED_SKILL_AUDIO.add(key)) {
                        SoundEvent sound = CloverSounds.move("lotus/lotus_cough");
                        if (sound != null) {
                           Vec3 at = cue.pos();
                           Entity target = level.getEntity(cue.id());
                           if (target != null) {
                              at = target.position().add(0.0, target.getBbHeight() * 0.75, 0.0);
                           }

                           if (!(listener.position().distanceToSqr(at) >= 256.0)) {
                              mc.getSoundManager().play(new ClientLotusEffects.SkillVoiceInstance(sound, at, 0.78F));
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
      if (level != mc.level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused()) {
         long tick = level.getGameTime();
         pollSkillAudio(mc, tick);
         double now = (float)tick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         CASTS.entrySet()
            .removeIf(
               entry -> {
                  ClientLotusEffects.Cast cast = entry.getValue();
                  cast.voices.removeIf(v -> tick - v.start > 2L && !mc.getSoundManager().isActive(v));
                  cast.waiting
                     .removeIf(
                        q -> {
                           if (q.tick > now) {
                              return false;
                           } else if (!q.trigger.equals("landing") || level.getEntity(q.target) instanceof LivingEntity target && target.isAlive()) {
                              Vec3 at = q.source;
                              if (q.trigger.equals("cast")) {
                                 Entity owner = level.getEntity(((ClientLotusEffects.Key)entry.getKey()).caster);
                                 at = cast.focus == null ? at : cast.focus;
                                 if (owner != null && (cast.focus == null || q.cue.tick() < 24.0 || q.cue.sound().startsWith("hermit_"))) {
                                    at = owner.position();
                                 }
                              }

                              if (now - q.tick < 100.0 && CloverSounds.move("lotus/" + q.cue.sound()) != null) {
                                 ClientLotusEffects.Pending placed = new ClientLotusEffects.Pending(q.cue, q.trigger, q.tick, at.add(0.0, 0.65, 0.0), q.target);
                                 ClientLotusEffects.Voice voice = new ClientLotusEffects.Voice(
                                    placed, tick, cast.decoded, CloverLocalAudio.isLocalPlayerId(((ClientLotusEffects.Key)entry.getKey()).caster)
                                 );
                                 cast.voices.add(voice);
                                 cast.submitted++;
                                 mc.getSoundManager().play(voice);
                              }

                              return true;
                           } else {
                              return true;
                           }
                        }
                     );
                  boolean expired = tick - entry.getKey().start > 260L && cast.voices.isEmpty() && cast.waiting.isEmpty();
                  if (expired) {
                     TARGETS.values()
                        .removeIf(
                           p -> p.casterId() == ((ClientLotusEffects.Key)entry.getKey()).caster && p.start() == ((ClientLotusEffects.Key)entry.getKey()).start
                        );
                     AUDIT_CENTERS.remove(entry.getKey());
                  }

                  return expired;
               }
            );
      }
   }

   private static void veil(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      boolean inside = mc.player != null && CloverLotusStatus.of(mc.player).inside();
      veil = Math.clamp(veil + (inside ? 0.25F : -0.35F) * delta.getGameTimeDeltaTicks(), 0.0F, 1.0F);
      if (!(veil <= 0.0F)) {
         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
         int w = f.cols();
         int h = f.rows();
         int band = Math.max(4, Math.min(14, Math.min(w, h) / 24));
         f.push(g.pose(), 0, 0);

         for (int i = 0; i < 6; i++) {
            int alpha = Math.round(61.199997F * veil * (6 - i) / 6.0F);
            if (alpha > 0) {
               int c = alpha << 24 | 10263958;
               int o = i * band;
               g.fill(o, o, w - o, o + band, c);
               g.fill(o, h - o - band, w - o, h - o, c);
               g.fill(o, o + band, o + band, h - o - band, c);
               g.fill(w - o - band, o + band, w - o, h - o - band, c);
            }
         }

         g.pose().popMatrix();
      }
   }

   private static void input() {
      Minecraft mc = Minecraft.getInstance();
      if (level != null && mc.level == level && mc.player != null && mc.gui.screen() == null && !mc.isPaused() && !CloverLotusStatus.of(mc.player).riding()) {
         long now = level.getGameTime();

         for (Entry<ClientLotusEffects.Key, ClientLotusEffects.Cast> e : CASTS.entrySet()) {
            ClientLotusEffects.Cast cast = e.getValue();
            long age = now - e.getKey().start;
            if (age >= 14L
               && age < 38L
               && !cast.closed
               && cast.focus != null
               && !cast.history.isEmpty()
               && cast.history.getFirst().move().equals("lotus_bustling_lazy_vehicle")) {
               Entity driver = level.getEntity(e.getKey().caster);
               if (driver instanceof LivingEntity living
                  && driver != mc.player
                  && CloverLotusCombat.ally(mc.player, living)
                  && !(mc.player.position().distanceToSqr(cast.focus) > 4.0)) {
                  if (CloverPressGate.fresh(mc.options.keySwapOffhand)) {
                     ClientPacketDistributor.sendToServer(LotusBoardPayload.INSTANCE, new CustomPacketPayload[0]);
                  }

                  return;
               }
            }
         }
      }
   }

   private static final class Cast {
      final List<CloverLotusEventPayload> history = new ArrayList<>();
      final List<CloverLotusEventPayload> view = Collections.unmodifiableList(this.history);
      final Map<CloverLotusEventPayload, Double> arrivals = new IdentityHashMap<>();
      final List<ClientLotusEffects.Pending> waiting = new ArrayList<>();
      final List<ClientLotusEffects.Voice> voices = new ArrayList<>();
      final AtomicInteger decoded = new AtomicInteger();
      long lastPulse = Long.MIN_VALUE;
      long lastReveal = Long.MIN_VALUE;
      int pulseCount;
      int submitted;
      boolean closed;
      Vec3 focus;

      void cut(String trigger) {
         this.waiting.removeIf(q -> q.trigger.equals(trigger));

         for (ClientLotusEffects.Voice v : this.voices) {
            if (v.play.trigger.equals(trigger)) {
               v.fade();
            }
         }
      }

      void accept(CloverLotusEventPayload e, double arrivedAt) {
         if (!this.history.contains(e)) {
            this.history.add(e);
            this.arrivals.put(e, arrivedAt);
            String event = e.event();
            if (event.equals("cast") || event.equals("tell") || event.equals("steer") || event.equals("boarding")) {
               this.focus = e.pos();
            }

            if (event.equals("releaseCart") || event.equals("drop")) {
               this.closed = true;
            }

            if (event.equals("drop") || event.equals("endField")) {
               this.cut("cast");
               this.cut("breach");
               this.cut("refill");
            }

            if (event.equals("drop") || event.equals("free")) {
               this.cut("bind");
            }

            if (event.equals("drop")) {
               this.cut("pulse");
            }

            CloverLotusScore score = CloverLotusScore.SCORES.get(e.move());
            if (score != null) {
               if (event.equals("pulse")) {
                  if (this.lastPulse != e.tick()) {
                     this.lastPulse = e.tick();
                     List<CloverLotusScore.Cue> draws = score.cues().stream().filter(c -> score.trigger(c).equals("pulse")).toList();
                     if (!draws.isEmpty()) {
                        this.waiting
                           .add(
                              new ClientLotusEffects.Pending(
                                 draws.get(Math.min(this.pulseCount++, draws.size() - 1)), event, (double)(e.tick() + 4L), e.pos(), e.targetId()
                              )
                           );
                     } else {
                        score.cues()
                           .stream()
                           .filter(c -> c.sound().equals("prison_puff_short"))
                           .findFirst()
                           .ifPresent(c -> this.waiting.add(new ClientLotusEffects.Pending(c, event, (double)e.tick(), e.pos(), e.targetId())));
                     }
                  }
               } else if (!event.equals("struggle") && !event.equals("resist")) {
                  if (event.equals("reveal")) {
                     if (this.lastReveal == e.tick()) {
                        return;
                     }

                     this.lastReveal = e.tick();
                  }

                  for (CloverLotusScore.Cue cue : score.cues()) {
                     String trigger = score.trigger(cue);
                     if (trigger.equals(event) || event.equals("free") && trigger.equals("landing")) {
                        double when = switch (trigger) {
                           case "cast", "bind" -> e.start() + cue.tick();
                           case "free", "reveal", "endField" -> e.tick() + cue.tick() - score.dissipate();
                           case "landing" -> e.tick() + 7L;
                           default -> e.tick();
                        };
                        this.waiting.add(new ClientLotusEffects.Pending(cue, trigger, when, e.pos(), e.targetId()));
                     }
                  }
               } else {
                  String sound = event.equals("struggle") ? "cross_coil" : "cross_spill";
                  float share = event.equals("struggle") ? 0.6F : 1.0F;
                  score.cues()
                     .stream()
                     .filter(c -> c.sound().equals(sound))
                     .findFirst()
                     .ifPresent(
                        c -> this.waiting
                           .add(
                              new ClientLotusEffects.Pending(
                                 new CloverLotusScore.Cue(c.sound(), c.tick(), c.gain() * share, c.pitch()), event, (double)e.tick(), e.pos(), e.targetId()
                              )
                           )
                     );
               }
            }
         }
      }
   }

   private record Key(int caster, long start) {
   }

   private record Pending(CloverLotusScore.Cue cue, String trigger, double tick, Vec3 source, int target) {
   }

   private record SkillAudioKey(int caster, int subject, String kind, long from) {
   }

   private static final class SkillVoiceInstance extends AbstractSoundInstance {
      SkillVoiceInstance(SoundEvent sound, Vec3 pos, float gain) {
         super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.x = pos.x;
         this.y = pos.y;
         this.z = pos.z;
         this.volume = gain;
         this.pitch = 1.0F;
         this.attenuation = Attenuation.LINEAR;
         this.relative = false;
      }
   }

   private record Target(int id, String event) {
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final ClientLotusEffects.Pending play;
      final AtomicInteger decoded;
      final long start;
      volatile float offset;
      volatile boolean ended;
      long cutAt = Long.MAX_VALUE;

      Voice(ClientLotusEffects.Pending p, long now, AtomicInteger decoded, boolean localOwner) {
         super(CloverSounds.move("lotus/" + p.cue.sound()), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.play = p;
         this.start = now;
         this.decoded = decoded;
         if (localOwner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         } else {
            this.x = p.source.x;
            this.y = p.source.y;
            this.z = p.source.z;
         }

         this.volume = p.cue.gain();
         this.pitch = p.cue.pitch();
         this.offset = (float)Math.max(0.0, (now - p.tick) / 20.0) * this.pitch;
      }

      public void tick() {
         if (ClientLotusEffects.level == null) {
            this.stop();
         } else {
            long now = ClientLotusEffects.level.getGameTime();
            this.offset = (float)Math.max(0.0, (now - this.play.tick) / 20.0) * this.pitch;
            if (now >= this.cutAt) {
               float remaining = (float)Math.max(0.0, 1.0 - (now - this.cutAt) / 1.1);
               this.volume = this.play.cue.gain() * remaining;
               if (remaining == 0.0F) {
                  this.cancel();
               }
            }
         }
      }

      void fade() {
         if (ClientLotusEffects.level != null) {
            this.cutAt = Math.min(this.cutAt, ClientLotusEffects.level.getGameTime());
         }
      }

      void cancel() {
         this.ended = true;
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }
   }
}
