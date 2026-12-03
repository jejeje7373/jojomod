package net.arna.jcraft.api.component.living;

import java.util.UUID;
import net.arna.jcraft.api.component.JComponent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public interface CommonMiscComponent extends JComponent {
   Vec3 getDesiredVelocity();

   void updateRemoteInputs(int var1, int var2, boolean var3);

   void startDamageTimer();

   boolean isOnDamageTimer();

   UUID getSlavedTo();

   void setSlavedTo(UUID var1);

   LivingEntity getMaster();

   int getStuckKnifeCount();

   void stab();

   int getHoverTime();

   void setHoverTime(int var1);

   boolean getPrevNoGrav();

   void setPrevNoGrav(boolean var1);

   int getArmoredHitTicks();

   void displayArmoredHit();

   float getAttackSpeedMult();

   void setAttackSpeedMult(float var1);

   float getMetallicaIron();

   void setMetallicaIron(float var1);

   float getAerosmithOverheat();

   void setAerosmithOverheat(float var1);
}
