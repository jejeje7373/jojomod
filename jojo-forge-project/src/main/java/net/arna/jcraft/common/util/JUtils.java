package net.arna.jcraft.common.util;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntObjectPair;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.JSpecHolder;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.compat.FtbChunksCompat;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.entity.projectile.GasCanProjectile;
import net.arna.jcraft.common.entity.projectile.ItemTossProjectile;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.item.GasCanItem;
import net.arna.jcraft.common.item.KnifeBundleItem;
import net.arna.jcraft.common.item.KnifeItem;
import net.arna.jcraft.common.item.ScalpelItem;
import net.arna.jcraft.common.network.s2c.JExplosionPacket;
import net.arna.jcraft.common.network.s2c.PlayerAnimPacket;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.Action;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ChunkMap.TrackedEntity;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

public final class JUtils {
   public static final float DEG_TO_RAD = 0.017453292F;
   public static final float RAD_TO_DEG = 57.29578F;
   private static final Map<EntityType<?>, Float> uniqueBloodMults = Map.ofEntries(
      Map.entry(EntityType.ZOMBIE, 1.0F),
      Map.entry(EntityType.ZOMBIE_VILLAGER, 1.0F),
      Map.entry(EntityType.ZOMBIE_HORSE, 1.0F),
      Map.entry(EntityType.ZOGLIN, 0.5F),
      Map.entry(EntityType.ZOMBIFIED_PIGLIN, 0.5F),
      Map.entry(EntityType.HUSK, 0.1F),
      Map.entry(EntityType.VILLAGER, 1.5F),
      Map.entry(EntityType.PLAYER, 1.5F)
   );
   public static int PLAYER_ANIMATION_DIST = 256;
   private static final Style runStandAboutStyle = Style.EMPTY
      .withColor(ChatFormatting.AQUA)
      .withUnderlined(true)
      .withClickEvent(new ClickEvent(Action.RUN_COMMAND, "/stand about"));
   private static final Style runSpecAboutStyle = Style.EMPTY
      .withColor(ChatFormatting.AQUA)
      .withUnderlined(true)
      .withClickEvent(new ClickEvent(Action.RUN_COMMAND, "/spec about"));

   public static Vec3 randUnitVec(RandomSource random) {
      return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
   }

   public static Vec3 randUnitVec(Random random) {
      return new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
   }

   public static void addVelocity(Entity entity, Vec3 vel) {
      GravityChangerAPI.addWorldVelocity(entity, vel.x, vel.y, vel.z);
      syncVelocityUpdate(entity);
   }

   public static void addVelocity(Entity entity, double x, double y, double z) {
      GravityChangerAPI.addWorldVelocity(entity, x, y, z);
      syncVelocityUpdate(entity);
   }

   public static void setVelocity(Entity entity, Vec3 vel) {
      entity.setDeltaMovement(vel.x, vel.y, vel.z);
      syncVelocityUpdate(entity);
   }

   public static void setVelocity(Entity entity, double x, double y, double z) {
      entity.setDeltaMovement(x, y, z);
      syncVelocityUpdate(entity);
   }

   public static double angleBetween(@NonNull Vec3 a, @NonNull Vec3 b) {
      if (a == null) {
         throw new NullPointerException("a is marked non-null but is null");
      } else if (b == null) {
         throw new NullPointerException("b is marked non-null but is null");
      } else {
         double aLength = a.length();
         double bLength = b.length();
         return aLength != 0.0 && bLength != 0.0 ? a.dot(b) / (aLength * bLength) : 0.0;
      }
   }

   public static void syncVelocityUpdate(Entity entity) {
      entity.hurtMarked = true;
      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
      }
   }

   public static boolean canAct(LivingEntity living) {
      MobEffectInstance stun = living.getEffect((MobEffect)JStatusRegistry.DAZED.get());
      return stun == null || stun.getAmplifier() == 2;
   }

   public static boolean canJump(LivingEntity living) {
      if (!canAct(living)) {
         return false;
      } else if (living.hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get())) {
         return false;
      } else {
         StandEntity<?, ?> stand = getStand(living);
         return stand == null || !stand.isRemoteAndControllable();
      }
   }

   public static void displayHitbox(Level world, Vec3 min, Vec3 max) {
      displayHitbox(world, new AABB(min, max));
   }

   public static void displayHitbox(Level world, AABB box) {
      displayHitboxes(world, Set.of(box));
   }

   public static void displayHitboxes(Level world, Collection<AABB> boxes) {
      if (world instanceof ServerLevel serverLevel) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(1);
         buf.writeVarInt(boxes.size());
         double minX = 1.7976931348623157E308;
         double minY = 1.7976931348623157E308;
         double minZ = 1.7976931348623157E308;
         double maxX = 5.0E-324;
         double maxY = 5.0E-324;
         double maxZ = 5.0E-324;

         for (AABB box : boxes) {
            if (box.minX < minX) {
               minX = box.minX;
            }

            if (box.minY < minY) {
               minY = box.minY;
            }

            if (box.minZ < minZ) {
               minZ = box.minZ;
            }

            if (box.maxX < maxX) {
               maxX = box.maxX;
            }

            if (box.maxY < maxY) {
               maxY = box.maxY;
            }

            if (box.maxZ < maxZ) {
               maxZ = box.maxZ;
            }

            buf.writeDouble(box.minX);
            buf.writeDouble(box.minY);
            buf.writeDouble(box.minZ);
            buf.writeDouble(box.maxX);
            buf.writeDouble(box.maxY);
            buf.writeDouble(box.maxZ);
         }

         AABB entireBox = new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(48.0);
         ServerChannelFeedbackPacket.send(serverLevel.getPlayers(p -> entireBox.contains(p.position())), buf);
      } else {
         throw new IllegalArgumentException("JUtils.displayHitboxes() must be called serverside!");
      }
   }

   public static Set<LivingEntity> generateHitbox(@NonNull Level world, @NonNull Vec3 center, double hitboxSize, @NonNull Set<Entity> except) {
      if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (center == null) {
         throw new NullPointerException("center is marked non-null but is null");
      } else if (except == null) {
         throw new NullPointerException("except is marked non-null but is null");
      } else {
         return generateHitbox(world, center, hitboxSize, e -> !except.contains(e));
      }
   }

   public static Set<LivingEntity> generateHitbox(@NonNull Level world, @NonNull Vec3 center, double hitboxSize, @NonNull Predicate<Entity> predicate) {
      if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (center == null) {
         throw new NullPointerException("center is marked non-null but is null");
      } else if (predicate == null) {
         throw new NullPointerException("predicate is marked non-null but is null");
      } else {
         double size = hitboxSize / 2.0;
         Vec3 v1 = center.subtract(size, size, size);
         Vec3 v2 = center.add(size, size, size);
         if (size > 0.0) {
            displayHitbox(world, v1, v2);
         }

         List<LivingEntity> hit = world.getEntitiesOfClass(LivingEntity.class, new AABB(v1, v2), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(predicate));
         Set<LivingEntity> toReturn = new HashSet<>(hit);

         for (LivingEntity l : hit) {
            if (l instanceof StandEntity) {
               StandEntity<?, ?> stand = (StandEntity<?, ?>)l;
               if (stand.hasUser() && predicate.test(stand.getUser())) {
                  toReturn.add(stand.getUserOrThrow());
               }
            }
         }

         return toReturn;
      }
   }

   public static Set<LivingEntity> generateHitboxNoDisplay(Level world, Vec3 center, double hitboxSize, Predicate<Entity> predicate) {
      double size = hitboxSize / 2.0;
      Vec3 v1 = center.subtract(size, size, size);
      Vec3 v2 = center.add(size, size, size);
      List<LivingEntity> hit = world.getEntitiesOfClass(LivingEntity.class, new AABB(v1, v2), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(predicate));
      Set<LivingEntity> toReturn = new HashSet<>(hit);

      for (LivingEntity l : hit) {
         if (l instanceof StandEntity) {
            StandEntity<?, ?> stand = (StandEntity<?, ?>)l;
            if (stand.hasUser()) {
               toReturn.add(stand.getUserOrThrow());
            }
         }
      }

      return toReturn;
   }

   public static JSpec<?, ?> getSpec(LivingEntity livingEntity) {
      return JComponentPlatformUtils.getSpecData(livingEntity).getSpec();
   }

   public static void serverPlaySound(SoundEvent sound, ServerLevel serverWorld, Vec3 pos) {
      serverPlaySound(sound, serverWorld, pos, 32.0);
   }

   public static void serverPlaySound(SoundEvent sound, ServerLevel serverWorld, Vec3 pos, double radius) {
      around(serverWorld, pos, radius)
         .forEach(
            serverPlayer -> serverPlayer.connection
                  .send(
                     new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS, pos.x, pos.y, pos.z, 1.0F, 1.0F, 0L
                     )
                  )
         );
   }

   public static BlockHitResult genericBlockRaycast(Level world, Entity entity, double range, Block shapeType, Fluid fluidHandling) {
      Vec3 eyePos = entity.position().add(GravityChangerAPI.getEyeOffset(entity));
      return world.clip(new ClipContext(eyePos, eyePos.add(entity.getLookAngle().scale(range)), shapeType, fluidHandling, entity));
   }

   public static HitResult raycastAll(Entity entity, Vec3 start, Vec3 end, Fluid fluidHandling) {
      return raycastAll(entity, start, end, fluidHandling, null);
   }

   public static HitResult raycastAll(Entity entity, Vec3 start, Vec3 end, Fluid fluidHandling, Predicate<Entity> entityPredicate) {
      Level world = entity.level();
      double rangeSquared = start.distanceToSqr(end);
      Predicate<Entity> combined = EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> !e.isPassengerOfSameVehicle(entity));
      if (entityPredicate != null) {
         combined = combined.and(entityPredicate);
      }

      EntityHitResult eHit = ProjectileUtil.getEntityHitResult(entity, start, end, entity.getBoundingBox().inflate(rangeSquared), combined, rangeSquared);
      boolean entityHit = eHit != null && eHit.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY;
      HitResult bHit = world.clip(new ClipContext(start, end, Block.COLLIDER, fluidHandling, entity));
      Vec3 blockPos = bHit.getLocation();
      if (entityHit) {
         Vec3 entityPos = eHit.getLocation();
         return (HitResult)(blockPos.distanceToSqr(start) > entityPos.distanceToSqr(start) ? eHit : bHit);
      } else {
         return bHit;
      }
   }

   public static Direction getLookDirection(Entity entity) {
      Vec3 rotVec = entity.getLookAngle();
      double x = rotVec.x;
      double y = rotVec.y;
      double z = rotVec.z;
      double absX = Math.abs(x);
      double absY = Math.abs(y);
      double absZ = Math.abs(z);
      Direction direction = Direction.DOWN;
      if (absX > absY && absX > absZ) {
         direction = x > 0.0 ? Direction.EAST : Direction.WEST;
      } else if (absY > absX && absY > absZ) {
         direction = y > 0.0 ? Direction.UP : Direction.DOWN;
      } else if (absZ > absX && absZ > absY) {
         direction = z > 0.0 ? Direction.SOUTH : Direction.NORTH;
      }

      return direction;
   }

   public static LivingEntity getUserIfStand(LivingEntity ent) {
      if (ent instanceof StandEntity<?, ?> stand && stand.hasUser()) {
         return stand.getUser();
      }

      return ent;
   }

   public static Entity getUserIfStand(Entity ent) {
      if (ent instanceof StandEntity<?, ?> stand && stand.hasUser()) {
         return stand.getUser();
      }

      return ent;
   }

   public static void projectileDamageLogic(
      Projectile proj,
      Level world,
      Entity ent,
      Vec3 kb,
      int stunTicks,
      int stunType,
      boolean overrideStun,
      float damage,
      int blockstun,
      CommonHitPropertyComponent.HitAnimation hitAnimation
   ) {
      projectileDamageLogic(proj, world, ent, kb, stunTicks, stunType, overrideStun, damage, blockstun, hitAnimation, false, false, true);
   }

   public static void projectileDamageLogic(
      Projectile proj,
      Level world,
      Entity ent,
      Vec3 kb,
      int stunTicks,
      int stunType,
      boolean overrideStun,
      float damage,
      int blockstun,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      boolean canBackstab,
      boolean unblockable
   ) {
      projectileDamageLogic(proj, world, ent, kb, stunTicks, stunType, overrideStun, damage, blockstun, hitAnimation, canBackstab, unblockable, true);
   }

   public static void projectileDamageLogic(
      Projectile proj,
      Level world,
      Entity ent,
      Vec3 kb,
      int stunTicks,
      int stunType,
      boolean overrideStun,
      float damage,
      int blockstun,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelMoves
   ) {
      Entity owner = proj.getOwner();
      DamageSource source = owner == null
         ? JDamageSources.create(world, DamageTypes.GENERIC)
         : JDamageSources.create(world, DamageTypes.MOB_PROJECTILE, proj, owner);
      projectileDamageLogic(
         proj,
         world,
         ent,
         new AttackData(
            kb, stunTicks, stunType, overrideStun, damage, true, blockstun, source, owner, hitAnimation, null, canBackstab, unblockable, cancelMoves
         )
      );
   }

   public static void projectileDamageLogic(Projectile proj, Level world, Entity ent, AttackData attackData) {
      if (!world.isClientSide) {
         Objects.requireNonNull(proj, "Attempted to run ProjectileDamageLogic with invalid projectile in world " + world);
         if (ent instanceof LivingEntity living) {
            LivingEntity target = living;
            if (ent instanceof StandEntity<?, ?> stand) {
               target = stand.getUser();
            }

            Attacks.damageLogic(world, target, attackData);
         }

         if (ent instanceof EndCrystal endCrystal) {
            endCrystal.hurt(attackData.source(), attackData.damage());
         }
      }
   }

   public static float getDamageThroughArmor(float damage, float totalArmor, float toughnessAttribute) {
      if (totalArmor > 20.0F) {
         totalArmor = 20.0F;
      }

      if (toughnessAttribute > 12.0F) {
         toughnessAttribute = 12.0F;
      }

      return CombatRules.getDamageAfterAbsorb(damage, totalArmor, toughnessAttribute);
   }

   public static boolean isBlocking(LivingEntity entity) {
      if (entity instanceof StandEntity<?, ?> stand) {
         return stand.blocking;
      } else {
         StandEntity<?, ?> stand = getStand(entity);
         return stand != null && stand.blocking;
      }
   }

   public static void stopTick(Entity entity) {
      if (entity instanceof LivingEntity livingEntity) {
         livingEntity.yBodyRotO = livingEntity.yBodyRot;
         livingEntity.yHeadRotO = livingEntity.yHeadRot;
         livingEntity.oAttackAnim = livingEntity.attackAnim;
      }

      entity.xo = entity.getX();
      entity.yo = entity.getY();
      entity.zo = entity.getZ();
      entity.xOld = entity.getX();
      entity.yOld = entity.getY();
      entity.zOld = entity.getZ();
      entity.xRotO = entity.getXRot();
      entity.yRotO = entity.getYRot();
      entity.walkDistO = entity.walkDist;
   }

   public static Vec3 deltaPos(@NonNull Entity ent) {
      if (ent == null) {
         throw new NullPointerException("ent is marked non-null but is null");
      } else {
         return new Vec3(ent.getX() - ent.xo, ent.getY() - ent.yo, ent.getZ() - ent.zo);
      }
   }

   public static List<BlockInfo> collectBlockInfo(Level world, BlockPos origin, int radius) {
      List<BlockInfo> infoList = new ArrayList<>();
      boolean[][] array = new boolean[radius * 2 + 1][radius * 2 + 1];
      int originX = origin.getX();
      int originY = origin.getY();
      int originZ = origin.getZ();

      for (int y = originY + radius; y >= originY - radius; y--) {
         for (int x = originX - radius; x <= originX + radius; x++) {
            for (int z = originZ - radius; z <= originZ + radius; z++) {
               double distance = Math.sqrt(Math.pow((double)(x - originX), 2.0) + Math.pow((double)(y - originY), 2.0) + Math.pow((double)(z - originZ), 2.0));
               if (distance <= (double)radius) {
                  double skipProbability = distance / (double)radius;
                  if (world.getRandom().nextDouble() > skipProbability / 2.0) {
                     BlockPos pos = new BlockPos(x, y, z);
                     BlockState state = world.getBlockState(pos);
                     int x0 = x - originX + radius;
                     int z0 = z - originZ + radius;
                     if (state.isFaceSturdy(world, pos, Direction.UP, SupportType.RIGID) && !array[x0][z0]) {
                        array[x0][z0] = true;
                        BlockInfo info = new BlockInfo(state, pos);
                        infoList.add(info);
                     }
                  }
               }
            }
         }
      }

      return infoList;
   }

   public static void explode(Level world, double x, double y, double z, float power, JExplosionModifier modifier) {
      explode(world, null, x, y, z, power, modifier);
   }

   public static void explode(Level world, @Nullable Entity entity, double x, double y, double z, float power, JExplosionModifier modifier) {
      if (modifier == null) {
         world.explode(entity, x, y, z, power, ExplosionInteraction.MOB);
      } else {
         boolean fire = modifier.getCreateFire() != null && modifier.getCreateFire();
         Explosion explosion = new Explosion(world, entity, x, y, z, power, fire, modifier.getBlockInteraction());
         ((IJExplosion)explosion).jcraft$setModifier(modifier);
         explosion.explode();
         explosion.finalizeExplosion(true);
         if (!world.isClientSide) {
            for (ServerPlayer player : around((ServerLevel)world, new Vec3(x, y, z), 64.0)) {
               JExplosionPacket.send(player, x, y, z, power, explosion, modifier);
            }
         }
      }
   }

   public static <T> Function<T, IntObjectPair<T>> enumerate() {
      AtomicInteger index = new AtomicInteger();
      return t -> IntObjectPair.of(index.getAndIncrement(), t);
   }

   public static JSplatterManager getSplatterManager(Level world) {
      return ((IJSplatterManagerHolder)world).jcraft$getSplatterManager();
   }

   @Nullable
   public static StandEntity<?, ?> getStand(LivingEntity entity) {
      return entity == null ? null : (entity instanceof StandEntity<?, ?> stand ? stand : JComponentPlatformUtils.getStandComponent(entity).getStand());
   }

   public static boolean isAffectedByTimeStop(Entity entity) {
      Optional<CommonTimeStopComponent> data = JComponentPlatformUtils.getTimeStopData(entity);
      return data.isEmpty() ? false : data.get().getTicks() > 0;
   }

   public static boolean canDamage(DamageSource damageSource, Entity ent) {
      return ent != null && ent.isAlive() && ent.isAttackable() && !ent.isInvulnerableTo(damageSource) && (!(ent instanceof ArmorStand armorStand) || !armorStand.isMarker());
   }

   public static void cancelMoves(LivingEntity livingEntity) {
      if (livingEntity instanceof Player player) {
         JSpec<?, ?> spec = getSpec(player);
         if (spec != null) {
            spec.cancelMove();
         }
      }

      StandEntity<?, ?> stand = getStand(livingEntity);
      if (stand != null) {
         stand.cancelMove();
      }
   }

   public static Vec2 rotationVectorToPolar(Vec3 rotationVector) {
      double x = rotationVector.x;
      double y = rotationVector.y;
      double z = rotationVector.z;
      double yaw = Math.atan2(x, z) * 57.29577951308232;
      double pitch = Math.atan2(rotationVector.horizontalDistance(), -y) * 57.29577951308232;
      return new Vec2(90.0F - (float)pitch, (float)(-yaw));
   }

   public static Mob mobCloneOf(Mob original) {
      EntityType<?> entityType = original.getType();
      Mob newMob = (Mob)entityType.create(original.level());
      if (newMob == null) {
         JCraft.LOGGER.error("Failed to create clone mob of type " + entityType + " in world " + original.level());
         return null;
      } else {
         newMob.setBaby(original.isBaby());
         if (original.hasCustomName()) {
            newMob.setCustomName(original.getCustomName());
            newMob.setCustomNameVisible(original.isCustomNameVisible());
         }

         newMob.tickCount = original.tickCount;
         newMob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
         newMob.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
         newMob.setDropChance(EquipmentSlot.HEAD, 0.0F);
         newMob.setDropChance(EquipmentSlot.CHEST, 0.0F);
         newMob.setDropChance(EquipmentSlot.LEGS, 0.0F);
         newMob.setDropChance(EquipmentSlot.FEET, 0.0F);
         return newMob;
      }
   }

   public static float getBloodMult(LivingEntity entity) {
      EntityType<?> type = entity.getType();
      if (type.is(JTagRegistry.BLOODLESS_ENTITIES)) {
         return 0.0F;
      } else if (type.is(EntityTypeTags.RAIDERS)) {
         return 1.5F;
      } else if (type.is(EntityTypeTags.AXOLOTL_HUNT_TARGETS)) {
         return 0.25F;
      } else if (entity instanceof Animal) {
         return 0.5F;
      } else if (uniqueBloodMults.containsKey(type)) {
         return uniqueBloodMults.get(type);
      } else {
         return !entity.isInvertedHealAndHarm() ? entity.getMaxHealth() / 20.0F : 0.0F;
      }
   }

   public static boolean canHoldMove(ServerPlayer player, MoveInputType type) {
      StandEntity<?, ?> stand = getStand(player);
      if (stand == null || !stand.allowMoveHandling()) {
         JSpec<?, ?> spec = getSpec(player);
         return spec != null && spec.canHoldMove(type) ? true : type.isHoldable();
      } else if (!stand.canHoldMove(type) && !type.isHoldable()) {
         return false;
      } else {
         if (stand.forwardInputToSpec(type)) {
            JSpec<?, ?> spec = getSpec(player);
            if (spec != null && !spec.canHoldMove(type)) {
               return false;
            }
         }

         return true;
      }
   }

   public static void shoot(@NonNull Projectile projectile, @Nullable Entity shooter, float pitch, float yaw, float roll, float speed, float divergence) {
      if (projectile == null) {
         throw new NullPointerException("projectile is marked non-null but is null");
      } else {
         float f = -Mth.sin(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F);
         float g = -Mth.sin((pitch + roll) * 0.017453292F);
         float h = Mth.cos(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F);
         projectile.shoot((double)f, (double)g, (double)h, speed, divergence);
         if (shooter != null) {
            Vec3 vec3d = shooter.getDeltaMovement();
            projectile.setDeltaMovement(projectile.getDeltaMovement().add(vec3d.x, shooter.onGround() ? 0.0 : vec3d.y, vec3d.z));
         }
      }
   }

   public static boolean playAnimIfUnoccupied(LivingEntity living, String animation) {
      JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData(living).getSpec();
      if (spec != null && spec.moveStun > 0) {
         return false;
      } else {
         playAnim(living, animation);
         return true;
      }
   }

   public static void playAnim(LivingEntity living, String animation) {
      if (living instanceof ServerPlayer player) {
         around(player.serverLevel(), player.position(), (double)PLAYER_ANIMATION_DIST).forEach(p -> PlayerAnimPacket.send(player, p, animation));
      } else if (living instanceof JSpecHolder specHolder) {
         specHolder.setAnimation(animation, 1.0F);
      }
   }

   public static Collection<ServerPlayer> around(ServerLevel world, Vec3 pos, double radius) {
      double radiusSq = radius * radius;
      return world.getPlayers(p -> p.distanceToSqr(pos) <= radiusSq);
   }

   public static Collection<ServerPlayer> all(@NonNull MinecraftServer server) {
      if (server == null) {
         throw new NullPointerException("server is marked non-null but is null");
      } else {
         return Collections.unmodifiableCollection(server.getPlayerList().getPlayers());
      }
   }

   @NonNull
   public static Collection<ServerPlayer> tracking(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (entity.level().getChunkSource() instanceof ServerChunkCache serverChunkCache) {
         ChunkMap storage = serverChunkCache.chunkMap;
         TrackedEntity tracker = (TrackedEntity)storage.entityMap.get(entity.getId());
         return tracker != null
            ? tracker.seenBy.stream().<ServerPlayer>map(ServerPlayerConnection::getPlayer).collect(Collectors.toUnmodifiableSet())
            : Collections.emptySet();
      } else {
         throw new IllegalArgumentException("Only supported on server worlds!");
      }
   }

   public static Vector2f getLookPY(Vec3 origin, Vec3 target) {
      double d = target.x - origin.x;
      double e = target.y - origin.y;
      double f = target.z - origin.z;
      double g = Math.sqrt(d * d + f * f);
      float yaw = Mth.wrapDegrees((float)(Mth.atan2(-f, -d) * 57.2957763671875) - 90.0F);
      float pitch = Mth.wrapDegrees((float)(Mth.atan2(-e, -g) * 57.2957763671875));
      return new Vector2f(pitch, yaw);
   }

   public static Vec3 getLookVector(Vec3 origin, Vec3 target) {
      Vector2f pitchYaw = getLookPY(origin, target);
      float pitch = pitchYaw.x;
      float yaw = pitchYaw.y;
      return new Vec3(
         (double)(-Mth.sin(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F)),
         (double)(-Mth.sin(pitch * 0.017453292F)),
         (double)(Mth.cos(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F))
      );
   }

   public static boolean isFerrous(@Nullable Entity entity) {
      if (entity == null) {
         return false;
      } else if (entity.getType().is(JTagRegistry.FERROUS_ENTITIES)) {
         return true;
      } else {
         if (entity instanceof ItemTossProjectile toss && toss.isFerrous()) {
            return true;
         }

         String stringName = entity.getName().toString().toLowerCase(Locale.ROOT);
         return stringName.contains("iron") || stringName.contains("ferro");
      }
   }

   public static boolean shouldRenderStandsFor(Player player) {
      if (JServerConfig.STAND_USER_SIGHT.getValue()) {
         StandType standType = JComponentPlatformUtils.getStandComponent(player).getType();
         return !StandTypeUtil.isNone(standType);
      } else {
         return true;
      }
   }

   @Nullable
   public static Entity tossItem(LivingEntity shooter, Level level, ItemStack itemStack, float velocity, float inaccurancy, boolean decrement) {
      return tossItem(shooter, level, itemStack, velocity, inaccurancy, decrement, null);
   }

   @Nullable
   public static Entity tossItem(
      LivingEntity shooter, Level level, ItemStack itemStack, float velocity, float inaccurancy, boolean decrement, @Nullable Vec3 spawnPos
   ) {
      if (!level.isClientSide() && !itemStack.isEmpty()) {
         Vec3 resolvedSpawnPos = spawnPos != null ? spawnPos : shooter.position().add(getEyePos(shooter));
         if (!(itemStack.getItem() instanceof KnifeBundleItem)) {
            Projectile spawned;
            if (itemStack.getItem() instanceof ArrowItem arrow) {
               Entity arrowOwner = getUserIfStand(shooter);
               spawned = arrow.createArrow(level, itemStack, arrowOwner instanceof LivingEntity le ? le : shooter);
            } else if (itemStack.getItem() instanceof SnowballItem) {
               Snowball snowballEntity = new Snowball(level, shooter);
               snowballEntity.setItem(itemStack);
               spawned = snowballEntity;
            } else if (itemStack.getItem() instanceof TridentItem) {
               spawned = new ThrownTrident(level, getUserIfStand(shooter), itemStack);
            } else if (itemStack.getItem() instanceof ThrowablePotionItem) {
               ThrownPotion thrownPotion = new ThrownPotion(level, shooter);
               thrownPotion.setItem(itemStack);
               spawned = thrownPotion;
            } else if (itemStack.getItem() instanceof EggItem) {
               ThrownEgg thrownEgg = new ThrownEgg(level, shooter);
               thrownEgg.setItem(itemStack);
               spawned = thrownEgg;
            } else if (itemStack.getItem() instanceof ScalpelItem) {
               spawned = new ScalpelProjectile(level, getUserIfStand(shooter));
            } else if (itemStack.getItem() instanceof KnifeItem) {
               spawned = new KnifeProjectile(level, getUserIfStand(shooter));
            } else if (itemStack.getItem() instanceof EnderpearlItem) {
               ThrownEnderpearl enderpearlProjectile = new ThrownEnderpearl(level, getUserIfStand(shooter));
               enderpearlProjectile.setItem(itemStack);
               spawned = enderpearlProjectile;
            } else if (itemStack.getItem() instanceof GasCanItem) {
               spawned = new GasCanProjectile(getUserIfStand(shooter), level);
            } else {
               spawned = new ItemTossProjectile(shooter, level, itemStack);
            }

            spawned.setPos(resolvedSpawnPos);
            spawned.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(), 0.0F, velocity, inaccurancy);
            level.addFreshEntity(spawned);
            if (decrement) {
               itemStack.shrink(1);
            }

            return spawned;
         } else {
            LivingEntity bundleOwner = getUserIfStand(shooter);

            for (int i = 0; i < 9; i++) {
               KnifeProjectile knife = new KnifeProjectile(level, bundleOwner);
               knife.setPos(
                  resolvedSpawnPos.add(level.random.triangle(0.0, 0.5), level.random.triangle(0.0, 0.5), level.random.triangle(0.0, 0.5))
               );
               knife.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(), 0.0F, velocity, 5.0F * inaccurancy);
               level.addFreshEntity(knife);
            }

            if (decrement) {
               itemStack.shrink(1);
            }

            return null;
         }
      } else {
         return null;
      }
   }

   public static void tossItem(Player player) {
      tossItem(player, player.level(), player.getItemInHand(InteractionHand.MAIN_HAND), 1.0F, 1.0F, !player.getAbilities().instabuild);
   }

   public static double nullSafeDistanceSqr(@Nullable Entity a, @Nullable Entity b) {
      return a != null && b != null ? a.distanceToSqr(b) : 1.0 / 0.0;
   }

   public static double min(double... arr) {
      double min = 1.0 / 0.0;

      for (double v : arr) {
         if (v < min) {
            min = v;
         }
      }

      return min;
   }

   @SafeVarargs
   @NonNull
   public static <T> T chooseRandom(@NonNull RandomSource rng, T... items) {
      if (rng == null) {
         throw new NullPointerException("rng is marked non-null but is null");
      } else if (items != null && items.length != 0) {
         return items[rng.nextInt(items.length)];
      } else {
         throw new IllegalArgumentException("At least one item must be provided.");
      }
   }

   @NonNull
   public static <T> T chooseRandom(@NonNull RandomSource rng, Collection<T> items) {
      if (rng == null) {
         throw new NullPointerException("rng is marked non-null but is null");
      } else if (items != null && !items.isEmpty()) {
         Iterator<T> it = items.iterator();

         for (int selection = rng.nextInt(items.size()); selection > 0; selection--) {
            it.next();
         }

         return it.next();
      } else {
         throw new IllegalArgumentException("At least one item must be provided.");
      }
   }

   public static void awardAdvancement(ServerPlayer player, ResourceLocation advancementLoc) {
      MinecraftServer server = player.getServer();
      if (server != null) {
         Advancement advancement = server.getAdvancements().getAdvancement(advancementLoc);
         if (advancement != null) {
            for (String criterion : advancement.getCriteria().keySet()) {
               player.getAdvancements().award(advancement, criterion);
            }
         }
      }
   }

   public static boolean hasAdvancement(ServerPlayer player, ResourceLocation advancementLoc) {
      MinecraftServer server = player.getServer();
      if (server == null) {
         return false;
      } else {
         Advancement advancement = server.getAdvancements().getAdvancement(advancementLoc);
         return advancement == null ? false : player.getAdvancements().getOrStartProgress(advancement).isDone();
      }
   }

   public static void maySendStandAboutInfo(ServerPlayer player) {
      if (!hasAdvancement(player, JCraft.id("obtain_stand"))) {
         player.sendSystemMessage(Component.translatable("info.jcraft.first_stand").withStyle(runStandAboutStyle));
      }
   }

   public static void maySendSpecAboutInfo(ServerPlayer player) {
      if (!hasAdvancement(player, JCraft.id("obtain_any_spec"))) {
         player.sendSystemMessage(Component.translatable("info.jcraft.first_spec").withStyle(runSpecAboutStyle));
      }
   }

   public static boolean isMortal(@Nullable ServerPlayer player) {
      return player == null ? false : !player.isSpectator() && !player.isCreative() && !player.isInvulnerable();
   }

   @NonNull
   public static Vec3 getEyePos(@NonNull LivingEntity ent) {
      if (ent == null) {
         throw new NullPointerException("ent is marked non-null but is null");
      } else {
         return RotationUtil.vecPlayerToWorld(0.0, (double)ent.getEyeHeight(), 0.0, GravityChangerAPI.getGravityDirection(ent));
      }
   }

   @NonNull
   public static Vec3 getLocalUp(@NonNull LivingEntity ent) {
      if (ent == null) {
         throw new NullPointerException("ent is marked non-null but is null");
      } else {
         return RotationUtil.vecPlayerToWorld(0.0, 1.0, 0.0, GravityChangerAPI.getGravityDirection(ent));
      }
   }

   @NonNull
   public static Vec3 getLocalDown(@NonNull LivingEntity ent) {
      if (ent == null) {
         throw new NullPointerException("ent is marked non-null but is null");
      } else {
         return RotationUtil.vecPlayerToWorld(0.0, -1.0, 0.0, GravityChangerAPI.getGravityDirection(ent));
      }
   }

   public static boolean mayAlter(@NonNull Level level, @Nullable LivingEntity user, @Nullable BlockPos pos, @Nullable Predicate<BlockState> pred) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         return mayAlter(level, user, pos, pred, true);
      }
   }

   public static boolean mayAlter(
      @NonNull Level level, @Nullable LivingEntity user, @Nullable BlockPos pos, @Nullable Predicate<BlockState> pred, boolean checkMayBuild
   ) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
         ServerPlayer player = user instanceof ServerPlayer p ? p : null;
         boolean isPlayer = player != null;
         boolean mobGriefing = level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
         boolean isSpawnProtected = serverLevel != null && player != null && pos != null && serverLevel.getServer().isUnderSpawnProtection(serverLevel, pos, player);
         boolean mayBuild = !isPlayer || pos == null || (!checkMayBuild || player.mayBuild()) && FtbChunksCompat.get().mayEdit(player, serverLevel, pos);
         boolean mayAttempt = (isPlayer || mobGriefing) && !isSpawnProtected && mayBuild;
         if (mayAttempt && pos != null && pred != null) {
            BlockState state = level.getBlockState(pos);
            return pred.test(state);
         } else {
            return mayAttempt;
         }
      }
   }

   public static boolean isHoldingSomethingThrowable(LivingEntity user) {
      if (user == null) {
         return false;
      } else {
         ItemStack mainHandStack = user.getItemInHand(InteractionHand.MAIN_HAND);
         if (!mainHandStack.isEmpty() && !mainHandStack.is(JTagRegistry.UNTHROWABLE)) {
            return true;
         } else {
            ItemStack offHandStack = user.getItemInHand(InteractionHand.OFF_HAND);
            return !offHandStack.isEmpty() && !offHandStack.is(JTagRegistry.UNTHROWABLE);
         }
      }
   }

   public static boolean inTimeErase(Entity entity) {
      if (entity instanceof LivingEntity living) {
         return getStand(living) instanceof KingCrimsonEntity kc ? kc.getTETime() > 0 : false;
      } else {
         return false;
      }
   }

   public static Class<?> resolveAttackerClass(Class<?> baseClass, Object object) {
      List<ParameterizedType> chain = new ArrayList<>();

      for (Class<?> clazz = object.getClass(); clazz != null && clazz != baseClass; clazz = clazz.getSuperclass()) {
         if (clazz.getGenericSuperclass() instanceof ParameterizedType pt) {
            chain.add(pt);
            if (pt.getRawType() == baseClass) {
               break;
            }
         }
      }

      if (chain.isEmpty()) {
         return null;
      } else {
         Map<TypeVariable<?>, Type> substitutions = new HashMap<>();
         Type attackerType = null;

         for (ParameterizedType ptx : chain) {
            Class<?> rawClass = (Class<?>)ptx.getRawType();
            TypeVariable<?>[] params = rawClass.getTypeParameters();
            Type[] args = ptx.getActualTypeArguments();
            Map<TypeVariable<?>, Type> next = new HashMap<>();

            for (int i = 0; i < params.length; i++) {
               Type arg = args[i];
               if (arg instanceof TypeVariable<?> tv) {
                  next.put(params[i], substitutions.getOrDefault(tv, tv));
               } else {
                  next.put(params[i], arg);
               }
            }

            substitutions = next;
            if (rawClass == baseClass) {
               attackerType = next.get(params[1]);
               break;
            }
         }

         return toClass(attackerType);
      }
   }

   private static Class<?> toClass(@Nullable Type type) {
      if (type instanceof Class) {
         return (Class<?>)type;
      } else if (type instanceof ParameterizedType pt) {
         return toClass(pt.getRawType());
      } else if (type instanceof TypeVariable<?> tv) {
         Type[] bounds = tv.getBounds();
         return bounds.length > 0 ? toClass(bounds[0]) : null;
      } else {
         return null;
      }
   }
}
