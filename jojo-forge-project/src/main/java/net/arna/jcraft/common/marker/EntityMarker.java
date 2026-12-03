package net.arna.jcraft.common.marker;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import lombok.NonNull;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;

public record EntityMarker(UUID id, CompoundTag state) implements Marker<UUID, EntityMarker> {
   @NonNull
   public static final Codec<EntityMarker> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               UUIDUtil.CODEC.fieldOf("id").forGetter(EntityMarker::id), CompoundTag.CODEC.fieldOf("state").forGetter(EntityMarker::state)
            )
            .apply(instance, EntityMarker::new)
   );

   @NonNull
   public UUID getId() {
      return this.id;
   }

   @NonNull
   @Override
   public Codec<EntityMarker> getCodec() {
      return CODEC;
   }
}
