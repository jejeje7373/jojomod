package net.arna.jcraft.client.input;

import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;

public class CrouchKeyBinding implements IJKeyBinding {
   public static final CrouchKeyBinding INSTANCE = new CrouchKeyBinding();
   private final AtomicReference<Object> vanillaCrouch = new AtomicReference<>();
   private final AtomicReference<Object> vanillaSprint = new AtomicReference<>();

   private CrouchKeyBinding() {
   }

   @Override
   public boolean isChangedThisTick() {
      return (this.isPlayerRiding() ? this.getVanillaSprint() : this.getVanillaCrouch()).isChangedThisTick();
   }

   @Override
   public boolean isPressedThisTick() {
      return (this.isPlayerRiding() ? this.getVanillaSprint() : this.getVanillaCrouch()).isPressedThisTick();
   }

   @Override
   public boolean isReleasedThisTick() {
      return (this.isPlayerRiding() ? this.getVanillaSprint() : this.getVanillaCrouch()).isReleasedThisTick();
   }

   @Override
   public boolean isDown() {
      return (this.isPlayerRiding() ? this.getVanillaSprint() : this.getVanillaCrouch()).isDown();
   }

   private boolean isPlayerRiding() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? false : mc.player.getVehicle() != null;
   }

   public TrackedKeyBinding getVanillaCrouch() {
      Object $value = this.vanillaCrouch.get();
      if ($value == null) {
         synchronized (this.vanillaCrouch) {
            $value = this.vanillaCrouch.get();
            if ($value == null) {
               TrackedKeyBinding actualValue = TrackedKeyBinding.wrap(Minecraft.getInstance().options.keyShift);
               $value = actualValue == null ? this.vanillaCrouch : actualValue;
               this.vanillaCrouch.set($value);
            }
         }
      }

      return (TrackedKeyBinding)($value == this.vanillaCrouch ? null : $value);
   }

   public TrackedKeyBinding getVanillaSprint() {
      Object $value = this.vanillaSprint.get();
      if ($value == null) {
         synchronized (this.vanillaSprint) {
            $value = this.vanillaSprint.get();
            if ($value == null) {
               TrackedKeyBinding actualValue = TrackedKeyBinding.wrap(Minecraft.getInstance().options.keySprint);
               $value = actualValue == null ? this.vanillaSprint : actualValue;
               this.vanillaSprint.set($value);
            }
         }
      }

      return (TrackedKeyBinding)($value == this.vanillaSprint ? null : $value);
   }
}
