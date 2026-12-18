package com.blockclover.worldgen.map;

import com.blockclover.BlockClover;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;

final class MapChunkBackup {
   private static final Object COMMIT = new Object();
   private static final AtomicBoolean NON_ATOMIC_WARNED = new AtomicBoolean();

   private MapChunkBackup() {
   }

   static CompletableFuture<Void> save(ServerLevel level, ChunkPos pos, String release) {
      Path dir = level.getServer().getWorldPath(LevelResource.ROOT).resolve("blockclover-map-backups").resolve(release);
      Path target = dir.resolve(pos.x() + "." + pos.z() + ".nbt.gz");
      return CompletableFuture.<Boolean>supplyAsync(() -> Files.isRegularFile(target), Util.ioPool())
         .thenCompose(exists -> exists ? CompletableFuture.completedFuture(null) : level.getChunkSource().chunkMap.read(pos).thenAcceptAsync(tag -> {
            try {
               CompoundTag original = (CompoundTag)tag.orElseThrow(() -> new IOException("Original saved chunk unavailable at " + pos));
               Files.createDirectories(dir);
               Path staging = Files.createTempFile(dir, ".backup-", ".tmp");

               try {
                  NbtIo.writeCompressed(original, staging);

                  try (FileChannel file = FileChannel.open(staging, StandardOpenOption.WRITE)) {
                     file.force(true);
                  }

                  synchronized (COMMIT) {
                     if (!Files.exists(target)) {
                        try {
                           Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
                        } catch (AtomicMoveNotSupportedException var19) {
                           if (NON_ATOMIC_WARNED.compareAndSet(false, true)) {
                              BlockClover.LOGGER.warn("Backup directory {} does not support atomic rename; falling back to serialized move", dir);
                           }

                           Files.move(staging, target);
                        }
                     }
                  }
               } finally {
                  Files.deleteIfExists(staging);
               }
            } catch (IOException var22) {
               throw new UncheckedIOException(var22);
            }
         }, Util.ioPool()));
   }
}
