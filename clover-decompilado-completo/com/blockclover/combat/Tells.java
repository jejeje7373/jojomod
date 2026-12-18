package com.blockclover.combat;

import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastStartPayload;
import com.blockclover.worldevent.EventBattle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class Tells {
   private static final Map<UUID, Tells.ActiveTell> LAST = new HashMap<>();
   private static final List<Tells.Listener> LISTENERS = new CopyOnWriteArrayList<>();

   private Tells() {
   }

   public static void observe(Tells.Listener listener) {
      LISTENERS.add(listener);
   }

   public static void show(LivingEntity caster, TellShape shape, int ticks) {
      show(caster, shape, ticks, "");
   }

   public static void show(LivingEntity caster, TellShape shape, int ticks, String moveId) {
      show(caster, shape, ticks, moveId, null, 0);
   }

   public static void show(LivingEntity caster, TellShape shape, int ticks, String moveId, TellPayload.Authored authored) {
      show(caster, shape, ticks, moveId, authored, 0);
   }

   public static void sequence(LivingEntity caster, TellShape shape, int ticks, int holdTicks) {
      show(caster, shape, ticks, "", null, holdTicks);
   }

   private static void show(LivingEntity caster, TellShape shape, int ticks, String moveId, @Nullable TellPayload.Authored authored, int holdTicks) {
      if (ticks > 0 && !caster.level().isClientSide()) {
         long start = HitStun.now(caster);
         TellPayload payload = new TellPayload(caster.getId(), shape, start, ticks, authored, holdTicks);
         boolean drawnByCast = moveId.startsWith("knight_");
         Tells.ActiveTell last = LAST.get(caster.getUUID());
         if (!drawnByCast
            && last != null
            && !last.drawnByCast
            && !last.payload.moving()
            && last.payload.startTick() == start
            && !last.payload.shape().equals(shape)) {
            List<TellPayload> others = new ArrayList<>(last.simultaneous);
            others.add(last.payload);
            LAST.put(caster.getUUID(), new Tells.ActiveTell(payload, false, start, false, List.copyOf(others)));
         } else {
            LAST.put(caster.getUUID(), new Tells.ActiveTell(payload, drawnByCast));
         }

         if (!drawnByCast) {
            PacketDistributor.sendToPlayersTrackingEntity(caster, payload, new CustomPacketPayload[0]);
         }

         for (Tells.Listener listener : LISTENERS) {
            listener.onTell(caster, shape, start, ticks, moveId);
         }
      }
   }

   public static TellShape follow(LivingEntity caster, TellShape shape, long startTick, int ticks, long lockTick) {
      return followInternal(caster, shape, startTick, ticks, lockTick, false);
   }

   public static TellShape followAir(LivingEntity caster, TellShape shape, long startTick, int ticks, long lockTick) {
      return followInternal(caster, shape, startTick, ticks, lockTick, true);
   }

   private static TellShape followInternal(LivingEntity caster, TellShape shape, long startTick, int ticks, long lockTick, boolean airborne) {
      if (ticks > 0 && !caster.level().isClientSide()) {
         long now = HitStun.now(caster);
         if (now >= startTick + ticks) {
            return shape;
         } else {
            Tells.ActiveTell last = LAST.get(caster.getUUID());
            boolean sameCast = last != null && last.payload.startTick() == startTick;
            if (sameCast && last.payload.locked()) {
               return last.payload.shape();
            } else {
               TellPayload.Authored authored = sameCast ? last.payload.authored() : null;
               int holdTicks = sameCast ? last.payload.holdTicks() : 0;
               boolean air = airborne;
               TellShape chosen = shape;
               if (sameCast && !WarningRules.takes(shape.origin().distanceTo(last.payload.shape().origin()), now, lockTick)) {
                  chosen = last.payload.shape();
                  air = last.payload.airborne();
               }

               boolean changed = !sameCast || last.payload.airborne() != air || !sameShape(last.payload.shape(), chosen);
               if (sameCast && last.lastSendTick == now && !changed) {
                  return chosen;
               } else if (sameCast && !changed && !last.wasMoving) {
                  return chosen;
               } else {
                  long effectiveLock = lockTick > 0L ? lockTick : (sameCast ? last.payload.lockTick() : startTick + ticks);
                  TellPayload payload = new TellPayload(caster.getId(), chosen, startTick, ticks, authored, holdTicks, now, effectiveLock, false, air);
                  LAST.put(caster.getUUID(), new Tells.ActiveTell(payload, false, now, changed));
                  PacketDistributor.sendToPlayersTrackingEntity(caster, payload, new CustomPacketPayload[0]);
                  if (!sameCast) {
                     for (Tells.Listener listener : LISTENERS) {
                        listener.onTell(caster, chosen, startTick, ticks, "");
                     }
                  }

                  return chosen;
               }
            }
         }
      } else {
         return shape;
      }
   }

   public static TellShape lock(LivingEntity caster, TellShape exactShape, long startTick) {
      if (caster.level().isClientSide()) {
         return exactShape;
      } else {
         Tells.ActiveTell last = LAST.get(caster.getUUID());
         return last != null && last.payload.startTick() == startTick ? lock(caster, exactShape, startTick, last.payload.airborne()) : exactShape;
      }
   }

   public static TellShape lock(LivingEntity caster, TellShape exactShape, long startTick, boolean airborne) {
      if (caster.level().isClientSide()) {
         return exactShape;
      } else {
         long now = HitStun.now(caster);
         Tells.ActiveTell last = LAST.get(caster.getUUID());
         if (last != null && last.payload.startTick() == startTick) {
            TellPayload p = last.payload;
            if (p.locked()) {
               return p.shape();
            } else if (now >= startTick + p.duration()) {
               return exactShape;
            } else {
               TellShape chosen = exactShape;
               boolean air = airborne;
               if (!WarningRules.takes(exactShape.origin().distanceTo(p.shape().origin()), now, now)) {
                  chosen = p.shape();
                  air = p.airborne();
               }

               TellPayload payload = new TellPayload(caster.getId(), chosen, startTick, p.ticks(), p.authored(), p.holdTicks(), now, now, true, air);
               LAST.put(caster.getUUID(), new Tells.ActiveTell(payload, false, now, false));
               PacketDistributor.sendToPlayersTrackingEntity(caster, payload, new CustomPacketPayload[0]);
               return chosen;
            }
         } else {
            return exactShape;
         }
      }
   }

   public static void move(LivingEntity caster, TellShape shape, long startTick, int ticks) {
      if (!caster.level().isClientSide()) {
         long now = HitStun.now(caster);
         if (now < startTick + ticks) {
            Tells.ActiveTell last = LAST.get(caster.getUUID());
            boolean sameCast = last != null && last.payload.startTick() == startTick;
            if (!sameCast || !last.payload.locked()) {
               TellPayload.Authored authored = sameCast ? last.payload.authored() : null;
               int holdTicks = sameCast ? last.payload.holdTicks() : 0;
               long lockTick = sameCast && last.payload.lockTick() > 0L ? last.payload.lockTick() : startTick + ticks;
               boolean air = sameCast && last.payload.airborne();
               TellPayload payload = new TellPayload(caster.getId(), shape, startTick, ticks, authored, holdTicks, now, lockTick, false, air);
               if (sameCast) {
                  LAST.put(caster.getUUID(), new Tells.ActiveTell(payload, false, now, true));
               }

               PacketDistributor.sendToPlayersTrackingEntity(caster, payload, new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static boolean sameShape(TellShape a, TellShape b) {
      return a.kind() == b.kind()
         && a.origin().x == b.origin().x
         && a.origin().y == b.origin().y
         && a.origin().z == b.origin().z
         && a.yaw() == b.yaw()
         && a.length() == b.length()
         && a.radius() == b.radius()
         && a.halfAngle() == b.halfAngle();
   }

   public static void spellTick(LivingEntity caster, CastStartPayload locked, long age, long lock, CloverGrimoires.Move move) {
      for (CombatTable.ShapeRow row : CombatTable.get().moves().get(locked.moveId())) {
         if (row.params().has("tell") && !TellShape.reaims(row) && age == Math.max(lock, (long)row.params().get("tell").getAsInt())) {
            Map<String, Double> beats = Map.of("travel", (double)move.launchTick(), "impact", (double)move.impactTick());
            double hit = CombatRules.time(row.from(), beats);
            TellPayload.Authored authored = CloverGrimoires.banditSpell(locked.moveId()) ? new TellPayload.Authored(locked.moveId(), locked.startTick()) : null;
            int hold = "kiln_slag_pools".equals(locked.moveId()) ? (int)Math.max(0L, Math.round(CombatRules.time(row.to(), beats) - hit)) : 0;
            show(caster, TellShape.spell(row, locked), (int)((Double.isNaN(hit) ? move.impactTick() : Math.round(hit)) - age), locked.moveId(), authored, hold);
         }
      }
   }

   public static void interrupt(LivingEntity caster) {
      if (!EventBattle.hasLaunchedSpell(caster)) {
         if (!CloverSekkeCombat.hasActiveLizardWarning(caster)) {
            if (!CloverMimosaCombat.hasActiveFieldWarning(caster)) {
               CloverCastService.Running cast = CloverCastService.casting(caster);
               if (cast == null || HitStun.now(caster) < cast.launchTick()) {
                  drop(caster);
               }
            }
         }
      }
   }

   public static void drop(LivingEntity caster) {
      Tells.ActiveTell last = LAST.remove(caster.getUUID());
      if (last != null && !last.drawnByCast && running(last.payload, HitStun.now(caster))) {
         PacketDistributor.sendToPlayersTrackingEntity(
            caster, new TellPayload(caster.getId(), TellShape.circle(Vec3.ZERO, 0.0), 0L, 0), new CustomPacketPayload[0]
         );
      }
   }

   public static int left(LivingEntity caster) {
      Tells.ActiveTell last = LAST.get(caster.getUUID());
      return last == null ? 0 : (int)Math.max(0L, last.payload.startTick() + last.payload.duration() - HitStun.now(caster));
   }

   private static boolean running(TellPayload payload, long now) {
      return now < payload.startTick() + payload.duration();
   }

   @Nullable
   public static TellPayload active(LivingEntity caster) {
      Tells.ActiveTell last = LAST.get(caster.getUUID());
      return last != null && running(last.payload, HitStun.now(caster)) ? last.payload : null;
   }

   static void onStartTracking(StartTracking event) {
      Tells.ActiveTell last = LAST.get(event.getTarget().getUUID());
      if (last != null && !last.drawnByCast && event.getEntity() instanceof ServerPlayer tracker) {
         long now = tracker.level().getGameTime();

         for (TellPayload other : last.simultaneous) {
            if (running(other, now)) {
               PacketDistributor.sendToPlayer(tracker, other, new CustomPacketPayload[0]);
            }
         }

         if (running(last.payload, now)) {
            PacketDistributor.sendToPlayer(tracker, last.payload, new CustomPacketPayload[0]);
         }
      }
   }

   static void forget(UUID caster) {
      LAST.remove(caster);
   }

   static void clear() {
      LAST.clear();
   }

   private record ActiveTell(TellPayload payload, boolean drawnByCast, long lastSendTick, boolean wasMoving, List<TellPayload> simultaneous) {
      ActiveTell(TellPayload payload, boolean drawnByCast, long lastSendTick, boolean wasMoving) {
         this(payload, drawnByCast, lastSendTick, wasMoving, List.of());
      }

      ActiveTell(TellPayload payload, boolean drawnByCast) {
         this(payload, drawnByCast, payload.sampleTick(), false);
      }
   }

   @FunctionalInterface
   public interface Listener {
      void onTell(LivingEntity var1, TellShape var2, long var3, int var5, String var6);
   }
}
