package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.quest.site.SiteGround;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class RevchiLaneEdgeProbe {
   static final int START = 80;
   static final int END = 400;
   private final ServerPlayer owner;
   private final Mob boss;
   private final Vec3 site;
   private double startRadius;
   private double closestRadius;
   private double outerRadius;
   private double inwardTravel;
   private double lastHealth;
   private double restoredWhileContested;
   private int firstOwner = -1;
   private int firstAttack = -1;
   private int ownerTicks;
   private int samples;

   RevchiLaneEdgeProbe(ServerPlayer owner, Mob boss, Vec3 site) {
      this.owner = owner;
      this.boss = boss;
      this.site = site;
   }

   void place() {
      ServerLevel level = this.owner.level();

      for (int bearing = 0; bearing < 16; bearing++) {
         double angle = bearing * Math.PI / 8.0;
         Vec3 direction = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
         Vec3 playerAt = SiteGround.near(level, this.site.add(direction.scale(35.5)), 2);
         Vec3 bossAt = SiteGround.near(level, this.site.add(direction.scale(38.0)), 2);
         if (playerAt != null
            && bossAt != null
            && !(playerAt.distanceTo(bossAt) < 1.8)
            && !(playerAt.distanceTo(bossAt) > 4.0)
            && !(playerAt.subtract(this.site).horizontalDistance() <= 34.0)
            && !(bossAt.subtract(this.site).horizontalDistance() < 36.0)
            && SpellClip.clear(level, playerAt.add(0.0, 1.5, 0.0), bossAt.add(0.0, 1.5, 0.0), this.owner)) {
            this.boss.snapTo(bossAt.x, bossAt.y, bossAt.z, this.boss.getYRot(), this.boss.getXRot());
            this.boss.getNavigation().stop();
            this.boss.setDeltaMovement(Vec3.ZERO);
            this.owner.teleportTo(level, playerAt.x, playerAt.y, playerAt.z, Set.of(), this.owner.getYRot(), 0.0F, true);
            this.owner.setDeltaMovement(Vec3.ZERO);
            this.boss.setHealth(80.0F);
            this.lastHealth = this.boss.getHealth();
            this.startRadius = this.closestRadius = this.outerRadius = bossAt.subtract(this.site).horizontalDistance();
            return;
         }
      }

      throw new IllegalStateException("No safe visible pair of real lane positions at the observed boundary");
   }

   void observe(int ticks, KitBrain.View v) {
      int elapsed = ticks - 80;
      if (elapsed > 0) {
         this.samples++;
         if (this.owner.getUUID().equals(v.target())) {
            if (this.firstOwner < 0) {
               this.firstOwner = elapsed;
            }

            this.ownerTicks++;
            if (this.firstAttack < 0 && Set.of("bind", "viper", "viper_after", "kick", "escape_interrupts").contains(v.option())) {
               this.firstAttack = elapsed;
            }
         }

         double radius = this.boss.position().subtract(this.site).horizontalDistance();
         this.outerRadius = Math.max(this.outerRadius, radius);
         this.inwardTravel = Math.max(this.inwardTravel, this.outerRadius - radius);
         this.closestRadius = Math.min(this.closestRadius, radius);
         double health = this.boss.getHealth();
         if (this.owner.distanceTo(this.boss) < 8.0F && this.boss.hasLineOfSight(this.owner)) {
            this.restoredWhileContested = this.restoredWhileContested + Math.max(0.0, health - this.lastHealth);
         }

         this.lastHealth = health;
      }
   }

   boolean passed() {
      return this.firstOwner > 0
         && this.firstOwner <= 60
         && this.firstAttack > 0
         && this.firstAttack <= 160
         && this.ownerTicks * 2 >= this.samples
         && this.restoredWhileContested < 0.01
         && this.outerRadius < 48.0
         && this.inwardTravel >= 1.0;
   }

   Map<String, Object> report() {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("stagedAtTick", 80);
      out.put("bossStartRadius", this.startRadius);
      out.put("closestBossRadius", this.closestRadius);
      out.put("outermostBossRadius", this.outerRadius);
      out.put("greatestInwardTravelFromOuterPoint", this.inwardTravel);
      out.put("firstOwnerTickAfterPlacement", this.firstOwner);
      out.put("firstOffensiveOptionTickAfterPlacement", this.firstAttack);
      out.put("ownerTargetTicks", this.ownerTicks);
      out.put("samples", this.samples);
      out.put("healthRestoredWhileCloseAndVisible", this.restoredWhileContested);
      out.put("passed", this.passed());
      return out;
   }
}
