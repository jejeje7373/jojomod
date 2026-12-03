package net.arna.jcraft.common.attack.moves.cream;

import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public abstract class AbstractSurpriseMove<T extends AbstractSurpriseMove<T>> extends AbstractMove<T, CreamEntity> {
   protected Vector3f outPos = new Vector3f();
   protected Vector3f outDir = new Vector3f();

   public AbstractSurpriseMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public void onInitiate(CreamEntity attacker) {
      super.onInitiate(attacker);
      attacker.setFree(true);
      attacker.setFreePos(attacker.getUserOrThrow().position().toVector3f());
   }

   @NonNull
   public Set<LivingEntity> perform(CreamEntity attacker, LivingEntity user) {
      attacker.setCharging(true);
      this.outPos.sub(this.outDir);
      attacker.setPos(new Vec3((double)this.outPos.x(), (double)this.outPos.y(), (double)this.outPos.z()));
      attacker.setFreePos(this.outPos);
      attacker.setVoidTime(this.getWindupPoint());
      attacker.playSound((SoundEvent)JSoundRegistry.IMPACT_5.get(), 1.0F, 0.75F);
      return Set.of();
   }

   public Vector3f getOutPos() {
      return this.outPos;
   }

   public Vector3f getOutDir() {
      return this.outDir;
   }
}
