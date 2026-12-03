package net.arna.jcraft.common.splatter;

import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.TickEvent.Server;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JSplatterTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.splatter.Splatter;
import net.arna.jcraft.api.splatter.SplatterFactory;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class GasolineSplatter extends Splatter {
   private static final ResourceLocation texture = JCraft.id("textures/effect/splatter/gasoline.png");
   private static long gasolineTickCount;
   private boolean litBefore = false;
   private int ignitionDelayTicks = -1;

   public GasolineSplatter(Level world, Vec3 pos, Direction direction, float xRange, float zRange, int maxAge, @Nullable LivingEntity creator) {
      super(world, pos, direction, xRange, zRange, maxAge, creator);
   }

   @Override
   public ResourceLocation getTexture() {
      return texture;
   }

   @Override
   public RegistrySupplier<SplatterFactory> getType() {
      return JSplatterTypeRegistry.GASOLINE_SPLATTER_TYPE;
   }

   @Override
   protected void baseTick(List<Runnable> toRunAfterTick) {
      if (this.ignitionDelayTicks > 0) {
         this.ignitionDelayTicks--;
         if (this.ignitionDelayTicks == 0) {
            this.ignitionDelayTicks = -1;

            for (SplatterSection section : this.getSections()) {
               this.lightSection(toRunAfterTick, section);
            }
         }
      } else {
         if (!this.getWorld().isClientSide()) {
            this.getWorld()
               .getEntitiesOfClass(LivingEntity.class, this.getMainBox(), e -> !e.hasEffect((MobEffect)JStatusRegistry.FLAMMABLE.get()))
               .forEach(e -> e.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.FLAMMABLE.get(), 80, 0, false, true)));
         }

         if (gasolineTickCount % 2L == 0L) {
            List<BlockPos> posList = BlockPos.betweenClosedStream(this.getMainBox().inflate(1.0)).<BlockPos>map(BlockPos::new).toList();
            boolean light = false;

            for (BlockPos pos : posList) {
               BlockState state = this.getWorld().getBlockState(pos);
               if (state.is(BlockTags.FIRE)) {
                  light = true;
                  break;
               }

               if ((state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) && (Boolean)state.getValue(CampfireBlock.LIT)) {
                  light = true;
                  break;
               }

               if (!state.is(Blocks.LAVA) && !state.is(Blocks.LAVA)) {
                  if (!state.is(Blocks.MAGMA_BLOCK)) {
                     continue;
                  }

                  light = true;
                  break;
               }

               light = true;
               break;
            }

            if (!light) {
               light = !this.getWorld().getEntities(EntityTypeTest.forClass(Entity.class), this.getMainBox(), Entity::isOnFire).isEmpty();
            }

            if (light) {
               for (SplatterSection section : this.getSections()) {
                  this.lightSection(toRunAfterTick, section);
               }
            }
         }
      }
   }

   public void lightOnFire() {
      List<Runnable> toRun = new ArrayList<>();

      for (SplatterSection section : this.getSections()) {
         this.lightSection(toRun, section);
      }

      toRun.forEach(Runnable::run);
   }

   public void lightOnFireDelayed(int delayTicks) {
      if (this.ignitionDelayTicks < 0 || delayTicks < this.ignitionDelayTicks) {
         this.ignitionDelayTicks = Math.max(1, delayTicks);
      }
   }

   private void lightSection(List<Runnable> toRunAfterTick, SplatterSection section) {
      Direction d = section.getDirection().getOpposite();

      for (BlockPos posToLight : BlockPos.betweenClosedStream(section.getHitBox())
         .filter(p -> FireBlock.canBePlacedAt(this.getWorld(), p, d))
         .filter(p -> this.getCreator() != null && JUtils.mayAlter(this.getWorld(), this.getCreator(), p, null))
         .map(BlockPos::new)
         .toList()) {
         BlockState toLightState = this.getWorld().getBlockState(posToLight);
         BlockState newState = toLightState.is(BlockTags.FIRE) ? toLightState : Blocks.FIRE.defaultBlockState();
         if (d != Direction.DOWN) {
            BooleanProperty dirProp = (BooleanProperty)PipeBlock.PROPERTY_BY_DIRECTION.get(d);
            newState = (BlockState)newState.setValue(dirProp, true);
         }

         BlockState finalNewState = newState;
         toRunAfterTick.add(() -> {
            this.getWorld().setBlockAndUpdate(posToLight, finalNewState);
            if (!this.litBefore) {
               this.getWorld().playSound(null, posToLight, SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 1.0F, 1.0F);
               this.litBefore = true;
            }
         });
      }
   }

   static {
      TickEvent.SERVER_POST.register((Server)s -> gasolineTickCount++);
   }
}
