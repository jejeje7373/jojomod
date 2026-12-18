package com.blockclover.client.magic;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.camera.CloverImpactShake;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientHitFeelRelease;
import com.blockclover.client.combat.ClientHitFeelSound;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.book.WitchBook;
import com.blockclover.client.magic.vfx.ClientRevchiPrimarySource;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfx;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverPhaseArenas;
import com.blockclover.client.magic.vfx.CloverSekkeSpecialMotion;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.magic.vfx.CloverYunoShowerSource;
import com.blockclover.client.magic.vfx.CloverYunoTornadoClock;
import com.blockclover.client.relic.ClientTomeBinding;
import com.blockclover.client.relic.ClientTomeConfinement;
import com.blockclover.client.relic.ClientTomeReversal;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.HitFeelRules;
import com.blockclover.combat.HitFeelSoundRules;
import com.blockclover.combat.ImpactShakeRules;
import com.blockclover.combat.RevchiBindingAimRules;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSekkeScore;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverYunoScore;
import com.blockclover.magic.CloverYunoShowerStride;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastLiveAimPayload;
import com.blockclover.network.CastPageReplyPayload;
import com.blockclover.network.CastReadyPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.CastWavePayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.network.YunoKnifePayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ClientCasts {
   private static final int MAX_CASTS = 64;
   private static final Map<Integer, ClientCasts.Run> CASTS = new HashMap<>();
   private static final List<Consumer<CastStartPayload>> LISTENERS = new ArrayList<>();

   private ClientCasts() {
   }

   public static void register(IEventBus modBus) {
      ClientYunoSound.register();
      ClientMarsSound.register();
      ClientLuckSound.register();
      ClientMimosaSound.register();
      modBus.addListener(ClientCasts::registerHandlers);
      NeoForge.EVENT_BUS.addListener(ClientCasts::onFrame);
      NeoForge.EVENT_BUS.addListener(ClientCasts::recordShowerSteps);
      NeoForge.EVENT_BUS.addListener(ClientCasts::shakes);
      NeoForge.EVENT_BUS.addListener(CloverCastSound::onDecoded);
      NeoForge.EVENT_BUS.addListener(ClientCasts::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(ClientCasts::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(ClientCasts::onLevelUnload);
   }

   public static void addListener(Consumer<CastStartPayload> listener) {
      LISTENERS.add(listener);
   }

   public static void removeListener(Consumer<CastStartPayload> listener) {
      LISTENERS.remove(listener);
   }

   private static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
      event.register(CastPageReplyPayload.TYPE, (reply, context) -> ClientPageCast.answered(reply.request()));
      event.register(CastReadyPayload.TYPE, (ready, context) -> ClientMoveLocks.ready(ready.lock(), ready.ticks()));
      event.register(CastStartPayload.TYPE, (cast, context) -> start(cast, true));
      event.register(CastTrackingPayload.TYPE, (snapshot, context) -> {
         if (snapshot.releasedEffect()) {
            CloverMoveVfx.releasedEffect(snapshot.cast());
         } else {
            start(snapshot.cast(), false);
         }
      });
      event.register(CastAimPayload.TYPE, ClientCasts::onCastAim);
      event.register(CastLiveAimPayload.TYPE, ClientCasts::onLiveAim);
      event.register(YunoKnifePayload.TYPE, (p, context) -> {
         if (!CloverYunoCrescentSource.accept(p)) {
            CloverYunoShowerSource.accept(p);
         }
      });
   }

   public static void heath(CloverHeathEventPayload e) {
      if (e.event().equals("cancel")) {
         ClientCasts.Run prior = CASTS.get(e.casterId());
         if (prior != null && prior.start.startTick() == e.start()) {
            CASTS.remove(e.casterId());
         }

         CloverActiveCasts.remove(e.casterId(), e.start());
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && e.event().equals("cast")) {
            Vec3 d = e.pos().subtract(e.origin());
            boolean fromFeet = e.move().equals("heath_ground_freeze") || e.move().equals("heath_ice_wall");
            double ground = fromFeet ? e.origin().y : CloverCastService.ground(level, e.pos().add(0.0, 0.01, 0.0));
            float pitch = (float)Math.toDegrees(Math.atan2(-d.y, d.horizontalDistance()));
            start(new CastStartPayload(e.casterId(), e.move(), e.start(), e.origin(), e.yaw(), pitch, e.pos(), ground, (int)e.start()), false);
            ClientCasts.Run run = CASTS.get(e.casterId());
            if (run != null && run.start.startTick() == e.start()) {
               run.serverLocked = true;
            }
         }
      }
   }

   private static void start(CastStartPayload payload, boolean playOpening) {
      ClientLevel level = Minecraft.getInstance().level;
      CloverGrimoires.Move move = CloverGrimoires.move(payload.moveId());
      Entity caster = level == null ? null : level.getEntity(payload.entityId());
      WitchBook.receive(caster, payload);
      if (level != null
         && move != null
         && caster != null
         && !ClientFightGroups.hasGhost(payload.entityId())
         && CloverCastRules.startTickPlayable(payload.startTick(), level.getGameTime(), move.lastTick())) {
         if (CASTS.size() >= 64 && !CASTS.containsKey(payload.entityId())) {
            prune(level.getGameTime());
            if (CASTS.size() >= 64) {
               return;
            }
         }

         ClientCasts.Run old = CASTS.get(payload.entityId());
         if (old != null && old.start.startTick() >= payload.startTick()) {
            if (old.start.equals(payload) && playOpening) {
               old.playOpening(caster);
            }
         } else {
            if (old != null && (!CloverMagnaKit.PAGES.contains(old.move.id()) || payload.startTick() - old.start.startTick() < old.move.lockTick())) {
               old.stopSound();
            }

            ClientCasts.Run run = new ClientCasts.Run(payload, move);
            CASTS.put(payload.entityId(), run);
            if (playOpening) {
               run.playOpening(caster);
            }

            for (Consumer<CastStartPayload> listener : LISTENERS) {
               listener.accept(payload);
            }
         }
      }
   }

   private static void onCastAim(CastAimPayload payload, IPayloadContext context) {
      ClientCasts.Run run = CASTS.get(payload.entityId());
      if (run != null && run.start.startTick() == payload.startTick()) {
         if (payload.cancelled()) {
            ClientMimosaSound.cancel(payload.entityId(), payload.startTick());
            CloverNoelleAudio.cancel(payload.entityId(), payload.startTick());
            CloverSekkeAudio.cancel(payload.entityId(), payload.startTick());
            CloverRevchiAudio.cancel(payload.entityId(), payload.startTick());
            ClientRevchiPrimarySource.cancel(payload.entityId(), payload.startTick());
            run.stopSound();
            CASTS.remove(payload.entityId());
            boolean shellTail = "sekke_magnum_cannonball".equals(run.move.id())
               && ClientSekkeEffects.events(payload.entityId(), payload.startTick())
                  .stream()
                  .anyMatch(e -> e.event().equals("fire") || e.event().equals("ward_break"));
            boolean tomeTail = "tome_confinement".equals(run.move.id()) && ClientTomeConfinement.hasTail(payload.entityId(), payload.startTick())
               || "tome_binding".equals(run.move.id()) && ClientTomeBinding.hasTail(payload.entityId(), payload.startTick())
               || "tome_reversal".equals(run.move.id()) && ClientTomeReversal.hasTail(payload.entityId(), payload.startTick());
            if (!shellTail && !tomeTail) {
               CloverActiveCasts.remove(payload.entityId(), payload.startTick());
            }

            return;
         }

         run.aimed = payload.applyTo(run.aimed);
         run.serverLocked = true;
         CloverRevchiAudio.lockAim(payload.entityId(), payload.startTick(), run.aimed.aim());
         if ("revchi_iron_chain_binding".equals(run.move.id())) {
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl != null) {
               ClientRevchiPrimarySource.onAimSample(payload, lvl.getGameTime());
            }
         }
      }
   }

   private static void onLiveAim(CastLiveAimPayload payload, IPayloadContext context) {
      ClientCasts.Run run = CASTS.get(payload.entityId());
      Minecraft mc = Minecraft.getInstance();
      if (run != null && run.start.startTick() == payload.startTick() && mc.level != null) {
         double now = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 from = run.liveAim(now);
         run.liveFrom = from == null ? payload.goal() : from;
         run.liveGoal = payload.goal();
         run.liveAt = now;
      }
   }

   private static void shakes(Post event) {
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = mc.getCameraEntity();
      if (mc.level != null && viewer != null && !mc.isPaused()) {
         for (ClientCasts.Run run : CASTS.values()) {
            CloverMoveDef def = CloverMoveVfxRenderer.def(run.move.id());
            if (def != null && def.json().has("shake")) {
               long age = mc.level.getGameTime() - run.start.startTick();
               long from = run.shaken == Long.MIN_VALUE ? age - 1L : run.shaken;
               if (age > from) {
                  run.shaken = age;

                  for (CloverMoveDef.Shake cue : def.shakes()) {
                     if (!(cue.at() <= from) && !(cue.at() > age)) {
                        Entity caster = mc.level.getEntity(run.start.entityId());
                        double far = Math.sqrt(
                           Math.min(
                              viewer.getEyePosition().distanceToSqr(run.aimed.aim()),
                              viewer.getEyePosition().distanceToSqr(caster == null ? run.aimed.origin() : caster.position())
                           )
                        );
                        double strength = ImpactShakeRules.atDistance(cue.strength(), cue.near(), cue.far(), far);
                        if (strength > 0.0) {
                           CloverImpactShake.hit(strength, cue.ticks() / 20.0);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void recordShowerSteps(Post event) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         long now = level.getGameTime();

         for (ClientCasts.Run run : CASTS.values()) {
            if (run.footwork != null && level.getEntity(run.start.entityId()) instanceof LivingEntity entity) {
               run.footwork.record((int)(now - run.start.startTick()), entity, ClientShowerFootwork.facing(entity, run.aimed, now, run.move.endTick()));
            }
         }
      }
   }

   @Nullable
   public static CloverYunoShowerStride.Stage showerSteps(LivingEntity entity, CastStartPayload cast, double now) {
      ClientCasts.Run run = CASTS.get(entity.getId());
      if (run != null && run.footwork != null && run.start.startTick() == cast.startTick()) {
         double age = now - cast.startTick();
         float yaw = ClientShowerFootwork.facing(entity, cast, now, run.move.endTick());
         run.footwork.record((int)Math.floor(age), entity, yaw);
         run.footwork.frame(age, yaw);
         return run.footwork.stage(entity, now);
      } else {
         return null;
      }
   }

   public static float showerFacing(LivingEntity entity, CastStartPayload cast, double now, double castEnd) {
      return ClientShowerFootwork.facing(entity, cast, now, castEnd);
   }

   private static void onFrame(Pre event) {
      CloverNoelleAudio.frame();
      CloverSekkeAudio.frame();
      CloverRevchiAudio.frame();
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (!CASTS.isEmpty() && level != null) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double now = (double)level.getGameTime() + partial;
         releaseBeat(mc, now);

         for (ClientCasts.Run run : CASTS.values()) {
            if (run.openingPending && level.getGameTime() >= run.start.startTick()) {
               Entity caster = level.getEntity(run.start.entityId());
               if (caster != null) {
                  run.playOpening(caster);
               }
            }

            boolean crescent = "yuno_crescent_kamaitachi".equals(run.move.id());
            if (!crescent && !"yuno_wind_blades_shower".equals(run.move.id())) {
               CloverSekkeKit.Page bronze = CloverSekkeKit.page(run.move.id());
               if (bronze != null) {
                  double age = now - run.start.startTick();
                  int freeAimUntil = "sekke_mana_whip".equals(bronze.move()) ? bronze.busyTo() : bronze.commit();
                  if (age < freeAimUntil) {
                     Entity caster = level.getEntity(run.start.entityId());
                     if (caster != null) {
                        run.aimed = follow(level, caster, run.start, partial);
                     }
                  }
               } else {
                  int lockTick = isEncounterRevchiBinding(level, run.start) ? CloverRevchiKit.binding().encounterCommit() : run.move.lockTick();
                  if (!"lotus_bustling_lazy_vehicle".equals(run.move.id())
                     && (!run.serverLocked || run.move.upper() || "revchi_iron_chain_binding".equals(run.move.id()))
                     && !CloverCastRules.aimLocked(now - run.start.startTick(), lockTick)) {
                     Entity caster = level.getEntity(run.start.entityId());
                     if (caster != null && run.serverLocked) {
                        CastStartPayload a = run.aimed;
                        run.aimed = new CastStartPayload(
                           a.entityId(), a.moveId(), a.startTick(), caster.getPosition(partial), a.yaw(), a.pitch(), a.aim(), a.groundY(), a.seed(), a.slot()
                        );
                     } else if (caster != null) {
                        run.aimed = follow(level, caster, run.start, partial);
                     }
                  }
               }
            } else {
               Entity caster = level.getEntity(run.start.entityId());
               if (caster != null) {
                  boolean aiming = crescent
                     ? level.getGameTime() - run.start.startTick() <= run.move.launchTick() + YunoCrescentKamaitachiMotion.AIM_UNTIL
                     : now - run.start.startTick() <= run.move.lockTick() + 40;
                  Vec3 goal = crescent && !(caster instanceof LocalPlayer) ? run.liveAim(now) : null;
                  if (aiming) {
                     run.aimed = goal != null ? aimedAt(level, caster, run.start, goal, partial) : follow(level, caster, run.start, partial);
                  } else {
                     CastStartPayload a = run.aimed;
                     run.aimed = new CastStartPayload(
                        a.entityId(), a.moveId(), a.startTick(), caster.getPosition(partial), a.yaw(), a.pitch(), a.aim(), a.groundY(), a.seed(), a.slot()
                     );
                  }
               }
            }
         }
      }
   }

   private static void releaseBeat(Minecraft mc, double now) {
      LocalPlayer player = mc.player;
      ClientCasts.Run run = player == null ? null : CASTS.get(player.getId());
      if (run != null && !run.released) {
         String beat = HitFeelSoundRules.releaseBeat(HitFeelRules.data(), run.move.id());
         int tick = beat == null ? -1 : HitFeelSoundRules.beatTick(run.move, beat);
         double late = now - (run.start.startTick() + tick);
         if (tick < 0 || late > 2.0) {
            run.released = true;
         } else if (!(late < 0.0)) {
            run.released = true;
            ClientHitFeelRelease.fire(System.nanoTime() * 1.0E-6 - late * 50.0);
            ClientHitFeelSound.release(player);
         }
      }
   }

   private static CastStartPayload aimedAt(ClientLevel level, Entity caster, CastStartPayload start, Vec3 goal, float partial) {
      Vec3 to = goal.subtract(caster.getEyePosition(partial));
      float[] rotation = to.lengthSqr() < 1.0E-8 ? new float[]{start.yaw(), start.pitch()} : CloverAimMath.rotation(to);
      return new CastStartPayload(
         start.entityId(),
         start.moveId(),
         start.startTick(),
         caster.getPosition(partial),
         rotation[0],
         rotation[1],
         goal,
         CloverCastService.ground(level, goal),
         start.seed(),
         start.slot()
      );
   }

   private static CastStartPayload follow(ClientLevel level, Entity caster, CastStartPayload start, float partial) {
      Vec3 eye = caster.getEyePosition(partial);
      Vec3 look = CloverShoulderAim.look(caster, partial);
      Vec3 end = CloverCastRules.aimEnd(eye, look);
      BlockHitResult block = SpellClip.clip(level, eye, end, caster);
      Vec3 blockHit = block.getType() == Type.MISS ? null : block.getLocation();
      Vec3 to = blockHit != null ? blockHit : end;
      AABB box = caster.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1.0);
      EntityHitResult entity = ProjectileUtil.getEntityHitResult(
         caster, eye, to, box, e -> !e.isSpectator() && e.isPickable() && e.isAlive(), eye.distanceToSqr(to)
      );
      Vec3 aim = CloverCastRules.pickAim(eye, look, blockHit, entity == null ? null : entity.getLocation());
      if (caster instanceof LocalPlayer local) {
         Vec3 crosshair = "yuno_crescent_kamaitachi".equals(start.moveId())
            ? CloverShoulderAim.shotTarget(local, partial, 16.0)
            : CloverShoulderAim.castTarget(local, partial, 16.0);
         if (crosshair != null && crosshair.distanceToSqr(eye) > 1.0E-6) {
            aim = crosshair;
            look = crosshair.subtract(eye).normalize();
         }
      }

      float[] rotation = CloverAimMath.rotation(look);
      CloverSwordAbility sword = CloverSwordAbility.of(start.moveId());
      if (sword != null && sword.flank()) {
         return start;
      } else {
         if (sword != null) {
            aim = sword.aim(start.origin(), rotation[0]);
         }

         CloverGrimoires.Move move = CloverGrimoires.move(start.moveId());
         CloverLotusKit.Page smoke = CloverLotusKit.page(start.moveId());
         boolean mobile = "yuno_towering_tornado".equals(start.moveId())
            || "yuno_wind_blades_shower".equals(start.moveId())
            || "yuno_crescent_kamaitachi".equals(start.moveId())
            || move != null && move.upper()
            || smoke != null && smoke.range() > 0
            || CloverSekkeKit.isPage(start.moveId())
            || CloverRevchiKit.isPage(start.moveId());
         Vec3 origin = mobile ? caster.getPosition(partial) : start.origin();
         return new CastStartPayload(
            start.entityId(),
            start.moveId(),
            start.startTick(),
            origin,
            rotation[0],
            rotation[1],
            aim,
            CloverCastService.ground(level, aim),
            start.seed(),
            start.slot()
         );
      }
   }

   @Nullable
   public static CastStartPayload active(int entityId, long gameTime) {
      ClientMarsEffects.Run mars = ClientMarsEffects.body(entityId, gameTime);
      if (mars != null) {
         return mars.placement(gameTime);
      } else {
         ClientLuckEffects.Run luck = ClientLuckEffects.body(entityId, gameTime);
         if (luck != null) {
            return luck.placement(gameTime);
         } else {
            ClientCasts.Run run = CASTS.get(entityId);
            if (run == null) {
               return null;
            } else if (over(run, gameTime)) {
               CASTS.remove(entityId);
               return null;
            } else {
               if ("mars_nemean_armor".equals(run.start.moveId())) {
                  ClientMarsEffects.Run armor = ClientMarsEffects.run(entityId, run.start.startTick(), run.start.moveId());
                  if (armor != null && (armor.formed != null || armor.off != null)) {
                     return null;
                  }
               }

               return run.aimed;
            }
         }
      }
   }

   public static void forEachNpc(ClientLevel level, BiConsumer<LivingEntity, CastStartPayload> action) {
      for (ClientCasts.Run run : CASTS.values()) {
         if (!over(run, level.getGameTime()) && level.getEntity(run.start.entityId()) instanceof LivingEntity caster && !(caster instanceof Player)) {
            action.accept(caster, run.aimed);
         }
      }
   }

   public static void wave(CastWavePayload payload) {
      ClientCasts.Run run = CASTS.get(payload.caster());
      if (run != null && run.start.startTick() == payload.start() && run.move.id().equals("knight_arrows_of_judgment")) {
         if (run.waveCenters == null) {
            run.waveCenters = new HashMap<>();
         }

         run.waveCenters.putIfAbsent(payload.tell(), payload.center());
      }
   }

   @Nullable
   static Vec3 waveCenter(CastStartPayload cast, int tell) {
      ClientCasts.Run run = CASTS.get(cast.entityId());
      return run != null && run.start.startTick() == cast.startTick() && run.waveCenters != null ? run.waveCenters.get(tell) : null;
   }

   @Nullable
   public static CastStartPayload current(int entityId, long startTick, String moveId) {
      ClientMarsEffects.Run mars = ClientMarsEffects.known(moveId) ? ClientMarsEffects.run(entityId, startTick, moveId) : null;
      if (mars != null && Minecraft.getInstance().level != null) {
         return mars.placement(
            (float)Minecraft.getInstance().level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)
         );
      } else {
         ClientLuckEffects.Run luck = ClientLuckEffects.known(moveId) ? ClientLuckEffects.run(entityId, startTick, moveId) : null;
         if (luck != null && Minecraft.getInstance().level != null) {
            return luck.placement(
               (float)Minecraft.getInstance().level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)
            );
         } else {
            ClientCasts.Run run = CASTS.get(entityId);
            return run != null && run.start.startTick() == startTick && run.start.moveId().equals(moveId) ? run.aimed : null;
         }
      }
   }

   private static boolean isEncounterRevchiBinding(@Nullable ClientLevel level, CastStartPayload cast) {
      return "revchi_iron_chain_binding".equals(cast.moveId()) && level != null && level.getEntity(cast.entityId()) instanceof CloverPerson;
   }

   static boolean following(int entityId, long startTick) {
      ClientCasts.Run run = CASTS.get(entityId);
      Minecraft mc = Minecraft.getInstance();
      int lockTick = run != null && isEncounterRevchiBinding(mc.level, run.start)
         ? CloverRevchiKit.binding().encounterCommit()
         : (run != null ? run.move.lockTick() : 0);
      return run != null
         && run.start.startTick() == startTick
         && mc.level != null
         && !CloverCastRules.aimLocked((double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) - startTick, lockTick);
   }

   static boolean locked(int entityId, long startTick) {
      ClientCasts.Run run = CASTS.get(entityId);
      return run == null || run.start.startTick() != startTick || run.serverLocked || !following(entityId, startTick);
   }

   public static boolean masterActive(int entityId, long startTick) {
      ClientCasts.Run run = CASTS.get(entityId);
      return run != null && run.start.startTick() == startTick && run.sound != null && Minecraft.getInstance().getSoundManager().isActive(run.sound);
   }

   @Nullable
   public static Vec3 started(int entityId) {
      ClientCasts.Run run = CASTS.get(entityId);
      return run == null ? null : run.start.aim();
   }

   public static double poseTick(CastStartPayload cast, double age) {
      if (ClientMarsEffects.known(cast.moveId())) {
         ClientMarsEffects.Run mars = ClientMarsEffects.run(cast.entityId(), cast.startTick(), cast.moveId());
         if (mars != null) {
            return mars.visualTick(cast.startTick() + age);
         }
      }

      if (ClientLuckEffects.known(cast.moveId())) {
         ClientLuckEffects.Run luck = ClientLuckEffects.run(cast.entityId(), cast.startTick(), cast.moveId());
         if (luck != null) {
            return luck.visualTick(cast.startTick() + age);
         }
      }

      if ("yuno_towering_tornado".equals(cast.moveId())) {
         double rising = CloverYunoTornadoClock.poseTick(cast, age);
         if (!Double.isNaN(rising)) {
            return rising;
         }
      }

      if ("sekke_shooting_star".equals(cast.moveId())) {
         return CloverSekkeSpecialMotion.ridePoseTick(age, ClientSekkeEffects.events(cast.entityId(), cast.startTick()));
      } else if (isEncounterRevchiBinding(Minecraft.getInstance().level, cast)) {
         CloverRevchiKit.MoveSpec b = CloverRevchiKit.binding();
         return RevchiBindingAimRules.encounterVisualTick(
            age, b.beat("release"), b.commit(), b.beat("travel"), b.impact(), b.encounterCommit(), b.encounterImpact()
         );
      } else {
         return ClientMimosaEffects.poseTick(cast, age);
      }
   }

   private static boolean over(ClientCasts.Run run, long gameTime) {
      long age = gameTime - run.start.startTick();
      return age > run.move.lastTick() + 200 ? true : poseTick(run.start, age) > run.move.lastTick();
   }

   private static void prune(long gameTime) {
      CASTS.values().removeIf(run -> over(run, gameTime));
   }

   private static void onLoggingOut(LoggingOut event) {
      clear();
   }

   public static void conceal(int caster) {
      ClientCasts.Run run = CASTS.remove(caster);
      if (run != null) {
         run.stopSound();
      }

      ClientModes.conceal(caster);
      CloverPhaseArenas.conceal(caster);
      CloverActiveCasts.conceal(caster);
      ClientLuckSound.conceal(caster);
      ClientMarsSound.conceal(caster);
      ClientLuckEffects.conceal(caster);
      ClientMarsEffects.conceal(caster);
      ClientMimosaEffects.conceal(caster);
      ClientSekkeEffects.conceal(caster);
      ClientLotusEffects.conceal(caster);
      ClientHeathEffects.conceal(caster);
      CloverLocalAudio.conceal(caster);
      ClientMimosaSound.conceal(caster);
      CloverNoelleAudio.conceal(caster);
      CloverRevchiAudio.conceal(caster);
      ClientRevchiPrimarySource.conceal(caster);
      CloverSekkeAudio.conceal(caster);
      ClientTells.conceal(caster);
   }

   private static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide()) {
         if (event.getEntity() instanceof LivingEntity actor && (actor instanceof Player || actor instanceof CloverFighter)) {
            int id = actor.getId();
            if (!actor.isDeadOrDying()) {
               conceal(id);
               EnemyBars.conceal(id);
               if (FighterPhase.of(actor) != null) {
                  CloverCombatMusic.conceal(id);
               }

               return;
            }

            ClientModes.conceal(id);
            ClientLuckEffects.conceal(id);
            ClientMarsEffects.conceal(id);
            ClientLuckSound.conceal(id);
            ClientMarsSound.conceal(id);
         }

         ClientCasts.Run leaving = CASTS.remove(event.getEntity().getId());
         if (leaving != null) {
            leaving.stopSound();
         }

         CloverLocalAudio.forgetSource(event.getEntity().getId());
      }
   }

   private static void onLevelUnload(Unload event) {
      if (event.getLevel().isClientSide()) {
         clear();
      }
   }

   private static void clear() {
      CloverLocalAudio.clearPositional();
      CloverNoelleAudio.clear();
      CloverSekkeAudio.clear();
      CloverRevchiAudio.clear();
      ClientRevchiPrimarySource.clear();
      CASTS.values().forEach(ClientCasts.Run::stopSound);
      CASTS.clear();
   }

   private static final class Run {
      final CastStartPayload start;
      final CloverGrimoires.Move move;
      @Nullable
      final ClientShowerFootwork footwork;
      CastStartPayload aimed;
      @Nullable
      Map<Integer, Vec3> waveCenters;
      boolean serverLocked;
      boolean openingPending;
      boolean waterOpeningQueued;
      @Nullable
      CloverCastSound sound;
      long shaken = Long.MIN_VALUE;
      boolean released;
      @Nullable
      Vec3 liveGoal;
      @Nullable
      Vec3 liveFrom;
      double liveAt;

      @Nullable
      Vec3 liveAim(double now) {
         return this.liveGoal != null && this.liveFrom != null ? this.liveFrom.lerp(this.liveGoal, Math.clamp(now - this.liveAt, 0.0, 1.0)) : this.liveGoal;
      }

      Run(CastStartPayload start, CloverGrimoires.Move move) {
         this.start = start;
         this.move = move;
         this.aimed = start;
         this.footwork = "yuno_wind_blades_shower".equals(start.moveId()) ? new ClientShowerFootwork(start, move.endTick()) : null;
      }

      void playOpening(Entity caster) {
         if (!CloverYunoScore.BANK.scores().containsKey(this.move.id())) {
            if (CloverSekkeScore.SCORES.containsKey(this.move.id())) {
               CloverSekkeAudio.start(this.start);
            } else if (CloverRevchiScore.BANK.scores().containsKey(this.move.id())) {
               CloverRevchiAudio.start(this.start);
            } else {
               if (!this.waterOpeningQueued && CloverNoelleKit.isPage(this.move.id())) {
                  CloverNoelleAudio.start(this.start);
                  this.waterOpeningQueued = true;
               }

               CloverMoveSounds.CastMaster master = CloverMoveSounds.castMaster(this.move.id());
               if (this.sound == null && master != null) {
                  long now = caster.level().getGameTime();
                  this.openingPending = now < this.start.startTick();
                  if (!this.openingPending) {
                     SoundSource category = caster instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
                     this.sound = new CloverCastSound(this.start, master, category, now);
                     Minecraft.getInstance().getSoundManager().play(this.sound);
                  }
               }
            }
         }
      }

      void stopSound() {
         if (this.sound != null) {
            this.sound.cancel();
         }
      }
   }
}
