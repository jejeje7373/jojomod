package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.jspecify.annotations.Nullable;

public record FighterPhase(String kit, int index, String stance, long since, @Nullable FighterPhase.Arena arena) {
   public static final FighterPhase.Sync SYNC = new FighterPhase.Sync();
   private static Consumer<Entity> arrived = entity -> {};

   public FighterPhase arena(@Nullable FighterPhase.Arena next) {
      return next == this.arena ? this : new FighterPhase(this.kit, this.index, this.stance, this.since, next);
   }

   public static void onArrival(Consumer<Entity> client) {
      arrived = client;
   }

   @Nullable
   public static FighterPhase of(LivingEntity fighter) {
      return fighter.isDeadOrDying() ? null : (FighterPhase)fighter.getExistingDataOrNull(CloverAttachments.FIGHTER_PHASE);
   }

   public static void clear(LivingEntity fighter) {
      if (fighter.hasData(CloverAttachments.FIGHTER_PHASE)) {
         fighter.removeData(CloverAttachments.FIGHTER_PHASE);
      }
   }

   public record Arena(Vec3 at, float yaw, int swords, double radius, String sword, double dim, long from) {
      public Arena(Vec3 at, float yaw, int swords, double radius, String sword, double dim, long from) {
         swords = Math.clamp((long)swords, 0, 32);
         radius = Math.clamp(radius, 0.0, 48.0);
         dim = Math.clamp(dim, 0.0, 1.0);
         this.at = at;
         this.yaw = yaw;
         this.swords = swords;
         this.radius = radius;
         this.sword = sword;
         this.dim = dim;
         this.from = from;
      }
   }

   public static final class Sync implements AttachmentSyncHandler<FighterPhase> {
      public void write(RegistryFriendlyByteBuf b, FighterPhase p, boolean initial) {
         b.writeUtf(p.kit, 64).writeVarInt(p.index).writeUtf(p.stance, 32).writeVarLong(p.since);
         b.writeBoolean(p.arena != null);
         if (p.arena != null) {
            FighterPhase.Arena a = p.arena;
            b.writeDouble(a.at.x).writeDouble(a.at.y).writeDouble(a.at.z);
            b.writeFloat(a.yaw).writeVarInt(a.swords).writeDouble(a.radius);
            b.writeUtf(a.sword, 64).writeDouble(a.dim).writeLong(a.from);
         }
      }

      public FighterPhase read(IAttachmentHolder holder, RegistryFriendlyByteBuf b, @Nullable FighterPhase before) {
         FighterPhase read = new FighterPhase(
            b.readUtf(64),
            b.readVarInt(),
            b.readUtf(32),
            b.readVarLong(),
            b.readBoolean()
               ? new FighterPhase.Arena(
                  new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                  b.readFloat(),
                  b.readVarInt(),
                  b.readDouble(),
                  b.readUtf(64),
                  b.readDouble(),
                  b.readLong()
               )
               : null
         );
         if (holder instanceof Entity entity) {
            FighterPhase.arrived.accept(entity);
         }

         return read;
      }
   }
}
