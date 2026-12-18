package com.blockclover.client.encounter;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.encounter.SoftWallRules;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.network.GhostLookPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class ClientFightGroups {
   private static final Map<Integer, ClientFightGroups.Ghost> GHOSTS = new HashMap<>();
   private static final Map<Integer, ClientFightGroups.GhostLook> LOOKS = new HashMap<>();
   @Nullable
   private static ClientFightGroups.Arena arena;
   @Nullable
   private static ClientArenaBoundary boundary;
   @Nullable
   private static ClientArenaBoundary softWalls;
   private static final List<ClientArenaBoundary> BOUNDARIES = new ArrayList<>();
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static int arenaPackets;
   @Nullable
   private static BiConsumer<Vec3, Vec3> positionObserver;
   private static List<SoftWallRules.Wall> doors = List.of();
   private static int visibleDoors;
   @Nullable
   static BiConsumer<Integer, Float> opacityObserver;
   static boolean previousGhost;
   static boolean flatGhostFill;

   public static void observePositions(@Nullable BiConsumer<Vec3, Vec3> observer) {
      if (AUDIT) {
         positionObserver = observer;
      }
   }

   public static void receivedPosition(Vec3 before, Vec3 after) {
      if (positionObserver != null) {
         positionObserver.accept(before, after);
      }
   }

   private ClientFightGroups() {
   }

   public static ClientFightGroups.Visibility visibility(Entity entity) {
      if (hasGhost(entity.getId())) {
         return ClientFightGroups.Visibility.GHOST;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         return level != null && level.getEntity(entity.getId()) == entity ? ClientFightGroups.Visibility.FULL : ClientFightGroups.Visibility.HIDDEN;
      }
   }

   public static boolean hasGhost(int entityId) {
      return GHOSTS.containsKey(entityId);
   }

   public static double ghostDistance(int id, Vec3 camera, double tick) {
      ClientFightGroups.Ghost ghost = GHOSTS.get(id);
      if (ghost == null) {
         return Double.POSITIVE_INFINITY;
      } else {
         Vec3 feet = ghost.position(tick);
         return camera.distanceTo(new Vec3(feet.x, Math.clamp(camera.y, feet.y, feet.y + 1.8 * ghostScale(id)), feet.z));
      }
   }

   public static void setGhostLook(int id, long key) {
      setGhostLook(id, key, 1.0F);
   }

   public static void setGhostLook(int id, long key, float raceScale) {
      if (Minecraft.getInstance().level != null) {
         LOOKS.put(id, new ClientFightGroups.GhostLook(GhostLookPayload.appearance(key), raceScale));
      }
   }

   @Nullable
   static CloverAppearance ghostAppearance(int id) {
      ClientFightGroups.GhostLook look = LOOKS.get(id);
      return look == null ? null : look.appearance();
   }

   static float ghostScale(int id) {
      ClientFightGroups.GhostLook look = LOOKS.get(id);
      return look == null ? 1.0F : look.scale();
   }

   public static boolean matchesGhostLook(int id, long key, float scale) {
      ClientFightGroups.GhostLook look = LOOKS.get(id);
      return look != null && look.scale() == scale && look.appearance().equals(GhostLookPayload.appearance(key));
   }

   public static boolean hasArena() {
      return arena != null;
   }

   public static boolean crossedEntranceSince(double tick) {
      return boundary != null && boundary.enteredSince(tick);
   }

   public static void previousPresentationForCapture(boolean enabled) {
      previousGhostForCapture(enabled);
   }

   public static boolean drewGhostAndBarrier() {
      return EncounterPresentationRenderer.drewPresentation();
   }

   public static void previousGhostForCapture(boolean enabled) {
      previousGhost = Boolean.getBoolean("blockclover.clientAudit") && enabled;
   }

   public static void flatGhostFillForCapture(boolean enabled) {
      flatGhostFill = Boolean.getBoolean("blockclover.clientAudit") && enabled;
   }

   public static void observeGhostOpacity(@Nullable BiConsumer<Integer, Float> observer) {
      opacityObserver = observer;
   }

   static Collection<ClientFightGroups.Ghost> ghosts() {
      return GHOSTS.values();
   }

   @Nullable
   static ClientFightGroups.Arena arena() {
      return arena;
   }

   static List<ClientArenaBoundary> boundaries() {
      return BOUNDARIES;
   }

   public static List<ClientFightGroups.GateView> gateViews() {
      return BOUNDARIES.isEmpty() ? List.of() : ManaSealRenderer.views();
   }

   public static int arenaPackets() {
      return arenaPackets;
   }

   public static int softWallCount() {
      return softWalls == null ? 0 : (int)softWalls.gates().stream().filter(FogGateState::active).count();
   }

   public static void setSoftWalls(List<SoftWallRules.Wall> walls) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null) {
         SoftWalls.install(mc.player, walls);
         doors = walls;
         showNearbyDoors(mc, true);
      }
   }

   private static void showNearbyDoors(Minecraft mc, boolean changed) {
      int mask = 0;
      Vec3 p = mc.player.position();

      for (int i = 0; i < doors.size(); i++) {
         SoftWallRules.Wall w = doors.get(i);
         if (w.visible() && !(Math.abs(p.y - w.feet().y) > 12.0)) {
            double dx = Math.abs(p.x - w.feet().x);
            double dz = Math.abs(p.z - w.feet().z);
            boolean normalX = Math.abs(Math.sin(w.yaw())) > 0.5;
            dx = Math.max(0.0, dx - (normalX ? 0.5 : w.width() * 0.5));
            dz = Math.max(0.0, dz - (normalX ? w.width() * 0.5 : 0.5));
            if (dx * dx + dz * dz <= 144.0) {
               mask |= 1 << i;
            }
         }
      }

      if (changed || visibleDoors != mask) {
         visibleDoors = mask;
         if (softWalls == null) {
            if (mask == 0) {
               return;
            }

            softWalls = new ClientArenaBoundary(p);
            BOUNDARIES.add(softWalls);
         }

         ArrayList<FogGateState.Shape> shapes = new ArrayList<>();

         for (int ix = 0; ix < doors.size(); ix++) {
            if ((mask & 1 << ix) != 0) {
               SoftWallRules.Wall w = doors.get(ix);
               shapes.add(new FogGateState.Shape(w.feet(), w.yaw(), w.width(), 0.0F, 0.0F));
            }
         }

         softWalls.reconcile(shapes, mc.level.getGameTime());
      }
   }

   public static void register(IEventBus bus) {
      bus.addListener(ManaSealRenderer::register);
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         bus.addListener(ManaBarrierRenderer::register);
      }

      bus.addListener(GhostWorldRenderer::register);
      NeoForge.EVENT_BUS.addListener(EncounterPresentationRenderer::draw);
      NeoForge.EVENT_BUS.addListener(e -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null) {
            if (!doors.isEmpty()) {
               showNearbyDoors(mc, false);
            }

            for (int i = BOUNDARIES.size() - 1; i >= 0; i--) {
               ClientArenaBoundary group = BOUNDARIES.get(i);
               group.tick(mc.level, mc.player.position(), mc.player.getEyePosition());
               if (group.gates().isEmpty()) {
                  BOUNDARIES.remove(i);
                  if (group == softWalls) {
                     softWalls = null;
                  }
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> clear());
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   public static void ghost(int id, Vec3 feet, float yaw, boolean moving, boolean crouching, boolean remove) {
      if (remove) {
         GHOSTS.remove(id);
         LOOKS.remove(id);
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            double tick = level.getGameTime();
            ClientFightGroups.Ghost old = GHOSTS.get(id);
            if (old == null) {
               ClientCasts.conceal(id);
               CloverCombatMusic.conceal(id);
            }

            boolean continuous = old != null && old.feet().distanceToSqr(feet) < 16.0;
            ClientFightGroups.Gait gait = ClientFightGroups.Gait.IDLE;
            if (crouching) {
               gait = ClientFightGroups.Gait.CROUCH;
            } else if (moving) {
               Vec3 delta = continuous ? feet.subtract(old.feet()) : Vec3.ZERO;
               double angle = Math.toRadians(yaw);
               gait = delta.z * Math.cos(angle) - delta.x * Math.sin(angle) < -0.001 ? ClientFightGroups.Gait.BACK : ClientFightGroups.Gait.WALK;
            }

            boolean changed = continuous && old.gait() != gait;
            GHOSTS.put(
               id,
               new ClientFightGroups.Ghost(
                  id,
                  continuous ? old.position(tick) : feet,
                  feet,
                  continuous ? old.rotation(tick) : yaw,
                  yaw,
                  tick,
                  gait,
                  changed ? old.gait() : (continuous ? old.priorGait() : gait),
                  !changed && continuous ? old.changed() : tick
               )
            );
         }
      }
   }

   public static void setArena(@Nullable Vec3 center, float radius) {
      setArena(center, radius, false);
   }

   public static void setArena(@Nullable Vec3 center, float radius, boolean admitted) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (mc.level != null && player != null) {
         SoftWalls.arena(player, center, radius, admitted);
         if (AUDIT) {
            arenaPackets++;
         }

         long tick = mc.level.getGameTime();
         if (center != null && arena != null && arena.center().equals(center) && arena.radius() == radius && boundary != null) {
            boundary.admitted(admitted, tick);
         } else {
            if (boundary != null) {
               boundary.close(tick);
            }

            boundary = null;
            arena = null;
            if (center != null && !(radius <= 0.0F)) {
               Vec3 radial = new Vec3(player.getX() - center.x, 0.0, player.getZ() - center.z);
               radial = radial.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : radial.normalize();
               Vec3 threshold = center.add(radial.scale(radius));
               arena = new ClientFightGroups.Arena(center, radius, ground(mc.level, threshold), (float)Math.atan2(radial.x, radial.z));

               for (ClientArenaBoundary existing : BOUNDARIES) {
                  if (existing.radius == radius && existing.center.equals(center)) {
                     boundary = existing;
                     boundary.admitted(admitted, tick);
                     return;
                  }
               }

               boundary = new ClientArenaBoundary(mc.level, center, radius, player.position(), admitted);
               BOUNDARIES.add(boundary);
            }
         }
      }
   }

   static Vec3 ground(ClientLevel level, Vec3 anchor) {
      BlockPos base = BlockPos.containing(anchor);
      if (!level.hasChunkAt(base)) {
         return anchor;
      } else {
         double nearest = Double.POSITIVE_INFINITY;
         double feet = anchor.y;

         for (int dy = -16; dy <= 16; dy++) {
            BlockPos block = base.offset(0, dy, 0);
            VoxelShape surface = level.getBlockState(block).getCollisionShape(level, block);
            if (!surface.isEmpty() && level.getBlockState(block.above()).getCollisionShape(level, block.above()).isEmpty()) {
               double top = block.getY() + surface.max(Axis.Y);
               double distance = Math.abs(top - anchor.y);
               if (distance < nearest) {
                  feet = top;
                  nearest = distance;
               }
            }
         }

         return new Vec3(anchor.x, feet, anchor.z);
      }
   }

   private static void clear() {
      ManaSealRenderer.close();
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         ManaBarrierRenderer.close();
      }

      GhostWorldRenderer.close();
      GHOSTS.clear();
      LOOKS.clear();
      opacityObserver = null;
      positionObserver = null;
      previousGhost = false;
      flatGhostFill = false;
      arena = null;
      boundary = null;
      softWalls = null;
      BOUNDARIES.clear();
      doors = List.of();
      visibleDoors = 0;
      arenaPackets = 0;
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         SoftWalls.install(player, doors);
         SoftWalls.arena(player, null, 0.0, false);
      }
   }

   record Arena(Vec3 center, float radius, Vec3 threshold, float yaw) {
   }

   static enum Gait {
      IDLE,
      WALK,
      BACK,
      CROUCH;
   }

   public record GateView(Vec3 feet, boolean following, boolean rendered, float opacity, float rippleAge, float height) {
   }

   record Ghost(
      int id,
      Vec3 previous,
      Vec3 feet,
      float previousYaw,
      float yaw,
      double received,
      ClientFightGroups.Gait gait,
      ClientFightGroups.Gait priorGait,
      double changed
   ) {
      double blend(double tick) {
         return Mth.clamp((tick - this.received) / 2.0, 0.0, 1.0);
      }

      Vec3 position(double tick) {
         return this.previous.lerp(this.feet, this.blend(tick));
      }

      float rotation(double tick) {
         return Mth.rotLerp((float)this.blend(tick), this.previousYaw, this.yaw);
      }
   }

   private record GhostLook(CloverAppearance appearance, float scale) {
   }

   public static enum Visibility {
      FULL,
      GHOST,
      HIDDEN;
   }
}
