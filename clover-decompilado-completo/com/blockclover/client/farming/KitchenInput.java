package com.blockclover.client.farming;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.network.KitchenCookPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent.Key;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class KitchenInput {
   @Nullable
   static KitchenInput.GuideObserver guideObserver;
   private static final int CANCEL_TICKS = 20;
   private static final int RESEND = 5;
   private static final int HIT_SPACING = 5;
   private static boolean list;
   private static boolean sneaking;
   private static int selected;
   private static int sneak;
   private static String hint = "";
   private static long hintUntil;
   private static long screenTick = -10L;
   private static long sentAt = -10L;
   private static long hitAt = -10L;
   private static int pressed = -1;
   private static boolean holding;

   public static void observeGuide(@Nullable KitchenInput.GuideObserver observer) {
      guideObserver = observer;
   }

   private KitchenInput() {
   }

   public static boolean list() {
      return list;
   }

   public static String selected() {
      return dishes().get(selected);
   }

   private static List<String> dishes() {
      return new ArrayList<>(FarmCatalog.recipes().keySet());
   }

   @Nullable
   static KitchenPlan plan() {
      KitchenCookPayload own = KitchenCooks.own();
      return own == null ? null : KitchenPlan.plans().get(own.recipe());
   }

   static KitchenPlan.KitchenStep step() {
      return plan().steps().get(KitchenCooks.own().index());
   }

   static float cancelling() {
      return sneak / 20.0F;
   }

   static String hint(long now) {
      return now < hintUntil ? hint : "";
   }

   static void open() {
      list = true;
      sneaking = true;
   }

   static void clear() {
      list = false;
      sneak = 0;
      pressed = -1;
      holding = false;
      KitchenCooks.clear();
      hitAt = -10L;
      sentAt = -10L;
      screenTick = -10L;
      hintUntil = 0L;
   }

   static void closed() {
      list = false;
   }

   private static boolean suspended(Minecraft mc) {
      return mc.gui.screen() != null || QuestHud.talking() || mc.player == null || mc.level == null || mc.level.getGameTime() - screenTick <= 1L;
   }

   static void tick(Minecraft mc) {
      long now = mc.level.getGameTime();
      KitchenCookPayload own = KitchenCooks.own();
      KitchenPlan plan = plan();
      boolean busy = mc.gui.screen() != null || QuestHud.talking();
      if (busy) {
         screenTick = now;
      }

      boolean shift = !busy && mc.options.keyShift.isDown();
      if (!shift) {
         sneaking = false;
      }

      if (list && (own != null || shift && !sneaking)) {
         list = false;
         if (own == null) {
            ClientFarming.send("close", "", -1);
         }

         sneaking = true;
      }

      if (plan == null) {
         sneak = 0;
         pressed = -1;
         holding = false;
         KitchenCooks.aim("", "");
      } else {
         KitchenPlan.KitchenStep step = step();
         String wanted = step.kind() == KitchenPlan.Kind.WAIT ? "" : step.part();
         String aimed = busy ? null : FarmSites.kitchen(mc.player, CloverShoulderAim.ray(mc.player), wanted);
         KitchenCooks.aim(aimed == null ? "" : aimed, wanted);
         if (aimed != null) {
            CloverShoulderAim.used(mc.player);
         }

         boolean down = mc.options.keyUse.isDown() || ClientFarming.gesture(mc) && mc.options.keySwapOffhand.isDown();
         if (!down) {
            pressed = -1;
         }

         boolean turn = step.kind() == KitchenPlan.Kind.HOLD && down && pressed == own.index() && step.part().equals(aimed);
         if (turn && own.hold() < 0L && now - sentAt >= 5L) {
            act((byte)1, step.part(), own.index());
            sentAt = now;
         } else if (!turn && own.hold() >= 0L && (holding || now - sentAt >= 5L)) {
            act((byte)2, step.part(), own.index());
            sentAt = now;
         }

         holding = turn;
         sneak = shift && !sneaking ? sneak + 1 : 0;
         if (sneak >= 20) {
            act((byte)3, "", own.index());
            sneak = 0;
            sneaking = true;
         }
      }
   }

   static boolean claims() {
      return KitchenCooks.own() != null && plan() != null && (!KitchenCooks.aimed().isEmpty() || pressed == KitchenCooks.own().index());
   }

   static void press(Minecraft mc) {
      KitchenCookPayload own = KitchenCooks.own();
      KitchenPlan.KitchenStep step = step();
      String aimed = KitchenCooks.aimed();
      if (!aimed.isEmpty()) {
         long now = mc.level.getGameTime();
         if (step.kind() != KitchenPlan.Kind.WAIT && aimed.equals(step.part())) {
            pressed = own.index();
            if (step.kind() == KitchenPlan.Kind.HOLD) {
               sentAt = now - 5L;
            } else if (step.kind() != KitchenPlan.Kind.HIT || now - hitAt >= 5L) {
               hitAt = now;
               act((byte)0, aimed, own.index());
            }
         } else {
            KitchenCooks.shake(aimed, now);
            hint = step.kind() == KitchenPlan.Kind.WAIT ? "early" : "wrong";
            hintUntil = now + 30L;
            Vec3 at = KitchenParts.PARTS.get(aimed).anchor();
            BuiltInRegistries.SOUND_EVENT
               .getOptional(BlockClover.id("farm_pat"))
               .ifPresent(sound -> mc.level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, 0.25F, 0.8F, false));
         }
      }
   }

   static void begin() {
      ClientFarming.send("cook", selected(), -1);
   }

   static void act(byte act, String part, int index) {
      ClientPacketDistributor.sendToServer(new KitchenActPayload(act, part, index), new CustomPacketPayload[0]);
   }

   private static void move(int by) {
      selected = Math.floorMod(selected + by, dishes().size());
   }

   static void scroll(MouseScrollingEvent e) {
      if (list && !suspended(Minecraft.getInstance())) {
         e.setCanceled(true);
         int wheel = e.getAccumulatedScrollY() != 0 ? e.getAccumulatedScrollY() : -e.getAccumulatedScrollX();
         if (wheel != 0) {
            move(-Integer.signum(wheel));
         }
      }
   }

   static void key(Key e) {
      if (list && e.getAction() != 0 && !suspended(Minecraft.getInstance())) {
         switch (e.getKey()) {
            case 257:
            case 335:
               if (e.getAction() == 1) {
                  begin();
               }
               break;
            case 264:
               move(1);
               break;
            case 265:
               move(-1);
         }
      }
   }

   public interface GuideObserver {
      void drawn(KitchenGuidance.Guide var1, boolean var2, int var3, int var4, float var5);
   }
}
