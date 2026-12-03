package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import dev.architectury.registry.registries.RegistrySupplier;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JCodecUtils;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class TimeSkipMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<TimeSkipMove<A>, A> {
   private final List<Supplier<SoundEvent>> sounds = new ArrayList<>();
   private final double range;
   private boolean particles = false;

   public TimeSkipMove(int cooldown, double range, int windup, int duration, float distance) {
      super(cooldown, windup, duration, distance);
      this.range = range;
      this.mobilityType = MobilityType.TELEPORT;
   }

   public TimeSkipMove(int cooldown, double range) {
      this(cooldown, range, 0, 0, 0.0F);
   }

   public TimeSkipMove<A> withSound(SoundEvent sound) {
      this.sounds.add(() -> sound);
      return this;
   }

   public TimeSkipMove<A> withSound(RegistrySupplier<SoundEvent> sound) {
      this.sounds.add(sound);
      return this;
   }

   public TimeSkipMove<A> withSounds(Collection<Supplier<SoundEvent>> sounds) {
      this.sounds.addAll(sounds);
      return this;
   }

   public TimeSkipMove<A> withParticles() {
      return this.withParticles(true);
   }

   public TimeSkipMove<A> withParticles(boolean particles) {
      this.particles = particles;
      return this;
   }

   @NonNull
   @Override
   public MoveType<TimeSkipMove<A>> getMoveType() {
      return TimeSkipMove.Type.INSTANCE.cast();
   }

   @Override
   public boolean conditionsMet(A attacker) {
      return Timestops.getTimestop(attacker.getUser()) != null ? false : super.conditionsMet(attacker);
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      if (this.particles) {
         this.spawnParticles(attacker);
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      doTimeSkip(attacker, user, this.range, this.getSounds().stream().map(Supplier::get).toList());
      return Set.of();
   }

   private void spawnParticles(A attacker) {
      LivingEntity user = attacker.getUserOrThrow();
      Vec3 pos = user.position();
      AABB bBox = user.getBoundingBox();
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeShort(2);
      buf.writeDouble(pos.x);
      buf.writeDouble(pos.y);
      buf.writeDouble(pos.z);
      buf.writeDouble(bBox.getXsize());
      buf.writeDouble(bBox.getYsize());
      buf.writeDouble(bBox.getZsize());
      ServerChannelFeedbackPacket.send(JUtils.around((ServerLevel)attacker.getBaseEntity().level(), pos, 128.0), buf);
   }

   public static void doTimeSkip(IAttacker<?, ?> attacker, LivingEntity user, double range, List<SoundEvent> sounds) {
      boolean hasVehicle = user.isPassenger();
      if (hasVehicle) {
         range /= 3.0;
      }

      Vec3 rotVec = user.getLookAngle();
      Vec3 eyePos = user.getEyePosition();
      HitResult hitResult = attacker.getEntityWorld()
         .clip(new ClipContext(eyePos, eyePos.add(rotVec.scale(range)), Block.COLLIDER, Fluid.NONE, user));
      Vec3 tpPos = hitResult.getLocation();
      CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
      if (cooldowns.getCooldown(CooldownType.STAND_ULTIMATE) < 60) {
         cooldowns.setCooldown(CooldownType.STAND_ULTIMATE, 60);
      }

      if (hasVehicle) {
         Entity vehicle = user.getVehicle();
         user.dismountVehicle(vehicle);
         vehicle.setPos(tpPos.x, tpPos.y, tpPos.z);
      }

      user.teleportToWithTicket(tpPos.x, tpPos.y, tpPos.z);

      for (SoundEvent sound : sounds) {
         attacker.getEntityWorld().playSound(null, tpPos.x, tpPos.y, tpPos.z, sound, SoundSource.PLAYERS, 1.0F, 1.0F);
      }
   }

   @NonNull
   protected TimeSkipMove<A> getThis() {
      return this;
   }

   @NonNull
   public TimeSkipMove<A> copy() {
      return this.copyExtras(
         new TimeSkipMove(this.getCooldown(), this.range, this.getWindup(), this.getDuration(), this.getMoveDistance())
            .withParticles(this.particles)
            .withSounds(this.sounds)
      );
   }

   public List<Supplier<SoundEvent>> getSounds() {
      return this.sounds;
   }

   public double getRange() {
      return this.range;
   }

   public boolean isParticles() {
      return this.particles;
   }

   public static class Type extends AbstractMove.Type<TimeSkipMove<?>> {
      public static final TimeSkipMove.Type INSTANCE = new TimeSkipMove.Type();

      @NonNull
      @Override
      protected App<Mu<TimeSkipMove<?>>, TimeSkipMove<?>> buildCodec(Instance<TimeSkipMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               Codec.DOUBLE.fieldOf("range").forGetter(TimeSkipMove::getRange),
               Codec.BOOL.optionalFieldOf("particles", false).forGetter(TimeSkipMove::isParticles),
               JCodecUtils.SOUND_EVENT_SUPPLIER_CODEC.listOf().optionalFieldOf("sounds", List.of()).forGetter(TimeSkipMove::getSounds)
            )
            .apply(
               instance,
               this.applyExtras(
                  (cooldown, windup, duration, moveDistance, distance, particles, sounds) -> new TimeSkipMove(
                           cooldown, distance, windup, duration, moveDistance
                        )
                        .withParticles(particles)
                        .withSounds(sounds)
               )
            );
      }
   }
}
