package com.blockclover.client.farming;

import com.blockclover.BlockClover;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.ui.wheel.FoodWheelScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.FoodCooldowns;
import com.blockclover.farming.FoodWheelRules;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.worldgen.HageWorld;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class ClientFarming {
   public static final KeyMapping BASKET = new KeyMapping("key.blockclover.farm_basket", 90, BlockCloverClient.KEYS);
   public static final KeyMapping QUICK = new KeyMapping("key.blockclover.farm_quick", 82, BlockCloverClient.KEYS);
   private static final Map<Integer, FarmMotionPayload> MOTIONS = new HashMap<>();
   private static final Map<Integer, FarmMotionPayload> VIEW = Collections.unmodifiableMap(MOTIONS);
   @Nullable
   private static FarmStatePayload state;
   @Nullable
   static FarmSites.Row nearby;
   @Nullable
   static FarmSites.Target aimed;
   static String notice = "";
   static long noticeUntil;
   private static boolean held;
   private static Vec3 lastFeet;

   private ClientFarming() {
   }

   public static void register(IEventBus bus) {
      CloverFarming.clientRoom = id -> state != null && state.roomFor(id) > 0;
      bus.addListener(ClientFarming::keys);
      bus.addListener(ClientFarming::handlers);
      bus.addListener(ClientFarming::layer);
      NeoForge.EVENT_BUS.addListener(ClientFarming::tick);
      NeoForge.EVENT_BUS.addListener(ClientFarming::use);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, KitchenInput::scroll);
      NeoForge.EVENT_BUS.addListener(KitchenInput::key);
      NeoForge.EVENT_BUS.addListener(ClientFarming::logout);
      NeoForge.EVENT_BUS.addListener(ClientFarming::leave);
      NeoForge.EVENT_BUS.addListener(ClientFarming::unload);
   }

   private static void keys(RegisterKeyMappingsEvent e) {
      e.register(BASKET);
      e.register(QUICK);
   }

   private static void layer(RegisterGuiLayersEvent e) {
      e.registerAboveAll(BlockClover.id("farm_field"), FarmHud::draw);
   }

   private static void handlers(RegisterClientPayloadHandlersEvent e) {
      e.register(FarmStatePayload.TYPE, (p, ctx) -> receive(p));
      e.register(FarmMotionPayload.TYPE, (p, ctx) -> {
         if (p.task().isEmpty()) {
            MOTIONS.remove(p.entityId());
         } else {
            MOTIONS.put(p.entityId(), p);
         }

         if (p.task().equals("consume") && p.entityId() == ctx.player().getId()) {
            FoodWheelScreen.ate(new FoodWheelRules.Food(true, p.crop()));
         }
      });
      e.register(KitchenCookPayload.TYPE, (p, ctx) -> KitchenCooks.receive(p));
   }

   @Nullable
   public static FarmStatePayload state() {
      return state;
   }

   public static String prompted() {
      return FarmHud.prompted;
   }

   public static int taskHudBottom() {
      return FarmHud.taskHudBottom;
   }

   public static void observePanels(@Nullable ClientFarming.PanelObserver observer) {
      FarmHud.observer = observer;
   }

   public static int kitchenClearance(double left, double top, double right, double bottom) {
      return KitchenPanel.clearance(left, top, right, bottom);
   }

   public static int kitchenRight() {
      return KitchenPanel.right();
   }

   public static Map<Integer, FarmMotionPayload> motions() {
      return VIEW;
   }

   @Nullable
   public static FarmMotionPayload motion(int id) {
      return MOTIONS.get(id);
   }

   private static void receive(FarmStatePayload p) {
      Minecraft mc = Minecraft.getInstance();
      state = p;
      if (mc.level != null && mc.player != null) {
         if (!p.notice().isEmpty()) {
            say(mc.level, p.notice());
         }

         if (p.screen().equals("stove")) {
            FarmGuide.stop();
            KitchenInput.open();
         } else if (!p.screen().isEmpty()) {
            KitchenInput.closed();
         }

         if (mc.gui.screen() instanceof FarmScreen open) {
            if (p.screen().equals("closed")) {
               open.dismiss();
            } else {
               open.receive(p);
            }
         } else if (p.screen().equals("basket")) {
            mc.gui.setScreen(new FarmScreen(p));
         }
      }
   }

   public static String notice() {
      return notice;
   }

   public static String noticeText() {
      return notice.isEmpty() ? "" : FarmPaint.notice(notice).getString();
   }

   public static void say(Level level, String key) {
      notice = key;
      noticeUntil = level.getGameTime() + 100L;
   }

   public static void send(String action, String value, int slot) {
      if (Minecraft.getInstance().getConnection() != null) {
         if (action.equals("eat")) {
            FoodWheelScreen.noteOrder();
         }

         ClientPacketDistributor.sendToServer(new FarmActionPayload(action, value, slot, state == null ? 0L : state.revision()), new CustomPacketPayload[0]);
      }
   }

   @Nullable
   public static FarmSites.Target aim(LocalPlayer player) {
      FarmSites.Target target = FarmSites.aim(player, CloverShoulderAim.ray(player));
      if (target != null) {
         return target;
      } else {
         Minecraft mc = Minecraft.getInstance();
         return mc.player == player
               && mc.hitResult instanceof BlockHitResult hit
               && hit.getType() == Type.BLOCK
               && FarmSites.stoveBlockHit(player, hit.getBlockPos())
            ? FarmSites.stoveTarget()
            : null;
      }
   }

   public static boolean claimsUse(Minecraft mc) {
      return mc.player != null
         && mc.level != null
         && !mc.player.isSpectator()
         && mc.level.dimension() == HageWorld.LEVEL
         && CloverServerConfig.farmingEnabled()
         && mc.gui.screen() == null
         && (KitchenInput.claims() || aim(mc.player) != null);
   }

   private static void use(InteractionKeyMappingTriggered event) {
      Minecraft mc = Minecraft.getInstance();
      if (event.isUseItem() && mc.player != null && mc.level != null) {
         Identifier key = BuiltInRegistries.ITEM.getKey(mc.player.getItemInHand(event.getHand()).getItem());
         if (key.getNamespace().equals("blockclover") && FoodCooldowns.secondsLeft(mc.player, key.getPath()) > 0) {
            say(mc.level, FoodCooldowns.notice(mc.player, mc.player.getItemInHand(event.getHand())));
         }
      }

      if (event.isUseItem() && claimsUse(mc)) {
         event.setSwingHand(false);
         event.setCanceled(true);
         if (event.getHand() == InteractionHand.MAIN_HAND && !held) {
            held = true;
            press(mc);
         }
      }
   }

   private static void press(Minecraft mc) {
      if (mc.player != null) {
         CloverShoulderAim.used(mc.player);
         CloverShoulderAim.resend(mc.player);
      }

      FarmSites.Target target = mc.player == null ? null : aim(mc.player);
      if (KitchenInput.claims()) {
         KitchenInput.press(mc);
      } else if (KitchenInput.list() && target != null && target.kind().equals("stove")) {
         KitchenInput.begin();
      } else {
         send("use", target != null && target.kind().equals("stove") ? "stove" : "", -1);
      }
   }

   static boolean gesture(Minecraft mc) {
      return mc.options.keySwapOffhand.getKey().getValue() == 70;
   }

   private static void tick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null) {
         if (!mc.options.keyUse.isDown()) {
            held = false;
         }

         if (CloverPressGate.fresh(BASKET) && mc.gui.screen() == null) {
            send("basket", "", -1);
         }

         while (QUICK.consumeClick()) {
            FoodWheelScreen.press(QUICK);
         }

         if (mc.level.dimension() == HageWorld.LEVEL && !mc.player.isSpectator() && CloverServerConfig.farmingEnabled()) {
            aimed = mc.gui.screen() == null ? aim(mc.player) : null;
            if (aimed != null) {
               CloverShoulderAim.used(mc.player);
            }

            KitchenInput.tick(mc);
            if ((aimed != null || KitchenInput.claims()) && gesture(mc) && CloverPressGate.fresh(mc.options.keySwapOffhand)) {
               press(mc);
            }

            Vec3 feet = mc.player.position();
            if (lastFeet == null || lastFeet.distanceToSqr(feet) > 0.09) {
               nearby = FarmGuide.row(feet);
               FarmGuide.update(feet);
               lastFeet = feet;
            }
         } else {
            nearby = null;
            aimed = null;
            FarmGuide.stop();
         }

         if (!MOTIONS.isEmpty()) {
            long now = mc.level.getGameTime();
            MOTIONS.values()
               .removeIf(
                  p -> p.startTick() >= 0L && now > p.startTick() + (long)p.ticks() * (!p.task().equals("cook") && !p.task().equals("consume") ? 3 : 1) + 5L
               );
         }
      }
   }

   private static void leave(EntityLeaveLevelEvent e) {
      if (e.getLevel().isClientSide()) {
         MOTIONS.remove(e.getEntity().getId());
         KitchenCooks.leave(e.getEntity().getId());
      }
   }

   private static void unload(Unload e) {
      if (e.getLevel().isClientSide()) {
         MOTIONS.clear();
         KitchenInput.clear();
         FarmGuide.stop();
         nearby = null;
         lastFeet = null;
         held = false;
         notice = "";
      }
   }

   private static void logout(LoggingOut e) {
      state = null;
      MOTIONS.clear();
      KitchenInput.clear();
      FarmGuide.stop();
      nearby = null;
      lastFeet = null;
      held = false;
      notice = "";
   }

   public interface PanelObserver {
      void drawn(String var1, int var2, int var3, int var4, int var5, int var6, double var7, long var9);
   }
}
