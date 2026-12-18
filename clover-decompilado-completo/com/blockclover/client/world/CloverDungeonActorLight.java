package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.HageWorld;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

public final class CloverDungeonActorLight {
   private static volatile CloverDungeonActorLight.Field field;
   private static final float[] BRIGHTNESS = new float[16];

   private CloverDungeonActorLight() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(
         AddClientReloadListenersEvent.class,
         event -> event.addListener(BlockClover.id("first_dungeon_actor_light"), new SimplePreparableReloadListener<CloverDungeonActorLight.Field>() {
            protected CloverDungeonActorLight.Field prepare(ResourceManager manager, ProfilerFiller profiler) {
               try {
                  CloverDungeonActorLight.Field var4;
                  try (InputStream raw = manager.open(BlockClover.id("world/first_dungeon_actor_light.bin.gz"))) {
                     var4 = CloverDungeonActorLight.Field.read(raw);
                  }

                  return var4;
               } catch (IOException var8) {
                  throw new UncheckedIOException(var8);
               }
            }

            protected void apply(CloverDungeonActorLight.Field fresh, ResourceManager manager, ProfilerFiller profiler) {
               CloverDungeonActorLight.field = fresh;
            }
         })
      );
   }

   public static int at(BlockPos pos, int vanilla) {
      CloverDungeonActorLight.Field data = field;
      return data == null ? vanilla : combine(vanilla, data.sample(pos.getX(), pos.getY(), pos.getZ()));
   }

   public static int forEntity(Entity entity, float partialTick, int vanilla) {
      CloverDungeonActorLight.Field data = field;
      if (data != null && entity.level().dimension() == HageWorld.LEVEL) {
         double x = entity.getX() - CloverFirstDungeon.ORIGIN_X - data.z0;
         double z = CloverFirstDungeon.ORIGIN_Z - entity.getZ() - data.x0;
         if (!(x < -2.0) && !(x > data.depth + 2) && !(z < -2.0) && !(z > data.width + 2)) {
            Vec3 eye = entity.getLightProbePosition(partialTick);
            return combine(vanilla, data.sample(Mth.floor(eye.x), Mth.floor(eye.y), Mth.floor(eye.z)));
         } else {
            return vanilla;
         }
      } else {
         return vanilla;
      }
   }

   private static int combine(int original, int minimum) {
      if (minimum == 0) {
         return original;
      } else {
         int block = minimum & 15;
         int sky = minimum >> 4;
         int nativeBlock = LightCoordsUtil.block(original);
         int nativeSky = LightCoordsUtil.sky(original);
         return nativeBlock != 15 && nativeSky != 15 && !(BRIGHTNESS[nativeBlock] + BRIGHTNESS[nativeSky] >= BRIGHTNESS[block] + BRIGHTNESS[sky])
            ? LightCoordsUtil.smoothPack(Math.max(LightCoordsUtil.smoothBlock(original), block << 4), Math.max(LightCoordsUtil.smoothSky(original), sky << 4))
            : original;
      }
   }

   static {
      for (int i = 0; i < BRIGHTNESS.length; i++) {
         BRIGHTNESS[i] = (float)i / (60 - 3 * i);
      }
   }

   private record Field(int x0, int y0, int z0, int width, int height, int depth, byte[] cells) {
      static CloverDungeonActorLight.Field read(InputStream raw) throws IOException {
         CloverDungeonActorLight.Field var9;
         try (DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            if (in.readInt() != 1145130033) {
               throw new IOException("Unknown dungeon actor light format");
            }

            int x = in.readShort();
            int y = in.readShort();
            int z = in.readShort();
            int w = in.readUnsignedShort();
            int h = in.readUnsignedShort();
            int d = in.readUnsignedShort();
            if (w == 0 || h == 0 || d == 0 || (long)w * h * d > 4000000L) {
               throw new IOException("Invalid dungeon actor light bounds");
            }

            byte[] cells = in.readNBytes(w * h * d);
            if (cells.length != w * h * d || in.read() != -1) {
               throw new IOException("Invalid dungeon actor light volume");
            }

            var9 = new CloverDungeonActorLight.Field(x, y, z, w, h, d, cells);
         }

         return var9;
      }

      int sample(int worldX, int worldY, int worldZ) {
         int x = CloverFirstDungeon.ORIGIN_Z - 1 - worldZ - this.x0;
         int y = worldY - CloverFirstDungeon.ORIGIN_Y - this.y0;
         int z = worldX - CloverFirstDungeon.ORIGIN_X - this.z0;
         return x >= 0 && x < this.width && y >= 0 && y < this.height && z >= 0 && z < this.depth
            ? this.cells[x + this.width * (z + this.depth * y)] & 0xFF
            : 0;
      }
   }
}
