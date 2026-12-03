package net.arna.jcraft.client.input;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.ClientLevel;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;

public class AerialKeyBinding implements IJKeyBinding {
   public static final AerialKeyBinding INSTANCE = new AerialKeyBinding();
   private final AtomicReference<Object> vanillaJump = new AtomicReference<>();
   private boolean wasSpaceHeld = false;
   private boolean wasAirborne = false;
   private boolean updatedThisTick = false;

   private AerialKeyBinding() {
   }

   @Override
   public boolean isChangedThisTick() {
      if (!this.isPlayerRiding()) {
         boolean isAirborne = this.isPlayerAirborne();
         boolean changed = this.wasAirborne != isAirborne;
         if (!this.updatedThisTick) {
            this.updatedThisTick = true;
            this.wasAirborne = isAirborne;
         }

         return changed;
      } else {
         boolean isSpaceHeld = this.isSpaceHeld();
         boolean changed = isSpaceHeld != this.wasSpaceHeld;
         if (!this.updatedThisTick) {
            this.updatedThisTick = true;
            this.wasSpaceHeld = isSpaceHeld;
         }

         return changed;
      }
   }

   @Override
   public boolean isPressedThisTick() {
      return !this.isPlayerRiding() ? this.isPlayerAirborne() && !this.wasAirborne : this.isChangedThisTick() && this.isSpaceHeld();
   }

   @Override
   public boolean isReleasedThisTick() {
      return !this.isPlayerRiding() ? !this.isPlayerAirborne() && this.wasAirborne : this.isChangedThisTick() && !this.isSpaceHeld();
   }

   @Override
   public boolean isDown() {
      return !this.isPlayerRiding() ? this.isPlayerAirborne() : this.isSpaceHeld();
   }

   private boolean isPlayerRiding() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? false : mc.player.getVehicle() != null;
   }

   private boolean isSpaceHeld() {
      return this.getVanillaJump().isDown();
   }

   private boolean isPlayerAirborne() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? false : !mc.player.onGround();
   }

   private void reset() {
      this.updatedThisTick = false;
   }

   public TrackedKeyBinding getVanillaJump() {
      Object $value = this.vanillaJump.get();
      if ($value == null) {
         synchronized (this.vanillaJump) {
            $value = this.vanillaJump.get();
            if ($value == null) {
               TrackedKeyBinding actualValue = TrackedKeyBinding.wrap(Minecraft.getInstance().options.keyJump);
               $value = actualValue == null ? this.vanillaJump : actualValue;
               this.vanillaJump.set($value);
            }
         }
      }

      return (TrackedKeyBinding)($value == this.vanillaJump ? null : $value);
   }

   static {
      ClientTickEvent.CLIENT_LEVEL_PRE.register((ClientLevel)l -> INSTANCE.reset());
   }
}
