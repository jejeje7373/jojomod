package net.arna.jcraft.client.input;

import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;

public class TrackedKeyBinding implements IJKeyBinding {
   private static final Map<KeyMapping, TrackedKeyBinding> bindings = new HashMap<>();
   private static boolean resetForScreen = false;
   private final KeyMapping parent;
   private boolean changedThisTick;
   private boolean pressedThisTick;
   private boolean releasedThisTick;

   public static void resetValues(boolean clientScreenAssigned) {
      bindings.values().forEach(TrackedKeyBinding::reset);
      if (clientScreenAssigned) {
         bindings.values().stream().filter(TrackedKeyBinding::isDown).forEach(TrackedKeyBinding::markReleased);
         resetForScreen = true;
      } else {
         resetForScreen = false;
      }
   }

   private TrackedKeyBinding(KeyMapping parent) {
      this.parent = parent;
   }

   public static TrackedKeyBinding create(String translationKey, Type type, int code, String category) {
      return wrap(new KeyMapping(translationKey, type, code, category));
   }

   public static TrackedKeyBinding wrap(KeyMapping binding) {
      TrackedKeyBinding trackingBinding = new TrackedKeyBinding(binding);
      bindings.put(binding, trackingBinding);
      return trackingBinding;
   }

   public static void onKeyPressSet(KeyMapping binding, boolean pressed) {
      TrackedKeyBinding trackedBinding = bindings.get(binding);
      if (trackedBinding != null) {
         if (pressed) {
            trackedBinding.markPressed();
         } else {
            trackedBinding.markReleased();
         }
      }
   }

   @Override
   public boolean isDown() {
      return this.parent.isDown();
   }

   private void markPressed() {
      this.changedThisTick = true;
      if (!this.releasedThisTick) {
         this.pressedThisTick = true;
      }
   }

   private void markReleased() {
      this.changedThisTick = true;
      this.pressedThisTick = false;
      this.releasedThisTick = true;
   }

   private void reset() {
      this.changedThisTick = this.pressedThisTick = this.releasedThisTick = false;
   }

   public KeyMapping getParent() {
      return this.parent;
   }

   @Override
   public boolean isChangedThisTick() {
      return this.changedThisTick;
   }

   @Override
   public boolean isPressedThisTick() {
      return this.pressedThisTick;
   }

   @Override
   public boolean isReleasedThisTick() {
      return this.releasedThisTick;
   }
}
