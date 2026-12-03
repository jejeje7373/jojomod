package net.arna.jcraft.common.saveddata;

import com.google.common.base.MoreObjects;
import dev.architectury.registry.registries.RegistrySupplier;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.mixin.LevelStorageAccessAccessor;
import net.arna.jcraft.mixin.MinecraftServerAccessor;
import net.minecraft.ReportedException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ExclusiveStandsData extends SavedData {
   public static final Path DEFAULT_FILE_LOCATION = new File("data", "jcraft_usedStands.dat").toPath();
   private static final CompoundTag NO_STANDS = new CompoundTag();
   private static final String KEYWORD = "used";
   private final Set<ResourceLocation> usedStands = new TreeSet<>();

   public ExclusiveStandsData(@NotNull CompoundTag compoundTag) {
      Tag tag = compoundTag.get("used");
      if (tag != null) {
         if (tag.getType() == IntArrayTag.TYPE) {
            for (IntTag i : (IntArrayTag)tag) {
               this.usedStands.add(((RegistrySupplier)JStandTypeRegistry.LEGACY_ORDINALS.get(i.getAsInt())).getId());
            }
         } else {
            this.usedStands.addAll(((ListTag)tag).stream().map(Tag::getAsString).map(ResourceLocation::new).toList());
         }
      }
   }

   public boolean isStandUsed(StandType standType) {
      return JServerConfig.EXCLUSIVE_STANDS.getValue() && this.usedStands.contains(standType.getId());
   }

   public boolean switchStand(@Nullable StandType prev, @Nullable StandType curr) {
      if (!JServerConfig.EXCLUSIVE_STANDS.getValue()) {
         return true;
      } else if (this.isStandUsed(curr)) {
         return false;
      } else {
         if (prev != null) {
            this.usedStands.remove(prev.getId());
         }

         if (curr != null) {
            this.usedStands.add(curr.getId());
         }

         this.setDirty();
         return true;
      }
   }

   public static File getDefaultFileLocation(MinecraftServer server) {
      return ((LevelStorageAccessAccessor)((MinecraftServerAccessor)server).getStorageSource())
         .getLevelDirectory()
         .path()
         .resolve(DEFAULT_FILE_LOCATION)
         .toFile();
   }

   @NotNull
   public CompoundTag save(CompoundTag compoundTag) {
      ListTag tag = new ListTag();
      tag.addAll(this.usedStands.stream().map(ResourceLocation::toString).map(StringTag::valueOf).toList());
      compoundTag.put("used", tag);
      return compoundTag;
   }

   public void saveToDefaultFile(MinecraftServer server) {
      this.save(getDefaultFileLocation(server));
   }

   public static ExclusiveStandsData fromFile(File file) {
      CompoundTag compoundTag = null;

      try {
         CompoundTag fileData = NbtIo.read(file);
         if (fileData != null) {
            compoundTag = (CompoundTag)fileData.get("data");
         }
      } catch (ClassCastException | IOException | ReportedException | NullPointerException var3) {
         JCraft.LOGGER.warn(var3);
      }

      return new ExclusiveStandsData((CompoundTag)MoreObjects.firstNonNull(compoundTag, NO_STANDS));
   }

   public static ExclusiveStandsData fromDefaultFile(MinecraftServer server) {
      return fromFile(getDefaultFileLocation(server));
   }
}
