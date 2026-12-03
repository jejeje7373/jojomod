package net.arna.jcraft.api.misc;

import com.mojang.datafixers.util.Pair;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.TickEvent.Server;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.common.events.JBlockEvents;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.Internal;

public class JBlockBreaker {
   private static final Map<Level, Map<BlockPos, JBlockBreaker.BreakState>> breakStates = new WeakHashMap<>();
   private static int tickCounter = 0;

   @Internal
   public static void init() {
      TickEvent.SERVER_LEVEL_POST.register(JBlockBreaker::tick);
      TickEvent.SERVER_POST.register((Server)s -> tickCounter++);
      JBlockEvents.BEFORE_SET.register((JBlockEvents.BeforeSet)(pos, oldState, newState, level) -> onBlockBreak(level, pos));
   }

   public static void setBreakState(Level level, @Nullable LivingEntity breaker, BlockPos pos, float breakage) {
      Vec3 attackFrom = breaker == null ? null : breaker.position();
      setBreakState(level, breaker, pos, breakage, attackFrom);
   }

   public static void setBreakState(Level level, @Nullable LivingEntity breaker, BlockPos pos, float breakage, @Nullable Vec3 attackFrom) {
      setBreakState(level, breaker, pos, breakage, getAttackDirection(attackFrom, pos));
   }

   public static void setBreakState(Level level, @Nullable LivingEntity breaker, BlockPos pos, float breakage, @Nullable Direction attackFrom) {
      int breakerId = breaker == null ? 0 : breaker.getId();
      JBlockBreaker.BreakState breakState = new JBlockBreaker.BreakState(pos, breakage + getBreakage(level, pos), breakerId, attackFrom);
      Map<BlockPos, JBlockBreaker.BreakState> breakStates = JBlockBreaker.breakStates.computeIfAbsent(level, l -> new HashMap<>());
      if (breakState.getBreakage() >= 1.0F) {
         breakBlockAndDrop(level, breaker, pos);
         breakStates.remove(pos);
      } else {
         breakStates.put(pos, breakState);
         sendBreakStates(level, List.of(breakState));
      }
   }

   public static void setBreakState(Level level, @Nullable LivingEntity breaker, Object2FloatMap<BlockPos> map) {
      Vec3 attackFrom = breaker == null ? null : breaker.position();
      setBreakState(level, breaker, map, attackFrom);
   }

   public static void setBreakState(Level level, @Nullable LivingEntity breaker, Object2FloatMap<BlockPos> map, @Nullable Vec3 attackFrom) {
      Object2FloatMap<Pair<BlockPos, Direction>> mapWithDirs = map.object2FloatEntrySet()
         .stream()
         .map(e -> Pair.of(Pair.of((BlockPos)e.getKey(), getAttackDirection(attackFrom, (BlockPos)e.getKey())), e.getFloatValue()))
         .collect(Collectors.toMap(Pair::getFirst, Pair::getSecond, (f1, f2) -> f1, Object2FloatOpenHashMap::new));
      setBreakStateDirectional(level, breaker, mapWithDirs);
   }

   public static void setBreakStateDirectional(Level level, @Nullable LivingEntity breaker, Object2FloatMap<Pair<BlockPos, Direction>> map) {
      int breakerId = breaker == null ? 0 : breaker.getId();
      Pair<List<JBlockBreaker.BreakState>, List<JBlockBreaker.BreakState>> newBreakStates = map.object2FloatEntrySet()
         .stream()
         .filter(entry -> entry.getFloatValue() > 0.0F)
         .map(
            e -> new JBlockBreaker.BreakState(
                  (BlockPos)((Pair)e.getKey()).getFirst(),
                  e.getFloatValue() + getBreakage(level, (BlockPos)((Pair)e.getKey()).getFirst()),
                  breakerId,
                  (Direction)((Pair)e.getKey()).getSecond()
               )
         )
         .reduce(
            Pair.of(new ArrayList(), new ArrayList()),
            (p, b) -> {
               if (b.getBreakage() >= 1.0F) {
                  ((List)p.getSecond()).add(b);
               } else {
                  ((List)p.getFirst()).add(b);
               }

               return p;
            },
            (p1, p2) -> Pair.of(
                  Stream.concat(((List)p1.getFirst()).stream(), ((List)p2.getFirst()).stream()).toList(),
                  Stream.concat(((List)p1.getSecond()).stream(), ((List)p2.getSecond()).stream()).toList()
               )
         );
      List<JBlockBreaker.BreakState> breaking = (List<JBlockBreaker.BreakState>)newBreakStates.getFirst();
      List<JBlockBreaker.BreakState> broken = (List<JBlockBreaker.BreakState>)newBreakStates.getSecond();
      Map<BlockPos, JBlockBreaker.BreakState> breakStates = JBlockBreaker.breakStates.computeIfAbsent(level, l -> new HashMap<>());
      if (!breaking.isEmpty()) {
         for (JBlockBreaker.BreakState s : breaking) {
            JBlockBreaker.BreakState prev = breakStates.put(s.getPos(), s);
            if ((prev == null || prev.getBreakage() <= 0.0F) && breaker instanceof Player player) {
               level.getBlockState(s.getPos()).attack(level, s.getPos(), player);
            }
         }

         sendBreakStates(level, breaking);
      }

      for (JBlockBreaker.BreakState breakState : broken) {
         breakBlockAndDrop(level, breaker, breakState.getPos());
         breakStates.remove(breakState.getPos());
      }
   }

   public static Direction getAttackDirection(Vec3 attackFromPos, BlockPos pos) {
      Direction direction = null;
      if (attackFromPos != null) {
         Vec3 dirVec = attackFromPos.subtract(pos.getCenter());
         direction = Direction.getNearest(dirVec.x, dirVec.y, dirVec.z);
      }

      return direction;
   }

   public static void breakBlockAndDrop(Level level, @Nullable LivingEntity breaker, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      BlockEntity blockEntity = level.getBlockEntity(pos);
      level.removeBlock(pos, false);
      Block.dropResources(state, level, pos, blockEntity, breaker, ItemStack.EMPTY);
      level.levelEvent(2001, pos, Block.getId(state));
   }

   public static float getBreakage(Level level, BlockPos pos) {
      JBlockBreaker.BreakState breakState = breakStates.getOrDefault(level, Collections.emptyMap()).get(pos);
      return breakState == null ? 0.0F : breakState.getBreakage();
   }

   public static float calcBreakage(Level level, BlockPos pos, float strength) {
      BlockState state = level.getBlockState(pos);
      float destroySpeed = state.getDestroySpeed(level, pos);
      return destroySpeed <= 0.0F ? 0.0F : strength / destroySpeed;
   }

   public static float calcBreakageForProjectile(Level level, BlockPos pos, Vec3 velocity, float strength) {
      float breakage = calcBreakage(level, pos, strength);
      return (float)((double)breakage * velocity.length());
   }

   private static void sendBreakStates(Level level, List<JBlockBreaker.BreakState> breakStates) {
      if (level instanceof ServerLevel serverLevel && !breakStates.isEmpty()) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeVarInt(breakStates.size());
         Vec3 pos = null;

         for (int i = 0; i < breakStates.size(); i++) {
            double mult = 1.0 / (double)(i + 1);
            JBlockBreaker.BreakState breakState = breakStates.get(i);
            if (pos == null) {
               pos = breakState.getPos().getCenter();
            } else {
               pos = pos.multiply((double)i, (double)i, (double)i).add(breakState.getPos().getCenter()).multiply(mult, mult, mult);
            }

            breakState.write(buf);
         }

         Collection<ServerPlayer> players = JUtils.around(serverLevel, pos, 512.0);
         NetworkManager.sendToPlayers(players, JPacketRegistry.S2C_BLOCK_BREAKAGE, buf);
         return;
      }
   }

   private static EventResult onBlockBreak(Level level, BlockPos pos) {
      breakStates.getOrDefault(level, Collections.emptyMap()).remove(pos);
      return EventResult.pass();
   }

   private static void tick(ServerLevel level) {
      Map<BlockPos, JBlockBreaker.BreakState> breakStates = JBlockBreaker.breakStates.get(level);
      if (breakStates != null) {
         List<BlockPos> toRemove = new ArrayList<>();

         for (JBlockBreaker.BreakState breakState : breakStates.values()) {
            breakState.tick();
            if (breakState.getBreakage() <= 0.0F) {
               toRemove.add(breakState.getPos());
            }
         }

         toRemove.forEach(breakStates::remove);
      }
   }

   public static class BreakState {
      private final BlockPos pos;
      private final int breakerId;
      @Nullable
      private final Direction attackedFrom;
      private int lastUpdate;
      private float breakage;

      public BreakState(BlockPos pos, float breakage, int breakerId, @Nullable Direction attackedFrom) {
         this.pos = pos;
         this.breakerId = breakerId;
         this.attackedFrom = attackedFrom;
         this.lastUpdate = JBlockBreaker.tickCounter;
         this.breakage = breakage;
      }

      public void write(FriendlyByteBuf buf) {
         buf.writeBlockPos(this.pos);
         buf.writeFloat(this.breakage);
         buf.writeVarInt(this.breakerId);
         buf.writeBoolean(this.attackedFrom != null);
         if (this.attackedFrom != null) {
            buf.writeEnum(this.attackedFrom);
         }
      }

      public void tick() {
         if (JBlockBreaker.tickCounter - this.lastUpdate >= 20) {
            this.breakage -= 0.1F;
            this.lastUpdate = JBlockBreaker.tickCounter;
         }
      }

      public BlockPos getPos() {
         return this.pos;
      }

      public int getBreakerId() {
         return this.breakerId;
      }

      @Nullable
      public Direction getAttackedFrom() {
         return this.attackedFrom;
      }

      public int getLastUpdate() {
         return this.lastUpdate;
      }

      public float getBreakage() {
         return this.breakage;
      }

      public void setLastUpdate(int lastUpdate) {
         this.lastUpdate = lastUpdate;
      }

      public void setBreakage(float breakage) {
         this.breakage = breakage;
      }

      @Override
      public boolean equals(Object o) {
         if (o == this) {
            return true;
         } else if (!(o instanceof JBlockBreaker.BreakState other)) {
            return false;
         } else if (!other.canEqual(this)) {
            return false;
         } else if (this.getBreakerId() != other.getBreakerId()) {
            return false;
         } else if (this.getLastUpdate() != other.getLastUpdate()) {
            return false;
         } else if (Float.compare(this.getBreakage(), other.getBreakage()) != 0) {
            return false;
         } else {
            Object this$pos = this.getPos();
            Object other$pos = other.getPos();
            if (this$pos == null ? other$pos == null : this$pos.equals(other$pos)) {
               Object this$attackedFrom = this.getAttackedFrom();
               Object other$attackedFrom = other.getAttackedFrom();
               return this$attackedFrom == null ? other$attackedFrom == null : this$attackedFrom.equals(other$attackedFrom);
            } else {
               return false;
            }
         }
      }

      protected boolean canEqual(Object other) {
         return other instanceof JBlockBreaker.BreakState;
      }

      @Override
      public int hashCode() {
         int PRIME = 59;
         int result = 1;
         result = result * 59 + this.getBreakerId();
         result = result * 59 + this.getLastUpdate();
         result = result * 59 + Float.floatToIntBits(this.getBreakage());
         Object $pos = this.getPos();
         result = result * 59 + ($pos == null ? 43 : $pos.hashCode());
         Object $attackedFrom = this.getAttackedFrom();
         return result * 59 + ($attackedFrom == null ? 43 : $attackedFrom.hashCode());
      }

      @Override
      public String toString() {
         return "JBlockBreaker.BreakState(pos="
            + this.getPos()
            + ", breakerId="
            + this.getBreakerId()
            + ", attackedFrom="
            + this.getAttackedFrom()
            + ", lastUpdate="
            + this.getLastUpdate()
            + ", breakage="
            + this.getBreakage()
            + ")";
      }
   }
}
