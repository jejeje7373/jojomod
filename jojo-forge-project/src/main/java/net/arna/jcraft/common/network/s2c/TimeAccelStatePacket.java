package net.arna.jcraft.common.network.s2c;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.TickEvent.ServerLevelTick;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;

public class TimeAccelStatePacket {
   private static final Int2ObjectMap<TimeAccelStatePacket.TimeAcceleration> accelerations = new Int2ObjectOpenHashMap();
   private static final Object lock = new Object();
   private static final WeakHashMap<Level, Long> startDayTime = new WeakHashMap<>();

   public static void init() {
      TickEvent.SERVER_POST.register(TimeAccelStatePacket::tick);
      if (Platform.getEnv() == Dist.CLIENT) {
         ClientTickEvent.CLIENT_POST.register((Client)c -> {
            if (!c.hasSingleplayerServer()) {
               tick(c);
            }
         });
      }

      TickEvent.SERVER_LEVEL_POST.register((ServerLevelTick)world -> {
         if (world.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            applyAcceleration(world, world::setDayTime);
         }
      });
   }

   public static void addAcceleration(int mihEntityId, int duration, long startTime) {
      synchronized (lock) {
         accelerations.put(mihEntityId, new TimeAccelStatePacket.TimeAcceleration(duration, mihEntityId, startTime));
      }
   }

   public static void removeAcceleration(int mihEntityId) {
      synchronized (lock) {
         accelerations.remove(mihEntityId);
      }
   }

   public static void sendStart(@NonNull MadeInHeavenEntity mih, int duration) {
      if (mih == null) {
         throw new NullPointerException("mih is marked non-null but is null");
      } else {
         long time = System.currentTimeMillis();
         if (Objects.requireNonNull(mih.getEntityWorld().getServer()).isDedicatedServer()) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeEnum(TimeAccelStatePacket.State.START);
            buf.writeVarInt(mih.getId());
            buf.writeVarInt(duration);
            buf.writeLong(time);
            NetworkManager.sendToPlayers(((ServerLevel)mih.level()).players(), JPacketRegistry.S2C_TIME_ACCELERATION_STATE, buf);
         }

         synchronized (lock) {
            accelerations.put(mih.getId(), new TimeAccelStatePacket.TimeAcceleration(duration, mih.getId(), time));
         }
      }
   }

   public static void sendStop(@NonNull MadeInHeavenEntity mih) {
      if (mih == null) {
         throw new NullPointerException("mih is marked non-null but is null");
      } else {
         if (Objects.requireNonNull(mih.getServer()).isDedicatedServer()) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeEnum(TimeAccelStatePacket.State.STOP);
            buf.writeVarInt(mih.getId());
            NetworkManager.sendToPlayers(((ServerLevel)mih.level()).players(), JPacketRegistry.S2C_TIME_ACCELERATION_STATE, buf);
         }

         synchronized (lock) {
            accelerations.remove(mih.getId());
         }
      }
   }

   private static double someBsArnaPutTogetherInDesmos(double x) {
      return Math.sqrt(1.0 - Math.pow(2.0 * x * x - 1.0, 2.0));
   }

   private static double integralOfSomeBsArnaPutTogetherInDesmos(double x) {
      double x2 = x * x;
      return (x2 - 1.0) * Math.sqrt(1.0 - x2) + 1.0;
   }

   public static void applyAcceleration(Level world, Consumer<Long> dayTimeSetter) {
      if (accelerations.isEmpty()) {
         startDayTime.put(world, -1L);
      } else {
         long start = startDayTime.getOrDefault(world, Long.valueOf(-1L));
         if (start < 0L) {
            startDayTime.put(world, start = world.getDayTime());
         }

         long total = accelerations.values()
            .stream()
            .filter(ta -> ta.isValid(world))
            .mapToLong(
               ta -> (long)Mth.lerp(
                     integralOfSomeBsArnaPutTogetherInDesmos(
                        Math.min(1.0, (double)(System.currentTimeMillis() - ta.getStartTime()) / ((double)ta.getInitialDuration() * 50.0))
                     ),
                     0.0,
                     240000.0
                  )
            )
            .sum();
         dayTimeSetter.accept(start + total);
      }
   }

   private static void tick(Object o) {
      synchronized (lock) {
         if (!accelerations.isEmpty()) {
            boolean done = accelerations.values().stream().allMatch(ta -> {
               if (ta.getDuration() > 0) {
                  ta.decrementDuration();
               }

               return ta.getDuration() <= 0;
            });
            if (done) {
               accelerations.clear();
            }
         }
      }
   }

   public static enum State {
      START,
      STOP;
   }

   public static class TimeAcceleration {
      private int duration;
      private double lastAcceleration;
      private final int initialDuration;
      private final long startTime;
      private final int entityId;

      public TimeAcceleration(int duration, int entityId, long startTime) {
         this.duration = this.initialDuration = duration;
         this.entityId = entityId;
         this.startTime = startTime;
      }

      public boolean isValid(Level world) {
         return world.isClientSide() || world.getEntity(this.entityId) instanceof MadeInHeavenEntity;
      }

      public void decrementDuration() {
         this.duration--;
      }

      public int getDuration() {
         return this.duration;
      }

      public double getLastAcceleration() {
         return this.lastAcceleration;
      }

      public int getInitialDuration() {
         return this.initialDuration;
      }

      public long getStartTime() {
         return this.startTime;
      }

      public int getEntityId() {
         return this.entityId;
      }

      public void setDuration(int duration) {
         this.duration = duration;
      }

      public void setLastAcceleration(double lastAcceleration) {
         this.lastAcceleration = lastAcceleration;
      }

      @Override
      public boolean equals(Object o) {
         if (o == this) {
            return true;
         } else if (!(o instanceof TimeAccelStatePacket.TimeAcceleration other)) {
            return false;
         } else if (!other.canEqual(this)) {
            return false;
         } else if (this.getDuration() != other.getDuration()) {
            return false;
         } else if (Double.compare(this.getLastAcceleration(), other.getLastAcceleration()) != 0) {
            return false;
         } else if (this.getInitialDuration() != other.getInitialDuration()) {
            return false;
         } else {
            return this.getStartTime() != other.getStartTime() ? false : this.getEntityId() == other.getEntityId();
         }
      }

      protected boolean canEqual(Object other) {
         return other instanceof TimeAccelStatePacket.TimeAcceleration;
      }

      @Override
      public int hashCode() {
         int PRIME = 59;
         int result = 1;
         result = result * 59 + this.getDuration();
         long $lastAcceleration = Double.doubleToLongBits(this.getLastAcceleration());
         result = result * 59 + (int)($lastAcceleration >>> 32 ^ $lastAcceleration);
         result = result * 59 + this.getInitialDuration();
         long $startTime = this.getStartTime();
         result = result * 59 + (int)($startTime >>> 32 ^ $startTime);
         return result * 59 + this.getEntityId();
      }

      @Override
      public String toString() {
         return "TimeAccelStatePacket.TimeAcceleration(duration="
            + this.getDuration()
            + ", lastAcceleration="
            + this.getLastAcceleration()
            + ", initialDuration="
            + this.getInitialDuration()
            + ", startTime="
            + this.getStartTime()
            + ", entityId="
            + this.getEntityId()
            + ")";
      }
   }
}
