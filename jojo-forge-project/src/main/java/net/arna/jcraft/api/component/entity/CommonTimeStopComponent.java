package net.arna.jcraft.api.component.entity;

import net.arna.jcraft.api.component.JComponent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public interface CommonTimeStopComponent extends JComponent {
   int getTicks();

   void setTicks(int var1);

   void addTotalVelocity(Vec3 var1);

   void tick(CallbackInfo var1);
}
