package net.arna.jcraft.client.rendering;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class MihAfterimageTrail {
   private static final Map<LivingEntity, MihAfterimageTrail> TRAILS = new WeakHashMap<>();
   private final Vec3[] positions;
   private int size = 0;
   private int lastTick = -2147483648;

   private MihAfterimageTrail(int capacity) {
      this.positions = new Vec3[capacity];
   }

   public static MihAfterimageTrail get(LivingEntity entity, int capacity) {
      return TRAILS.computeIfAbsent(entity, e -> new MihAfterimageTrail(capacity));
   }

   public boolean sample(int tick, Vec3 position) {
      if (tick == this.lastTick) {
         return false;
      } else {
         if (this.lastTick != -2147483648 && tick - this.lastTick != 1) {
            this.size = 0;
         }

         this.lastTick = tick;

         for (int i = this.positions.length - 1; i > 0; i--) {
            this.positions[i] = this.positions[i - 1];
         }

         this.positions[0] = position;
         if (this.size < this.positions.length) {
            this.size++;
         }

         return true;
      }
   }

   public Vec3 at(int index) {
      return index >= 0 && index < this.size ? this.positions[index] : null;
   }
}
