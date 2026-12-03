package net.arna.jcraft.common.component.impl.world;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.component.world.CommonShockwaveHandlerComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class CommonShockwaveHandlerComponentImpl implements CommonShockwaveHandlerComponent {
   private final List<CommonShockwaveHandlerComponent.Shockwave> shockwaves = new ArrayList<>();
   protected final Level world;

   public CommonShockwaveHandlerComponentImpl(Level world) {
      this.world = world;
   }

   @Override
   public void addShockwave(double x, double y, double z, float pitch, float yaw, float scale, CommonShockwaveHandlerComponent.Shockwave.Type type) {
      CommonShockwaveHandlerComponent.Shockwave shockwave = new CommonShockwaveHandlerComponent.Shockwave(x, y, z, pitch, yaw, scale, type);
      this.shockwaves.add(shockwave);
      this.sync(shockwave);
   }

   public void sync(CommonShockwaveHandlerComponent.Shockwave shockwave) {
   }

   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         for (Tag element : tag.getList("shockwaves", 10)) {
            CompoundTag compound = (CompoundTag)element;
            this.shockwaves
               .add(
                  new CommonShockwaveHandlerComponent.Shockwave(
                     compound.getDouble("x"),
                     compound.getDouble("y"),
                     compound.getDouble("z"),
                     compound.getFloat("pitch"),
                     compound.getFloat("yaw"),
                     compound.getFloat("scale"),
                     compound.getInt("age"),
                     CommonShockwaveHandlerComponent.Shockwave.Type.of(compound.getInt("type"))
                  )
               );
         }
      }
   }

   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         ListTag list = new ListTag();

         for (CommonShockwaveHandlerComponent.Shockwave shockwave : this.shockwaves) {
            CompoundTag compound = new CompoundTag();
            compound.putDouble("x", shockwave.getX());
            compound.putDouble("y", shockwave.getY());
            compound.putDouble("z", shockwave.getZ());
            compound.putFloat("pitch", shockwave.getPitch());
            compound.putFloat("yaw", shockwave.getYaw());
            compound.putFloat("scale", shockwave.getScale());
            compound.putInt("age", shockwave.getAge());
            compound.putInt("type", shockwave.getType().getId());
            list.add(compound);
         }

         tag.put("shockwaves", list);
      }
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      this.writeSyncPacket(buf, (CommonShockwaveHandlerComponent.Shockwave)null);
   }

   public void writeSyncPacket(FriendlyByteBuf buf, @Nullable CommonShockwaveHandlerComponent.Shockwave shockwave) {
      List<CommonShockwaveHandlerComponent.Shockwave> shockwaves = shockwave == null ? this.shockwaves : List.of(shockwave);
      buf.writeInt(shockwaves.size());

      for (CommonShockwaveHandlerComponent.Shockwave sw : shockwaves) {
         buf.writeDouble(sw.getX());
         buf.writeDouble(sw.getY());
         buf.writeDouble(sw.getZ());
         buf.writeFloat(sw.getPitch());
         buf.writeFloat(sw.getYaw());
         buf.writeFloat(sw.getScale());
         buf.writeInt(sw.getAge());
         buf.writeInt(sw.getType().getId());
      }
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      int count = buf.readInt();

      for (int i = 0; i < count; i++) {
         this.shockwaves
            .add(
               new CommonShockwaveHandlerComponent.Shockwave(
                  buf.readDouble(),
                  buf.readDouble(),
                  buf.readDouble(),
                  buf.readFloat(),
                  buf.readFloat(),
                  buf.readFloat(),
                  buf.readInt(),
                  CommonShockwaveHandlerComponent.Shockwave.Type.of(buf.readInt())
               )
            );
      }
   }

   public void tick() {
      for (int i = 0; i < this.shockwaves.size(); i++) {
         CommonShockwaveHandlerComponent.Shockwave shockwave = this.shockwaves.get(i);
         shockwave.tick();
         if (shockwave.getAge() >= 6) {
            this.shockwaves.remove(i);
            i--;
         }
      }
   }

   @Override
   public List<CommonShockwaveHandlerComponent.Shockwave> getShockwaves() {
      return this.shockwaves;
   }
}
