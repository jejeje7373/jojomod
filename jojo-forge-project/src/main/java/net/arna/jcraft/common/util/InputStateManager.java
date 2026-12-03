package net.arna.jcraft.common.util;

public class InputStateManager {
   public InputMap heldInputs = new InputMap();
   public boolean forward;
   public boolean backward;
   public boolean left;
   public boolean right;
   public boolean dashing;
   public boolean jumping;
   public boolean sneaking;

   public int calcForward() {
      int forward = 0;
      if (this.forward) {
         forward++;
      }

      if (this.backward) {
         forward--;
      }

      return forward;
   }

   public int calcSide() {
      int side = 0;
      if (this.left) {
         side++;
      }

      if (this.right) {
         side--;
      }

      return side;
   }

   public void copyFrom(InputStateManager other) {
      this.heldInputs = (InputMap)other.heldInputs.cloneOf();
      this.forward = other.forward;
      this.backward = other.backward;
      this.left = other.left;
      this.right = other.right;
      this.dashing = other.dashing;
      this.jumping = other.jumping;
      this.sneaking = other.sneaking;
   }
}
