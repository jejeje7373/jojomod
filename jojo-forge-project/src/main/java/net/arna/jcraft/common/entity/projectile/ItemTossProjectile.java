package net.arna.jcraft.common.entity.projectile;

import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.entity.stand.AbstractKillerQueenEntity;
import net.arna.jcraft.common.entity.stand.WhiteSnakeEntity;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin.BucketItemAccessor;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowlFoodItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jetbrains.annotations.NotNull;

public class ItemTossProjectile extends AbstractArrow {
   protected static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(ItemTossProjectile.class, EntityDataSerializers.ITEM_STACK);
   protected static final EntityDataAccessor<Integer> RICOCHETS = SynchedEntityData.defineId(ItemTossProjectile.class, EntityDataSerializers.INT);
   private static final float SPIN_DEGREES_PER_VELOCITY = 40.0F;
   private float prevSpinAngle = 0.0F;
   private float spinAngle = 0.0F;

   public ItemTossProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.ITEM_TOSS_PROJECTILE.get(), level);
      this.setItem(ItemStack.EMPTY);
   }

   public ItemTossProjectile(LivingEntity shooter, Level level, ItemStack item) {
      super((EntityType)JEntityTypeRegistry.ITEM_TOSS_PROJECTILE.get(), shooter, level);
      this.setCritArrow(true);
      this.setItem(item);
      if (this.getItem().is(JTagRegistry.HEAVY_IMPACT)) {
         this.setBaseDamage(2.0);
         this.setKnockback(4);
      } else {
         this.setBaseDamage(0.0);
         this.setKnockback(0);
      }
   }

   public void tick() {
      this.prevSpinAngle = this.spinAngle;
      if (!this.inGround) {
         this.spinAngle = this.spinAngle + (float)this.getDeltaMovement().length() * 40.0F;
      }

      super.tick();
   }

   public ItemStack getItem() {
      return (ItemStack)this.entityData.get(ITEM);
   }

   protected void setItem(@NotNull ItemStack item) {
      this.entityData.set(ITEM, item.copyWithCount(1));
   }

   public int getRicochets() {
      return (Integer)this.entityData.get(RICOCHETS);
   }

   protected void incrementRicochets() {
      this.entityData.set(RICOCHETS, this.getRicochets() + 1);
   }

   protected ItemStack getPickupItem() {
      return this.getItem();
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(ITEM, ItemStack.EMPTY);
      this.entityData.define(RICOCHETS, 0);
   }

   public boolean isOnFire() {
      return super.isOnFire() || this.getItem().is(JTagRegistry.BURNS_ON_IMPACT);
   }

   protected void doPostHurtEffects(LivingEntity target) {
      if (this.getItem().is(JTagRegistry.BLINDS_ON_IMPACT)) {
         target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40));
      }

      if (this.getItem().is(JTagRegistry.SLOWS_ON_IMPACT)) {
         target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60));
      }

      if (this.getItem().is(JTagRegistry.POISONS_ON_IMPACT)) {
         target.addEffect(new MobEffectInstance(MobEffects.POISON, 60));
      }
   }

   protected boolean maybeExplode() {
      if (!this.level().isClientSide && this.getItem().is(JTagRegistry.EXPLODES_ON_IMPACT)) {
         boolean grief = this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
         boolean standGrief = !(this.getOwner() instanceof StandEntity) || this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING);
         this.level().explode(this, this.getX(), this.getY(), this.getZ(), 1.0F, grief && standGrief, ExplosionInteraction.MOB);
         this.discard();
         return true;
      } else {
         return false;
      }
   }

   protected void onHit(HitResult result) {
      Type type = result.getType();
      if (type == Type.ENTITY) {
         this.onHitEntity((EntityHitResult)result);
      } else if (type == Type.BLOCK) {
         BlockHitResult blockHitResult = (BlockHitResult)result;
         this.onHitBlock(blockHitResult);
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult result) {
      if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      } else if (!this.level().isClientSide()) {
         Entity entity = result.getEntity();
         Entity entity2 = JUtils.getUserIfStand(this.getOwner());
         DamageSource damageSource;
         if (entity2 == null) {
            damageSource = this.damageSources().arrow(this, this);
         } else {
            damageSource = this.damageSources().arrow(this, entity2);
            if (entity2 instanceof LivingEntity) {
               ((LivingEntity)entity2).setLastHurtMob(entity);
            }
         }

         boolean targetIsEnderman = entity.getType() == EntityType.ENDERMAN;
         if (this.isOnFire() && !targetIsEnderman) {
            entity.setSecondsOnFire(5);
         }

         entity.hurt(damageSource, this.calculateDamage(entity));
         if (!targetIsEnderman) {
            int fireSeconds = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FIRE_ASPECT, this.getItem()) * 4;
            if (fireSeconds > 0) {
               entity.setSecondsOnFire(fireSeconds);
            }

            boolean effectActivated = false;
            if (entity instanceof LivingEntity livingEntity) {
               float knockback = this.calculateKnockback();
               if (knockback > 0.0F) {
                  double d = Math.max(0.0, 1.0 - livingEntity.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                  Vec3 vec3 = this.getDeltaMovement().multiply(1.0, 0.0, 1.0).normalize().scale((double)knockback * 0.6 * d);
                  if (vec3.lengthSqr() > 0.0) {
                     livingEntity.push(vec3.x, 0.1, vec3.z);
                  }
               }

               if (this.getOwner() instanceof LivingEntity owner) {
                  EnchantmentHelper.doPostHurtEffects(livingEntity, owner);
                  EnchantmentHelper.doPostDamageEffects(owner, livingEntity);
               }

               this.doPostHurtEffects(livingEntity);
            }

            if (!this.maybeExplode()) {
               if (this.getOwner() instanceof AbstractKillerQueenEntity<?, ?> kq && kq.hasUser()) {
                  CommonBombTrackerComponent.BombData bombData = JComponentPlatformUtils.getBombTracker(kq.getUserOrThrow()).getMainBomb();
                  if (bombData.isEntity && bombData.bombEntityID == this.getId()) {
                     bombData.setBomb(entity);
                     this.discard();
                     return;
                  }
               }

               if (entity instanceof LivingEntity livingEntity
                  && this.getOwner() instanceof WhiteSnakeEntity
                  && this.getItem().is((Item)JItemRegistry.STAND_DISC.get())) {
                  StandType itemStand = null;
                  int itemSkin = 0;
                  CompoundTag data = this.getItem().getOrCreateTag();
                  if (data.contains("StandID")) {
                     itemStand = StandTypeUtil.readFromNBT(data, "StandID");
                  }

                  if (data.contains("Skin", 3)) {
                     itemSkin = data.getInt("Skin");
                  }

                  if (itemStand != null && !JCraft.getExclusiveStandsData().isStandUsed(itemStand)) {
                     CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(livingEntity);
                     if (standData.getType() == null) {
                        standData.setTypeAndSkin(itemStand, itemSkin, false);
                        JCraft.summon(this.level(), livingEntity);
                     }

                     effectActivated = true;
                  }
               }

               if (entity instanceof Mob mob && this.getItem().is(JTagRegistry.EQUIPABLES)) {
                  mob.equipItemIfPossible(this.getItem());
                  effectActivated = true;
               }

               if (entity instanceof LivingEntity livingEntity && this.getItem().isEdible() && !JComponentPlatformUtils.getVampirism(livingEntity).isVampire()) {
                  boolean canEat = true;
                  if (livingEntity instanceof Player player) {
                     canEat = player.getFoodData().needsFood();
                  }

                  if (canEat) {
                     livingEntity.eat(this.level(), this.getItem());
                     if (this.getItem().getItem() instanceof BowlFoodItem) {
                        this.setItem(Items.BOWL.getDefaultInstance());
                        this.dropItem(result.getLocation());
                     }

                     effectActivated = true;
                  }
               }

               if (entity instanceof LivingEntity living && this.getItem().getItem() instanceof PotionItem) {
                  for (MobEffectInstance mobEffectInstance : PotionUtils.getMobEffects(this.getItem())) {
                     if (mobEffectInstance.getEffect().isInstantenous()) {
                        mobEffectInstance.getEffect().applyInstantenousEffect(this.getOwner(), this.getOwner(), living, mobEffectInstance.getAmplifier(), 1.0);
                     } else {
                        living.addEffect(new MobEffectInstance(mobEffectInstance));
                     }
                  }

                  effectActivated = true;
               }

               if (entity instanceof IronGolem golem && this.getItem().is(Items.IRON_INGOT)) {
                  float prevHealHealth = golem.getHealth();
                  golem.heal(25.0F);
                  if (golem.getHealth() != prevHealHealth) {
                     float g = 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.2F;
                     this.playSound(SoundEvents.IRON_GOLEM_REPAIR, 1.0F, g);
                  }

                  effectActivated = true;
               }

               if (entity instanceof Saddleable saddleable && this.getItem().is(Items.SADDLE)) {
                  saddleable.equipSaddle(null);
                  float g = 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.2F;
                  this.playSound(saddleable.getSaddleSoundEvent(), 1.0F, g);
                  effectActivated = true;
               }

               if (entity instanceof AbstractHorse horse && horse.isArmor(this.getItem())) {
                  horse.inventory.setItem(1, this.getItem());
                  effectActivated = true;
               }

               if (!this.level().isClientSide && this.getItem().is(JTagRegistry.EXPLODES_ON_IMPACT)) {
                  entity.hurt(this.damageSources().arrow(this, entity2), 6.0F);
               }

               if (this.getPierceLevel() <= 0) {
                  if (!effectActivated
                     && !this.getItem().is(JTagRegistry.BLINDS_ON_IMPACT)
                     && !this.getItem().is(JTagRegistry.BURNS_ON_IMPACT)
                     && !this.getItem().is(JTagRegistry.HEAVY_IMPACT)
                     && !this.getItem().is(JTagRegistry.EXPLODES_ON_IMPACT)
                     && !this.getItem().is(JTagRegistry.SLOWS_ON_IMPACT)
                     && !this.getItem().is(JTagRegistry.POISONS_ON_IMPACT)) {
                     Vec3 dropTarget = entity2 != null ? entity2.position() : result.getLocation();
                     this.dropItem(dropTarget);
                  }

                  this.discard();
               }
            }
         }
      }
   }

   private float calculateDamage(Entity target) {
      float damage = (float)this.getBaseDamage();
      if (target instanceof LivingEntity livingTarget && JUtils.getUserIfStand(this.getOwner()) instanceof LivingEntity owner) {
         damage = (float)owner.getAttributeValue(Attributes.ATTACK_DAMAGE);
         return damage + EnchantmentHelper.getDamageBonus(this.getItem(), livingTarget.getMobType());
      }

      return damage;
   }

   private float calculateKnockback() {
      int knockbackLevel = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.KNOCKBACK, this.getItem());
      return (float)this.getKnockback() + 0.5F * (float)knockbackLevel;
   }

   protected void onHitBlock(BlockHitResult result) {
      BlockState blockstate = this.level().getBlockState(result.getBlockPos());
      blockstate.onProjectileHit(this.level(), blockstate, result, this);
      BlockState hitBlock = this.level().getBlockState(result.getBlockPos());
      double hardness = (double)hitBlock.getBlock().defaultDestroyTime();
      if (hardness < 0.0) {
         hardness = 1.7976931348623157E308;
      }

      if (!this.maybeExplode()) {
         this.incrementRicochets();
         if (this.getRicochets() <= this.maxRicochets()) {
            Vec3i intNormal = result.getDirection().getNormal();
            Vec3 normal = new Vec3((double)intNormal.getX(), (double)intNormal.getY(), (double)intNormal.getZ());
            Vec3 impactVec = this.getDeltaMovement();
            double impactAngleRad = Math.acos(normal.dot(impactVec.normalize())) - 1.5707963267948966;
            double impactAngleDeg = Math.toDegrees(impactAngleRad);
            double kineticEnergy = this.mass() * impactVec.lengthSqr() / 2.0;
            double penAngle = this.penetrationAngle() + hardness * 5.0;
            boolean lowEnergy = kineticEnergy < 0.001;
            if (impactAngleDeg <= penAngle && !lowEnergy) {
               this.setDeltaMovement(impactVec.add(normal).scale(0.5 / hardness));
               return;
            }
         }

         label126: {
            ItemStack item = this.getItem();
            BlockPos pos = result.getBlockPos().relative(result.getDirection());
            if (item.getItem() instanceof BlockItem block && !item.is(Items.POINTED_DRIPSTONE)) {
               LivingEntity placer = JUtils.getUserIfStand(this.getOwner()) instanceof LivingEntity living ? living : null;
               if (!item.is(JTagRegistry.BRITTLE) || !(hardness >= (double)Blocks.STONE.defaultDestroyTime())) {
                  if (!JUtils.mayAlter(this.level(), placer, pos, null)) {
                     this.dropItem(result.getLocation());
                  } else if ((!(this.getOwner() instanceof StandEntity) || this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING))
                     && InteractionResult.SUCCESS
                        != block.place(new BlockPlaceContext(new UseOnContext(this.level(), null, InteractionHand.MAIN_HAND, item, result)))) {
                     this.dropItem(result.getLocation());
                  }
               }
               break label126;
            }

            if (item.getItem() instanceof AxeItem axe) {
               BlockState blockState = this.level().getBlockState(result.getBlockPos());
               Optional<BlockState> stripped = axe.getStripped(blockState);
               if (stripped.isPresent()) {
                  this.level().setBlockAndUpdate(result.getBlockPos(), stripped.get());
                  item.hurtAndBreak(1, (LivingEntity)this.getOwner(), owner -> {
                  });
               }

               this.stickOrDrop(result.getLocation());
            } else if (item.getItem() instanceof HoeItem) {
               UseOnContext context = new UseOnContext(this.level(), null, InteractionHand.MAIN_HAND, item, result);
               Pair<Predicate<UseOnContext>, Consumer<UseOnContext>> pair = (Pair<Predicate<UseOnContext>, Consumer<UseOnContext>>)HoeItem.TILLABLES
                  .get(this.level().getBlockState(result.getBlockPos()).getBlock());
               if (pair != null) {
                  Predicate<UseOnContext> predicate = (Predicate<UseOnContext>)pair.getFirst();
                  Consumer<UseOnContext> consumer = (Consumer<UseOnContext>)pair.getSecond();
                  if (predicate.test(context) && !this.level().isClientSide) {
                     consumer.accept(context);
                     context.getItemInHand().hurtAndBreak(1, (LivingEntity)this.getOwner(), owner -> {
                     });
                  }
               }

               this.stickOrDrop(result.getLocation());
            } else {
               label110: {
                  if (item.getItem() instanceof BucketItem bucket && ((BucketItemAccessor)bucket).getContent() != Fluids.EMPTY) {
                     if (bucket.emptyContents(null, this.level(), result.getBlockPos(), result)) {
                        bucket.checkExtraContent(null, this.level(), item, pos);
                        this.setItem(Items.BUCKET.getDefaultInstance());
                     }

                     this.dropItem(result.getLocation());
                     break label110;
                  }

                  if (item.is(ItemTags.MUSIC_DISCS)) {
                     BlockState box = this.level().getBlockState(result.getBlockPos());
                     if (box.is(Blocks.JUKEBOX) && !(Boolean)box.getValue(JukeboxBlock.HAS_RECORD)) {
                        if (this.level().getBlockEntity(result.getBlockPos()) instanceof JukeboxBlockEntity boxEntity) {
                           boxEntity.setFirstItem(item.copy());
                        } else {
                           this.dropItem(result.getLocation());
                        }
                     } else {
                        this.dropItem(result.getLocation());
                     }
                  } else if (item.getItem() instanceof PotionItem potion) {
                     ThrownPotion thrown = new ThrownPotion(this.level(), result.getLocation().x, result.getLocation().y, result.getLocation().z);
                     Potion effect = PotionUtils.getPotion(item);
                     thrown.setItem(item);
                     if (potion instanceof LingeringPotionItem) {
                        thrown.makeAreaOfEffectCloud(item, effect);
                     } else {
                        thrown.applySplash(PotionUtils.getMobEffects(item), null);
                     }

                     int i = effect.hasInstantEffects() ? 2007 : 2002;
                     this.level().levelEvent(i, pos, PotionUtils.getColor(item));
                  } else if (item.getItem() instanceof ExperienceBottleItem) {
                     if (!this.level().isClientSide()) {
                        this.level().levelEvent(2002, pos, PotionUtils.getColor(Potions.WATER));
                        int amount = 3 + this.level().random.nextInt(5) + this.level().random.nextInt(5);
                        ExperienceOrb.award((ServerLevel)this.level(), result.getLocation(), amount);
                     }
                  } else if (item.getItem() instanceof SpawnEggItem egg) {
                     EntityType<?> entityType2 = egg.getType(item.getTag());
                     if (!this.level().isClientSide()) {
                        entityType2.spawn((ServerLevel)this.level(), item, null, pos, MobSpawnType.SPAWN_EGG, true, false);
                     }
                  } else {
                     this.stickOrDrop(result.getLocation());
                  }
               }
            }
         }

         if (this.pickup == Pickup.ALLOWED) {
            Vec3 loc = result.getLocation();
            Vec3 toHit = loc.subtract(this.getX(), this.getY(), this.getZ()).normalize().scale(0.05);
            this.setPosRaw(loc.x - toHit.x, loc.y - toHit.y, loc.z - toHit.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.inGround = true;
         } else {
            this.inGround = true;
            this.discard();
         }
      }
   }

   private boolean stickOrDrop(Vec3 pos) {
      if (this.getItem().getItem() instanceof TieredItem) {
         this.pickup = Pickup.ALLOWED;
         return true;
      } else {
         this.dropItem(pos);
         return false;
      }
   }

   private void dropItem(Vec3 pos) {
      Vec3 vec3 = pos.subtract(this.getX(), this.getY(), this.getZ());
      this.setDeltaMovement(vec3);
      Vec3 vecN = vec3.normalize().scale(0.05);
      Containers.dropItemStack(this.level(), this.getX() - vecN.x, this.getY() - vecN.y, this.getZ() - vecN.z, this.getItem());
   }

   public int maxRicochets() {
      if (this.getItem().is(JTagRegistry.SUPER_BOUNCY)) {
         return 15;
      } else if (this.getItem().is(JTagRegistry.BOUNCY)) {
         return 10;
      } else {
         return this.getItem().is(JTagRegistry.SOMEWHAT_BOUNCY) ? 5 : 0;
      }
   }

   public double penetrationAngle() {
      if (this.getItem().is(JTagRegistry.ACUTE)) {
         return 15.0;
      } else {
         return this.getItem().is(JTagRegistry.OBTUSE) ? 60.0 : 45.0;
      }
   }

   public double mass() {
      if (this.getItem().is(JTagRegistry.VERY_HEAVY)) {
         return 50.0;
      } else if (this.getItem().is(JTagRegistry.HEAVY)) {
         return 10.0;
      } else {
         return this.getItem().is(JTagRegistry.LIGHT) ? 0.1 : 1.0;
      }
   }

   public boolean isFerrous() {
      ItemStack stack = this.getItem();
      return stack != null && stack.is(JTagRegistry.FERROUS_ITEMS);
   }

   public float getPrevSpinAngle() {
      return this.prevSpinAngle;
   }

   public float getSpinAngle() {
      return this.spinAngle;
   }
}
