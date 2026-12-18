package com.blockclover.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public record FighterWardView(int entityId, long start, long until, float share, long hitAt, float x, float y, float z) {
   public static final FighterWardView NONE = new FighterWardView(-1, 0L, 0L, 0.0F);
   static final StreamCodec<ByteBuf, FighterWardView> CODEC = StreamCodec.of(
      (buf, v) -> buf.writeInt(v.entityId)
         .writeLong(v.start)
         .writeLong(v.until)
         .writeFloat(v.share)
         .writeLong(v.hitAt)
         .writeFloat(v.x)
         .writeFloat(v.y)
         .writeFloat(v.z),
      buf -> new FighterWardView(
         buf.readInt(), buf.readLong(), buf.readLong(), buf.readFloat(), buf.readLong(), buf.readFloat(), buf.readFloat(), buf.readFloat()
      )
   );

   public FighterWardView(int entityId, long start, long until, float share) {
      this(entityId, start, until, share, -1L, 0.0F, 0.0F, 0.0F);
   }

   public static FighterWardView of(LivingEntity caster) {
      FighterWardView view = (FighterWardView)caster.getExistingDataOrNull(CloverCombat.WARD);
      return view != null && caster.level().getGameTime() < view.until ? view : NONE;
   }

   static void wallHit(LivingEntity caster, WardRules.Ward ward, Vec3 local) {
      long now = caster.level().getGameTime();
      FighterWardView old = of(caster);
      caster.setData(
         CloverCombat.WARD,
         new FighterWardView(
            ward.broken ? -1 : caster.getId(),
            old.start,
            ward.broken ? now + 20L : ward.until,
            (float)ward.share(),
            now,
            (float)local.x,
            (float)local.y,
            (float)local.z
         )
      );
   }

   static void update(LivingEntity recipient, WardRules.Ward ward) {
      if (recipient.level() instanceof ServerLevel level && level.getEntity(ward.caster) instanceof LivingEntity caster) {
         long var10 = level.getGameTime();
         if (!WardRules.live(ward, var10)) {
            if (of(caster).entityId() == recipient.getId()) {
               caster.removeData(CloverCombat.WARD);
            }
         } else {
            FighterWardView old = of(caster);
            long start = old.entityId() == recipient.getId() && old.until == ward.until ? old.start : var10;
            caster.setData(CloverCombat.WARD, new FighterWardView(recipient.getId(), start, ward.until, (float)ward.share()));
         }
      }
   }
}
