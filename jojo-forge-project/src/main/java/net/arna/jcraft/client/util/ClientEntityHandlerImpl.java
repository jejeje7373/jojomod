package net.arna.jcraft.client.util;

import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.particle.AuraArcParticle;
import net.arna.jcraft.client.particle.AuraBlobParticle;
import net.arna.jcraft.client.particle.MoshParticle;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.entity.stand.HGEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.entity.stand.WhiteSnakeEntity;
import net.arna.jcraft.common.entity.vehicle.AbstractGroundVehicleEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.IClientEntityHandler;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class ClientEntityHandlerImpl implements IClientEntityHandler {
   public static final ClientEntityHandlerImpl INSTANCE = new ClientEntityHandlerImpl();
   private static final double metersPerTickSquared = 0.024525;

   private ClientEntityHandlerImpl() {
   }

   @Override
   public void bombTrackerParticleTick(Entity entity, CommonBombTrackerComponent.BombData bombData) {
      Vec3 bombPos = bombData.getBombPos();
      if (bombPos != null) {
         ClientLevel clientWorld = (ClientLevel)entity.level();
         SimpleParticleType particleType = ParticleTypes.WITCH;
         Vec3 v1 = bombPos.add(3.0, 3.0, 3.0);
         Vec3 v2 = bombPos.add(-3.0, -3.0, -3.0);
         List<LivingEntity> list = clientWorld.getEntitiesOfClass(LivingEntity.class, new AABB(v1, v2), EntitySelector.LIVING_ENTITY_STILL_ALIVE);
         double xLength = 0.0;
         double yLength = 0.0;
         double zLength = 0.0;
         if (!bombData.isBlock) {
            Entity bombEntity = bombData.bombEntity;
            if (bombEntity == null) {
               bombEntity = bombData.bombItem.getEntityRepresentation();
            }

            if (bombEntity == null) {
               return;
            }

            list.remove(bombEntity);
            xLength = bombEntity.getBoundingBox().getXsize();
            yLength = bombEntity.getBoundingBox().getYsize();
            zLength = bombEntity.getBoundingBox().getZsize();
         }

         for (LivingEntity l : list) {
            if (l.distanceToSqr(bombPos) < 9.0) {
               particleType = ParticleTypes.WAX_ON;
               break;
            }
         }

         RandomSource random = clientWorld.getRandom();
         if (bombData.isEntity) {
            for (int h = 0; h < 16; h++) {
               clientWorld.addParticle(
                  particleType,
                  bombPos.x + random.triangle(0.0, 1.0) * xLength,
                  bombPos.y + random.triangle(0.0, 1.0) * yLength,
                  bombPos.z + random.triangle(0.0, 1.0) * zLength,
                  0.0,
                  0.0,
                  0.0
               );
            }
         }

         if (bombData.isBlock) {
            for (int h = 0; h < 16; h++) {
               clientWorld.addParticle(
                  particleType,
                  bombPos.x + random.nextDouble(),
                  bombPos.y + random.nextDouble(),
                  bombPos.z + random.nextDouble(),
                  0.0,
                  0.0,
                  0.0
               );
            }
         }
      }
   }

   @Override
   public void standEntityClientTick(StandEntity<?, ?> stand) {
      LivingEntity user = stand.getUserOrThrow();
      Minecraft client = Minecraft.getInstance();
      if (JClientConfig.getInstance().isStandAuras() && JClientUtils.shouldRenderStands()) {
         if (stand.distanceToSqr(client.player) > 6400.0) {
            return;
         }

         if (user.isInvisible() || stand.isInvisible()) {
            return;
         }

         boolean isFP = client.options.getCameraType().isFirstPerson();
         boolean isOwnerAndFP = user == client.player && isFP;
         ClientLevel clientWorld = (ClientLevel)stand.level();
         RandomSource random = clientWorld.getRandom();
         Direction gravity = GravityChangerAPI.getGravityDirection(stand);
         Vector3f auraColor = stand.getAuraColor();
         if ((!isOwnerAndFP || stand.isFree()) && (!stand.isRemoteAndControllable() || !isFP) && random.nextBoolean()) {
            this.displayAuraParticles(
               clientWorld, random, stand, RotationUtil.vecPlayerToWorld(stand.getBbWidth(), stand.getBbHeight(), stand.getBbWidth(), gravity), gravity, auraColor
            );
         }

         if (!isOwnerAndFP && random.nextBoolean() && !JClientUtils.shouldNotRender(user)) {
            this.displayAuraParticles(
               clientWorld, random, user, RotationUtil.vecPlayerToWorld(user.getBbWidth(), user.getBbHeight(), user.getBbWidth(), gravity), gravity, auraColor
            );
         }

         if (stand instanceof MetallicaEntity metallica && !metallica.isInvisible() && !isOwnerAndFP && !JClientUtils.shouldNotRender(user)) {
            boolean doingMove = !metallica.isIdle() && !metallica.isBlocking();
            if (random.nextInt(doingMove ? 2 : 4) == 0) {
               int count = doingMove ? 1 + random.nextInt(2) : 1;
               Vector3f userBox = RotationUtil.vecPlayerToWorld(user.getBbWidth(), user.getBbHeight(), user.getBbWidth(), gravity);
               this.displayMoshParticles(clientWorld, random, user, userBox, count, metallica.getMoshColor());
            }
         }
      }
   }

   private void displayAuraParticles(ClientLevel clientWorld, RandomSource random, Entity entity, Vector3f maxBox, Direction gravity, Vector3f color) {
      this.displayAuraParticles(clientWorld, random, entity, maxBox, gravity, color, false);
   }

   private void displayAuraParticles(
      ClientLevel clientWorld, RandomSource random, Entity entity, Vector3f maxBox, Direction gravity, Vector3f color, boolean overrideNoRender
   ) {
      if (overrideNoRender || !JClientUtils.shouldNotRender(entity)) {
         Vec3 pos = entity.position();
         Vec3 vel = Vec3.atLowerCornerOf(gravity.getNormal()).scale(-0.024525);
         AuraArcParticle.Factory.parent = entity;
         AuraArcParticle.Factory.color = color;
         AuraBlobParticle.Factory.parent = entity;
         AuraBlobParticle.Factory.color = color;
         clientWorld.addParticle(
            (ParticleOptions)JParticleTypeRegistry.AURA_ARC.get(),
            false,
            pos.x + (double)maxBox.x() * random.triangle(0.0, 1.0),
            pos.y + (double)maxBox.y() * random.triangle(0.5, 0.5),
            pos.z + (double)maxBox.z() * random.triangle(0.0, 1.0),
            vel.x,
            vel.y,
            vel.z
         );
         clientWorld.addParticle(
            (ParticleOptions)JParticleTypeRegistry.AURA_BLOB.get(),
            false,
            pos.x + (double)maxBox.x() * random.triangle(0.0, 1.0),
            pos.y + (double)maxBox.y() * random.triangle(0.5, 0.5),
            pos.z + (double)maxBox.z() * random.triangle(0.0, 1.0),
            vel.x,
            vel.y,
            vel.z
         );
      }
   }

   @Override
   public void displayMetallicaAura(MetallicaEntity metallica) {
      LivingEntity user = metallica.getUser();
      if (user != null && JClientUtils.shouldRenderStands()) {
         Direction gravity = GravityChangerAPI.getGravityDirection(metallica);
         Vector3f auraColor = metallica.getAuraColor();
         ClientLevel clientWorld = (ClientLevel)metallica.level();
         RandomSource random = metallica.getRandom();
         this.displayAuraParticles(
            clientWorld, random, metallica, RotationUtil.vecPlayerToWorld(user.getBbWidth(), user.getBbHeight(), user.getBbWidth(), gravity), gravity, auraColor, true
         );
         if (random.nextBoolean()) {
            this.displayMoshParticles(
               clientWorld,
               random,
               metallica,
               RotationUtil.vecPlayerToWorld(user.getBbWidth(), user.getBbHeight(), user.getBbWidth(), gravity),
               1 + random.nextInt(2),
               metallica.getMoshColor()
            );
         }
      }
   }

   private void displayMoshParticles(ClientLevel clientWorld, RandomSource random, Entity entity, Vector3f maxBox, int count, Vector3f color) {
      Vec3 pos = entity.position();

      for (int i = 0; i < count; i++) {
         clientWorld.addParticle(
            new MoshParticle.Options(entity.getId(), color),
            true,
            pos.x + (double)maxBox.x() * random.triangle(0.0, 2.0),
            pos.y + (double)maxBox.y() * random.triangle(0.5, 0.5),
            pos.z + (double)maxBox.z() * random.triangle(0.0, 2.0),
            0.0,
            0.0,
            0.0
         );
      }
   }

   @Override
   public void spawnGroundedMoshParticles(AbstractArrow projectile) {
      if (JClientConfig.getInstance().isStandAuras()) {
         if (JClientUtils.shouldRenderStands()) {
            Entity owner = projectile.getOwner();
            if (owner instanceof LivingEntity living) {
               if (owner == Minecraft.getInstance().player) {
                  if (JUtils.getStand(living) instanceof MetallicaEntity metallica) {
                     Vec3 pos = projectile.position();
                     Vector3f color = metallica.getMoshColor();
                     ClientLevel clientWorld = (ClientLevel)projectile.level();
                     RandomSource random = clientWorld.getRandom();
                     clientWorld.addParticle(
                        new MoshParticle.Options(projectile.getId(), color),
                        false,
                        pos.x + random.triangle(0.0, 0.2),
                        pos.y + 0.5 + random.triangle(0.0, 0.2),
                        pos.z + random.triangle(0.0, 0.2),
                        0.0,
                        0.0,
                        0.0
                     );
                  }
               }
            }
         }
      }
   }

   @Override
   public void whiteSnakeRemoteClientTick(@NonNull WhiteSnakeEntity whiteSnakeEntity) {
      if (whiteSnakeEntity == null) {
         throw new NullPointerException("whiteSnakeEntity is marked non-null but is null");
      } else {
         Minecraft client = Minecraft.getInstance();
         if (JUtils.getStand(client.player) == whiteSnakeEntity) {
            Options options = client.options;
            float f = 0.0F;
            float s = 0.0F;
            boolean jump = options.keyJump.isDown();
            if (options.keyUp.isDown()) {
               f++;
            }

            if (options.keyDown.isDown()) {
               f++;
            }

            if (options.keyLeft.isDown()) {
               s--;
            }

            if (options.keyRight.isDown()) {
               s++;
            }

            whiteSnakeEntity.tickRemoteMovement((double)f, (double)s, jump);
         }
      }
   }

   @Override
   public void purpleHazeRemoteClientTick(@NonNull AbstractPurpleHazeEntity<?, ?> purpleHazeEntity) {
      if (purpleHazeEntity == null) {
         throw new NullPointerException("purpleHazeEntity is marked non-null but is null");
      } else {
         Minecraft client = Minecraft.getInstance();
         if (JUtils.getStand(client.player) == purpleHazeEntity) {
            Options options = client.options;
            float f = 0.0F;
            float s = 0.0F;
            boolean jump = options.keyJump.isDown();
            if (options.keyUp.isDown()) {
               f++;
            }

            if (options.keyDown.isDown()) {
               f++;
            }

            if (options.keyLeft.isDown()) {
               s--;
            }

            if (options.keyRight.isDown()) {
               s++;
            }

            purpleHazeEntity.tickRemoteMovement((double)f, (double)s, jump);
         }
      }
   }

   @Override
   public void hierophantGreenRemoteClientTick(@NonNull HGEntity hgEntity) {
      if (hgEntity == null) {
         throw new NullPointerException("hgEntity is marked non-null but is null");
      } else {
         Minecraft client = Minecraft.getInstance();
         if (JUtils.getStand(client.player) == hgEntity) {
            Options options = client.options;
            float f = 0.0F;
            float s = 0.0F;
            boolean jump = options.keyJump.isDown();
            boolean sneak = options.keyShift.isDown();
            if (options.keyUp.isDown()) {
               f++;
            }

            if (options.keyDown.isDown()) {
               f++;
            }

            if (options.keyLeft.isDown()) {
               s--;
            }

            if (options.keyRight.isDown()) {
               s++;
            }

            hgEntity.tickRemoteMovement((double)f, (double)s, jump, sneak);
         }
      }
   }

   @Override
   public void sheerHeartAttackEntityTick(SheerHeartAttackEntity sHAEntity) {
      Minecraft client = Minecraft.getInstance();
      UUID ownerId = sHAEntity.getOwnerId();
      if (ownerId != null) {
         if (ownerId.equals(client.player.getUUID()) && sHAEntity.tickCount <= 300) {
            sHAEntity.setCustomName(Component.literal(15 - sHAEntity.tickCount / 20 + "s"));
         }
      }
   }

   @Override
   public void vehicleMovementTick(AbstractGroundVehicleEntity vehicle) {
      Minecraft client = Minecraft.getInstance();
      if (client.player == vehicle.getFirstPassenger()) {
         Options options = client.options;
         boolean w = options.keyUp.isDown();
         boolean a = options.keyLeft.isDown();
         boolean s = options.keyDown.isDown();
         boolean d = options.keyRight.isDown();
         boolean jump = options.keyJump.isDown();
         boolean sneak = options.keyShift.isDown();
         vehicle.movementTick(w, a, s, d, jump, sneak);
      }
   }

   @Override
   public void blockProjectileTick(BlockProjectile proj) {
      if (proj.level() instanceof ClientLevel clientLevel) {
         BlockProjectile.IDLE.sendForEntity(proj);
         RandomSource random = proj.getRandom();
         Vec3 vel = JUtils.deltaPos(proj);
         int effect = proj.getEffect();
         double x = proj.getX();
         double y = proj.getY();
         double z = proj.getZ();
         if (effect != 0) {
            boolean breaking = effect == 1;
            Block block = Block.byItem(proj.getBlockStack().getItem());
            BlockState blockState = block.defaultBlockState();
            clientLevel.playLocalSound(x, y, z, block.getSoundType(blockState).getBreakSound(), proj.getSoundSource(), 1.0F, 1.0F, true);
            ParticleOptions particle = (ParticleOptions)(breaking ? new BlockParticleOption(ParticleTypes.BLOCK, blockState) : ParticleTypes.REVERSE_PORTAL);

            for (int i = 0; i < 48; i++) {
               clientLevel.addParticle(
                  particle,
                  x + vel.x * random.nextDouble() + random.nextDouble() - 0.5,
                  y + vel.y * random.nextDouble() + random.nextDouble() - 0.5,
                  z + vel.z * random.nextDouble() + random.nextDouble() - 0.5,
                  vel.x + random.nextDouble() * 2.0 - 1.0,
                  vel.y + random.nextDouble() * 2.0 - 1.0,
                  vel.z + random.nextDouble() * 2.0 - 1.0
               );
            }
         }

         clientLevel.addParticle(
            ParticleTypes.REVERSE_PORTAL,
            x + random.nextDouble() - 0.5,
            y + random.nextDouble() - 0.5,
            z + random.nextDouble() - 0.5,
            vel.x / 2.0,
            vel.y / 2.0,
            vel.z / 2.0
         );
      }
   }
}
