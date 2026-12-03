package net.arna.jcraft.api.component.living;

public interface CommonGravityShiftComponent {
   void startRadial();

   void startDirectional(int var1);

   void swapRadialType();

   boolean isActive();

   void stop();
}
