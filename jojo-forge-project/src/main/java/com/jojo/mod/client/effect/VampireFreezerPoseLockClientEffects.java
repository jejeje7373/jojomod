package com.jojo.mod.client.effect;

import com.jojo.mod.network.S2CVampireFreezerPoseLockPacket;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderPlayerEvent.Post;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireFreezerPoseLockClientEffects {
   private static final Map<Integer, VampireFreezerPoseLockClientEffects.PoseLock> ACTIVE = new HashMap<>();
   private static final Map<Integer, VampireFreezerPoseLockClientEffects.SavedPose> SAVED = new HashMap<>();

   private VampireFreezerPoseLockClientEffects() {
   }

   public static void setPoseLock(S2CVampireFreezerPoseLockPacket packet) {
      if (packet.durationTicks() <= 0) {
         ACTIVE.remove(packet.entityId());
         SAVED.remove(packet.entityId());
      } else {
         ACTIVE.put(
            packet.entityId(),
            new VampireFreezerPoseLockClientEffects.PoseLock(
               packet.durationTicks(), packet.directYaw(), packet.startYaw(), packet.endYaw(), packet.pitch(), packet.directHoldTicks(), packet.sweepTicks()
            )
         );
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Iterator<Entry<Integer, VampireFreezerPoseLockClientEffects.PoseLock>> iterator = ACTIVE.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<Integer, VampireFreezerPoseLockClientEffects.PoseLock> entry = iterator.next();
            VampireFreezerPoseLockClientEffects.PoseLock lock = entry.getValue();
            lock.remainingTicks--;
            if (lock.remainingTicks <= 0) {
               iterator.remove();
               SAVED.remove(entry.getKey());
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      ACTIVE.clear();
      SAVED.clear();
   }

   public static boolean isActiveFor(Player player) {
      return player != null && ACTIVE.containsKey(player.getId());
   }

   public static float getRenderYaw(Player player, float fallbackYaw) {
      if (player == null) {
         return fallbackYaw;
      } else {
         VampireFreezerPoseLockClientEffects.PoseLock lock = ACTIVE.get(player.getId());
         return lock != null ? lock.currentYaw() : fallbackYaw;
      }
   }

   public static float getRenderPitch(Player player, float fallbackPitch) {
      if (player == null) {
         return fallbackPitch;
      } else {
         VampireFreezerPoseLockClientEffects.PoseLock lock = ACTIVE.get(player.getId());
         return lock != null ? lock.pitch : fallbackPitch;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      Player player = event.getEntity();
      VampireFreezerPoseLockClientEffects.PoseLock lock = ACTIVE.get(player.getId());
      if (lock != null) {
         SAVED.put(player.getId(), VampireFreezerPoseLockClientEffects.SavedPose.capture(player));
         applyRenderOnlyPose(player, lock.currentYaw(), lock.pitch);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      Player player = event.getEntity();
      VampireFreezerPoseLockClientEffects.SavedPose saved = SAVED.remove(player.getId());
      if (saved != null) {
         saved.restore(player);
      }
   }

   private static void applyRenderOnlyPose(Player player, float yaw, float pitch) {
      player.setYRot(yaw);
      player.yRotO = yaw;
      player.setXRot(pitch);
      player.xRotO = pitch;
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static float lerpDegrees(float from, float to, float t) {
      float delta = wrapDegrees(to - from);
      return wrapDegrees(from + delta * t);
   }

   private static float wrapDegrees(float degrees) {
      float wrapped = degrees % 360.0F;
      if (wrapped >= 180.0F) {
         wrapped -= 360.0F;
      }

      if (wrapped < -180.0F) {
         wrapped += 360.0F;
      }

      return wrapped;
   }

   private static final class PoseLock {
      private int remainingTicks;
      private final int totalTicks;
      private final float directYaw;
      private final float startYaw;
      private final float endYaw;
      private final float pitch;
      private final int directHoldTicks;
      private final int sweepTicks;

      private PoseLock(int remainingTicks, float directYaw, float startYaw, float endYaw, float pitch, int directHoldTicks, int sweepTicks) {
         this.remainingTicks = Math.max(1, remainingTicks);
         this.totalTicks = Math.max(1, remainingTicks);
         this.directYaw = directYaw;
         this.startYaw = startYaw;
         this.endYaw = endYaw;
         this.pitch = pitch;
         this.directHoldTicks = Mth.clamp(directHoldTicks, 0, this.totalTicks - 1);
         this.sweepTicks = Mth.clamp(sweepTicks, 1, this.totalTicks);
      }

      private float currentYaw() {
         int elapsed = this.totalTicks - this.remainingTicks;
         if (elapsed <= this.directHoldTicks) {
            return this.directYaw;
         } else {
            int sweepElapsed = elapsed - this.directHoldTicks;
            if (sweepElapsed >= this.sweepTicks) {
               return this.endYaw;
            } else {
               float t = Mth.clamp((float)sweepElapsed / (float)Math.max(1, this.sweepTicks), 0.0F, 1.0F);
               float eased = 1.0F - (1.0F - t) * (1.0F - t);
               return VampireFreezerPoseLockClientEffects.lerpDegrees(this.startYaw, this.endYaw, eased);
            }
         }
      }
   }

   private static record SavedPose(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static VampireFreezerPoseLockClientEffects.SavedPose capture(Player player) {
         return new VampireFreezerPoseLockClientEffects.SavedPose(
            player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.yBodyRot, player.yBodyRotO, player.getYHeadRot(), player.yHeadRotO
         );
      }

      private void restore(Player player) {
         player.setYRot(this.yRot);
         player.yRotO = this.yRotO;
         player.setXRot(this.xRot);
         player.xRotO = this.xRotO;
         player.setYBodyRot(this.yBodyRot);
         player.yBodyRotO = this.yBodyRotO;
         player.setYHeadRot(this.yHeadRot);
         player.yHeadRotO = this.yHeadRotO;
      }
   }
}
