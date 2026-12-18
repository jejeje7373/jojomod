package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.combat.ai.FightBody;
import com.blockclover.combat.ai.RoadFighterAudio;
import com.blockclover.combat.hideout.HideoutFightService;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class FighterThrows {
   private static final Map<UUID, FighterThrows.Windup> WINDUPS = new HashMap<>();
   private static final List<FighterThrows.Flight> FLIGHTS = new ArrayList<>();

   private FighterThrows() {
   }

   @Nullable
   public static FightBody.Cast casting(LivingEntity fighter) {
      FighterThrows.Windup windup = WINDUPS.get(fighter.getUUID());
      return windup == null ? null : windup.cast();
   }

   public static boolean start(LivingEntity caster, String move, Supplier<Vec3> aim) {
      CombatTable.Thrown row = CombatTable.get().thrown().get(move);
      if (row != null
         && caster.level() instanceof ServerLevel
         && caster.isAlive()
         && HitStun.canAct(caster)
         && CloverCastService.casting(caster) == null
         && !WINDUPS.containsKey(caster.getUUID())) {
         long start = caster.level().getGameTime();
         long launch = start + row.launch();
         long impact = launch + (long)Math.ceil(row.range() / Math.max(0.05, row.speed()));
         FightBody.Cast cast = new FightBody.Cast(move, start, start, launch, impact, Math.max(impact, start + row.end()));
         CloverComboService.stop(caster);
         WINDUPS.put(caster.getUUID(), new FighterThrows.Windup(caster, aim, row, cast));
         return true;
      } else {
         return false;
      }
   }

   public static void interrupt(LivingEntity fighter) {
      FighterThrows.Windup windup = WINDUPS.get(fighter.getUUID());
      if (windup != null && fighter.level().getGameTime() < windup.cast().launch()) {
         WINDUPS.remove(fighter.getUUID());
      }
   }

   static void tick() {
      for (FighterThrows.Windup windup : List.copyOf(WINDUPS.values())) {
         LivingEntity caster = windup.caster();
         long now = caster.level().getGameTime();
         if (!caster.isAlive() || caster.isRemoved() || now >= windup.cast().end()) {
            WINDUPS.remove(caster.getUUID());
         } else if (now == windup.cast().launch()) {
            if (CloverHeathStatus.of(caster).frozenEnd() > now) {
               WINDUPS.remove(caster.getUUID());
            } else {
               FLIGHTS.add(new FighterThrows.Flight(windup));
            }
         }
      }

      FLIGHTS.removeIf(flight -> {
         if (!flight.step()) {
            return false;
         } else {
            flight.display.discard();
            return true;
         }
      });
   }

   static void forget(LivingEntity fighter) {
      WINDUPS.remove(fighter.getUUID());
   }

   static void clear() {
      WINDUPS.clear();
      FLIGHTS.forEach(flight -> flight.display.discard());
      FLIGHTS.clear();
   }

   private static final class Flight {
      final LivingEntity caster;
      final String move;
      final CombatTable.Thrown row;
      final List<CombatTable.ShapeRow> shapes;
      final Set<UUID> struck = new HashSet<>();
      final ServerLevel level;
      final Vec3 from;
      final Vec3 direction;
      final double length;
      final ItemDisplay display;
      double gone;

      Flight(FighterThrows.Windup cast) {
         this.caster = cast.caster();
         this.level = (ServerLevel)this.caster.level();
         this.move = cast.cast().moveId();
         this.row = cast.row();
         this.shapes = CombatTable.get().moves().get(this.move);
         this.from = this.caster.position().add(0.0, this.caster.getBbHeight() * 0.7, 0.0);
         Vec3 to = cast.aim().get().subtract(this.from);
         boolean snare = this.shapes.stream().anyMatch(shape -> shape.kind().equals("bind"));
         this.length = snare ? Math.min(this.row.range(), to.length()) : this.row.range();
         this.direction = to.normalize();
         this.display = new ItemDisplay(EntityTypes.ITEM_DISPLAY, this.level) {
            {
               Objects.requireNonNull(Flight.this);
            }

            public boolean shouldBeSaved() {
               return false;
            }
         };
         float visualScale = BoltScaleRules.thrownScale(this.move);
         if (visualScale > 1.01F) {
            applyScale(this.display, this.level, visualScale);
         }

         ItemStack item = new ItemStack(snare ? Items.STRING : Items.IRON_NUGGET);
         item.set(DataComponents.ITEM_MODEL, BlockClover.id(snare ? "road/snare_cord" : "road/throwing_knife"));
         this.display.getSlot(0).set(item);
         float yaw = (float)Math.toDegrees(Math.atan2(-this.direction.x, this.direction.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(this.direction.y, this.direction.horizontalDistance())));
         this.display.snapTo(this.from.x, this.from.y, this.from.z, yaw, pitch);
         this.level.addFreshEntity(this.display);
      }

      boolean step() {
         Vec3 last = this.from.add(this.direction.scale(this.gone));
         this.gone = Math.min(this.length, this.gone + this.row.speed());
         Vec3 point = this.from.add(this.direction.scale(this.gone));
         if (!this.display.isRemoved() && this.level.isLoaded(BlockPos.containing(point))) {
            HitResult wall = this.level.clip(new ClipContext(last, point, Block.COLLIDER, Fluid.NONE, this.caster));
            boolean blocked = wall.getType() != Type.MISS;
            if (blocked) {
               point = wall.getLocation();
            }

            this.display.setPos(point);
            boolean landed = this.gone >= this.length - 1.0E-6;

            for (CombatTable.ShapeRow shape : this.shapes) {
               if (shape.kind().equals("ball") && this.sweep(last, point, shape)) {
                  return true;
               }

               if (shape.kind().equals("bind") && landed && (!blocked || point.distanceToSqr(this.from.add(this.direction.scale(this.length))) < 0.01)) {
                  for (LivingEntity target : this.level
                     .getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(shape.radius() + 1.0, 2.5, shape.radius() + 1.0))) {
                     if (Combat.canHarm(this.caster, target) && Binds.bind(this.caster, target, point, shape.radius(), shape.bind(), false)) {
                        RoadFighterAudio.bound(this.caster, target);
                     }
                  }
               }
            }

            return blocked || landed;
         } else {
            return true;
         }
      }

      boolean sweep(Vec3 last, Vec3 point, CombatTable.ShapeRow shape) {
         TellShape swept = TellShape.line(last, point, shape.radius());
         AABB bounds = new AABB(last, point).inflate(shape.radius() + 1.0, 2.5, shape.radius() + 1.0);
         List<LivingEntity> victims = this.level
            .getEntitiesOfClass(
               LivingEntity.class, bounds, targetx -> Combat.canHarm(this.caster, targetx) && !Binds.isBound(targetx) && swept.hits(targetx.getBoundingBox())
            );
         victims.sort(Comparator.comparingDouble(targetx -> targetx.distanceToSqr(last)));

         for (LivingEntity target : victims) {
            if (this.level.clip(new ClipContext(last, target.getBoundingBox().getCenter(), Block.COLLIDER, Fluid.NONE, this.caster)).getType() == Type.MISS
               && this.struck.add(target.getUUID())) {
               Strike strike = new Strike(
                  (float)(shape.damage() * Combat.moveScale(this.caster)),
                  shape.stun(),
                  shape.knockback(),
                  Strike.Kind.MOVE,
                  0.0,
                  point,
                  shape.poise(),
                  shape.breaksGuard()
               );
               if (Combat.strike(this.caster, target, strike, this.move)) {
                  HideoutFightService.applyStatus(this.caster, target, shape.params(), this.move);
                  if (shape.stops()) {
                     return true;
                  }
               }
            }
         }

         return false;
      }

      private static void applyScale(ItemDisplay display, ServerLevel level, float scale) {
         CompoundTag transform = new CompoundTag();
         transform.put("translation", floats(0.0F, 0.0F, 0.0F));
         transform.put("left_rotation", floats(0.0F, 0.0F, 0.0F, 1.0F));
         transform.put("right_rotation", floats(0.0F, 0.0F, 0.0F, 1.0F));
         transform.put("scale", floats(scale, scale, scale));
         CompoundTag root = new CompoundTag();
         root.put("transformation", transform);
         display.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), root));
      }

      private static ListTag floats(float... values) {
         ListTag list = new ListTag();

         for (float v : values) {
            list.add(FloatTag.valueOf(v));
         }

         return list;
      }
   }

   private record Windup(LivingEntity caster, Supplier<Vec3> aim, CombatTable.Thrown row, FightBody.Cast cast) {
   }
}
