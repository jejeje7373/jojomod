package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.spell.CrimsonMeteorSpell;
import com.blockclover.relic.spell.FallingBellSpell;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class HideoutPressureQa {
   static final boolean ENABLED = "pressure".equals(System.getProperty("blockclover.qa.variant"));
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final boolean kiln;
   private final Function<ServerPlayer, LivingEntity> boss;
   private final String move;
   private TellPayload warning;
   private float health;
   private long clearAt;
   private String runId;

   HideoutPressureQa(String room, Function<ServerPlayer, LivingEntity> boss) {
      this.kiln = "kiln_heart".equals(room);
      this.boss = boss;
      this.move = this.kiln ? "scroll_crimson_meteor" : "scroll_falling_bell";
   }

   void start(ServerPlayer p) {
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(20);
      p.setInvulnerable(false);
      p.teleportTo(
         p.level(), this.kiln ? 168.5 : -231.5, this.kiln ? 83.0 : 126.0, this.kiln ? 315.5 : -238.5, Set.of(), this.kiln ? 0.0F : 180.0F, 12.0F, true
      );
      if (this.runId == null) {
         this.runId = RelicRunService.runOf(p.getUUID());
      }
   }

   void build(ClientAudit.Script s) {
      this.attack(s, true);
      s.action("repeat_" + this.move, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Mob caster = (Mob)this.boss.apply(p);
         FighterKits.interruptAttack(caster);
         CloverCastService.finishRelic(caster);
         caster.setNoAi(true);
         this.start(p);
         HageQa.result(s, "stationary_control_cast", CloverCastService.tryCastNpc(caster, this.move, p::position), this.move);
         return null;
      }));
      this.attack(s, false);
      this.displace(s, true);
      this.displace(s, false);
      if (this.kiln) {
         this.pools(s);
      }
   }

   private void pools(ClientAudit.Script s) {
      s.action("place_slag_pools", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Mob caster = (Mob)this.boss.apply(p);
         FighterKits.interruptAttack(caster);
         caster.setNoAi(true);
         Vec3 ground = p.position().add(0.0, 0.0, 4.0);
         HageQa.result(s, "pools_cast", CloverCastService.tryCastNpc(caster, "kiln_slag_pools", () -> ground), "kiln_slag_pools");
         return null;
      }));
      s.waitFor("three_pool_warnings", GAME, 0.0F, 3.0F, mc -> this.poolsVisible(mc));
      s.capture("slag_pools", GAME, 0.4F);
      s.check("three_pools_still_visible", GAME, 1.0F, mc -> this.poolsVisible(mc));
      s.action("restore_kiln_ai", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ((Mob)this.boss.apply(p)).setNoAi(false);
         return null;
      }));
   }

   private boolean poolsVisible(Minecraft mc) {
      int id = onServer(mc, p -> this.boss.apply(p).getId());
      return ClientTells.auditCircles(id, mc.level.getGameTime(), 60) == 3L;
   }

   private void attack(ClientAudit.Script s, boolean dodge) {
      String tag = this.move + (dodge ? "_sprint" : "_stand");
      s.waitFor(
         tag + "_warned",
         GAME,
         0.0F,
         12.0F,
         mc -> {
            TellPayload tell = onServer(
               mc,
               p -> {
                  LivingEntity caster = this.boss.apply(p);
                  CloverCastService.Running cast = CloverCastService.casting(caster);
                  TellPayload mark = Tells.active(caster);
                  if (cast != null
                     && this.move.equals(cast.moveId())
                     && mark != null
                     && !mark.moving()
                     && mark.shape().kind() == TellShape.Kind.CIRCLE
                     && mark.shape().hits(p.getBoundingBox())
                     && mark.shape().radius() == (this.kiln ? 4.0 : 2.5)
                     && mark.ticks() == (this.kiln ? 24 : 24)
                     && mark.startTick() + mark.ticks() == cast.impactTick()) {
                     this.health = p.getHealth();
                     return mark;
                  } else {
                     return null;
                  }
               }
            );
            if (tell != null && ClientTells.auditWarning(tell.caster(), mc.level.getGameTime())) {
               if (!this.kiln && ClientTells.auditCircles(tell.caster(), mc.level.getGameTime(), 0) < 2L) {
                  return false;
               } else {
                  this.warning = tell;
                  this.clearAt = -1L;
                  s.log(tag + " visible " + tell.ticks() + "t at " + tell.shape().origin() + " r=" + tell.shape().radius());
                  if (dodge) {
                     mc.options.keyUp.setDown(true);
                     mc.options.keySprint.setDown(true);
                  }

                  return true;
               }
            } else {
               return false;
            }
         }
      );
      s.capture(tag + "_warning", GAME, dodge ? 0.25F : 0.7F);
      s.waitFor(tag + "_impact", GAME, 0.0F, 4.0F, mc -> this.warning == null || onServer(mc, p -> {
         long now = p.level().getGameTime();
         long impact = this.warning.startTick() + this.warning.ticks();
         if (now < impact && this.clearAt < 0L && !this.warning.shape().hits(p.getBoundingBox())) {
            this.clearAt = now;
         }

         return now > impact + (this.kiln ? 0 : 10);
      }));
      s.action(
         tag + "_result",
         GAME,
         0.0F,
         (mc, audit) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            HageQa.onServer(
               mc,
               p -> {
                  Mob caster = (Mob)this.boss.apply(p);
                  FallingBellSpell.QaView bell = FallingBellSpell.qa(caster);
                  boolean landed = this.kiln ? CrimsonMeteorSpell.qaActive(caster.getUUID()) : bell != null && bell.impacted() && bell.tolled();
                  boolean vulnerable = !p.isInvulnerable() && !p.getAbilities().invulnerable && Combat.canHarm(caster, p);
                  boolean expected = dodge
                     ? this.clearAt >= 0L && this.health == p.getHealth() && !FallingBellSpell.isStaggered(p)
                     : this.clearAt < 0L && p.getHealth() < this.health;
                  HageQa.result(
                     s,
                     tag,
                     this.warning != null && landed && vulnerable && p.isAlive() && expected,
                     "landed="
                        + landed
                        + " vulnerable="
                        + vulnerable
                        + " hp="
                        + this.health
                        + " -> "
                        + p.getHealth()
                        + (
                           this.clearAt >= 0L && this.warning != null
                              ? " clearTicksBeforeHit=" + (this.warning.startTick() + this.warning.ticks() - this.clearAt)
                              : ""
                        )
                        + " position="
                        + p.position()
                  );
                  this.warning = null;
                  p.setInvulnerable(true);
                  if (!dodge) {
                     CloverCastService.finishRelic(caster);
                     caster.setNoAi(false);
                     p.setHealth(p.getMaxHealth());
                  }

                  return null;
               }
            );
         }
      );
   }

   private void displace(ClientAudit.Script s, boolean below) {
      String tag = below ? "below_floor" : "outside_arena";
      s.action(
         tag,
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               LivingEntity caster = this.boss.apply(p);
               Vec3 playerSpot = below
                  ? (this.kiln ? new Vec3(168.5, 81.0, 317.5) : new Vec3(-247.5, 123.0, -245.5))
                  : (this.kiln ? new Vec3(182.5, 83.0, 320.5) : new Vec3(-247.5, 126.0, -248.5));
               Vec3 bossSpot = below
                  ? (this.kiln ? new Vec3(168.5, 81.0, 324.5) : new Vec3(-217.5, 123.0, -253.5))
                  : (this.kiln ? new Vec3(185.5, 83.0, 320.5) : new Vec3(-249.5, 126.0, -248.5));
               p.teleportTo(p.level(), playerSpot.x, playerSpot.y, playerSpot.z, Set.of(), p.getYRot(), 8.0F, true);
               caster.setPos(bossSpot);
               p.fallDistance = caster.fallDistance = 6.0;
               p.setDeltaMovement(0.0, -0.6, 0.0);
               caster.setDeltaMovement(0.0, -0.6, 0.0);
               HageQa.result(
                  s,
                  tag + "_displaced",
                  p.position().distanceToSqr(playerSpot) < 0.01 && caster.position().distanceToSqr(bossSpot) < 0.01,
                  "player=" + p.position() + " boss=" + caster.position()
               );
               return null;
            }
         )
      );
      s.waitFor(
         tag + "_recovered",
         GAME,
         0.0F,
         2.0F,
         mc -> onServer(
            mc,
            p -> {
               LivingEntity caster = this.boss.apply(p);
               PlaceDef place = RelicData.places().places().get(this.kiln ? "hideout_cinder_kiln" : "hideout_hollow_belfry");
               PlaceDef.Room room = place.room(this.kiln ? "kiln_heart" : "bell_loft").orElseThrow();
               if (this.runId.equals(RelicRunService.runOf(p.getUUID()))
                  && PlaceService.hasActor(this.runId, caster.getUUID())
                  && safe(p, room.box())
                  && safe(caster, room.box())) {
                  s.log(tag + " recovered player=" + p.position() + " boss=" + caster.position() + " run=" + this.runId);
                  return true;
               } else {
                  return false;
               }
            }
         )
      );
   }

   private static boolean safe(LivingEntity entity, PlaceDef.Box room) {
      return entity.isAlive()
         && room.contains(entity.getX(), entity.getY(), entity.getZ())
         && entity.getY() >= room.min().y() + 1
         && entity.fallDistance == 0.0
         && entity.level().noCollision(entity, entity.getBoundingBox())
         && !entity.level().noCollision(entity, entity.getBoundingBox().move(0.0, -0.1, 0.0));
   }

   private static <T> T onServer(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
