package com.blockclover.relic.place;

import com.blockclover.encounter.SoftWallRules;
import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record VaultBoundary(PlaceDef.Box hall, PlaceDef.Box door) {
   public static final String PLACE = "vault_three_vows";
   public static final String ROOM = "rotunda";

   @Nullable
   public static VaultBoundary of(PlaceDef def) {
      if (!"vault_three_vows".equals(def.id())) {
         return null;
      } else {
         PlaceDef.Room room = def.room("rotunda").orElse(null);
         PlaceDef.Room stair = def.room("chained_stair").orElse(null);
         if (room != null && stair != null && room.boss()) {
            for (PlaceDef.Gate gate : stair.gates()) {
               if (gate.kind() == PlaceDef.GateKind.FORWARD) {
                  return new VaultBoundary(room.box(), gate.box());
               }
            }

            return null;
         } else {
            return null;
         }
      }
   }

   public boolean active(PlaceRun run) {
      return "vault_three_vows".equals(run.placeId()) && !run.won() && !run.actors().getOrDefault("rotunda", Set.of()).isEmpty();
   }

   public boolean inside(Vec3 feet) {
      return this.hall.contains(feet.x, feet.y, feet.z) && feet.y >= this.door.min().y() && feet.z < this.door.centerZ();
   }

   public SoftWallRules.Wall seal() {
      return new SoftWallRules.Wall(
         new Vec3(this.door.centerX(), this.door.min().y(), this.door.centerZ()),
         0.0F,
         this.door.max().x() - this.door.min().x() + 1,
         true,
         false,
         this.door.max().y() - this.door.min().y() + 1
      );
   }

   public SoftWallRules.Wall backing() {
      return this.guard(this.hall.min().x(), this.hall.max().x() + 1, true);
   }

   public List<SoftWallRules.Wall> wings(boolean mayEnterHall) {
      return List.of(
         this.guard(this.hall.min().x(), this.door.min().x(), mayEnterHall), this.guard(this.door.max().x() + 1, this.hall.max().x() + 1, mayEnterHall)
      );
   }

   private SoftWallRules.Wall guard(int left, int right, boolean mayEnterHall) {
      return new SoftWallRules.Wall(
         new Vec3((left + right) / 2.0, this.hall.min().y(), this.door.centerZ()),
         0.0F,
         right - left,
         mayEnterHall,
         false,
         this.hall.max().y() - this.hall.min().y() + 1,
         false
      );
   }

   public Vec3 constrain(double x, double y, double z, double width) {
      double half = width * 0.5;
      return new Vec3(
         Math.clamp(x, this.hall.min().x() + half, this.hall.max().x() + 1 - half),
         Math.max(y, (double)this.door.min().y()),
         Math.clamp(z, this.hall.min().z() + half, this.door.centerZ() - half)
      );
   }
}
