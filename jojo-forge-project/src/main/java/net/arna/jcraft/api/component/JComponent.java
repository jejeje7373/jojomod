package net.arna.jcraft.api.component;

import lombok.NonNull;
import net.minecraft.nbt.CompoundTag;

public interface JComponent {
   void readFromNbt(@NonNull CompoundTag var1);

   void writeToNbt(@NonNull CompoundTag var1);
}
