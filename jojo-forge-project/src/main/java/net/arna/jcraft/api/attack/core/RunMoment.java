package net.arna.jcraft.api.attack.core;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.util.JCodecUtils;
import net.minecraft.world.entity.LivingEntity;

public abstract class RunMoment {
   private static final BiMap<String, RunMoment.RunMomentType<?>> BY_NAME = HashBiMap.create();
   public static RunMoment NEVER = create("never", RunMoment.RunMomentType.unit(() -> RunMoment.NEVER));
   public static RunMoment AT_INIT = create("at_init", RunMoment.RunMomentType.unit(() -> RunMoment.AT_INIT));
   public static RunMoment ON_STRIKE = create("on_strike", RunMoment.RunMomentType.unit(() -> RunMoment.ON_STRIKE));
   public static RunMoment ON_HIT = create("on_hit", RunMoment.RunMomentType.unit(() -> RunMoment.ON_HIT));
   public static RunMoment AT_END = create("on_end", RunMoment.RunMomentType.unit(() -> RunMoment.AT_END));
   public static RunMoment EVERY_TICK = create("every_tick", RunMoment.RunMomentType.unit(() -> RunMoment.EVERY_TICK));
   public static MapCodec<RunMoment> CODEC = JCodecUtils.codecFromMap(Codec.STRING, BY_NAME)
      .dispatchMap("run", RunMoment::getType, RunMoment.RunMomentType::getCodec);
   private final RunMoment.RunMomentType<?> type;

   private static RunMoment create(String name, RunMoment.RunMomentType<?> type) {
      return create(name, type, (move, attacker, user, tick, targets) -> false);
   }

   private static RunMoment create(String name, RunMoment.RunMomentType<?> type, RunMoment.RunMomentFunc func) {
      RunMoment runMoment = new RunMoment(type) {
         @Override
         public boolean shouldRun(AbstractMove<?, ?> move, IAttacker<?, ?> attacker, LivingEntity user, int tick, @Nullable Set<LivingEntity> targets) {
            return func.shouldRun(move, attacker, user, tick, targets);
         }
      };
      BY_NAME.put(name, type);
      return runMoment;
   }

   public static RunMoment atTick(int tick) {
      return new RunMoment.TickRunMoment(tick);
   }

   public abstract boolean shouldRun(AbstractMove<?, ?> var1, IAttacker<?, ?> var2, LivingEntity var3, int var4, @Nullable Set<LivingEntity> var5);

   private RunMoment(RunMoment.RunMomentType<?> type) {
      this.type = type;
   }

   public RunMoment.RunMomentType<?> getType() {
      return this.type;
   }

   static {
      BY_NAME.put("at_tick", RunMoment.TickRunMomentType.INSTANCE);
   }

   @FunctionalInterface
   private interface RunMomentFunc {
      boolean shouldRun(AbstractMove<?, ?> var1, IAttacker<?, ?> var2, LivingEntity var3, int var4, @Nullable Set<LivingEntity> var5);
   }

   public interface RunMomentType<T extends RunMoment> {
      Codec<T> getCodec();

      static <T extends RunMoment> RunMoment.RunMomentType<T> unit(Supplier<T> runMoment) {
         return () -> Codec.unit(runMoment);
      }
   }

   private static class TickRunMoment extends RunMoment {
      private final int tick;

      public TickRunMoment(int tick) {
         super(RunMoment.TickRunMomentType.INSTANCE);
         this.tick = tick;
      }

      @Override
      public boolean shouldRun(AbstractMove<?, ?> move, IAttacker<?, ?> attacker, LivingEntity user, int tick, @Nullable Set<LivingEntity> targets) {
         return tick < 0 ? attacker.getMoveStun() == -tick - 1 : tick == this.tick;
      }
   }

   private static class TickRunMomentType implements RunMoment.RunMomentType<RunMoment.TickRunMoment> {
      public static final RunMoment.TickRunMomentType INSTANCE = new RunMoment.TickRunMomentType();
      private static final Codec<RunMoment.TickRunMoment> codec = RecordCodecBuilder.create(
         instance -> instance.group(Codec.INT.fieldOf("tick").forGetter(runMoment -> runMoment.tick)).apply(instance, RunMoment.TickRunMoment::new)
      );

      @Override
      public Codec<RunMoment.TickRunMoment> getCodec() {
         return codec;
      }
   }
}
