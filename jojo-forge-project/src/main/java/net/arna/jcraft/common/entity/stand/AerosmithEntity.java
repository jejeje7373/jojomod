package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonMiscComponent;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.attack.conditions.RemoteCondition;
import net.arna.jcraft.common.attack.moves.aerosmith.AerosmithAttackOrderMove;
import net.arna.jcraft.common.attack.moves.aerosmith.AerosmithChargeAttack;
import net.arna.jcraft.common.attack.moves.aerosmith.BombDropAttack;
import net.arna.jcraft.common.attack.moves.aerosmith.BombThrowAttack;
import net.arna.jcraft.common.attack.moves.aerosmith.BreathXrayMove;
import net.arna.jcraft.common.attack.moves.aerosmith.BulletHeatManager;
import net.arna.jcraft.common.attack.moves.aerosmith.FlybyMove;
import net.arna.jcraft.common.attack.moves.aerosmith.ItemDropAttack;
import net.arna.jcraft.common.attack.moves.aerosmith.MuzzleHitscanAttack;
import net.arna.jcraft.common.attack.moves.aerosmith.PatrolMove;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.entity.CarbonDioxideRadarEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class AerosmithEntity extends StandEntity<AerosmithEntity, AerosmithEntity.State> {
   public static final MoveSet<AerosmithEntity, AerosmithEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.AEROSMITH, AerosmithEntity::registerDefaultMoves, AerosmithEntity.class, AerosmithEntity.State.class
   );
   public static final EntityDataAccessor<Float> OVERHEAT = SynchedEntityData.defineId(AerosmithEntity.class, EntityDataSerializers.FLOAT);
   public static final float OVERHEAT_MAX = 15.0F;
   public static final int OVERHEAT_LOSS_COOLDOWN_MAX = 20;
   public static final double SLOW_CRUISE_SPEED = 0.075;
   public static final double CRUISE_SPEED = 0.15;
   public static final double MAX_SPEED = 0.22;
   public static final float DEFAULT_PATROL_RADIUS = 48.0F;
   public static final int FORCED_RETURN_ULT_COOLDOWN = 600;
   private static final float STUN_TURN_RATE_MULTIPLIER = 0.7F;
   private static final float STUN_SPEED_MULTIPLIER = 0.9F;
   private float patrolRadius = 48.0F;
   @NonNull
   private Vec3 flyTarget = Vec3.ZERO;
   private AerosmithEntity.FlyState flyState = AerosmithEntity.FlyState.NONE;
   private boolean forcedReturn = false;
   private boolean inLineOfSight = false;
   private int overheatLossCooldown = 0;
   public float oldPitch = 0.0F;
   public float oldYaw = 0.0F;
   public float oldRoll = 0.0F;
   public float pitch = 0.0F;
   public float yaw = 0.0F;
   public float roll = 0.0F;
   public static final MuzzleHitscanAttack BULLET = new MuzzleHitscanAttack(1, 1, 2, 1.5F, 2.0F, 0, 0.12F, 30.0F, 0.01F)
      .withBlockStun(0)
      .withSound(JSoundRegistry.AS_SHOOT)
      .withHitSpark(JParticleType.HIT_SPARK_1)
      .withShootSpark(JParticleType.LEMON)
      .withStunType(StunType.WINDED)
      .withInfo(
         Component.literal("Fire Gunpods"),
         Component.literal("Shoots supersonic bullets in front of Aerosmith. Prolonged use overheats the guns, making them far less accurate.")
      );
   public static final ItemDropAttack ITEM_DROP = new ItemDropAttack(200, 67.0F)
      .withInfo(Component.literal("Item Drop"), Component.literal("Orders Aerosmith to drop an item above a given location."));
   public static final BombDropAttack BOMB_DROP = new BombDropAttack(200, 67.0F)
      .withCrouchingVariant(ITEM_DROP)
      .withInfo(Component.literal("Bomb Drop"), Component.literal("Orders Aerosmith to drop a bomb above a given location."));
   public static final AerosmithChargeAttack CHARGE = new AerosmithChargeAttack(
         100, 50, 1.0F, 15, 1.66F, 0.1F, 0.0F, IntSet.of(new int[]{10, 15, 20, 25, 30, 35, 40, 45, 50})
      )
      .withStaticY()
      .withStunType(StunType.LAUNCH)
      .withSound(JSoundRegistry.AS_MANEUVER)
      .withImpactSound(JSoundRegistry.AS_BARRAGE_HIT)
      .withInfo(Component.literal("Dive Charge"), Component.literal("Non-remote: a straight charge, rising at the end. Carries enemies with Aerosmith."));
   public static final MainBarrageAttack<AerosmithEntity> SAWBLADE = ((MainBarrageAttack<AerosmithEntity>)((MainBarrageAttack<AerosmithEntity>)new MainBarrageAttack<>(
               280, 0, 24, 0.9F, 1.0F, 13, 1.5F, 0.1F, 0.0F, 3, Blocks.OAK_LEAVES.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.AS_NAME))
         .withImpactSound(JSoundRegistry.AS_BARRAGE_HIT))
      .withCrouchingVariant(CHARGE)
      .withInfo(Component.literal("Propeller Strike"), Component.literal("A makeshift barrage wielding Aerosmith as a saw-blade."));
   public static final AerosmithAttackOrderMove ATTACK_ORDER_MOVE = new AerosmithAttackOrderMove(0, 0.0F)
      .withInfo(Component.literal("Attack Order"), Component.literal("Orders Aerosmith to attack the entity at a detected location."));
   public static final FlybyMove FLYBY = new FlybyMove(0, 67.0F)
      .withInfo(Component.literal("Fly by Location"), Component.literal("Orders Aerosmith to fly to a given location, returning after arriving."));
   public static final BombThrowAttack<AerosmithEntity> BOMB_THROW = ((BombThrowAttack<AerosmithEntity>)((BombThrowAttack<AerosmithEntity>)new BombThrowAttack<>(200, 9, 42, 1.2F)
            .withSound(JSoundRegistry.AS_BARRAGE))
         .withInfo(Component.literal("Loft Bombing"), Component.literal("Orders Aerosmith to throw a bomb in front of the user using its inertia.")))
      .withCondition(new RemoteCondition(false));
   public static final BreathXrayMove<AerosmithEntity> XRAY = (BreathXrayMove<AerosmithEntity>)new BreathXrayMove<>(0, 0.0F, 128.0F, true)
      .withInfo(Component.literal("Breath Detection"), Component.literal("Aerosmith scans the surroundings for the breath of living things."));
   public static final PatrolMove PATROL = new PatrolMove(0, 67.0F, 48.0F)
      .withInfo(
         Component.literal("Patrol Location"),
         Component.literal("Orders Aerosmith to fly around a given location. Use while crouching to invert the patrol direction.")
      );
   public static final StandData DATA = StandData.builder()
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.aerosmith"))
            .skinName(Component.literal("Manga"))
            .skinName(Component.literal("Vento Aureo"))
            .skinName(Component.literal("Interceptor"))
            .freeSpace(
               Component.literal(
                  "Remote-oriented stand with individually powerful moves that are weak up-close. While remote, Aerosmith's moves cannot be cancelled by the user being hit."
               )
            )
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.AS_SUMMON).withAnimDuration(48))
      .build();
   private CommonMiscComponent miscComponent;
   private int overheatTick;
   private final MuzzleHitscanAttack shootAttack;
   private final BombDropAttack bombDropAttack;
   private final ItemDropAttack itemDropAttack;
   private final AerosmithChargeAttack chargeAttack;
   private final BreathXrayMove<AerosmithEntity> breathXrayMove;
   private final AerosmithAttackOrderMove attackOrderMove;
   @Nullable
   private AbstractMove<?, ? super AerosmithEntity> preCancelMove = null;
   private BoundSoundPlayer.SoundHandle volaHandle;
   private static final EntityDataAccessor<Boolean> ALLOW_MOVE_HANDLING = SynchedEntityData.defineId(AerosmithEntity.class, EntityDataSerializers.BOOLEAN);
   private AerosmithEntity.PatrolDirection patrolDirection = AerosmithEntity.PatrolDirection.CLOCKWISE;
   private boolean xRotChangeAllowed = false;

   public boolean isAllowingMoveHandling() {
      return (Boolean)this.entityData.get(ALLOW_MOVE_HANDLING);
   }

   public AerosmithEntity(Level world) {
      super((StandType)JStandTypeRegistry.AEROSMITH.get(), world);
      this.setYDistanceOffset(1.2F);
      this.setNoGravity(true);
      this.shootAttack = this.getMove(MuzzleHitscanAttack.class);
      this.bombDropAttack = this.getMove(BombDropAttack.class);
      this.itemDropAttack = this.getMove(ItemDropAttack.class);
      this.chargeAttack = this.getMove(AerosmithChargeAttack.class);
      this.breathXrayMove = this.getMove(BreathXrayMove.class);
      this.attackOrderMove = this.getMove(AerosmithAttackOrderMove.class);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.3F, 0.2F), new Vector3f(0.2F, 0.4F, 0.7F), new Vector3f(0.8F, 0.2F, 0.5F), new Vector3f(0.0F, 0.1F, 1.0F)
      };
   }

   @NonNull
   public ItemStack getHeldItem() {
      return this.getItemBySlot(EquipmentSlot.FEET);
   }

   public void setHeldItem(@NonNull ItemStack stack) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         this.setItemSlot(EquipmentSlot.FEET, stack);
      }
   }

   @Override
   public boolean remoteControllable() {
      return false;
   }

   @Override
   public boolean shouldOffsetHeight() {
      return this.getState() == AerosmithEntity.State.IDLE || this.getState() == AerosmithEntity.State.BLOCK;
   }

   @Override
   public boolean allowMoveHandling() {
      return this.forcedReturn
         ? false
         : this.getCurrentMove() == this.shootAttack
            || this.getCurrentMove() == null
               && this.getMoveStun() < 7
               && this.bombDropAttack.getDropLocation() == null
               && this.itemDropAttack.getDropLocation() == null
               && this.attackOrderMove.getCurrentTarget() == null;
   }

   public void triggerForcedReturn() {
      this.forcedReturn = true;
      this.bombDropAttack.clearDropLocation();
      this.itemDropAttack.clearDropLocation();
      this.cancelMove(false);
      this.setFlyState(AerosmithEntity.FlyState.RETURN);
      if (this.hasUser()) {
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(this.getUserOrThrow());
         cooldowns.setCooldown(CooldownType.ULTIMATE, 600);
      }
   }

   @NonNull
   public AerosmithEntity getThis() {
      return this;
   }

   private static void registerDefaultMoves(@NonNull MoveMap<AerosmithEntity, AerosmithEntity.State> moves) {
      if (moves == null) {
         throw new NullPointerException("moves is marked non-null but is null");
      } else {
         moves.register(MoveClass.LIGHT, BULLET, AerosmithEntity.State.LIGHT);
         moves.register(MoveClass.HEAVY, BOMB_DROP, AerosmithEntity.State.ACTIVE);
         moves.register(MoveClass.BARRAGE, SAWBLADE, AerosmithEntity.State.SAWBLADE).withCrouchingVariant(AerosmithEntity.State.CHARGE);
         moves.register(MoveClass.SPECIAL1, FLYBY);
         moves.register(MoveClass.SPECIAL2, BOMB_THROW, AerosmithEntity.State.BOMB);
         moves.register(MoveClass.SPECIAL3, XRAY);
         moves.register(MoveClass.ULTIMATE, ATTACK_ORDER_MOVE);
         moves.register(MoveClass.UTILITY, PATROL, AerosmithEntity.State.ACTIVE);
      }
   }

   public void allowXRotChange() {
      this.xRotChangeAllowed = true;
   }

   public void disallowXRotChange() {
      this.xRotChangeAllowed = false;
   }

   public void setXRot(float xRot) {
      if (this.xRotChangeAllowed) {
         super.setXRot(xRot);
      }
   }

   public void lookAt(@NonNull Anchor anchor, @NonNull Vec3 target) {
      if (anchor == null) {
         throw new NullPointerException("anchor is marked non-null but is null");
      } else if (target == null) {
         throw new NullPointerException("target is marked non-null but is null");
      } else {
         boolean store = this.xRotChangeAllowed;
         this.xRotChangeAllowed = true;
         super.lookAt(anchor, target);
         this.xRotChangeAllowed = store;
      }
   }

   @Override
   public boolean canBlock() {
      return this.isRemote() ? false : super.canBlock();
   }

   @Override
   public void cancelMove(boolean offensiveCancel) {
      if (!offensiveCancel || !this.isRemote()) {
         this.preCancelMove = this.getCurrentMove();
         super.cancelMove(offensiveCancel);
      }
   }

   @Override
   public boolean hurt(@NotNull DamageSource source, float amount) {
      if (!this.level().isClientSide()) {
         this.attackOrderMove.onHitTarget(this, this.attackOrderMove.getCurrentTarget());
      }

      return super.hurt(source, amount);
   }

   @Override
   protected void onJCraftDamageReceived(AttackData attackData) {
      this.attackOrderMove.onHitTarget(this, this.attackOrderMove.getCurrentTarget());
   }

   @Override
   public boolean hasAlphaOverride() {
      return super.hasAlphaOverride() || !this.isRemote();
   }

   @Override
   public float getAlphaOverride() {
      return !this.isRemote() ? 0.15F : super.getAlphaOverride();
   }

   @Override
   public void tick() {
      this.xRotChangeAllowed = false;
      this.noPhysics = true;
      if (this.isRemote()) {
         this.wantToBlock = false;
      }

      super.tick();
      if (this.flyState == AerosmithEntity.FlyState.RETURN && this.getState() != AerosmithEntity.State.RECALL) {
         this.setState(AerosmithEntity.State.RECALL);
      }

      this.noPhysics = false;
      this.xRotChangeAllowed = true;
      this.resetFallDistance();
      LivingEntity user = this.getUser();
      if (this.isAlive() && user != null) {
         if (!this.level().isClientSide()) {
            this.entityData.set(ALLOW_MOVE_HANDLING, this.allowMoveHandling());
            if (this.forcedReturn) {
               ServerLevel serverLevel = (ServerLevel)this.level();
               Vec3 behind = this.position().subtract(this.getLookAngle().scale(0.4));
               serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, behind.x, behind.y, behind.z, 2, 0.15, 0.15, 0.15, 0.02);
            }

            BulletHeatManager.tick((ServerLevel)this.level());
            if (this.tickCount == 1) {
               CarbonDioxideRadarEntity radar = new CarbonDioxideRadarEntity(this.level());
               radar.setUser(user);
               radar.setPos(user.getX(), user.getY(), user.getZ());
               this.level().addFreshEntity(radar);
            }

            AbstractMove<?, ? super AerosmithEntity> currentMove = this.getCurrentMove();
            boolean isShooting = currentMove instanceof MuzzleHitscanAttack;
            if (isShooting) {
               this.overheatLossCooldown = 20;
            } else if (this.overheatLossCooldown-- <= 0 && ++this.overheatTick % 5 == 0) {
               this.addOverheat(-0.4F);
            }

            if (this.isInWall() && this.patrolRadius > this.patrolRadius / 2.0F) {
               this.patrolRadius -= 0.2F;
            }

            if (currentMove != this.chargeAttack) {
               boolean isStunned = user.hasEffect((MobEffect)JStatusRegistry.DAZED.get());
               float turnMult = isStunned ? 0.7F : 1.0F;
               float speedMult = isStunned ? 0.9F : 1.0F;
               switch (this.flyState) {
                  case FLYBY:
                     this.lookAt(this.flyTarget, 6.0F * turnMult, 6.0F * turnMult);
                     double distanceSqrx = this.distanceToSqr(this.flyTarget);
                     double cruiseSpeedx = distanceSqrx <= 49.0 ? 0.075 : 0.15;
                     LivingEntity attackTarget = this.attackOrderMove.getCurrentTarget();
                     boolean hasAttackTarget = attackTarget != null;
                     if (hasAttackTarget && this.distanceToSqr(attackTarget) > attackTarget.distanceToSqr(this.xOld, this.yOld, this.zOld)) {
                        cruiseSpeedx = 0.22;
                     }

                     this.setDeltaMovement(this.getDeltaMovement().scale(0.9).add(this.getLookAngle().scale(cruiseSpeedx * (double)speedMult)));
                     if (this.distanceToSqr(this.flyTarget) <= 4.0 && this.bombDropAttack.getDropLocation() == null && this.itemDropAttack.getDropLocation() == null
                        )
                      {
                        this.setFlyState(hasAttackTarget ? AerosmithEntity.FlyState.PATROL : AerosmithEntity.FlyState.RETURN);
                     }
                     break;
                  case PATROL:
                     float theta = (float)this.tickCount / this.patrolRadius / 2.0F * this.patrolDirection.getValue();
                     Vec3 offset = RotationUtil.vecPlayerToWorld(
                        (double)(Mth.sin(theta) * this.patrolRadius),
                        1.0,
                        (double)(Mth.cos(theta) * this.patrolRadius),
                        GravityChangerAPI.getGravityDirection(this)
                     );
                     this.lookAt(this.flyTarget.add(offset), 6.0F * turnMult, 6.0F * turnMult);
                     this.setDeltaMovement(this.getDeltaMovement().scale(0.9).add(this.getLookAngle().scale(0.075 * (double)speedMult)));
                     break;
                  case RETURN:
                     Vec3 targetPos = user.position();
                     this.lookAt(targetPos, 6.0F * turnMult, 12.0F * turnMult);
                     double distanceSqr = this.distanceToSqr(targetPos);
                     double cruiseSpeed = distanceSqr <= 49.0 ? 0.075 : 0.15;
                     this.setDeltaMovement(this.getDeltaMovement().scale(0.9).add(this.getLookAngle().scale(cruiseSpeed * (double)speedMult)));
                     if (distanceSqr <= 6.25) {
                        this.setRemote(false);
                        this.setFlyState(AerosmithEntity.FlyState.NONE);
                        this.cancelMove();
                        this.playSound((SoundEvent)JSoundRegistry.AS_LANDING.get());
                     }
               }
            }

            this.xRotChangeAllowed = false;
         } else {
            this.inLineOfSight = this.isRemote() && this.hasUser() && user.hasLineOfSight(this);
         }
      }
   }

   public void setFlyState(AerosmithEntity.FlyState flyState) {
      AerosmithEntity.FlyState prev = this.flyState;
      this.flyState = flyState;
      if (flyState == AerosmithEntity.FlyState.NONE && prev == AerosmithEntity.FlyState.RETURN) {
         this.setState(AerosmithEntity.State.RECALL_TOUCHDOWN);
         this.forcedReturn = false;
      }
   }

   @Override
   public void executePlan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      LivingEntity user = this.getUser();
      if (user != null) {
         if (user instanceof Mob mob) {
            LivingEntity target = mob.getTarget();
            if (target != null && !this.forcedReturn) {
               this.attackOrderMove.setCurrentTarget(target);
            }
         }

         if (user.distanceToSqr(this) > 4096.0) {
            info.setDesiredStandOffTime(this.random.nextInt(40));
         } else {
            info.setDesiredStandOffTime(0);
         }
      }
   }

   public void setMove(AbstractMove<?, ? super AerosmithEntity> move, @Nullable AerosmithEntity.State animState) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at java.base/java.lang.ThreadLocal.get(ThreadLocal.java:171)
      //   at org.jetbrains.java.decompiler.main.DecompilerContext.getCurrentContext(DecompilerContext.java:67)
      //   at org.jetbrains.java.decompiler.main.DecompilerContext.getStructContext(DecompilerContext.java:137)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$18(InvocationExprent.java:1598)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: aload 2
      // 03: invokespecial net/arna/jcraft/api/stand/StandEntity.setMove (Lnet/arna/jcraft/api/attack/moves/AbstractMove;Ljava/lang/Enum;)V
      // 06: aload 1
      // 07: aload 0
      // 08: getfield net/arna/jcraft/common/entity/stand/AerosmithEntity.preCancelMove Lnet/arna/jcraft/api/attack/moves/AbstractMove;
      // 0b: if_acmpne 12
      // 0e: bipush 1
      // 0f: goto 13
      // 12: bipush 0
      // 13: istore 3
      // 14: aload 0
      // 15: aconst_null
      // 16: putfield net/arna/jcraft/common/entity/stand/AerosmithEntity.preCancelMove Lnet/arna/jcraft/api/attack/moves/AbstractMove;
      // 19: iload 3
      // 1a: ifne 90
      // 1d: aload 1
      // 1e: instanceof net/arna/jcraft/common/attack/moves/aerosmith/BreathXrayMove
      // 21: ifne 90
      // 24: aload 0
      // 25: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.isRemote ()Z
      // 28: ifeq 3d
      // 2b: aload 0
      // 2c: getstatic net/arna/jcraft/api/registry/JSoundRegistry.AS_MANEUVER Ldev/architectury/registry/registries/RegistrySupplier;
      // 2f: invokeinterface dev/architectury/registry/registries/RegistrySupplier.get ()Ljava/lang/Object; 1
      // 34: checkcast net/minecraft/sounds/SoundEvent
      // 37: fconst_1
      // 38: fconst_1
      // 39: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.playBoundSound (Lnet/minecraft/sounds/SoundEvent;FF)Lnet/arna/jcraft/api/misc/BoundSoundPlayer$EntitySoundHandle;
      // 3c: pop
      // 3d: aload 0
      // 3e: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 41: ifnull 90
      // 44: aload 1
      // 45: instanceof net/arna/jcraft/common/attack/moves/aerosmith/MuzzleHitscanAttack
      // 48: ifeq 6d
      // 4b: aload 0
      // 4c: aload 0
      // 4d: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 50: getstatic net/arna/jcraft/api/registry/JSoundRegistry.AS_VOLA Ldev/architectury/registry/registries/RegistrySupplier;
      // 53: invokeinterface dev/architectury/registry/registries/RegistrySupplier.get ()Ljava/lang/Object; 1
      // 58: checkcast net/minecraft/sounds/SoundEvent
      // 5b: aload 0
      // 5c: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 5f: invokevirtual net/minecraft/world/entity/LivingEntity.getSoundSource ()Lnet/minecraft/sounds/SoundSource;
      // 62: fconst_1
      // 63: fconst_1
      // 64: invokestatic net/arna/jcraft/api/misc/BoundSoundPlayer.playSoundFrom (Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)Lnet/arna/jcraft/api/misc/BoundSoundPlayer$EntitySoundHandle;
      // 67: putfield net/arna/jcraft/common/entity/stand/AerosmithEntity.volaHandle Lnet/arna/jcraft/api/misc/BoundSoundPlayer$SoundHandle;
      // 6a: goto 90
      // 6d: aload 0
      // 6e: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.isRemote ()Z
      // 71: ifeq 90
      // 74: aload 0
      // 75: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 78: getstatic net/arna/jcraft/api/registry/JSoundRegistry.AS_SHOUT Ldev/architectury/registry/registries/RegistrySupplier;
      // 7b: invokeinterface dev/architectury/registry/registries/RegistrySupplier.get ()Ljava/lang/Object; 1
      // 80: checkcast net/minecraft/sounds/SoundEvent
      // 83: aload 0
      // 84: invokevirtual net/arna/jcraft/common/entity/stand/AerosmithEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 87: invokevirtual net/minecraft/world/entity/LivingEntity.getSoundSource ()Lnet/minecraft/sounds/SoundSource;
      // 8a: fconst_1
      // 8b: fconst_1
      // 8c: invokestatic net/arna/jcraft/api/misc/BoundSoundPlayer.playSoundFrom (Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)Lnet/arna/jcraft/api/misc/BoundSoundPlayer$EntitySoundHandle;
      // 8f: pop
      // 90: return
   }

   @Override
   public void queueMove(@Nullable MoveInputType type) {
      if (type != MoveInputType.LIGHT) {
         super.queueMove(type);
      }
   }

   public void patrol(@NonNull Vec3 targetPos, float radius) {
      if (targetPos == null) {
         throw new NullPointerException("targetPos is marked non-null but is null");
      } else {
         this.setFlyState(AerosmithEntity.FlyState.PATROL);
         this.flyTarget = targetPos;
         this.patrolRadius = radius;
      }
   }

   @Override
   public void desummon(boolean playSound) {
      LivingEntity user = this.getUser();
      if (user != null) {
         this.forcedReturn = false;
         this.bombDropAttack.clearDropLocation();
         this.itemDropAttack.clearDropLocation();
         this.attackOrderMove.clearCurrentTarget();
         if (this.isRemote()) {
            if (this.flyState != AerosmithEntity.FlyState.RETURN) {
               this.setFlyState(AerosmithEntity.FlyState.RETURN);
               this.playBoundSound((SoundEvent)JSoundRegistry.AS_MANEUVER.get(), 1.0F, 1.0F);
               if (this.hasUser()) {
                  BoundSoundPlayer.playSoundFrom(this.getUser(), (SoundEvent)JSoundRegistry.AS_SHOUT.get(), this.getUser().getSoundSource(), 1.0F, 1.0F);
               }
            }

            if (this.distanceToSqr(user) >= 4.0) {
               return;
            }
         }
      }

      super.desummon(playSound);
   }

   public void stopVolaSound() {
      if (this.volaHandle != null) {
         this.volaHandle.stop();
      }
   }

   public void lookAt(Vec3 target, float maxYRotIncrease, float maxXRotIncrease) {
      double d = target.x - this.getX();
      double e = target.z - this.getZ();
      double f = target.y - this.getY();
      double g = Math.sqrt(d * d + e * e);
      float h = (float)(Mth.atan2(e, d) * 180.0 / 3.1415927410125732) - 90.0F;
      float i = (float)(-(Mth.atan2(f, g) * 180.0 / 3.1415927410125732));
      this.setXRot(this.rotlerp(this.getXRot(), i, maxXRotIncrease));
      this.setYRot(this.rotlerp(this.getYRot(), h, maxYRotIncrease));
   }

   private float rotlerp(float angle, float targetAngle, float maxIncrease) {
      float f = Mth.wrapDegrees(targetAngle - angle);
      if (f > maxIncrease) {
         f = maxIncrease;
      }

      if (f < -maxIncrease) {
         f = -maxIncrease;
      }

      return angle + f;
   }

   protected void pushEntities() {
      if (this.getState() != AerosmithEntity.State.CHARGE) {
         super.pushEntities();
      }
   }

   @Override
   public void setUser(@Nullable LivingEntity user) {
      super.setUser(user);
      if (user != null) {
         this.miscComponent = JComponentPlatformUtils.getMiscData(this.getUser());
         if (this.miscComponent != null) {
            this.setOverheat(this.miscComponent.getAerosmithOverheat());
         }
      }
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      float startValue = this.miscComponent == null ? 0.0F : this.miscComponent.getAerosmithOverheat();
      this.entityData.define(OVERHEAT, startValue);
      this.entityData.define(ALLOW_MOVE_HANDLING, false);
   }

   public float getOverheat() {
      return (Float)this.entityData.get(OVERHEAT);
   }

   public void setOverheat(float overheat) {
      this.entityData.set(OVERHEAT, overheat);
      if (this.miscComponent != null) {
         this.miscComponent.setAerosmithOverheat(overheat);
      }
   }

   public void addOverheat(float amount) {
      this.setOverheat(Mth.clamp((Float)this.entityData.get(OVERHEAT) + amount, 0.0F, 15.0F));
   }

   @Override
   public void setRemote(boolean r) {
      super.setRemote(r);
      this.setAlphaOverride(r ? 1.0F : -1.0F);
   }

   @Override
   public void desummon() {
      if (!this.level().isClientSide() && !this.getHeldItem().isEmpty()) {
         Containers.dropItemStack(this.level(), this.getX(), this.getY(), this.getZ(), this.getHeldItem());
      }

      super.desummon();
   }

   @NotNull
   @Override
   public Vec3 getLookAngle() {
      return this.calculateViewVector(this.getXRot(), this.getYRot());
   }

   protected AerosmithEntity.State[] getStateValues() {
      return AerosmithEntity.State.values();
   }

   public AerosmithEntity.State getBlockState() {
      return AerosmithEntity.State.BLOCK;
   }

   public float getPatrolRadius() {
      return this.patrolRadius;
   }

   public void setPatrolRadius(float patrolRadius) {
      this.patrolRadius = patrolRadius;
   }

   @NonNull
   public Vec3 getFlyTarget() {
      return this.flyTarget;
   }

   public void setFlyTarget(@NonNull Vec3 flyTarget) {
      if (flyTarget == null) {
         throw new NullPointerException("flyTarget is marked non-null but is null");
      } else {
         this.flyTarget = flyTarget;
      }
   }

   public AerosmithEntity.FlyState getFlyState() {
      return this.flyState;
   }

   public boolean isInLineOfSight() {
      return this.inLineOfSight;
   }

   public MuzzleHitscanAttack getShootAttack() {
      return this.shootAttack;
   }

   public BombDropAttack getBombDropAttack() {
      return this.bombDropAttack;
   }

   public ItemDropAttack getItemDropAttack() {
      return this.itemDropAttack;
   }

   public AerosmithChargeAttack getChargeAttack() {
      return this.chargeAttack;
   }

   public BreathXrayMove<AerosmithEntity> getBreathXrayMove() {
      return this.breathXrayMove;
   }

   public AerosmithAttackOrderMove getAttackOrderMove() {
      return this.attackOrderMove;
   }

   public AerosmithEntity.PatrolDirection getPatrolDirection() {
      return this.patrolDirection;
   }

   public void setPatrolDirection(AerosmithEntity.PatrolDirection patrolDirection) {
      this.patrolDirection = patrolDirection;
   }

   public static enum FlyState {
      NONE,
      FLYBY,
      PATROL,
      RETURN;
   }

   public static enum PatrolDirection {
      CLOCKWISE(1.0F),
      COUNTER_CLOCKWISE(-1.0F);

      private final float value;

      private PatrolDirection(float value) {
         this.value = value;
      }

      public AerosmithEntity.PatrolDirection invert() {
         return this.value == 1.0F ? COUNTER_CLOCKWISE : CLOCKWISE;
      }

      public float getValue() {
         return this.value;
      }
   }

   public static enum State implements StandAnimationState<AerosmithEntity> {
      IDLE(AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP)),
      ACTIVE(AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP)),
      CHARGE(AzCommand.create("base_controller", "charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT(AzCommand.create("base_controller", "burst", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "block", AzPlayBehaviors.LOOP)),
      SAWBLADE(AzCommand.create("base_controller", "sawblade", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BOMB(AzCommand.create("base_controller", "bomb", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      RECALL(
         AzCommand.controllerBuilder()
            .playSequence(
               "base_controller",
               sb -> sb.queue("recall landing pattern", p -> p.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
                     .queue("recall aproach idle", p -> p.withPlayBehavior(AzPlayBehaviors.LOOP))
            )
            .build()
      ),
      RECALL_TOUCHDOWN(
         AzCommand.controllerBuilder()
            .playSequence(
               "base_controller",
               sb -> sb.queue("recall touchdown", p -> p.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
                     .queue("idle", p -> p.withPlayBehavior(AzPlayBehaviors.LOOP))
            )
            .build()
      );

      private final AzCommand animator;

      private State(@NonNull final AzCommand animator) {
         if (animator == null) {
            throw new NullPointerException("animator is marked non-null but is null");
         } else {
            this.animator = animator;
         }
      }

      public void playAnimation(@NonNull AerosmithEntity attacker) {
         if (attacker == null) {
            throw new NullPointerException("attacker is marked non-null but is null");
         } else {
            this.animator.sendForEntity(attacker);
         }
      }

      @Override
      public boolean mayLinger() {
         return this == RECALL || this == RECALL_TOUCHDOWN;
      }
   }
}
