package com.blockclover.skill;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SkillEvent {
   private SkillEvent() {
   }

   public record Cast(ServerPlayer caster, SkillBuild build, String moveId, int castId, Vec3 origin, Vec3 aim, double manaPaid, long tick) {
      public Cast(ServerPlayer caster, SkillBuild build, String moveId, int castId, Vec3 origin, Vec3 aim, double manaPaid, long tick) {
         build = build == null ? SkillBuild.EMPTY : build;
         moveId = moveId == null ? "" : moveId;
         origin = origin == null ? caster.position() : origin;
         aim = aim == null ? origin : aim;
         this.caster = caster;
         this.build = build;
         this.moveId = moveId;
         this.castId = castId;
         this.origin = origin;
         this.aim = aim;
         this.manaPaid = manaPaid;
         this.tick = tick;
      }
   }

   public record Dodge(ServerPlayer player, SkillBuild build, @Nullable LivingEntity attacker, boolean evaded, Vec3 from, Vec3 to, long tick) {
      public Dodge(ServerPlayer player, SkillBuild build, @Nullable LivingEntity attacker, boolean evaded, Vec3 from, Vec3 to, long tick) {
         build = build == null ? SkillBuild.EMPTY : build;
         from = from == null ? player.position() : from;
         to = to == null ? player.position() : to;
         this.player = player;
         this.build = build;
         this.attacker = attacker;
         this.evaded = evaded;
         this.from = from;
         this.to = to;
         this.tick = tick;
      }
   }

   public record Hit(
      ServerPlayer caster, SkillBuild build, LivingEntity target, String moveId, int castId, double damage, Vec3 pos, boolean secondary, long tick
   ) {
      public Hit(ServerPlayer caster, SkillBuild build, LivingEntity target, String moveId, int castId, double damage, Vec3 pos, boolean secondary, long tick) {
         build = build == null ? SkillBuild.EMPTY : build;
         moveId = moveId == null ? "" : moveId;
         pos = pos == null ? target.position() : pos;
         this.caster = caster;
         this.build = build;
         this.target = target;
         this.moveId = moveId;
         this.castId = castId;
         this.damage = damage;
         this.pos = pos;
         this.secondary = secondary;
         this.tick = tick;
      }
   }

   public record HitTaken(
      ServerPlayer victim,
      SkillBuild build,
      @Nullable LivingEntity attacker,
      String sourceId,
      double damage,
      boolean physical,
      boolean guarded,
      boolean frontal,
      Vec3 pos,
      long tick
   ) {
      public HitTaken(
         ServerPlayer victim,
         SkillBuild build,
         @Nullable LivingEntity attacker,
         String sourceId,
         double damage,
         boolean physical,
         boolean guarded,
         boolean frontal,
         Vec3 pos,
         long tick
      ) {
         build = build == null ? SkillBuild.EMPTY : build;
         sourceId = sourceId == null ? "" : sourceId;
         pos = pos == null ? victim.position() : pos;
         this.victim = victim;
         this.build = build;
         this.attacker = attacker;
         this.sourceId = sourceId;
         this.damage = damage;
         this.physical = physical;
         this.guarded = guarded;
         this.frontal = frontal;
         this.pos = pos;
         this.tick = tick;
      }
   }

   public record Kill(ServerPlayer killer, SkillBuild build, LivingEntity victim, String moveId, int castId, long tick) {
      public Kill(ServerPlayer killer, SkillBuild build, LivingEntity victim, String moveId, int castId, long tick) {
         build = build == null ? SkillBuild.EMPTY : build;
         moveId = moveId == null ? "" : moveId;
         this.killer = killer;
         this.build = build;
         this.victim = victim;
         this.moveId = moveId;
         this.castId = castId;
         this.tick = tick;
      }
   }
}
