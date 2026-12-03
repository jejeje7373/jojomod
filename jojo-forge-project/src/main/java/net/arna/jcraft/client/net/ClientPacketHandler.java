package net.arna.jcraft.client.net;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.splatter.Splatter;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.gui.ServerConfigUI;
import net.arna.jcraft.client.gui.hud.EpitaphOverlay;
import net.arna.jcraft.client.renderer.effects.AttackHitboxEffectRenderer;
import net.arna.jcraft.client.renderer.effects.TimeErasePredictionEffectRenderer;
import net.arna.jcraft.client.rendering.DamageIndicatorManager;
import net.arna.jcraft.client.rendering.handler.CrimsonShaderHandler;
import net.arna.jcraft.client.rendering.handler.MandomRewindShaderHandler;
import net.arna.jcraft.client.rendering.handler.ZaWarudoShaderHandler;
import net.arna.jcraft.client.sound.BoundSoundClient;
import net.arna.jcraft.client.util.BlockBreakerClient;
import net.arna.jcraft.client.util.JClientUtils;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.data.AttackerDataLoader;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.network.s2c.TimeAccelStatePacket;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.common.util.IJCraftAnimatedPlayer;
import net.arna.jcraft.common.util.IJExplosion;
import net.arna.jcraft.common.util.JExplosionModifier;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ClientPacketHandler {
   private static final int NUM_MAGNETIC_CIRCLES = 16;
   private static final int NUM_MAGNETIC_PARTICLES = 32;

   public static void init() {
      register(JPacketRegistry.S2C_SERVER_CHANNEL_FEEDBACK, ClientPacketHandler::handleChannelFeedback);
      register(JPacketRegistry.S2C_PLAYER_ANIMATION, ClientPacketHandler::handleAnimation);
      register(JPacketRegistry.S2C_SHADER_ACTIVATION, ClientPacketHandler::handleShaderActivation);
      register(JPacketRegistry.S2C_SHADER_DEACTIVATION, ClientPacketHandler::handleShaderDeactivation);
      register(JPacketRegistry.S2C_TIME_ACCELERATION_STATE, ClientPacketHandler::handleTimeAccelState);
      register(JPacketRegistry.S2C_EPITAPH_STATE, ClientPacketHandler::handleEpitaphOverlayState);
      register(JPacketRegistry.S2C_TIME_ERASE_PREDICTION_STATE, ClientPacketHandler::handlePredictionState);
      register(JPacketRegistry.S2C_SERVER_CONFIG, ClientPacketHandler::handleServerConfig);
      register(JPacketRegistry.S2C_J_EXPLOSION, ClientPacketHandler::handleJExplosion);
      register(JPacketRegistry.S2C_COMBO_COUNTER, ClientPacketHandler::handleComboCounter);
      register(JPacketRegistry.S2C_TIME_STOP, ClientPacketHandler::handleTimeStop);
      register(JPacketRegistry.S2C_SPLATTER, ClientPacketHandler::handleSplatter);
      register(JPacketRegistry.S2C_STAND_HURT, ClientPacketHandler::handleStandHurt);
      register(JPacketRegistry.S2C_PREDICTION_UPDATE, ClientPacketHandler::handlePrediction);
      register(JPacketRegistry.S2C_MAGNETIC_FIELD_PARTICLE, ClientPacketHandler::handleMagneticFieldParticle);
      register(JPacketRegistry.S2C_ATTACKER_DATA, ClientPacketHandler::handleAttackerData);
      register(JPacketRegistry.S2C_MANDOM_DATA, ClientPacketHandler::handleMandomData);
      register(JPacketRegistry.S2C_IPS_TRIGGERED, ClientPacketHandler::handleIPSTriggered);
      register(JPacketRegistry.S2C_DAMAGE_NUMBER, ClientPacketHandler::handleDamageNumber);
      register(JPacketRegistry.S2C_BLOCK_BREAKAGE, ClientPacketHandler::handleBlockBreakage);
      register(JPacketRegistry.S2C_BOUND_SOUND, ClientPacketHandler::handleBoundSound);
   }

   private static void handleBoundSound(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         BoundSoundClient.onBoundSoundPacket(client, buf);
      }
   }

   private static void handleBlockBreakage(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         BlockBreakerClient.onBreakagePacket(buf);
      }
   }

   private static void handleDamageNumber(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         int entityId = buf.readInt();
         float damageAmount = buf.readFloat();
         client.execute(() -> {
            Entity entity = Minecraft.getInstance().level.getEntity(entityId);
            if (entity != null) {
               DamageIndicatorManager.spawnDamageNumber(entity, damageAmount);
            }
         });
      }
   }

   private static void handleIPSTriggered(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         JCraftClient.markIPSTriggered();
      }
   }

   private static void handleAttackerData(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         AttackerDataLoader.readFromBuffer(buf);
      }
   }

   private static void handleMagneticFieldParticle(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         double strength = buf.readDouble();
         Vec3 pos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
         client.execute(
            () -> {
               if (client.level != null) {
                  for (int i = 0; i < 16; i++) {
                     double phi = (double)i * 3.141592653589793 * 2.0 / 16.0;
                     Vec3 direction = new Vec3(Math.cos(phi), 0.0, Math.sin(phi));
                     if (strength < 0.0) {
                        direction = direction.add(JUtils.randUnitVec(client.level.random));
                     }

                     Vec3 basePos = pos.add(direction.scale(strength / 2.0));

                     for (int j = 0; j < 32; j++) {
                        double phi_2 = (double)j * 3.141592653589793 * 2.0 / 32.0;
                        Vec3 horizontalOffset = direction.scale(Math.cos(phi_2));
                        double verticalOffset = Math.sin(phi_2);
                        client.level
                           .addParticle(
                              ParticleTypes.ENCHANTED_HIT,
                              basePos.x + horizontalOffset.x,
                              basePos.y + horizontalOffset.y + verticalOffset * strength / 2.0,
                              basePos.z + horizontalOffset.z,
                              0.0,
                              0.0,
                              0.0
                           );
                     }
                  }
               }
            }
         );
      }
   }

   private static void handlePrediction(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else if (client.level != null) {
         int size = buf.readInt();
         if (size != 0) {
            for (int i = 0; i < size; i++) {
               int entID = buf.readInt();
               Vec3 predictedPos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
               client.execute(() -> {
                  Entity ent = client.level.getEntity(entID);
                  if (ent != null) {
                     ent.getPositionCodec().setBase(predictedPos);
                  }
               });
            }
         }
      }
   }

   private static void handleTimeStop(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else if (client.level != null) {
         boolean isStart = buf.readBoolean();
         int entID = buf.readInt();
         if (isStart) {
            Vec3 position = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
            ResourceKey<Level> registryKey = buf.readResourceKey(Registries.DIMENSION);
            int time = buf.readInt();
            client.execute(() -> {
               if (client.level.getEntity(entID) instanceof LivingEntity livingEntity) {
                  JClientUtils.activeTimestops.add(new DimensionData(livingEntity, position, registryKey, time));
               }
            });
         } else {
            JClientUtils.removeTimestop(entID);
         }
      }
   }

   private static void register(ResourceLocation id, Consumer<FriendlyByteBuf> handler) {
      NetworkManager.registerReceiver(Side.C2S, id, (buf, context) -> handler.accept(buf));
   }

   private static void register(ResourceLocation id, BiConsumer<Minecraft, FriendlyByteBuf> handler) {
      NetworkManager.registerReceiver(Side.S2C, id, (buf, context) -> handler.accept(Minecraft.getInstance(), buf));
   }

   public static void handleAnimation(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else if (client.level != null) {
         int entID = buf.readInt();
         String animID = buf.readUtf();
         boolean isSpec = buf.readBoolean();
         int moveStun;
         float animationSpeed;
         if (isSpec) {
            moveStun = buf.readInt();
            animationSpeed = buf.readFloat();
         } else {
            moveStun = 0;
            animationSpeed = 0.0F;
         }

         client.execute(() -> {
            if (client.level.getEntity(entID) instanceof Player player) {
               ModifierLayer<IAnimation> animationContainer = ((IJCraftAnimatedPlayer)player).jcraft_getModAnimation();
               KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(JCraft.id(animID));
               if (anim == null) {
                  JCraft.LOGGER.error(String.format("Tried to play null animation on player: %s, in world %s", player, client.level));
                  return;
               }

               if (animationContainer.size() > 0) {
                  animationContainer.removeModifier(0);
               }

               if (isSpec) {
                  JSpec<?, ?> spec = JUtils.getSpec(player);
                  if (spec == null) {
                     JCraft.LOGGER.error(String.format("Tried to set spec animation values on player without spec: %s, in world %s", player, client.level));
                  } else {
                     spec.moveStun = moveStun;
                     animationContainer.addModifierBefore(new SpeedModifier(animationSpeed));
                  }
               }

               animationContainer.setAnimation(new KeyframeAnimationPlayer(anim));
            }
         });
      }
   }

   public static void handleChannelFeedback(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else if (client.level != null && client.player != null) {
         short control = buf.readShort();
         switch (control) {
            case 1:
               int count = buf.readVarInt();
               AABB[] boxes = new AABB[count];

               for (int i = 0; i < count; i++) {
                  double minX = buf.readDouble();
                  double minY = buf.readDouble();
                  double minZ = buf.readDouble();
                  double maxX = buf.readDouble();
                  double maxY = buf.readDouble();
                  double maxZ = buf.readDouble();
                  boxes[i] = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
               }

               RenderSystem.recordRenderCall(() -> AttackHitboxEffectRenderer.addHitboxes(boxes));
               break;
            case 2:
               double posX = buf.readDouble();
               double posY = buf.readDouble();
               double posZ = buf.readDouble();
               double sizeX = Mth.clamp(buf.readDouble(), 0.1, 100.0);
               double sizeY = Mth.clamp(buf.readDouble(), 0.1, 100.0);
               double sizeZ = Mth.clamp(buf.readDouble(), 0.1, 100.0);
               client.execute(
                  () -> {
                     Random random = new Random();

                     for (int h = 0; h < 8; h++) {
                        client.level
                           .addParticle(
                              (ParticleOptions)JParticleTypeRegistry.KCPARTICLE.get(),
                              posX + random.nextDouble(sizeX) - sizeX / 2.0,
                              posY + random.nextDouble(sizeY),
                              posZ + random.nextDouble(sizeZ) - sizeZ / 2.0,
                              0.0,
                              0.0,
                              0.0
                           );
                     }
                  }
               );
               break;
            case 3: {
               double x = buf.readDouble();
               double y = buf.readDouble();
               double z = buf.readDouble();
               JParticleType particleType = (JParticleType)buf.readEnum(JParticleType.class);
               client.execute(() -> client.level.addParticle(particleType.getParticleType(), true, x, y, z, 0.0, 0.0, 0.0));
            }
            case 4:
            case 6:
            case 8:
            case 12:
            default:
               break;
            case 5: {
               double x = buf.readDouble();
               double y = buf.readDouble();
               double z = buf.readDouble();
               JParticleType particleType = (JParticleType)buf.readEnum(JParticleType.class);
               int sparkCount = buf.readInt();
               double speed = buf.readDouble();
               client.execute(
                  () -> {
                     Random random = new Random();
                     SimpleParticleType type = particleType.getParticleType();

                     for (int i = 0; i < sparkCount; i++) {
                        Vec3 vel = JUtils.randUnitVec(random);
                        client.level
                           .addParticle(
                              type,
                              false,
                              x + random.nextGaussian() * 0.33,
                              y + random.nextGaussian() * 0.33,
                              z + random.nextGaussian() * 0.33,
                              vel.x * speed,
                              vel.y * speed,
                              vel.z * speed
                           );
                     }
                  }
               );
               break;
            }
            case 7: {
               int entID = buf.readInt();
               Vec3 originalPos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
               client.execute(
                  () -> {
                     Entity ent = client.level.getEntity(entID);
                     if (ent != null) {
                        Vec3 currentPos = ent.getEyePosition();
                        Vec3 originalToCurrent = currentPos.subtract(originalPos).normalize();

                        for (double h = 0.0; h < currentPos.distanceTo(originalPos); h++) {
                           client.level
                              .addParticle(
                                 ParticleTypes.ELECTRIC_SPARK,
                                 originalPos.x + originalToCurrent.x * h,
                                 originalPos.y + originalToCurrent.y * h,
                                 originalPos.z + originalToCurrent.z * h,
                                 -originalToCurrent.x,
                                 -originalToCurrent.y,
                                 -originalToCurrent.z
                              );
                        }
                     }
                  }
               );
               break;
            }
            case 9:
               double v1x = buf.readDouble();
               double v1y = buf.readDouble();
               double v1z = buf.readDouble();
               double v2x = buf.readDouble();
               double v2y = buf.readDouble();
               double v2z = buf.readDouble();
               double oX = buf.readDouble();
               double oY = buf.readDouble();
               double oZ = buf.readDouble();
               boolean inRange = buf.readBoolean();
               client.execute(() -> {
                  Random random = new Random();

                  for (int h = 0; h < 16; h++) {
                     double xxx = v1x + random.nextDouble(v2x) - v2x / 2.0;
                     double yxx = v1y + random.nextDouble(v2y) - v2y / 2.0;
                     double zxx = v1z + random.nextDouble(v2z) - v2z / 2.0;
                     client.level.addParticle(inRange ? ParticleTypes.WAX_OFF : ParticleTypes.GLOW, xxx, yxx, zxx, 0.0, 0.0, 0.0);
                  }

                  for (int h = 0; h < 8; h++) {
                     double xx = oX + random.nextDouble(v2x) - v2x / 2.0;
                     double yx = oY + random.nextDouble(v2y) - v2y / 2.0;
                     double zx = oZ + random.nextDouble(v2z) - v2z / 2.0;
                     client.level.addParticle(ParticleTypes.GLOW, xx, yx, zx, 0.0, 0.0, 0.0);
                  }
               });
               break;
            case 10: {
               Random random = new Random();
               double x = buf.readDouble();
               double y = buf.readDouble();
               double z = buf.readDouble();
               client.execute(
                  () -> {
                     for (int h = 0; h < 360; h++) {
                        client.level
                           .addParticle(
                              random.nextInt(0, 5) > 3 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                              x + Math.sin((double)h) * 4.0 + random.nextGaussian() * 2.0,
                              y + random.nextGaussian() * 1.5,
                              z + Math.cos((double)h) * 4.0 + random.nextGaussian() * 2.0,
                              Math.sin((double)h + 1.57) / 4.0,
                              0.0,
                              Math.cos((double)h + 1.57) / 4.0
                           );
                     }
                  }
               );
               break;
            }
            case 11: {
               double x = buf.readDouble();
               double y = buf.readDouble();
               double z = buf.readDouble();
               double size = buf.readDouble();
               client.execute(
                  () -> {
                     Random randomx = new Random();

                     for (int h = 0; (double)h < size * 128.0; h++) {
                        client.level
                           .addParticle(
                              new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
                              x + randomx.nextGaussian() * size,
                              y + randomx.nextGaussian() * size,
                              z + randomx.nextGaussian() * size,
                              0.0,
                              0.0,
                              0.0
                           );
                     }
                  }
               );
               break;
            }
            case 13: {
               int entID = buf.readInt();
               client.execute(() -> {
                  if (client.level.getEntity(entID) instanceof Player player) {
                     ModifierLayer<IAnimation> animationContainer = ((IJCraftAnimatedPlayer)player).jcraft_getModAnimation();
                     animationContainer.setAnimation(null);
                  }
               });
               break;
            }
            case 14: {
               double x = buf.readDouble();
               double y = buf.readDouble();
               double z = buf.readDouble();
               double velX = buf.readDouble();
               double velY = buf.readDouble();
               double velZ = buf.readDouble();
               JParticleType particleType = (JParticleType)buf.readEnum(JParticleType.class);
               client.execute(() -> client.level.addParticle(particleType.getParticleType(), true, x, y, z, velX, velY, velZ));
            }
         }
      }
   }

   public static void handleMandomData(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         int entID = buf.readInt();
         Vec3 originalPos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
         float r = buf.readFloat();
         float g = buf.readFloat();
         float b = buf.readFloat();
         client.execute(
            () -> {
               Entity ent = client.level.getEntity(entID);
               if (ent != null && !ent.isInvisible() && !JClientUtils.shouldNotRender(ent) && !(ent instanceof StandEntity)) {
                  Vec3 currentPos = ent.position();
                  Vec3 originalToCurrent = currentPos.subtract(originalPos).normalize();

                  for (double h = 0.0; h < currentPos.distanceTo(originalPos); h++) {
                     client.level
                        .addParticle(
                           new DustParticleOptions(new Vector3f(r, g, b), 1.0F),
                           originalPos.x + originalToCurrent.x * h,
                           originalPos.y + originalToCurrent.y * h,
                           originalPos.z + originalToCurrent.z * h,
                           -originalToCurrent.x,
                           -originalToCurrent.y,
                           -originalToCurrent.z
                        );
                  }
               }
            }
         );
      }
   }

   public static void handleShaderActivation(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         int delay = buf.readInt();
         int duration = buf.readInt();
         ShaderActivationPacket.Type type = ShaderActivationPacket.Type.byName(buf.readUtf());
         Level world = client.level;
         if (world != null) {
            switch (type) {
               case NONE:
               default:
                  break;
               case ZA_WARUDO:
                  int id = buf.readInt();
                  client.execute(() -> {
                     if (world.getEntity(id) instanceof LivingEntity livingEntity) {
                        ZaWarudoShaderHandler zaWarudoShaderHandler = ZaWarudoShaderHandler.INSTANCE;
                        zaWarudoShaderHandler.shaderSourceEntity = Optional.of(livingEntity).orElse(client.player);
                        zaWarudoShaderHandler.effectLength = (long)duration;
                        zaWarudoShaderHandler.shouldRender = true;
                     }
                  });
                  break;
               case CRIMSON:
                  client.execute(() -> {
                     if (JClientConfig.getInstance().isTimeEraseShader()) {
                        CrimsonShaderHandler crimsonShaderHandler = CrimsonShaderHandler.INSTANCE;
                        crimsonShaderHandler.effectLength = (long)duration;
                        crimsonShaderHandler.shouldRender = true;
                     }
                  });
                  break;
               case MANDOM_REWIND:
                  float r = buf.readFloat();
                  float g = buf.readFloat();
                  float b = buf.readFloat();
                  client.execute(() -> {
                     MandomRewindShaderHandler mandomHandler = MandomRewindShaderHandler.INSTANCE;
                     mandomHandler.duration = duration;
                     mandomHandler.shaderColor = new Vector3f(r, g, b);
                     mandomHandler.shouldRender = true;
                  });
            }
         }
      }
   }

   public static void handleShaderDeactivation(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         ShaderActivationPacket.Type type = ShaderActivationPacket.Type.byName(buf.readUtf());
         Level world = client.level;
         if (world != null) {
            switch (type) {
               case NONE:
               default:
                  break;
               case ZA_WARUDO:
                  client.execute(() -> {
                     ZaWarudoShaderHandler zaWarudoShaderHandler = ZaWarudoShaderHandler.INSTANCE;
                     zaWarudoShaderHandler.shouldRender = false;
                     zaWarudoShaderHandler.renderingEffect = false;
                  });
                  break;
               case CRIMSON:
                  client.execute(() -> {
                     CrimsonShaderHandler crimsonShaderHandler = CrimsonShaderHandler.INSTANCE;
                     crimsonShaderHandler.shouldRender = false;
                     crimsonShaderHandler.renderingEffect = false;
                  });
            }
         }
      }
   }

   public static void handleTimeAccelState(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         TimeAccelStatePacket.State state = (TimeAccelStatePacket.State)buf.readEnum(TimeAccelStatePacket.State.class);
         int entityId = buf.readVarInt();
         switch (state) {
            case START:
               int duration = buf.readVarInt();
               long startTime = buf.readLong();
               TimeAccelStatePacket.addAcceleration(entityId, (int)((long)duration - (System.currentTimeMillis() - startTime) / 50L), startTime);
               break;
            case STOP:
               TimeAccelStatePacket.removeAcceleration(entityId);
         }
      }
   }

   public static void handleEpitaphOverlayState(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         boolean start = buf.readBoolean();
         client.execute(() -> {
            if (start) {
               EpitaphOverlay.start();
            } else {
               EpitaphOverlay.stop();
            }
         });
      }
   }

   public static void handlePredictionState(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         boolean start = buf.readBoolean();
         int length = start ? buf.readVarInt() : 0;
         client.execute(() -> {
            if (start) {
               TimeErasePredictionEffectRenderer.startEffect(length);
            } else {
               TimeErasePredictionEffectRenderer.stopEffect();
            }
         });
      }
   }

   public static void handleServerConfig(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         boolean editable = buf.readBoolean();
         boolean show = buf.readBoolean();
         JServerConfig.readOptions(buf);
         if (show) {
            client.execute(() -> ServerConfigUI.show(editable));
         }
      }
   }

   private static void handleJExplosion(@NonNull Minecraft client, FriendlyByteBuf buf) {
      if (client == null) {
         throw new NullPointerException("client is marked non-null but is null");
      } else {
         ClientboundExplodePacket nativePacket = new ClientboundExplodePacket(buf);
         JExplosionModifier modifier = buf.readBoolean() ? JExplosionModifier.read(buf) : null;
         client.execute(
            () -> {
               Explosion explosion = new Explosion(
                  client.level,
                  null,
                  nativePacket.getX(),
                  nativePacket.getY(),
                  nativePacket.getZ(),
                  nativePacket.getPower(),
                  nativePacket.getToBlow()
               );
               ((IJExplosion)explosion).jcraft$setModifier(modifier);
               explosion.finalizeExplosion(true);
               Objects.requireNonNull(client.player)
                  .setDeltaMovement(
                     client.player.getDeltaMovement().add((double)nativePacket.getKnockbackX(), (double)nativePacket.getKnockbackY(), (double)nativePacket.getKnockbackZ())
                  );
            }
         );
      }
   }

   private static void handleComboCounter(@NonNull Minecraft minecraftClient, FriendlyByteBuf buf) {
      if (minecraftClient == null) {
         throw new NullPointerException("minecraftClient is marked non-null but is null");
      } else {
         JCraftClient.comboCounter = buf.readInt();
         if (JCraftClient.comboCounter == 1) {
            JCraftClient.markComboStarted();
         }

         JCraftClient.damageScaling = buf.readFloat();
         JCraftClient.framesSinceCounted = 0;
      }
   }

   private static void handleSplatter(Minecraft client, FriendlyByteBuf buf) {
      ClientLevel world = client.level;
      if (world != null) {
         Splatter splatter = JUtils.getSplatterManager(world).readSplatter(buf);
         long ageMs = (long)splatter.getMaxAge() * 50L;
         AttackHitboxEffectRenderer.addHitbox(splatter.getMainBox(), ageMs, true);
         splatter.getSections()
            .stream()
            .filter(section -> !section.isRemoved())
            .forEach(section -> AttackHitboxEffectRenderer.addHitbox(section.getHitBox(), ageMs, true));
      }
   }

   private static void handleStandHurt(Minecraft client, FriendlyByteBuf buf) {
      int entityId = buf.readVarInt();
      client.execute(() -> {
         if (client.level != null) {
            if (client.level.getEntity(entityId) instanceof LivingEntity living) {
               living.invulnerableTime = 20;
               living.hurtTime = living.hurtDuration = 10;
            }
         }
      });
   }

   private ClientPacketHandler() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
