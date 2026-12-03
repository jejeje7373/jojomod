package net.arna.jcraft.api.component.entity;

import java.util.List;
import net.arna.jcraft.common.gravity.RotationAnimation;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.minecraft.core.Direction;

public interface CommonGravityComponent {
   void onGravityChanged(Direction var1, Direction var2, RotationParameters var3, boolean var4);

   void updateGravity(RotationParameters var1, boolean var2);

   Direction getGravityDirection();

   Direction getPrevGravityDirection();

   Direction getDefaultGravityDirection();

   Direction getActualGravityDirection();

   List<Gravity> getGravity();

   boolean getInvertGravity();

   RotationAnimation getGravityAnimation();

   void setGravity(List<Gravity> var1, boolean var2);

   void invertGravity(boolean var1, RotationParameters var2, boolean var3);

   void setDefaultGravityDirection(Direction var1, RotationParameters var2, boolean var3);

   void addGravity(Gravity var1, boolean var2);

   void clearGravity(RotationParameters var1, boolean var2);
}
