package com.blockclover.encounter;

import com.blockclover.network.SoftWallsPayload;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class SoftWalls {
   private SoftWalls() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (blocked(e.getPlayer(), e.getTarget())) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof Player p && blocked(p, e.getTarget())) {
            e.setCanceled(true);
         }
      });
   }

   private static boolean blocked(Player p, Vec3 target) {
      return active(p) && clipDestination(p, target) != target;
   }

   @Nullable
   private static SoftWalls.State state(Player player) {
      return ((SoftWalls.Holder)player).blockclover$gates();
   }

   public static boolean active(Player player) {
      return state(player) != null && player.isAlive() && !player.isSpectator();
   }

   public static void apply(ServerPlayer player, List<SoftWallRules.Wall> walls) {
      SoftWalls.State old = state(player);
      if (old == null ? !walls.isEmpty() : !old.doors.equals(walls)) {
         if (walls.size() > 32) {
            throw new IllegalArgumentException("Too many gates for one player");
         } else {
            List<SoftWallRules.Wall> copy = List.copyOf(walls);
            install(player, copy);
            if (player.connection != null) {
               PacketDistributor.sendToPlayer(player, new SoftWallsPayload(copy), new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static void clear(ServerPlayer player) {
      apply(player, List.of());
   }

   public static void install(Player player, List<SoftWallRules.Wall> walls) {
      SoftWalls.State old = state(player);
      Vec3 center = old == null ? null : old.center;
      ((SoftWalls.Holder)player)
         .blockclover$gates(
            walls.isEmpty() && center == null
               ? null
               : new SoftWalls.State(List.copyOf(walls), center, old == null ? 0.0 : old.radius, old != null && old.admitted)
         );
   }

   public static void arena(Player player, @Nullable Vec3 center, double radius, boolean admitted) {
      SoftWalls.State old = state(player);
      List<SoftWallRules.Wall> doors = old == null ? List.of() : old.doors;
      ((SoftWalls.Holder)player).blockclover$gates(doors.isEmpty() && center == null ? null : new SoftWalls.State(doors, center, radius, admitted));
   }

   @Nullable
   public static Player mover(Entity entity) {
      if (entity instanceof Player p) {
         return p;
      } else {
         return entity.isVehicle() && entity.getControllingPassenger() instanceof Player driver ? driver : null;
      }
   }

   public static Vec3 clipMovement(Entity entity, Vec3 delta) {
      Player p = mover(entity);
      return p != null && active(p) ? sweep(p, p.position(), delta, p.getBbWidth() * 0.5, 0.0) : delta;
   }

   public static Vec3 clipDestination(Player p, Vec3 target) {
      if (!active(p)) {
         return target;
      } else {
         Vec3 from = p.position();
         Vec3 delta = target.subtract(from);
         Vec3 step = sweep(p, from, delta, p.getBbWidth() * 0.5, 0.0);
         if (step == delta) {
            return target;
         } else {
            Vec3 safe = from.add(step);
            return p.level().hasChunkAt(BlockPos.containing(safe)) && p.level().noCollision(p, p.getBoundingBox().move(step)) ? safe : from;
         }
      }
   }

   public static boolean blocksStep(ServerPlayer player, Vec3 from, Vec3 to, double pad, double extraHeight) {
      if (!active(player)) {
         return false;
      } else {
         Vec3 delta = to.subtract(from);
         return sweep(player, from, delta, pad, extraHeight) != delta;
      }
   }

   private static Vec3 sweep(Player p, Vec3 from, Vec3 delta, double half, double extraHeight) {
      SoftWalls.State gates = state(p);
      return gates == null
         ? delta
         : SoftWallRules.sweep(gates.doors, gates.center, gates.radius, gates.admitted, from, delta, half, p.getBbHeight(), extraHeight);
   }

   public interface Holder {
      @Nullable
      SoftWalls.State blockclover$gates();

      void blockclover$gates(@Nullable SoftWalls.State var1);
   }

   public record State(List<SoftWallRules.Wall> doors, @Nullable Vec3 center, double radius, boolean admitted) {
   }
}
