package net.arna.jcraft.api.component.entity;

import net.arna.jcraft.api.component.JComponent;
import net.minecraft.world.entity.Entity;

public interface CommonGrabComponent extends JComponent {
   void startGrab(Entity var1, int var2, double var3, double var5);

   void startGrab(Entity var1, int var2, double var3);

   void endGrab();

   int getDuration();

   Entity getAttacker();

   Entity getGrabbed();
}
