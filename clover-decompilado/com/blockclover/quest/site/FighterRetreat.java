package com.blockclover.quest.site;

import com.blockclover.combat.FighterKits;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.FighterBrain;
import com.blockclover.quest.people.NpcExit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class FighterRetreat implements FighterBrain {
   private final Mob fighter;
   private final Vec3 start;
   private final Vec3 away;
   private int age;

   private FighterRetreat(Mob fighter, Vec3 from) {
      this.fighter = fighter;
      this.start = fighter.position();
      Vec3 direction = this.start.subtract(from).multiply(1.0, 0.0, 1.0);
      this.away = direction.lengthSqr() > 0.001 ? direction.normalize() : Vec3.directionFromRotation(0.0F, fighter.getYRot());
   }

   static void begin(Mob fighter, CloverFighter body, Vec3 from) {
      FighterKits.yieldFight(fighter);
      body.setBrain(new FighterRetreat(fighter, from));
      fighter.setTarget(null);
   }

   @Override
   public void tick() {
      if (++this.age < 100 && !(this.fighter.distanceToSqr(this.start) >= 196.0)) {
         if (this.age == 1 || this.age % 12 == 0 && this.fighter.getNavigation().isDone()) {
            for (float angle : new float[]{0.0F, 0.7F, -0.7F, 1.4F, -1.4F}) {
               Vec3 exit = SiteGround.near((ServerLevel)this.fighter.level(), this.fighter.position().add(this.away.yRot(angle).scale(15.0)), 3);
               if (exit != null && this.fighter.getNavigation().moveTo(exit.x, exit.y, exit.z, 1.45)) {
                  break;
               }
            }
         }
      } else {
         NpcExit.begin(this.fighter);
      }
   }

   @Override
   public boolean onHurt(DamageSource source, float amount) {
      return false;
   }

   @Override
   public void stop() {
      this.fighter.getNavigation().stop();
   }
}
