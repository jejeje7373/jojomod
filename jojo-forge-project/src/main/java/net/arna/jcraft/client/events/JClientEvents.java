package net.arna.jcraft.client.events;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.architectury.event.EventResult;
import dev.architectury.networking.NetworkManager;
import dev.architectury.registry.registries.RegistrySupplier;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.input.TrackedKeyBinding;
import net.arna.jcraft.client.rendering.RenderHandler;
import net.arna.jcraft.client.sound.AerosmithSoundInstance;
import net.arna.jcraft.client.tracer.MuzzleTracker;
import net.arna.jcraft.client.util.JClientUtils;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.network.c2s.StandBlockPacket;
import net.arna.jcraft.common.network.c2s.VariantInputPacket;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.MovementInputType;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

@OnlyIn(Dist.CLIENT)
public class JClientEvents {
   private static final Map<UUID, Integer> menacingEntryTimes = new HashMap<>();
   private static final Map<UUID, Integer> menacingCheckTimes = new HashMap<>();

   public static void onLast(PoseStack matrixStack, Vec3 cameraPos) {
      matrixStack.pushPose();
      matrixStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
      Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
      RenderHandler.beginBufferedRendering(matrixStack);
      if (RenderHandler.MATRIX4F != null) {
         RenderSystem.getModelViewMatrix().get(RenderHandler.MATRIX4F);
      }

      RenderHandler.renderBufferedBatches(matrixStack);
      RenderHandler.endBufferedRendering(matrixStack);
      matrixStack.popPose();
   }

   public static void afterTranslucent(PoseStack matrixStack, Vec3 cameraPos, LevelRenderer worldRenderer) {
      matrixStack.pushPose();
      matrixStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
      RenderHandler.MATRIX4F = new Matrix4f(RenderSystem.getModelViewMatrix());
      matrixStack.popPose();
   }

   public static void clientPlayerJoin(LocalPlayer clientPlayerEntity) {
      if (clientPlayerEntity == null) {
         JCraft.LOGGER.fatal("onPlayReady was called with invalid client player!");
      }
   }

   public static void renderHud(GuiGraphics ctx, float tickDelta) {
   }

   public static void tickClient(Minecraft client) {
      LocalPlayer player = client.player;
      if (player != null) {
         StandEntity<?, ?> stand = JUtils.getStand(player);
         if (player.isAlive()) {
            Object2BooleanMap<MovementInputType> movementInput = JCraftClient.getChangedInputs(JCraftClient.getMovementBindings());
            Object2BooleanMap<MoveInputType> moveInput = JCraftClient.getChangedInputs(JCraftClient.getBindings());
            if (!movementInput.isEmpty() || !moveInput.isEmpty()) {
               NetworkManager.sendToServer(JPacketRegistry.C2S_PLAYER_INPUT, PlayerInputPacket.write(movementInput, moveInput));
            }

            Object2BooleanMap<MoveInputType> heldMoves = new Object2BooleanOpenHashMap();
            JCraftClient.getBindings().forEach((key, value) -> {
               if (key.isDown()) {
                  heldMoves.put(value, true);
               }
            });
            if (!heldMoves.isEmpty()) {
               FriendlyByteBuf buf = PlayerInputPacket.write(null, heldMoves);
               NetworkManager.sendToServer(JPacketRegistry.C2S_PLAYER_INPUT_HOLD, buf);
            }
         }

         if (JCraftClient.getTrackedUseKey().isChangedThisTick()) {
            boolean pressed = JCraftClient.getTrackedUseKey().isPressedThisTick();
            NetworkManager.sendToServer(JPacketRegistry.C2S_STAND_BLOCK, StandBlockPacket.write(pressed));
            if (stand != null && stand.isRemoteAndControllable() && pressed) {
               NetworkManager.sendToServer(JPacketRegistry.C2S_REMOTE_STAND_INTERACT, new FriendlyByteBuf(Unpooled.buffer()));
            }
         }

         if (JCraftClient.COOLDOWN_CANCEL_KEY.isPressedThisTick()) {
            NetworkManager.sendToServer(JPacketRegistry.C2S_COOLDOWN_CANCEL, new FriendlyByteBuf(Unpooled.buffer()));
         }

         if (JCraftClient.AERIAL_VARIANT_KEY.isChangedThisTick() || JCraftClient.CROUCH_VARIANT_KEY.isChangedThisTick()) {
            FriendlyByteBuf buf = VariantInputPacket.write(JCraftClient.AERIAL_VARIANT_KEY.isDown(), JCraftClient.CROUCH_VARIANT_KEY.isDown());
            NetworkManager.sendToServer(JPacketRegistry.C2S_VARIANT, buf);
         }

         if (!client.isPaused() || !client.isLocalServer()) {
            Iterator<DimensionData> iter = JClientUtils.activeTimestops.iterator();

            while (iter.hasNext()) {
               DimensionData timestop = iter.next();
               LivingEntity user = timestop.getUser();
               if (user != null && user.isAlive()) {
                  timestop.decreaseTimer();
                  if (timestop.getTimer() <= 0) {
                     iter.remove();
                  } else {
                     Vec3 pos = timestop.getPos();

                     for (Entity entity : user.level()
                        .getEntitiesOfClass(Entity.class, new AABB(pos.add(96.0, 96.0, 96.0), pos.subtract(96.0, 96.0, 96.0)), Timestops.TIMESTOP_PREDICATE)) {
                        if (entity != user && entity != JUtils.getStand(user) && entity != user.getVehicle()) {
                           JComponentPlatformUtils.getTimeStopData(entity).ifPresent(d -> d.setTicks(2));
                        }
                     }
                  }
               } else {
                  iter.remove();
               }
            }

            TrackedKeyBinding.resetValues(client.screen != null);
            tickMenacing(client, player);
         }
      }
   }

   @Nullable
   private static Vec3 getMainHandMuzzle(Minecraft client, Object2BooleanMap<MoveInputType> moveInput) {
      if (client.player == null || !client.options.getCameraType().isFirstPerson()) {
         return null;
      } else {
         return !moveInput.getOrDefault(MoveInputType.LIGHT, false) ? null : MuzzleTracker.get(client.player.getUUID(), InteractionHand.MAIN_HAND);
      }
   }

   public static EventResult onEntityAdd(Entity entity, Level level) {
      if (entity instanceof AerosmithEntity aerosmith) {
         Minecraft.getInstance().getSoundManager().play(new AerosmithSoundInstance(aerosmith));
      }

      return EventResult.pass();
   }

   private static void tickMenacing(Minecraft client, LocalPlayer player) {
      ClientLevel level = client.level;
      boolean playerWarning = JClientConfig.getInstance().isShowStandUserWarningPlayer();
      boolean mobWarning = JClientConfig.getInstance().isShowStandUserWarningMob();
      if (level != null && (playerWarning || mobWarning) && !player.isSpectator() && !player.isInvisible()) {
         StandType type = JComponentPlatformUtils.getStandComponent(player).getType();
         if (StandTypeUtil.isNone(type)) {
            menacingEntryTimes.clear();
            menacingCheckTimes.clear();
         } else if (!JClientUtils.shouldRenderStands()) {
            menacingEntryTimes.clear();
            menacingCheckTimes.clear();
         } else {
            double radius = 100.0;
            double radiusSq = 10000.0;
            AABB searchBox = AABB.ofSize(player.position(), 200.0, 200.0, 200.0);
            Set<UUID> inRangeIds = new HashSet<>();
            if (playerWarning) {
               int count = 0;

               for (Player p : level.getEntitiesOfClass(
                  Player.class,
                  searchBox,
                  px -> {
                     StandType pType = JComponentPlatformUtils.getStandComponent(px).getType();
                     return px != player
                        && !px.isSpectator()
                        && !px.isCreative()
                        && px.distanceToSqr(player) <= 10000.0
                        && !px.isInvisible()
                        && !JClientUtils.shouldNotRender(px)
                        && !StandTypeUtil.isNone(pType);
                  }
               )) {
                  tickMenacing(p, inRangeIds, level, JParticleTypeRegistry.DO, count++ > 15);
               }
            }

            if (mobWarning) {
               int count = 0;

               for (StandEntity<?, ?> stand : level.getEntitiesOfClass(
                  StandEntity.class, searchBox, standx -> standx.hasUser() && standx.distanceToSqr(player) <= 10000.0 && !standx.isInvisible()
               )) {
                  LivingEntity user = stand.getUserOrThrow();
                  if (!(user instanceof Player) && !JClientUtils.shouldNotRender(user)) {
                     tickMenacing(user, inRangeIds, level, JParticleTypeRegistry.GO, count++ > 15);
                  }
               }
            }

            menacingEntryTimes.keySet().removeIf(id -> !inRangeIds.contains(id));
            menacingCheckTimes.entrySet().removeIf(entry -> entry.getValue() > 600);
         }
      }
   }

   private static void tickMenacing(
      LivingEntity living, Set<UUID> inRangeIds, ClientLevel level, RegistrySupplier<SimpleParticleType> particle, boolean limited
   ) {
      UUID uuid = living.getUUID();
      inRangeIds.add(uuid);
      menacingEntryTimes.putIfAbsent(uuid, -1);
      menacingEntryTimes.put(uuid, menacingEntryTimes.get(uuid) + 1);
      menacingCheckTimes.putIfAbsent(uuid, -1);
      menacingCheckTimes.put(uuid, menacingCheckTimes.get(uuid) + 1);
      if (menacingEntryTimes.get(uuid) < 80 && menacingCheckTimes.get(uuid) < 80) {
         RandomSource rng = level.getRandom();
         if (!limited && !(rng.nextDouble() > 0.125)) {
            spawnMenacingParticle(level, rng, (SimpleParticleType)particle.get());
         }
      }
   }

   private static void spawnMenacingParticle(ClientLevel level, RandomSource rng, SimpleParticleType type) {
      LivingEntity entity = Minecraft.getInstance().player;
      if (entity != null) {
         Vec3 pos = entity.position();
         float spread = entity.getBbWidth() * 2.0F;
         double minY = pos.y + (double)entity.getBbHeight() * 0.7;
         double maxY = pos.y + (double)entity.getBbHeight() * 1.4;
         level.addParticle(
            type,
            false,
            pos.x + rng.triangle(0.0, (double)spread),
            minY + rng.nextDouble() * (maxY - minY),
            pos.z + rng.triangle(0.0, (double)spread),
            0.0,
            0.0,
            0.0
         );
      }
   }
}
