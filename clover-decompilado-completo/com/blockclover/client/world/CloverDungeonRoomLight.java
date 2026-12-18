package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad.MaterialInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

public final class CloverDungeonRoomLight {
   private static volatile CloverDungeonRoomLight.Table table;
   private static final ThreadLocal<CloverDungeonRoomLight.Sample> LAST = ThreadLocal.withInitial(CloverDungeonRoomLight.Sample::new);

   private CloverDungeonRoomLight() {
   }

   public static void reload(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("first_dungeon_room_light"), new SimplePreparableReloadListener<CloverDungeonRoomLight.Table>() {
         protected CloverDungeonRoomLight.Table prepare(ResourceManager manager, ProfilerFiller profiler) {
            Identifier id = BlockClover.id("world/first_dungeon_room_light.bin.gz");

            try {
               CloverDungeonRoomLight.Table var20;
               try (GZIPInputStream stream = new GZIPInputStream(manager.open(id))) {
                  ByteBuffer data = ByteBuffer.wrap(stream.readNBytes(16777216)).order(ByteOrder.LITTLE_ENDIAN);
                  if (stream.read() != -1 || data.getInt() != 827085380) {
                     throw new IOException("Invalid First Dungeon room light");
                  }

                  int length = data.getInt();
                  int n = data.getInt();
                  if (length < 1 || length > 65536 || n < 0 || n > 500000 || data.remaining() != length + n * 24) {
                     throw new IOException("Invalid room light length");
                  }

                  byte[] text = new byte[length];
                  data.get(text);
                  String[] names = new String(text, StandardCharsets.UTF_8).split("\n");
                  Block[] palette = new Block[names.length];

                  for (int i = 0; i < names.length; i++) {
                     palette[i] = (Block)BuiltInRegistries.BLOCK.getValue(Identifier.parse(names[i]));
                  }

                  int[] keys = new int[n];
                  int[] rgb = new int[n * 6];
                  Block[] owners = new Block[n];

                  for (int i = 0; i < n; i++) {
                     keys[i] = data.getInt();
                     owners[i] = palette[Short.toUnsignedInt(data.getShort())];

                     for (int j = 0; j < 6; j++) {
                        rgb[i * 6 + j] = (data.get() & 255) << 16 | (data.get() & 255) << 8 | data.get() & 255;
                     }
                  }

                  var20 = new CloverDungeonRoomLight.Table(keys, owners, rgb);
               }

               return var20;
            } catch (IOException var18) {
               throw new UncheckedIOException(var18);
            }
         }

         protected void apply(CloverDungeonRoomLight.Table next, ResourceManager manager, ProfilerFiller profiler) {
            CloverDungeonRoomLight.table = next;
         }
      });
   }

   public static void illuminate(BlockAndTintGetter view, BlockPos p, BlockState state, BakedQuad face, QuadInstance quad) {
      if (p.getY() < CloverFirstDungeon.ORIGIN_Y && view != BlockAndTintGetter.EMPTY) {
         int key = CloverDungeonAmbientData.key(p);
         if (key >= 0) {
            ClientLevel level = Minecraft.getInstance().level;
            CloverDungeonRoomLight.Table current = table;
            if (current != null && level != null && level.dimension() == HageWorld.LEVEL) {
               CloverDungeonRoomLight.Sample previous = LAST.get();
               if (current != previous.table || key != previous.key) {
                  previous.key = key;
                  previous.table = current;
                  previous.index = Arrays.binarySearch(current.keys, key);
               }

               int i = previous.index;
               if (i >= 0 && state.is(current.owners[i])) {
                  int dir = switch (face.direction()) {
                     case DOWN -> 0;
                     case UP -> 1;
                     case WEST -> 2;
                     case EAST -> 3;
                     case SOUTH -> 4;
                     case NORTH -> 5;
                     default -> throw new MatchException(null, null);
                  };
                  MaterialInfo material = face.materialInfo();
                  int emission = material.lightEmission();
                  short var19;
                  if (material.shade()) {
                     switch (dir) {
                        case 0:
                           var19 = 128;
                           break;
                        case 1:
                           var19 = 255;
                           break;
                        case 2:
                        case 3:
                           var19 = 204;
                           break;
                        default:
                           var19 = 153;
                     }
                  } else {
                     var19 = 255;
                  }

                  int shade = var19;
                  shade = Math.max(shade, 17 * emission);
                  int rgb = emission >= 15 ? 16777215 : current.rgb[i * 6 + dir];
                  int r = ((rgb >> 16) * shade + 127) / 255;
                  int g = ((rgb >> 8 & 0xFF) * shade + 127) / 255;
                  int b = ((rgb & 0xFF) * shade + 127) / 255;
                  quad.setLightCoords(15728880);
                  quad.setColor(0xFF000000 | r << 16 | g << 8 | b);
               }
            }
         }
      }
   }

   private static final class Sample {
      CloverDungeonRoomLight.Table table;
      int key = -1;
      int index = -1;
   }

   private record Table(int[] keys, Block[] owners, int[] rgb) {
   }
}
