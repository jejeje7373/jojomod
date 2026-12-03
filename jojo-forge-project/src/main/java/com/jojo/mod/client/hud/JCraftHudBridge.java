package com.jojo.mod.client.hud;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.network.C2SStandGuardPacket;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.client.input.IJKeyBinding;
import net.arna.jcraft.client.input.TrackedKeyBinding;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class JCraftHudBridge {
   private static final JCraftHudBridge.JCraftSlot[] ALL_SLOTS = new JCraftHudBridge.JCraftSlot[]{
      new JCraftHudBridge.JCraftSlot(0, "jcraft_utility", "Utility", "utility", MoveClass.UTILITY, CooldownType.UTILITY, CooldownType.UTILITY),
      new JCraftHudBridge.JCraftSlot(1, "jcraft_special1", "Special 1", "special1", MoveClass.SPECIAL1, CooldownType.STAND_SP1, CooldownType.SPECIAL1),
      new JCraftHudBridge.JCraftSlot(2, "jcraft_barrage", "Barrage", "barrage", MoveClass.BARRAGE, CooldownType.STAND_BARRAGE, CooldownType.BARRAGE),
      new JCraftHudBridge.JCraftSlot(3, "jcraft_special2", "Special 2", "special2", MoveClass.SPECIAL2, CooldownType.STAND_SP2, CooldownType.SPECIAL2),
      new JCraftHudBridge.JCraftSlot(4, "jcraft_ult", "Ultimate", "ult", MoveClass.ULTIMATE, CooldownType.STAND_ULTIMATE, CooldownType.ULTIMATE),
      new JCraftHudBridge.JCraftSlot(5, "jcraft_heavy", "Heavy", "heavy", MoveClass.HEAVY, CooldownType.STAND_HEAVY, CooldownType.HEAVY),
      new JCraftHudBridge.JCraftSlot(6, "jcraft_special3", "Special 3", "special3", MoveClass.SPECIAL3, CooldownType.STAND_SP3, CooldownType.SPECIAL3)
   };
   private static final CombatHudSlot[] DEFAULT_SIX_SLOTS = new CombatHudSlot[]{
      ALL_SLOTS[0], ALL_SLOTS[1], ALL_SLOTS[2], ALL_SLOTS[3], ALL_SLOTS[4], ALL_SLOTS[5]
   };
   private static boolean jcraftGuardWasDown;
   private static boolean keysSynced;
   private static Map<IJKeyBinding, MoveInputType> cachedWrappedBindings;

   private JCraftHudBridge() {
   }

   public static Map<IJKeyBinding, MoveInputType> wrapBindings(Map<IJKeyBinding, MoveInputType> var0) {
      if (cachedWrappedBindings != null) {
         return cachedWrappedBindings;
      } else {
         try {
            LinkedHashMap var1 = new LinkedHashMap();
            if (var0 != null) {
               var1.putAll(var0);
            }

            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SKILL_1), MoveInputType.UTILITY);
            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SKILL_2), MoveInputType.SPECIAL1);
            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SKILL_3), MoveInputType.BARRAGE);
            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SKILL_4), MoveInputType.SPECIAL2);
            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SKILL_5), MoveInputType.ULTIMATE);
            var1.put(TrackedKeyBinding.wrap(ModKeyMappings.POWER_SPECIAL), MoveInputType.SPECIAL3);
            cachedWrappedBindings = var1;
            return var1;
         } catch (Throwable var2) {
            return var0;
         }
      }
   }

   private static void syncKeyMappingsOnce() {
      if (!keysSynced) {
         keysSynced = true;

         try {
            JCraftClient.getBindings();
            boolean var0 = false;
            TrackedKeyBinding[] var1 = new TrackedKeyBinding[]{
               JCraftClient.STAND_SUMMON_KEY,
               JCraftClient.UTILITY_KEY,
               JCraftClient.SPECIAL1_KEY,
               JCraftClient.BARRAGE_KEY,
               JCraftClient.SPECIAL2_KEY,
               JCraftClient.ULT_KEY,
               JCraftClient.SPECIAL3_KEY
            };

            for (TrackedKeyBinding var5 : var1) {
               if (var5 != null && var5.getParent() != null && !var5.getParent().isDefault()) {
                  var5.getParent().setKey(InputConstants.UNKNOWN);
                  var0 = true;
               }
            }

            if (JCraftClient.HEAVY_KEY != null && JCraftClient.HEAVY_KEY.getParent() != null) {
               String var7 = JCraftClient.HEAVY_KEY.getParent().saveString();
               if ("key.keyboard.r".equals(var7) || "key.keyboard.b".equals(var7)) {
                  JCraftClient.HEAVY_KEY.getParent().setKey(Type.KEYSYM.getOrCreate(72));
                  var0 = true;
               }
            }

            if (var0) {
               KeyMapping.resetMapping();
            }
         } catch (Throwable var6) {
         }
      }
   }

   public static void clientTick() {
      try {
         syncKeyMappingsOnce();
         Minecraft var0 = Minecraft.getInstance();
         LocalPlayer var1 = var0.player;
         if (var1 == null || StandClientState.hasLocalStand()) {
            if (jcraftGuardWasDown) {
               jcraftGuardWasDown = false;
               ModNetwork.sendToServer(new C2SStandGuardPacket(false));
            }

            return;
         }

         boolean var2 = JUtils.getStand(var1) != null;
         boolean var3 = var2 && var0.screen == null && ModKeyMappings.STAND_GUARD.isDown();
         if (var3 != jcraftGuardWasDown) {
            jcraftGuardWasDown = var3;
            ModNetwork.sendToServer(new C2SStandGuardPacket(var3));
         }

         if (isJCraftHudActive()) {
            drainClicks(ModKeyMappings.POWER_SKILL_1);
            drainClicks(ModKeyMappings.POWER_SKILL_2);
            drainClicks(ModKeyMappings.POWER_SKILL_3);
            drainClicks(ModKeyMappings.POWER_SKILL_4);
            drainClicks(ModKeyMappings.POWER_SKILL_5);
            drainClicks(ModKeyMappings.POWER_SPECIAL);
         }
      } catch (Throwable var4) {
      }
   }

   private static void drainClicks(KeyMapping var0) {
      if (var0 != null) {
         while (var0.consumeClick()) {
         }
      }
   }

   public static boolean hasJCraftPower() {
      try {
         LocalPlayer var0 = Minecraft.getInstance().player;
         if (var0 == null) {
            return false;
         } else if (JUtils.getStand(var0) != null) {
            return true;
         } else {
            StandType var1 = JComponentPlatformUtils.getStandComponent(var0).getType();
            return !StandTypeUtil.isNone(var1) ? true : JUtils.getSpec(var0) != null;
         }
      } catch (Throwable var2) {
         return false;
      }
   }

   private static boolean isHoldingSteelBall(LocalPlayer var0) {
      try {
         return var0.getMainHandItem().getItem() == ModItems.STEEL_BALL.get() || var0.getOffhandItem().getItem() == ModItems.STEEL_BALL.get();
      } catch (Throwable var2) {
         return false;
      }
   }

   public static boolean isJCraftHudActive() {
      try {
         if (StandClientState.hasLocalStand()) {
            return false;
         } else {
            LocalPlayer var0 = Minecraft.getInstance().player;
            if (var0 == null) {
               return false;
            } else {
               boolean var1 = SpinClientData.isSpinUser() && isHoldingSteelBall(var0);
               if (JUtils.getStand(var0) != null) {
                  return !var1;
               } else if (!VampireClientData.isCombatMode()) {
                  return false;
               } else {
                  StandType var2 = JComponentPlatformUtils.getStandComponent(var0).getType();
                  if (!StandTypeUtil.isNone(var2)) {
                     return !var1;
                  } else {
                     return JUtils.getSpec(var0) == null ? false : !var1 && !VampireClientData.isVampire();
                  }
               }
            }
         }
      } catch (Throwable var3) {
         return false;
      }
   }

   public static CombatHudSlot[] getSlots() {
      try {
         LocalPlayer var0 = Minecraft.getInstance().player;
         if (var0 == null) {
            return DEFAULT_SIX_SLOTS;
         }

         StandEntity var1 = JUtils.getStand(var0);
         if (var1 != null) {
            List<CombatHudSlot> var6 = filterSlotsForAttacker(var1);
            if (!var6.isEmpty()) {
               return var6.toArray(new CombatHudSlot[0]);
            }

            return DEFAULT_SIX_SLOTS;
         }

         StandType var2 = JComponentPlatformUtils.getStandComponent(var0).getType();
         if (!StandTypeUtil.isNone(var2)) {
            return DEFAULT_SIX_SLOTS;
         }

         JSpec var3 = JUtils.getSpec(var0);
         if (var3 != null) {
            List<CombatHudSlot> var4 = filterSlotsForAttacker(var3);
            if (!var4.isEmpty()) {
               return var4.toArray(new CombatHudSlot[0]);
            }
         }
      } catch (Throwable var5) {
      }

      return DEFAULT_SIX_SLOTS;
   }

   private static List<CombatHudSlot> filterSlotsForAttacker(IAttacker<?, ?> var0) {
      ArrayList var1 = new ArrayList(ALL_SLOTS.length);
      MoveMap var2 = var0.getMoveMap();
      if (var2 == null) {
         return var1;
      } else {
         for (JCraftHudBridge.JCraftSlot var6 : ALL_SLOTS) {
            Collection var7 = var2.getEntries(var6.moveClass);
            if (var7 != null && !var7.isEmpty()) {
               var1.add(var6);
            }
         }

         return var1;
      }
   }

   private static MoveMap.Entry<?, ?> findEntry(IAttacker var0, MoveClass var1, boolean var2, boolean var3) {
      MoveMap var4 = var0.getMoveMap();
      if (var4 == null) {
         return null;
      } else {
         MoveMap.Entry var5 = var4.getFirstValidEntry(var1, var0, var2, var3);
         if (var5 == null) {
            var5 = var4.getFirstValidEntry(var1, var0, false, false);
         }

         if (var5 == null) {
            Collection var6 = var4.getEntries(var1);
            if (var6 != null && !var6.isEmpty()) {
               var5 = (MoveMap.Entry)var6.iterator().next();
            }
         }

         return var5;
      }
   }

   static Component resolveMoveName(JCraftHudBridge.JCraftSlot var0) {
      try {
         LocalPlayer var1 = Minecraft.getInstance().player;
         if (var1 != null) {
            boolean var2 = var1.isShiftKeyDown();
            boolean var3 = !var1.onGround();
            StandEntity var4 = JUtils.getStand(var1);
            Object var5 = var4;
            if (var4 == null && StandTypeUtil.isNone(JComponentPlatformUtils.getStandComponent(var1).getType())) {
               var5 = JUtils.getSpec(var1);
            }

            if (var5 != null) {
               MoveMap.Entry var6 = findEntry((IAttacker)var5, var0.moveClass, var2, var3);
               if (var6 != null && var6.getMove() != null) {
                  Component var7 = var6.getMove().getName();
                  if (var7 != null && !var7.getString().isEmpty()) {
                     return var7;
                  }
               }
            }
         }
      } catch (Throwable var8) {
      }

      return Component.literal(var0.defaultName);
   }

   static ResourceLocation resolveIcon(JCraftHudBridge.JCraftSlot var0) {
      try {
         LocalPlayer var1 = Minecraft.getInstance().player;
         if (var1 != null) {
            StandType var2 = JComponentPlatformUtils.getStandComponent(var1).getType();
            if (!StandTypeUtil.isNone(var2) && var2.getId() != null) {
               return new ResourceLocation(var2.getId().getNamespace(), "textures/gui/ability_icons/" + var2.getId().getPath() + "/" + var0.iconKey + ".png");
            }

            JSpec var3 = JUtils.getSpec(var1);
            if (var3 != null && var3.getType() != null && var3.getType().getId() != null) {
               return new ResourceLocation("jcraft", "textures/gui/specs/" + var3.getType().getId().getPath() + "/" + var0.iconKey + ".png");
            }
         }
      } catch (Throwable var4) {
      }

      return new ResourceLocation("jcraft", "textures/gui/ability_icons/none.png");
   }

   public static float getPressPhase(int var0, float var1) {
      int var2 = Mth.clamp(var0, 0, ALL_SLOTS.length - 1);
      return ALL_SLOTS[var2].isKeyDown() ? 1.0F : -1.0F;
   }

   public static float getCooldownRemainingTicks(int var0, float var1) {
      try {
         LocalPlayer var2 = Minecraft.getInstance().player;
         if (var2 == null) {
            return 0.0F;
         } else {
            JCraftHudBridge.JCraftSlot var3 = ALL_SLOTS[Mth.clamp(var0, 0, ALL_SLOTS.length - 1)];
            boolean var4 = JUtils.getStand(var2) != null || !StandTypeUtil.isNone(JComponentPlatformUtils.getStandComponent(var2).getType());
            CooldownType var5 = var4 ? var3.standCooldown : var3.specCooldown;
            CommonCooldownsComponent var6 = JComponentPlatformUtils.getCooldowns(var2);
            int var7 = var6.getCooldown(var5);
            return var7 <= 0 ? 0.0F : Math.max(0.0F, (float)var7 - Mth.clamp(var1, 0.0F, 1.0F));
         }
      } catch (Throwable var8) {
         return 0.0F;
      }
   }

   public static float getCooldownProgress(int var0, float var1) {
      try {
         LocalPlayer var2 = Minecraft.getInstance().player;
         if (var2 == null) {
            return 1.0F;
         } else {
            JCraftHudBridge.JCraftSlot var3 = ALL_SLOTS[Mth.clamp(var0, 0, ALL_SLOTS.length - 1)];
            boolean var4 = JUtils.getStand(var2) != null || !StandTypeUtil.isNone(JComponentPlatformUtils.getStandComponent(var2).getType());
            CooldownType var5 = var4 ? var3.standCooldown : var3.specCooldown;
            CommonCooldownsComponent var6 = JComponentPlatformUtils.getCooldowns(var2);
            int var7 = var6.getCooldown(var5);
            if (var7 <= 0) {
               return 1.0F;
            } else {
               int var8 = Math.max(var7, var6.getInitialDuration(var5));
               float var9 = Math.max(0.0F, (float)var7 - Mth.clamp(var1, 0.0F, 1.0F));
               return Mth.clamp(1.0F - var9 / (float)Math.max(1, var8), 0.0F, 1.0F);
            }
         }
      } catch (Throwable var10) {
         return 1.0F;
      }
   }

   public static boolean renderIconIfPresent(Minecraft var0, GuiGraphics var1, ResourceLocation var2, int var3, int var4, int var5) {
      if (var2 != null && !var0.getResourceManager().getResource(var2).isEmpty()) {
         float var6 = (float)Mth.clamp(var5, 0, 255) / 255.0F;
         RenderSystem.enableBlend();
         RenderSystem.defaultBlendFunc();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, var6);
         if ("jcraft".equals(var2.getNamespace())) {
            var1.pose().pushPose();
            var1.pose().translate((double)((float)var3), (double)((float)var4), 0.0);
            var1.pose().scale(0.5F, 0.5F, 1.0F);
            var1.blit(var2, 0, 0, 0.0F, 0.0F, 18, 18, 18, 18);
            var1.pose().popPose();
         } else {
            var1.blit(var2, var3, var4, 0.0F, 0.0F, 9, 9, 9, 9);
         }

         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         return true;
      } else {
         return false;
      }
   }

   private static final class JCraftSlot implements CombatHudSlot {
      private final int index;
      private final String id;
      private final String defaultName;
      private final String iconKey;
      private final MoveClass moveClass;
      private final CooldownType standCooldown;
      private final CooldownType specCooldown;

      private JCraftSlot(int var1, String var2, String var3, String var4, MoveClass var5, CooldownType var6, CooldownType var7) {
         this.index = var1;
         this.id = var2;
         this.defaultName = var3;
         this.iconKey = var4;
         this.moveClass = var5;
         this.standCooldown = var6;
         this.specCooldown = var7;
      }

      private KeyMapping getKeyMapping() {
         return switch (this.index) {
            case 0 -> ModKeyMappings.POWER_SKILL_1;
            case 1 -> ModKeyMappings.POWER_SKILL_2;
            case 2 -> ModKeyMappings.POWER_SKILL_3;
            case 3 -> ModKeyMappings.POWER_SKILL_4;
            case 4 -> ModKeyMappings.POWER_SKILL_5;
            case 5 -> JCraftClient.HEAVY_KEY.getParent();
            case 6 -> ModKeyMappings.POWER_SPECIAL;
            default -> null;
         };
      }

      @Override
      public int slotIndex() {
         return this.index;
      }

      public String id() {
         return this.id;
      }

      @Override
      public Component displayName() {
         return JCraftHudBridge.resolveMoveName(this);
      }

      @Override
      public ResourceLocation icon() {
         return JCraftHudBridge.resolveIcon(this);
      }

      @Override
      public String keyLabel() {
         KeyMapping var1 = this.getKeyMapping();
         return var1 == null ? "" : var1.getTranslatedKeyMessage().getString();
      }

      @Override
      public boolean isKeyDown() {
         KeyMapping var1 = this.getKeyMapping();
         return var1 != null && var1.isDown();
      }
   }
}
