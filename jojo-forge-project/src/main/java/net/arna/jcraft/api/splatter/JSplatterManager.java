package net.arna.jcraft.api.splatter;

import dev.architectury.networking.NetworkManager;
import dev.architectury.registry.registries.RegistrySupplier;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.Pair;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.common.splatter.SplatterSplitter;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.Internal;

public class JSplatterManager {
   private final Level world;
   private final Set<Splatter> splatters = ConcurrentHashMap.newKeySet();

   @Internal
   public JSplatterManager(Level world) {
      this.world = world;
   }

   public static JSplatterManager get(Level world) {
      return JUtils.getSplatterManager(world);
   }

   public Splatter addSplatter(Vec3 pos, RegistrySupplier<SplatterFactory> type, int duration) {
      return this.addSplatter(pos, type, 0.5F, duration, null);
   }

   public Splatter addSplatter(Vec3 pos, RegistrySupplier<SplatterFactory> type, float range, int duration, @Nullable LivingEntity creator) {
      return this.addSplatter(pos, type, range, range, duration, creator);
   }

   public Splatter addSplatter(Vec3 pos, RegistrySupplier<SplatterFactory> type, float xRange, float zRange, int duration, @Nullable LivingEntity creator) {
      Pair<Vec3, Direction> anchoredPos = this.anchorPos(pos);
      pos = (Vec3)anchoredPos.left();
      Splatter splatter = ((SplatterFactory)type.get())
         .create(this.world, pos, ((Direction)anchoredPos.right()).getOpposite(), xRange, zRange, duration, creator);
      this.splatters.add(splatter);
      if (this.world.isClientSide) {
         return splatter;
      } else {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         this.writeSplatter(splatter, buf);
         NetworkManager.sendToPlayers(JUtils.around((ServerLevel)this.world, pos, 64.0), JPacketRegistry.S2C_SPLATTER, buf);
         return splatter;
      }
   }

   private Pair<Vec3, Direction> anchorPos(Vec3 position) {
      BlockPos bPos = BlockPos.containing(position);
      Direction direction = Direction.stream()
         .filter(d -> SplatterSplitter.isValidAnchor(this.world, bPos.relative(d)))
         .min((d1, d2) -> Double.compare(this.getDistanceToAnchor(position, d1), this.getDistanceToAnchor(position, d2)))
         .orElse(Direction.DOWN);
      double x = position.x();
      double y = position.y();
      double z = position.z();
      DoubleUnaryOperator modifier = direction.getAxisDirection() == AxisDirection.POSITIVE ? Math::ceil : Math::floor;
      switch (direction.getAxis()) {
         case X:
            x = modifier.applyAsDouble(x);
            break;
         case Y:
            y = modifier.applyAsDouble(y);
            break;
         case Z:
            z = modifier.applyAsDouble(z);
      }

      return Pair.of(new Vec3(x, y, z), direction);
   }

   private double getDistanceToAnchor(Vec3 position, Direction direction) {
      DoubleUnaryOperator modifier = direction.getAxisDirection() == AxisDirection.POSITIVE ? Math::ceil : Math::floor;
      return Math.abs(
         direction.getAxis()
            .choose(
               position.x() - modifier.applyAsDouble(position.x()),
               position.y() - modifier.applyAsDouble(position.y()),
               position.z() - modifier.applyAsDouble(position.z())
            )
      );
   }

   public void writeSplatter(Splatter splatter, FriendlyByteBuf buf) {
      Vec3 pos = splatter.getPos();
      buf.writeDouble(pos.x());
      buf.writeDouble(pos.y());
      buf.writeDouble(pos.z());
      buf.writeEnum(splatter.getDirection());
      buf.writeResourceLocation(splatter.getType().getId());
      buf.writeFloat(splatter.getXRange());
      buf.writeFloat(splatter.getZRange());
      buf.writeVarInt(splatter.getMaxAge());
      buf.writeVarInt(splatter.getCreator() == null ? -1 : splatter.getCreator().getId());
   }

   public Splatter readSplatter(FriendlyByteBuf buf) {
      double x = buf.readDouble();
      double y = buf.readDouble();
      double z = buf.readDouble();
      Direction direction = (Direction)buf.readEnum(Direction.class);
      ResourceLocation typeRl = buf.readResourceLocation();
      RegistrySupplier<SplatterFactory> type = JRegistries.SPLATTER_TYPE_REGISTRY.delegate(typeRl);
      if (!type.isPresent()) {
         throw new IllegalArgumentException("Received splatter with unknown type: " + typeRl);
      } else {
         float xRange = buf.readFloat();
         float zRange = buf.readFloat();
         int maxAge = buf.readVarInt();
         int creatorId = buf.readVarInt();
         LivingEntity creator = creatorId < 0 ? null : (this.world.getEntity(creatorId) instanceof LivingEntity le ? le : null);
         Splatter splatter = ((SplatterFactory)type.get()).create(this.world, new Vec3(x, y, z), direction, xRange, zRange, maxAge, creator);
         this.splatters.add(splatter);
         return splatter;
      }
   }

   public void tick() {
      this.splatters.stream().flatMap(s -> s.tick().stream()).toList().forEach(Runnable::run);
      this.splatters.removeIf(Splatter::isRemoved);
   }

   public void iterateSplatters(Consumer<Splatter> consumer) {
      this.splatters.forEach(consumer);
   }

   public List<Splatter> getHit(Vec3 pos, @Nullable Predicate<Splatter> pred) {
      pred = pred == null ? s -> true : pred;
      return this.splatters
         .stream()
         .filter(s -> !s.isRemoved())
         .filter(s -> s.getMainBox().contains(pos) && s.getSections().stream().anyMatch(ss -> ss.getHitBox().contains(pos)))
         .filter(pred)
         .toList();
   }

   public List<Splatter> getIntersections(AABB box, @Nullable Predicate<Splatter> pred) {
      pred = pred == null ? s -> true : pred;
      return this.splatters
         .stream()
         .filter(s -> !s.isRemoved())
         .filter(s -> s.getMainBox().intersects(box) && s.getSections().stream().anyMatch(ss -> ss.getHitBox().intersects(box)))
         .filter(pred)
         .toList();
   }
}
