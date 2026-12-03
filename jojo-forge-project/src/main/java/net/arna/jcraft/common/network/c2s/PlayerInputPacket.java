package net.arna.jcraft.common.network.c2s;

import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager.PacketContext;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap.Entry;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.vehicle.AbstractGroundVehicleEntity;
import net.arna.jcraft.common.events.JServerPlayerInputEvent;
import net.arna.jcraft.common.item.Peacemaker;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DashData;
import net.arna.jcraft.common.util.IJInputStateManagerHolder;
import net.arna.jcraft.common.util.InputStateManager;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.MovementInputType;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.jetbrains.annotations.Nullable;

public class PlayerInputPacket {
   private static final int HOLD_TIMEOUT_TICKS = 3;
   private static final Map<ServerPlayer, Object2BooleanMap<MoveInputType>> successMap = new WeakHashMap<>();
   private static final int MOVEMENT_INPUT_TYPES = MovementInputType.values().length;

   public static FriendlyByteBuf write(Object2BooleanMap<MovementInputType> movementInput, Object2BooleanMap<MoveInputType> moveInput) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      writeInput(buf, movementInput);
      writeInput(buf, moveInput);
      return buf;
   }

   private static void writeInput(FriendlyByteBuf buf, @Nullable Object2BooleanMap<? extends Enum<?>> input) {
      if (input == null) {
         buf.writeVarInt(0);
      } else {
         buf.writeVarInt(input.size());
         ObjectIterator var2 = input.object2BooleanEntrySet().iterator();

         while (var2.hasNext()) {
            Entry<? extends Enum<?>> entry = (Entry<? extends Enum<?>>)var2.next();
            buf.writeEnum((Enum)entry.getKey());
            buf.writeBoolean(entry.getBooleanValue());
         }
      }
   }

   public static void handle(FriendlyByteBuf buf, PacketContext context) {
      ServerPlayer player = (ServerPlayer)context.getPlayer();
      MinecraftServer server = context.getPlayer().getServer();
      InputStateManager sm = getInputStateManager(player);
      handleMovementInput(server, player, buf, sm);
      handleMoveInput(player, buf, sm);
   }

   public static void handleHold(FriendlyByteBuf buf, PacketContext context) {
      ServerPlayer player = (ServerPlayer)context.getPlayer();
      MinecraftServer server = context.getPlayer().getServer();
      buf.readVarInt();
      int count = buf.readVarInt();
      if (count > 10) {
         player.connection.disconnect(Component.nullToEmpty("Illegal input packet!"));
      }

      InputStateManager sm = getInputStateManager(player);

      for (int i = 0; i < count; i++) {
         MoveInputType type = (MoveInputType)buf.readEnum(MoveInputType.class);
         buf.readBoolean();
         if (JUtils.canHoldMove(player, type)) {
            sm.heldInputs.put(type, Integer.valueOf(3));
         }
      }
   }

   private static void handleMovementInput(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf, InputStateManager sm) {
      int count = buf.readVarInt();
      if (count > MOVEMENT_INPUT_TYPES) {
         player.connection.disconnect(Component.nullToEmpty("Illegal input packet!"));
      }

      for (int i = 0; i < count; i++) {
         MovementInputType type = (MovementInputType)buf.readEnum(MovementInputType.class);
         boolean pressed = buf.readBoolean();
         switch (type) {
            case FORWARD:
               sm.forward = pressed;
               break;
            case BACKWARD:
               sm.backward = pressed;
               break;
            case LEFT:
               sm.left = pressed;
               break;
            case RIGHT:
               sm.right = pressed;
         }

         if (type == MovementInputType.JUMP) {
            sm.jumping = pressed;
         }

         if (type == MovementInputType.CROUCH) {
            sm.sneaking = pressed;
         }

         if (type == MovementInputType.DASH) {
            sm.dashing = pressed;
            if (pressed) {
               server.execute(() -> DashData.tryDash(sm.calcForward(), sm.calcSide(), player));
            }
         }
      }

      if (sm.jumping) {
         server.execute(() -> checkComboBreak(player));
      }
   }

   private static void handleMoveInput(ServerPlayer player, FriendlyByteBuf buf, InputStateManager sm) {
      int count = buf.readVarInt();
      if (count > 10) {
         player.connection.disconnect(Component.nullToEmpty("Illegal input packet!"));
      }

      MinecraftServer server = Objects.requireNonNull(player.getServer());
      MoveInputType[] types = new MoveInputType[count];
      boolean[] pressedStates = new boolean[count];

      for (int i = 0; i < count; i++) {
         MoveInputType type = (MoveInputType)buf.readEnum(MoveInputType.class);
         boolean pressed = buf.readBoolean();
         types[i] = type;
         pressedStates[i] = pressed;
         if (JUtils.canHoldMove(player, type)) {
            if (pressed) {
               sm.heldInputs.put(type, Integer.valueOf(3));
            } else {
               sm.heldInputs.put(type, Integer.valueOf(0));
            }
         }
      }

      for (int ix = 0; ix < count; ix++) {
         MoveInputType type = types[ix];
         boolean pressed = pressedStates[ix];
         if (pressed) {
            handleMoveInput(server, player, type).thenAccept(bx -> {
               successMap.computeIfAbsent(player, p -> new Object2BooleanOpenHashMap()).put(type, bx);
               server.execute(() -> {
                  ((JServerPlayerInputEvent)JServerPlayerInputEvent.EVENT.invoker()).onPlayerInput(player, type, true, bx);
                  boolean success = bx;
                  StandEntity<?, ?> stand = JUtils.getStand(player);
                  if (stand != null && stand.allowMoveHandling()) {
                     stand.onUserMoveInput(type, true, success);
                     success = false;
                  }

                  JSpec<?, ?> spec = JUtils.getSpec(player);
                  if (spec != null) {
                     spec.onUserMoveInput(type, true, success);
                  }
               });
            });
         } else {
            boolean b = successMap.computeIfAbsent(player, p -> new Object2BooleanOpenHashMap()).getOrDefault(type, false);
            server.execute(() -> {
               ((JServerPlayerInputEvent)JServerPlayerInputEvent.EVENT.invoker()).onPlayerInput(player, type, false, b);
               boolean success = b;
               StandEntity<?, ?> stand = JUtils.getStand(player);
               if (stand != null && stand.allowMoveHandling()) {
                  stand.onUserMoveInput(type, false, b);
                  success = false;
               }

               JSpec<?, ?> spec = JUtils.getSpec(player);
               if (spec != null) {
                  spec.onUserMoveInput(type, false, success);
               }
            });
         }
      }
   }

   private static CompletableFuture<Boolean> handleMoveInput(MinecraftServer server, ServerPlayer player, MoveInputType type) {
      CompletableFuture<Boolean> future = new CompletableFuture<>();
      ServerLevel world = (ServerLevel)player.level();
      server.execute(() -> {
         switch (type) {
            case STAND_SUMMON:
               FriendlyByteBuf buf2 = new FriendlyByteBuf(Unpooled.buffer());
               buf2.writeShort(6);
               buf2.writeInt(0);
               ServerChannelFeedbackPacket.send(player, buf2);
               CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(player);
               StandEntity<?, ?> stand = standData.getStand();
               if (stand != null) {
                  int moveStun = stand.getMoveStun();
                  if (moveStun > 0 && moveStun < 7) {
                     stand.queueMove(MoveInputType.STAND_SUMMON);
                     future.complete(false);
                  } else {
                     stand.desummon();
                     future.complete(true);
                  }
               } else if (world != null) {
                  JCraft.summon(world, player);
                  future.complete(true);
               }
               break;
            case LIGHT:
               boolean peacemakerHandled = Peacemaker.handleLeftClick(player, null);
               if (peacemakerHandled) {
                  future.complete(true);
                  return;
               }

               future.complete(initStandOrSpecMove(player, MoveInputType.LIGHT));
               break;
            case TOSS:
               if (Peacemaker.handleReloadInput(player)) {
                  future.complete(true);
                  return;
               }

               future.complete(initStandOrSpecMove(player, MoveInputType.TOSS));
               break;
            case UTILITY:
               StandEntity<?, ?> utilityStand = JUtils.getStand(player);
               boolean s;
               if (utilityStand != null) {
                  s = initStandMove(utilityStand, MoveInputType.UTILITY);
               } else {
                  StandEntity<?, ?> stand2 = JCraft.summon(world, player);
                  if (stand2 != null && !stand2.wantToBlock) {
                     s = stand2.initMove(MoveClass.UTILITY);
                  } else {
                     s = false;
                  }
               }

               future.complete(s);
               break;
            default:
               future.complete(initStandOrSpecMove(player, type));
         }
      });
      return future;
   }

   private static boolean initStandOrSpecMove(ServerPlayer player, MoveInputType type) {
      StandEntity<?, ?> stand = JUtils.getStand(player);
      boolean standExists = stand != null;
      boolean forwardToSpec = !standExists || !stand.allowMoveHandling() || stand.forwardInputToSpec(type);
      boolean success = false;
      if (standExists && stand.allowMoveHandling()) {
         success = initStandMove(stand, type);
      }

      if (forwardToSpec) {
         JSpec<?, ?> spec = JUtils.getSpec(player);
         if (spec == null) {
            return success;
         }

         if (spec.initMove(type.getMoveClass())) {
            success = true;
         } else if (spec.moveStun > 0 && spec.moveStun < 11) {
            spec.queuedMove = type;
         }
      }

      return success;
   }

   private static boolean initStandMove(StandEntity<?, ?> stand, MoveInputType type) {
      if (!stand.blocking) {
         if (!stand.acceptsUserMoveInit(type)) {
            return false;
         }

         int moveStun = stand.getMoveStun();
         if (stand.initMove(type.getMoveClass())) {
            return true;
         }

         if (moveStun > 0 && moveStun < 7) {
            stand.queueMove(type);
         }
      }

      return false;
   }

   private static void checkComboBreak(ServerPlayer player) {
      InputStateManager sm = getInputStateManager(player);
      boolean blocking = JUtils.isBlocking(player);
      if (sm != null && sm.jumping && player.isShiftKeyDown()) {
         if (blocking) {
            StandEntity<?, ?> stand = JUtils.getStand(player);
            if (stand == null) {
               JCraft.LOGGER.warn("Player " + player + " was blocking despite having no stand?");
            } else {
               if (stand.getMoveStun() < 2) {
                  return;
               }

               JCraft.tryPushBlock((ServerLevel)player.level(), player, stand);
            }
         } else {
            MobEffectInstance stun = player.getEffect((MobEffect)JStatusRegistry.DAZED.get());
            if (stun != null) {
               JCraft.comboBreak((ServerLevel)player.level(), player, stun);
            }
         }
      }
   }

   public static InputStateManager getInputStateManager(ServerPlayer player) {
      return ((IJInputStateManagerHolder)player).jcraft$getJInputStateManager();
   }

   private static void tick(MinecraftServer instance) {
      for (ServerPlayer player : instance.getPlayerList().getPlayers()) {
         InputStateManager sm = getInputStateManager(player);
         if (!sm.heldInputs.isEmpty()) {
            sm.heldInputs.forEach((type, integer) -> handleHeldInput(instance, player, type, integer, sm));
            sm.heldInputs.keySet().forEach(type -> handleMoveInput(instance, player, type));
         }

         int forward = sm.calcForward();
         int side = sm.calcSide();
         JComponentPlatformUtils.getMiscData(player).updateRemoteInputs(forward, side, sm.jumping);
         StandEntity<?, ?> stand = JUtils.getStand(player);
         if (stand != null) {
            stand.updateRemoteInputs(forward, side, sm.jumping, sm.sneaking);
         }

         if (player.getVehicle() instanceof AbstractGroundVehicleEntity groundVehicle) {
            groundVehicle.updateInputs(forward, side, sm.jumping, sm.sneaking);
         }

         if (sm.dashing) {
            DashData.tryDash(forward, side, player);
         }

         if (sm.jumping) {
            if (DashData.isDashing(player)) {
               JComponentPlatformUtils.getCooldowns(player).setCooldown(CooldownType.DASH, 100);
            }

            checkComboBreak(player);
         }
      }
   }

   private static void handleHeldInput(MinecraftServer instance, ServerPlayer player, MoveInputType type, Integer integer, InputStateManager sm) {
      if (integer == 0) {
         sm.heldInputs.remove(type);
         JSpec<?, ?> spec = JUtils.getSpec(player);
         if (spec != null) {
            spec.onUserMoveInput(type, false, false);
         }
      } else {
         Integer newValue = integer - 1;
         if (newValue > 0 && JUtils.canHoldMove(player, type)) {
            sm.heldInputs.put(type, newValue);
         } else {
            instance.execute(() -> {
               boolean success = true;
               ((JServerPlayerInputEvent)JServerPlayerInputEvent.EVENT.invoker()).onPlayerInput(player, type, false, success);
               StandEntity<?, ?> stand = JUtils.getStand(player);
               if (stand != null && stand.allowMoveHandling()) {
                  stand.onUserMoveInput(type, false, success);
                  success = false;
               }

               JSpec<?, ?> spec = JUtils.getSpec(player);
               if (spec != null) {
                  spec.onUserMoveInput(type, false, success);
               }
            });
            sm.heldInputs.remove(type);
         }
      }
   }

   static {
      TickEvent.SERVER_PRE.register(PlayerInputPacket::tick);
   }
}
