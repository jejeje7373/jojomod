package com.blockclover.combat.ai;

import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.EnemyFights;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.telemetry.CombatTelemetry;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.FighterBrain;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.HealthCombatActivity;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record McBrain(KitBrain kit, GroupScaling.Encounter scaling) implements FighterBrain {
   @Nullable
   public static McBrain of(Mob mob, FighterDef def, CombatTable.Kit kit, int level, @Nullable UUID owner) {
      boolean beast = mob instanceof CloverBeast;
      if (beast == (def.clips() != null) && (!beast || BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath().equals(def.clips()))) {
         Vec3 home = mob.hasHome() ? Vec3.atBottomCenterOf(mob.getHomePosition()) : mob.position();
         if (beast && !mob.hasHome()) {
            mob.setHomeTo(mob.blockPosition(), (int)def.home().leash());
         }

         return new McBrain(
            new KitBrain(new KitBrain.Setup(new McBody(mob), McArena.of((ServerLevel)mob.level()), def, kit, level, owner, home)),
            new GroupScaling.Encounter(mob, kit.id(), kit.kind())
         );
      } else {
         return null;
      }
   }

   @Override
   public void tick() {
      McBody body = (McBody)this.kit.body;
      LivingEntity fighter = body.entity;
      if (this.kit.targetId() != null
         && fighter.tickCount % 40 == 0
         && ((ServerLevel)fighter.level()).getEntity(this.kit.targetId()) instanceof ServerPlayer current) {
         GroupScaling.contact(fighter, current);
      }

      this.scaling.sample(fighter, this.kit.targetId() != null && !body.yielded());
      this.kit.groupScaling(this.scaling.scale(), this.scaling.ids(), this.scaling.escape());
      this.kit.tick();
      UUID target = this.kit.targetId();
      ServerLevel level = (ServerLevel)fighter.level();
      if (!Objects.equals(body.lastTarget, target) && fighter instanceof Mob mob) {
         UUID previous = body.lastTarget;
         body.lastTarget = target;
         String kitId = Combat.kitOf(mob);
         if (target != null && level.getEntity(target) instanceof LivingEntity foe) {
            if (foe instanceof ServerPlayer participant) {
               PartyLevel.engage(participant, mob);
            }

            FighterEvents.engaged(level, mob, foe, kitId == null ? "" : kitId);
         } else if (previous != null) {
            CombatTelemetry.onFightEnded(mob.getUUID(), "disengaged");
            FighterEvents.disengaged(level, mob, kitId == null ? "" : kitId);
         }
      }

      if (target != null && level.getEntity(target) instanceof ServerPlayer player) {
         HealthCombatActivity.pursued(player);
         if (fighter instanceof Mob mobx) {
            CombatTelemetry.sampleBrainTick(level, mobx, this.kit, player);
         }
      }

      EnemyFights.targets(fighter, target, this.kit.attacking());
      body.syncStance(this.kit.targetId() != null, this.kit.option(), this.kit.punishUntil());
      body.syncPhase(this.kit.shownPhase());
   }

   public void enablePursuit(double chaseRadius) {
      this.kit.enablePursuit(chaseRadius);
      if (this.kit.body instanceof McBody body && body.entity instanceof Mob mob) {
         AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
         double needed = Math.max(48.0, chaseRadius + 16.0);
         if (follow != null && follow.getBaseValue() < needed) {
            follow.setBaseValue(needed);
         }
      }
   }

   public void disablePursuit() {
      this.kit.disablePursuit();
   }

   public void setHome(Vec3 pos) {
      this.kit.setHome(pos);
      if (this.kit.body instanceof McBody body && body.entity instanceof Mob mob) {
         mob.setHomeTo(BlockPos.containing(pos), this.kit.leash());
      }
   }

   public void setGroup(@Nullable String groupId) {
      this.kit.setGroup(groupId);
   }

   public boolean pursue(LivingEntity target, double chaseRadius) {
      this.enablePursuit(chaseRadius);
      return this.engage(target);
   }

   public boolean engage(LivingEntity target) {
      McBody body = (McBody)this.kit.body;
      if (body.entity.level() instanceof ServerLevel level) {
         FightBody foe = McArena.of(level).find(target.getUUID());
         if (foe == null) {
            return false;
         } else {
            this.kit.engage(foe);
            if (body.entity instanceof Mob mob && target.getUUID().equals(this.kit.targetId()) && !Objects.equals(body.lastTarget, target.getUUID())) {
               body.lastTarget = target.getUUID();
               String kitId = Combat.kitOf(mob);
               if (target instanceof ServerPlayer participant) {
                  PartyLevel.engage(participant, mob);
               }

               FighterEvents.engaged(level, mob, target, kitId == null ? "" : kitId);
            }

            return target.getUUID().equals(this.kit.targetId());
         }
      } else {
         return false;
      }
   }

   @Override
   public boolean onHurt(DamageSource source, float amount) {
      this.kit.hurtBy(source.getEntity() instanceof LivingEntity by ? by.getUUID() : null);
      return true;
   }

   @Override
   public void stop() {
      McBody body = (McBody)this.kit.body;
      if (body.lastTarget != null && body.entity instanceof Mob mob && mob.level() instanceof ServerLevel level) {
         body.lastTarget = null;
         CombatTelemetry.onFightEnded(mob.getUUID(), "stopped");
         String kitId = Combat.kitOf(mob);
         FighterEvents.disengaged(level, mob, kitId == null ? "" : kitId);
      }

      this.kit.stop();
      body.clearStance();
   }
}
