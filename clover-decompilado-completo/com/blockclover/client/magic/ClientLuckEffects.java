package com.blockclover.client.magic;

import com.blockclover.client.character.PlayerContextPose;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.vfx.CloverLuckWorldVisuals;
import com.blockclover.combat.CloverLuckMeleeRules;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverModeSyncRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientLuckEffects {
   private static final LinkedHashMap<ClientLuckEffects.Key, ClientLuckEffects.Run> RUNS = new LinkedHashMap<>();
   private static final Map<AbstractClientPlayer, ClientLuckEffects.MeleeAnim> MELEE_ANIMS = new WeakHashMap<>();

   private ClientLuckEffects() {
   }

   public static boolean known(@Nullable String id) {
      if (id != null) {
         switch (id) {
            case "luck_thunder_god_boots":
            case "luck_thunder_god_gloves":
            case "luck_lightning_blitz":
            case "luck_mana_sense_flicker":
            case "luck_thunderclap_crumbling_orb":
               return true;
         }
      }

      return false;
   }

   public static double equipmentHeldTick(String move, double age, double endAge) {
      double hold;
      double loop;
      double end;
      if ("luck_thunder_god_boots".equals(move)) {
         hold = 34.0;
         loop = 28.0;
         end = 62.0;
      } else {
         if (!"luck_thunder_god_gloves".equals(move)) {
            return Math.max(0.0, age);
         }

         hold = 32.0;
         loop = 40.0;
         end = 72.0;
      }

      if (!Double.isNaN(endAge)) {
         return end + Math.max(0.0, endAge);
      } else {
         double clamped = Math.max(0.0, age);
         if (clamped < hold) {
            return clamped;
         } else {
            double phase = (clamped - hold) % loop;
            return hold + (phase < 0.0 ? phase + loop : phase);
         }
      }
   }

   public static List<ClientLuckEffects.Run> activeEquipment(int owner, double now) {
      List<ClientLuckEffects.Run> out = new ArrayList<>(2);

      for (ClientLuckEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && !r.finished(now)) {
            String m = r.cast.move();
            if ("luck_thunder_god_boots".equals(m) || "luck_thunder_god_gloves".equals(m)) {
               out.add(r);
            }
         }
      }

      return out;
   }

   public static boolean wearing(int owner) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      } else {
         long now = level.getGameTime();

         for (ClientLuckEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == owner
               && !r.finished(now)
               && ("luck_thunder_god_boots".equals(r.cast.move()) || "luck_thunder_god_gloves".equals(r.cast.move()))) {
               return true;
            }
         }

         if (level.getEntity(owner) instanceof LivingEntity living && living.isAlive() && !living.isSpectator() && !ClientFightGroups.hasGhost(owner)) {
            CloverLuckStatus st = CloverLuckStatus.of(living);
            return st.boots() || st.gloves();
         } else {
            return false;
         }
      }
   }

   public static boolean wearingGloves(int owner) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      } else {
         long now = level.getGameTime();

         for (ClientLuckEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == owner && !r.finished(now) && "luck_thunder_god_gloves".equals(r.cast.move())) {
               return true;
            }
         }

         return level.getEntity(owner) instanceof LivingEntity living && living.isAlive() && !living.isSpectator() && !ClientFightGroups.hasGhost(owner)
            ? CloverLuckStatus.of(living).gloves()
            : false;
      }
   }

   public static boolean glovesCoverArms(int owner) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return false;
      } else {
         double now = (double)level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

         for (ClientLuckEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == owner && !r.finished(now) && "luck_thunder_god_gloves".equals(r.cast.move())) {
               double vt = r.visualTick(now);
               if (vt >= 24.0 && vt < 77.0) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public static int tuckMask(int owner) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return 0;
      } else {
         double now = (double)level.getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
         int mask = 0;

         for (ClientLuckEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == owner && !r.finished(now)) {
               String m = r.cast.move();
               if ("luck_thunder_god_gloves".equals(m)) {
                  double vt = r.visualTick(now);
                  if (vt >= 12.0 && vt <= 87.0) {
                     mask |= 2;
                  }
               } else if ("luck_thunder_god_boots".equals(m)) {
                  double vt = r.visualTick(now);
                  if (vt >= 12.0 && vt <= 84.0) {
                     mask |= 4;
                  }
               }
            }
         }

         if (mask != 6
            && level.getEntity(owner) instanceof LivingEntity living
            && living.isAlive()
            && !living.isSpectator()
            && !ClientFightGroups.hasGhost(owner)) {
            CloverLuckStatus st = CloverLuckStatus.of(living);
            if (st.gloves() && !hasRun(owner, "luck_thunder_god_gloves", now)) {
               mask |= 2;
            }

            if (st.boots() && !hasRun(owner, "luck_thunder_god_boots", now)) {
               mask |= 4;
            }
         }

         return mask;
      }
   }

   private static boolean hasRun(int owner, String move, double now) {
      for (ClientLuckEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && move.equals(r.cast.move()) && !r.finished(now)) {
            return true;
         }
      }

      return false;
   }

   private static boolean hasNonEndingRun(int owner, String move, double now) {
      for (ClientLuckEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && move.equals(r.cast.move()) && !r.finished(now) && r.off == null) {
            return true;
         }
      }

      return false;
   }

   public static void reconcile(ClientLevel level, double now) {
      Iterator<Entry<ClientLuckEffects.Key, ClientLuckEffects.Run>> it = RUNS.entrySet().iterator();

      while (it.hasNext()) {
         ClientLuckEffects.Run r = it.next().getValue();
         if (r.finished(now)) {
            r.cancelled = true;
            it.remove();
            CloverLuckWorldVisuals.remove(r);
         } else {
            String m = r.cast.move();
            if ("luck_thunder_god_boots".equals(m) || "luck_thunder_god_gloves".equals(m)) {
               int owner = r.cast.casterId();
               if (ClientFightGroups.hasGhost(owner)) {
                  r.cancelled = true;
                  it.remove();
                  CloverLuckWorldVisuals.remove(r);
               } else {
                  Entity ent = level.getEntity(owner);
                  boolean present = ent instanceof LivingEntity;
                  boolean alive = present && ent.isAlive() && !ent.isSpectator();
                  boolean statusActive = alive
                     && ("luck_thunder_god_boots".equals(m) ? CloverLuckStatus.of((LivingEntity)ent).boots() : CloverLuckStatus.of((LivingEntity)ent).gloves());
                  if (statusActive) {
                     r.sawStatusActive = true;
                     r.statusOffSince = Double.NaN;
                  } else if (Double.isNaN(r.statusOffSince)) {
                     r.statusOffSince = now;
                  }

                  double age = Math.max(0.0, now - r.cast.start());
                  double offElapsed = Double.isNaN(r.statusOffSince) ? 0.0 : Math.max(0.0, now - r.statusOffSince);
                  if (CloverModeSyncRules.reconcile(present, alive, statusActive, true, r.off != null, r.synthetic, r.sawStatusActive, age, offElapsed)
                     == CloverModeSyncRules.ReconcileAction.DROP) {
                     r.cancelled = true;
                     it.remove();
                     CloverLuckWorldVisuals.remove(r);
                  }
               }
            }
         }
      }

      long gameTick = level.getGameTime();

      for (AbstractClientPlayer player : level.players()) {
         if (player.isAlive() && !player.isSpectator() && !ClientFightGroups.hasGhost(player.getId())) {
            CloverLuckStatus st = CloverLuckStatus.of(player);
            if (st.boots() && !hasNonEndingRun(player.getId(), "luck_thunder_god_boots", now)) {
               synthesizeHeld(player, "luck_thunder_god_boots", gameTick);
            }

            if (st.gloves() && !hasNonEndingRun(player.getId(), "luck_thunder_god_gloves", now)) {
               synthesizeHeld(player, "luck_thunder_god_gloves", gameTick);
            }
         }
      }
   }

   private static void synthesizeHeld(AbstractClientPlayer player, String move, long gameTick) {
      long start = CloverModeSyncRules.syntheticStartTick(gameTick, move);
      Vec3 pos = player.position();
      Vec3 aim = pos.add(player.getLookAngle().scale(8.0));
      CloverLuckEventPayload payload = new CloverLuckEventPayload(player.getId(), move, start, "release", -1, -1, pos, aim, player.yBodyRot, gameTick, 0);
      ClientLuckEffects.Key key = new ClientLuckEffects.Key(player.getId(), start, move);
      if (!RUNS.containsKey(key)) {
         evictIfFull();
         ClientLuckEffects.Run r = new ClientLuckEffects.Run(payload, true);
         RUNS.put(key, r);
         CloverLuckWorldVisuals.accept(r);
      }
   }

   private static void evictIfFull() {
      while (RUNS.size() >= 64) {
         Entry<ClientLuckEffects.Key, ClientLuckEffects.Run> evicted = RUNS.pollFirstEntry();
         if (evicted != null) {
            evicted.getValue().cancelled = true;
            CloverLuckWorldVisuals.remove(evicted.getValue());
         }
      }
   }

   public static void receive(CloverLuckEventPayload e) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         if (ClientFightGroups.hasGhost(e.casterId())) {
            conceal(e.casterId());
         } else if (e.event().equals("shove")) {
            ClientLuckEffects.Run r = run(e.casterId(), e.start(), "luck_thunder_god_gloves");
            if (r != null && r.off == null) {
               r.shoveTick = Math.max(r.shoveTick, e.tick());
            }
         } else {
            ClientLuckSound.accept(e);
            if (known(e.move())) {
               long now = level.getGameTime();
               Iterator<Entry<ClientLuckEffects.Key, ClientLuckEffects.Run>> it = RUNS.entrySet().iterator();

               while (it.hasNext()) {
                  ClientLuckEffects.Run existing = it.next().getValue();
                  if (existing.finished(now)) {
                     existing.cancelled = true;
                     it.remove();
                     CloverLuckWorldVisuals.remove(existing);
                  }
               }

               if ("cancel".equals(e.event())) {
                  it = RUNS.entrySet().iterator();

                  while (it.hasNext()) {
                     ClientLuckEffects.Run existing = it.next().getValue();
                     if (existing.cast.casterId() == e.casterId()
                        && existing.cast.move().equals(e.move())
                        && (
                           existing.cast.start() == e.start()
                              || existing.synthetic
                              || "luck_thunder_god_boots".equals(e.move())
                              || "luck_thunder_god_gloves".equals(e.move())
                        )) {
                        existing.cancelled = true;
                        it.remove();
                        CloverLuckWorldVisuals.remove(existing);
                     }
                  }
               } else {
                  if ("off".equals(e.event()) && ("luck_thunder_god_boots".equals(e.move()) || "luck_thunder_god_gloves".equals(e.move()))) {
                     it = RUNS.entrySet().iterator();

                     while (it.hasNext()) {
                        ClientLuckEffects.Run existing = it.next().getValue();
                        if (existing.synthetic && existing.cast.casterId() == e.casterId() && existing.cast.move().equals(e.move())) {
                           existing.cancelled = true;
                           it.remove();
                           CloverLuckWorldVisuals.remove(existing);
                        }
                     }
                  }

                  ClientLuckEffects.Key key = new ClientLuckEffects.Key(e.casterId(), e.start(), e.move());
                  ClientLuckEffects.Run r = RUNS.get(key);
                  if (r == null) {
                     if (!e.event().equals("cast") && !e.event().equals("release")) {
                        return;
                     }

                     if ("luck_thunder_god_boots".equals(e.move()) || "luck_thunder_god_gloves".equals(e.move())) {
                        Iterator<Entry<ClientLuckEffects.Key, ClientLuckEffects.Run>> itx = RUNS.entrySet().iterator();

                        while (itx.hasNext()) {
                           ClientLuckEffects.Run existing = itx.next().getValue();
                           if (existing.synthetic && existing.cast.casterId() == e.casterId() && existing.cast.move().equals(e.move())) {
                              existing.cancelled = true;
                              itx.remove();
                              CloverLuckWorldVisuals.remove(existing);
                           }
                        }
                     }

                     evictIfFull();
                     r = new ClientLuckEffects.Run(e);
                     RUNS.put(key, r);
                  }

                  if (!r.history.contains(e)) {
                     r.history.add(e);
                     String var15 = e.event();
                     switch (var15) {
                        case "release":
                           if (r.formed == null) {
                              r.formed = e;
                           }
                           break;
                        case "dash":
                           r.dash = e;
                           break;
                        case "counter":
                           r.counter = e;
                           r.off = e;
                           break;
                        case "whiff":
                           r.whiff = e;
                           r.off = e;
                           break;
                        case "off":
                           r.off = e;
                     }

                     CloverLuckWorldVisuals.accept(r);
                  }
               }
            }
         }
      }
   }

   @Nullable
   public static ClientLuckEffects.Run run(int owner, long start, String move) {
      return RUNS.get(new ClientLuckEffects.Key(owner, start, move));
   }

   @Nullable
   public static ClientSwordLocomotion.Frame shoveFrame(AbstractClientPlayer player, double at) {
      CloverLuckStatus status = CloverLuckStatus.of(player);
      if (status.gloves() && !status.boots() && player.isAlive()) {
         for (ClientLuckEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == player.getId() && r.off == null && !r.cancelled && "luck_thunder_god_gloves".equals(r.cast.move())) {
               double age = at - r.shoveTick;
               if (!(age < 0.0) && !(age >= 4.0)) {
                  String clip = ComboOneMotion.meleeTake("run_fast_loop");
                  double seconds = Math.max(0.0, age - 1.0) / 20.0;
                  ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(clip, seconds, true);
                  if (age > 2.0) {
                     String idle = ComboOneMotion.meleeTake("idle_combat");
                     ComboOneMotion.Pose standing = ComboOneMotion.sampleLocomotion(idle, at / 20.0 % ComboOneMotion.locomotionDuration(idle), true);
                     pose = ComboOneMotion.blend(pose, standing, (float)CloverLuckMeleeRules.smoothstep((age - 2.0) / 2.0));
                  }

                  return new ClientSwordLocomotion.Frame(clip, seconds, player.yBodyRot, pose);
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   @Nullable
   public static CloverLuckEventPayload latest(int owner, String move) {
      CloverLuckEventPayload found = null;

      for (ClientLuckEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && r.cast.move().equals(move)) {
            found = r.cast;
         }
      }

      return found;
   }

   public static List<CloverLuckEventPayload> events(int owner, long start, String move) {
      ClientLuckEffects.Run r = run(owner, start, move);
      return r == null ? List.of() : r.events();
   }

   @Nullable
   public static ClientLuckEffects.Run body(int owner, double now) {
      ClientLuckEffects.Run chosen = null;
      int priority = 0;

      for (ClientLuckEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && !r.finished(now)) {
            double age = now - r.cast.start();
            String var10 = r.cast.move();

            int p = switch (var10) {
               case "luck_lightning_blitz" -> age < 28.0 ? 5 : 0;
               case "luck_mana_sense_flicker" -> r.counter != null ? (now - r.counter.tick() < 20.0 ? 5 : 0) : (r.whiff == null && age < 13.0 ? 4 : 0);
               case "luck_thunderclap_crumbling_orb" -> age < (r.cast.gloved() ? 30 : 36) ? 5 : 0;
               case "luck_thunder_god_boots", "luck_thunder_god_gloves" -> !(age < 10.0) && (r.off == null || !(now - r.off.tick() < 12.0)) ? 0 : 2;
               default -> 0;
            };
            if (p > 0 && p >= priority) {
               chosen = r;
               priority = p;
            }
         }
      }

      return chosen;
   }

   public static boolean guarding(LivingEntity entity, double now) {
      if (entity.isAlive() && !entity.isSpectator() && CloverLuckStatus.of(entity).guarding()) {
         ClientLuckEffects.Run action = body(entity.getId(), now);
         return action == null || action.cast.move().equals("luck_thunder_god_boots") || action.cast.move().equals("luck_thunder_god_gloves");
      } else {
         return false;
      }
   }

   public static boolean meleeActive(AbstractClientPlayer player, double at) {
      CloverLuckStatus status = CloverLuckStatus.of(player);
      if (status.meleeStep() < 0 || status.meleeForm() == 0) {
         return false;
      } else if (player.isAlive() && !player.isSpectator()) {
         double rawLocal = at - status.meleeStart();
         if (rawLocal < -10.0) {
            return false;
         } else {
            double local = Math.max(0.0, rawLocal);
            CloverLuckKit.ComboStep step = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
            return step != null && local < step.length();
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static ClientSwordLocomotion.Frame meleeFrame(AbstractClientPlayer player, float partialTick) {
      CloverLuckStatus status = CloverLuckStatus.of(player);
      if (status.meleeStep() < 0 || status.meleeForm() == 0) {
         MELEE_ANIMS.remove(player);
         return null;
      } else if (player.isAlive() && !player.isSpectator()) {
         double now = (double)player.level().getGameTime() + partialTick;
         double rawLocal = now - status.meleeStart();
         if (rawLocal < -10.0) {
            return null;
         } else {
            double local = Math.max(0.0, rawLocal);
            CloverLuckKit.ComboStep step = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
            if (step != null && !(local >= step.length())) {
               ClientLuckEffects.MeleeAnim anim = MELEE_ANIMS.computeIfAbsent(player, ignored -> new ClientLuckEffects.MeleeAnim());
               if (anim.lastFrame != null
                  && Math.abs(now - anim.lastFrameAt) < 1.0E-6
                  && anim.activeForm == status.meleeForm()
                  && anim.activeStep == status.meleeStep()
                  && anim.activeStart == status.meleeStart()) {
                  return anim.lastFrame;
               } else {
                  if (now < anim.lastAt - 1.0 || now - anim.lastAt > 20.0) {
                     anim.activeForm = 0;
                     anim.activeStep = -1;
                     anim.activeClip = null;
                     anim.blend = null;
                  }

                  double sec = local / 20.0;
                  String clipId;
                  ComboOneMotion.Pose rawPose;
                  if (step.clip() != null) {
                     clipId = step.clip();
                     rawPose = ComboOneMotion.sampleTakeInPlace(clipId, sec);
                  } else {
                     if (step.combo() == null) {
                        return null;
                     }

                     CloverComboDef combo = CloverComboDef.get(step.combo());
                     if (combo == null || combo.step(step.step()) == null) {
                        return null;
                     }

                     clipId = "luck_kick_" + step.step();
                     rawPose = PlayerContextPose.fromKeyed(combo.pose(step.step(), local, null, 0.0, 0.0), now);
                  }

                  CloverLuckKit.MeleeMotion motion = CloverLuckKit.DATA.meleeMotion();
                  double entryTicks = motion != null ? motion.entryBlendTicks() : 2.4;
                  double chainTicks = motion != null ? motion.chainBlendTicks() : 3.0;
                  double exitTicks = motion != null ? motion.exitBlendTicks() : 5.0;
                  boolean newStep = anim.activeForm != status.meleeForm() || anim.activeStep != status.meleeStep() || anim.activeStart != status.meleeStart();
                  if (newStep) {
                     boolean isChain = anim.activeStep >= 0 && anim.lastPose != null && Math.abs(now - anim.lastAt) < 4.0;
                     if (isChain) {
                        double span = CloverLuckMeleeRules.blendSpanTicks(chainTicks, step.hit());
                        String liveFromClip = anim.blend == null ? anim.activeClip : null;
                        anim.blend = new ClientLuckEffects.MeleeBlend(anim.lastPose, liveFromClip, anim.activeStart, anim.lastYaw, now, span);
                     } else {
                        ClientSwordLocomotion.Frame prior = ClientMeleeLocomotion.lastPose(player, now, 6.0);
                        if (prior != null) {
                           double span = CloverLuckMeleeRules.blendSpanTicks(entryTicks, step.hit());
                           anim.blend = new ClientLuckEffects.MeleeBlend(prior.pose(), null, 0L, prior.bodyYaw(), now, span);
                        } else {
                           anim.blend = null;
                        }
                     }

                     anim.activeForm = status.meleeForm();
                     anim.activeStep = status.meleeStep();
                     anim.activeStart = status.meleeStart();
                     anim.activeClip = step.clip();
                  }

                  float yaw = status.meleeYaw();
                  ComboOneMotion.Pose pose = rawPose;
                  if (anim.blend != null) {
                     double u = (now - anim.blend.startAt()) / Math.max(0.01, anim.blend.durationTicks());
                     if (u >= 1.0) {
                        anim.blend = null;
                     } else {
                        float w = (float)CloverLuckMeleeRules.smoothstep(u);
                        yaw = Mth.rotLerp(w, anim.blend.fromYaw(), status.meleeYaw());
                        ComboOneMotion.Pose outgoing = anim.blend.fromClip() != null
                           ? ComboOneMotion.sampleTakeInPlace(anim.blend.fromClip(), Math.max(0.0, (now - anim.blend.fromStart()) / 20.0))
                           : anim.blend.fromPose();
                        if (outgoing != null) {
                           ComboOneMotion.Pose outRebased = ComboOneMotion.rebaseYaw(outgoing, Mth.wrapDegrees(anim.blend.fromYaw() - yaw));
                           ComboOneMotion.Pose inRebased = ComboOneMotion.rebaseYaw(rawPose, Mth.wrapDegrees(status.meleeYaw() - yaw));
                           pose = ComboOneMotion.blend(outRebased, inRebased, w);
                        }
                     }
                  }

                  if (status.meleeForm() == 2
                     && status.meleeStep() == CloverLuckKit.DATA.combos().boots().size() - 1
                     && exitTicks > 0.0
                     && local > step.length() - exitTicks) {
                     float recovery = (float)CloverLuckMeleeRules.smoothstep((local - step.length() + exitTicks) / exitTicks);
                     String idle = ComboOneMotion.meleeTake("idle_combat");
                     double seconds = now / 20.0 % ComboOneMotion.locomotionDuration(idle);
                     pose = ComboOneMotion.blend(pose, ComboOneMotion.sampleLocomotion(idle, seconds, true), recovery);
                  }

                  anim.lastAt = now;
                  anim.lastYaw = yaw;
                  anim.lastPose = pose;
                  ClientSwordLocomotion.Frame frame = new ClientSwordLocomotion.Frame(clipId, sec, yaw, pose);
                  anim.lastFrameAt = now;
                  anim.lastFrame = frame;
                  ClientMeleeLocomotion.recordExternalAttack(player, now, yaw, pose, frame, exitTicks);
                  return frame;
               }
            } else {
               MELEE_ANIMS.remove(player);
               return null;
            }
         }
      } else {
         MELEE_ANIMS.remove(player);
         return null;
      }
   }

   static void conceal(int owner) {
      Iterator<Entry<ClientLuckEffects.Key, ClientLuckEffects.Run>> it = RUNS.entrySet().iterator();

      while (it.hasNext()) {
         Entry<ClientLuckEffects.Key, ClientLuckEffects.Run> entry = it.next();
         if (entry.getKey().owner == owner) {
            entry.getValue().cancelled = true;
            it.remove();
         }
      }

      CloverLuckWorldVisuals.conceal(owner);
   }

   public static void clear() {
      RUNS.clear();
      MELEE_ANIMS.clear();
      ClientLuckMelee.clear();
      CloverLuckWorldVisuals.clear();
   }

   private record Key(int owner, long start, String move) {
   }

   private static final class MeleeAnim {
      int activeForm = 0;
      int activeStep = -1;
      long activeStart;
      @Nullable
      String activeClip;
      @Nullable
      ClientLuckEffects.MeleeBlend blend;
      double lastAt = Double.NEGATIVE_INFINITY;
      float lastYaw;
      @Nullable
      ComboOneMotion.Pose lastPose;
      double lastFrameAt = Double.NEGATIVE_INFINITY;
      @Nullable
      ClientSwordLocomotion.Frame lastFrame;
   }

   private record MeleeBlend(
      @Nullable ComboOneMotion.Pose fromPose, @Nullable String fromClip, long fromStart, float fromYaw, double startAt, double durationTicks
   ) {
   }

   public static final class Run {
      public final CloverLuckEventPayload cast;
      private final List<CloverLuckEventPayload> history = new ArrayList<>();
      private final List<CloverLuckEventPayload> view = Collections.unmodifiableList(this.history);
      @Nullable
      public CloverLuckEventPayload formed;
      @Nullable
      public CloverLuckEventPayload dash;
      @Nullable
      public CloverLuckEventPayload counter;
      @Nullable
      public CloverLuckEventPayload whiff;
      @Nullable
      public CloverLuckEventPayload off;
      public boolean cancelled;
      public final boolean synthetic;
      boolean sawStatusActive;
      double statusOffSince = Double.NaN;
      private long shoveTick = Long.MIN_VALUE;

      private Run(CloverLuckEventPayload c) {
         this(c, false);
      }

      private Run(CloverLuckEventPayload c, boolean synthetic) {
         this.cast = c;
         this.synthetic = synthetic;
         if (synthetic) {
            this.formed = c;
            this.sawStatusActive = true;
         }
      }

      public List<CloverLuckEventPayload> events() {
         return this.view;
      }

      @Nullable
      public CloverLuckEventPayload event(String kind, int step) {
         for (int i = this.history.size() - 1; i >= 0; i--) {
            CloverLuckEventPayload e = this.history.get(i);
            if (e.event().equals(kind) && e.step() == step) {
               return e;
            }
         }

         return null;
      }

      public boolean finished(double now) {
         double age = now - this.cast.start();
         if (!this.cancelled && !(age < -60.0)) {
            String var5 = this.cast.move();

            return switch (var5) {
               case "luck_thunder_god_boots" -> this.off != null && now - this.off.tick() > 28.0;
               case "luck_thunder_god_gloves" -> this.off != null && now - this.off.tick() > 26.0;
               case "luck_lightning_blitz" -> age > 46.0;
               case "luck_mana_sense_flicker" -> this.off != null ? now - this.off.tick() > (this.counter != null ? 34 : 10) : age > 52.0;
               case "luck_thunderclap_crumbling_orb" -> age > 62.0;
               default -> true;
            };
         } else {
            return true;
         }
      }

      public double visualTick(double now) {
         double age = Math.max(0.0, now - this.cast.start());
         String var5 = this.cast.move();

         return switch (var5) {
            case "luck_thunder_god_boots", "luck_thunder_god_gloves" -> ClientLuckEffects.equipmentHeldTick(
               this.cast.move(), age, this.off == null ? Double.NaN : Math.max(0.0, now - this.off.tick())
            );
            case "luck_lightning_blitz" -> age;
            case "luck_mana_sense_flicker" -> this.counter != null
               ? 17.0 + Math.max(0.0, now - this.counter.tick())
               : (this.whiff != null ? 17.0 + Math.min(2.0, Math.max(0.0, now - this.whiff.tick())) : Math.min(age, 17.0));
            case "luck_thunderclap_crumbling_orb" -> this.cast.gloved() ? age + CloverLuckKit.DATA.equipment().gloves().orbSpeedupTicks() : age;
            default -> age;
         };
      }

      public CastStartPayload placement(double now) {
         Minecraft mc = Minecraft.getInstance();
         long whole = (long)Math.floor(now);
         float part = (float)(now - whole);
         Entity entity = mc.level == null ? null : mc.level.getEntity(this.cast.casterId());
         boolean equipment = this.cast.move().equals("luck_thunder_god_boots") || this.cast.move().equals("luck_thunder_god_gloves");
         if (equipment) {
            Vec3 origin = entity == null
               ? this.cast.origin()
               : (entity instanceof AbstractClientPlayer avatar ? ClientDodgePose.renderFeet(avatar, part, avatar.getPosition(part)) : entity.getPosition(part));
            float yaw = entity instanceof LivingEntity l ? Mth.rotLerp(part, l.yBodyRotO, l.yBodyRot) : this.cast.yaw();
            Vec3 aim = entity == null ? this.cast.pos() : origin.add(entity.getLookAngle().scale(8.0));
            return new CastStartPayload(
               this.cast.casterId(), this.cast.move(), this.cast.start(), origin, yaw, entity == null ? 0.0F : entity.getXRot(), aim, origin.y, 0
            );
         } else {
            CloverLuckEventPayload locked = this.counter != null ? this.counter : (this.dash != null ? this.dash : (this.off != null ? this.off : null));
            Vec3 origin = locked != null ? locked.origin() : (entity == null ? this.cast.origin() : entity.getPosition(part));
            float yaw = locked != null ? locked.yaw() : (entity instanceof LivingEntity l ? l.getYHeadRot() : this.cast.yaw());
            Vec3 aim = locked != null
               ? locked.pos()
               : (entity == null ? this.cast.pos() : origin.add(entity.getLookAngle().scale(Math.max(4.0, this.cast.origin().distanceTo(this.cast.pos())))));
            return new CastStartPayload(
               this.cast.casterId(), this.cast.move(), this.cast.start(), origin, yaw, entity == null ? 0.0F : entity.getXRot(), aim, origin.y, 0
            );
         }
      }
   }
}
