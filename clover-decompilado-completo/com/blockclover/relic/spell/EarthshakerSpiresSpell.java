package com.blockclover.relic.spell;

import com.blockclover.combat.Combat;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class EarthshakerSpiresSpell implements RelicSpell {
   private static final double RANGE = 24.0;
   private final Map<UUID, EarthshakerSpiresSpell.State> casts = new HashMap<>();

   @Override
   public String moveId() {
      return "scroll_earthshaker_spires";
   }

   @Override
   public void lock(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level) {
         Vec3 var11 = ScrollServer.aim(cast, 24.0);
         EarthshakerSpiresRules.Line ln = EarthshakerSpiresRules.line(caster.getX(), caster.getY(), caster.getZ(), var11.x, var11.z);
         List plan = EarthshakerSpiresRules.plan(cells(level), ln, 0);
         this.casts.put(caster.getUUID(), new EarthshakerSpiresSpell.State(level.getGameTime(), ln, plan));
         if (!plan.isEmpty()) {
            EarthshakerSpiresRules.Section a = (EarthshakerSpiresRules.Section)plan.getFirst();
            EarthshakerSpiresRules.Section b = (EarthshakerSpiresRules.Section)plan.getLast();
            Vec3 from = new Vec3(ln.fx() + ln.dx() * a.from(), a.y(), ln.fz() + ln.dz() * a.from());
            Vec3 to = new Vec3(ln.fx() + ln.dx() * b.to(), b.y(), ln.fz() + ln.dz() * b.to());
            Tells.show(
               caster,
               TellShape.line(from, to, 0.75),
               b.hit(),
               "scroll_earthshaker_spires",
               new TellPayload.Authored("scroll_earthshaker_spires", cast.start())
            );
         }
      }
   }

   @Override
   public void release(RelicCast cast) {
      EarthshakerSpiresSpell.State s = this.casts.get(cast.caster().getUUID());
      if (s != null && cast.caster().level() instanceof ServerLevel level) {
         s.released = true;
         step(cast, level, s);
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      EarthshakerSpiresSpell.State s = this.casts.get(cast.caster().getUUID());
      if (s != null && s.released && cast.caster().level() instanceof ServerLevel level) {
         step(cast, level, s);
      }
   }

   private static void step(RelicCast cast, ServerLevel level, EarthshakerSpiresSpell.State s) {
      long now = level.getGameTime();
      if (now != s.last && !s.plan.isEmpty()) {
         s.last = now;
         int t = (int)(now - s.lock);
         if (t >= 12 && t <= 24) {
            LivingEntity caster = cast.caster();
            EarthshakerSpiresRules.Line ln = s.line;
            double far = s.plan.getLast().to() + 1.0;
            Vec3 a = new Vec3(ln.fx(), ln.fy(), ln.fz());
            Vec3 b = a.add(ln.dx() * far, 0.0, ln.dz() * far);
            double lowY = s.plan.stream().mapToDouble(EarthshakerSpiresRules.Section::y).min().orElse(ln.fy()) - 1.0;
            double highY = s.plan.stream().mapToDouble(EarthshakerSpiresRules.Section::y).max().orElse(ln.fy()) + 2.5;
            AABB box = new AABB(Math.min(a.x, b.x), lowY, Math.min(a.z, b.z), Math.max(a.x, b.x), highY, Math.max(a.z, b.z)).inflate(1.75, 0.0, 1.75);
            Map<UUID, LivingEntity> byId = new HashMap<>();
            List<EarthshakerSpiresRules.Body<UUID>> bodies = new ArrayList<>();
            Set<UUID> foes = new HashSet<>();

            for (LivingEntity e : ScrollServer.near(caster, box)) {
               byId.put(e.getUUID(), e);
               bodies.add(new EarthshakerSpiresRules.Body<>(e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getBbWidth() / 2.0F));
               if (!ScrollServer.body(caster, e).ally()) {
                  foes.add(e.getUUID());
               }
            }

            for (EarthshakerSpiresRules.Blow<UUID> blow : EarthshakerSpiresRules.hits(ln, s.plan, t, bodies, body -> foes.contains(body.id()), s.struck)) {
               LivingEntity ex = byId.get(blow.id());
               Vec3 from = new Vec3(ex.getX() - blow.kx(), ex.getY(), ex.getZ() - blow.kz());
               HitFeelKey.next(caster, "scroll_earthshaker_spires", -1, true);
               Combat.strike(caster, ex, new Strike((float)(blow.damage() * Combat.moveScale(caster)), -1, 0.22, Strike.Kind.MOVE, 0.52, from));
            }
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      EarthshakerSpiresSpell.State s = this.casts.remove(cast.caster().getUUID());
      if (s != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }
   }

   private static EarthshakerSpiresRules.Cells cells(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();
      return (x, y, z) -> {
         pos.set(x, y, z);
         if (!level.hasChunkAt(pos)) {
            return EarthshakerSpiresRules.Fill.AIR;
         } else {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
               return EarthshakerSpiresRules.Fill.WATER;
            } else {
               return state.getCollisionShape(level, pos).isEmpty() ? EarthshakerSpiresRules.Fill.AIR : EarthshakerSpiresRules.Fill.SOLID;
            }
         }
      };
   }

   private static final class State {
      final long lock;
      final EarthshakerSpiresRules.Line line;
      final List<EarthshakerSpiresRules.Section> plan;
      final Set<UUID> struck = new HashSet<>();
      boolean released;
      long last = Long.MIN_VALUE;

      State(long lock, EarthshakerSpiresRules.Line line, List<EarthshakerSpiresRules.Section> plan) {
         this.lock = lock;
         this.line = line;
         this.plan = plan;
      }
   }
}
