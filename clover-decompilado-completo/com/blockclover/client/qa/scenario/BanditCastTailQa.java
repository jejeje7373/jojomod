package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Binds;
import com.blockclover.combat.FighterBindView;
import com.blockclover.magic.CloverCastService;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;

final class BanditCastTailQa {
   private BanditCastTailQa() {
   }

   static void append(ClientAudit.Script s, String spell, Supplier<Mob> owner, LongSupplier original) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      String next = spell.equals("bandit_frost_patch") ? "bandit_ice_shard" : "mage_ember_bolt";
      long[] recast = new long[]{-1L};
      s.action(
         spell + "_recast",
         any,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Mob caster = owner.get();
               Vec3 point = caster.position().add(6.0, 1.0, 0.0);
               recast[0] = caster.level().getGameTime();
               boolean active = spell.equals("bandit_frost_patch") ? p.hasEffect(MobEffects.SLOWNESS) : Binds.isBound(p);
               HageQa.result(
                  a,
                  spell + "_live_at_recast",
                  active && CloverCastService.tryCastNpc(caster, next, () -> point),
                  "hazard active " + active + ", age " + (recast[0] - original.getAsLong())
               );
               return null;
            }
         )
      );
      s.waitFor(spell + "_both_visible", any, 0.0F, 4.0F, mc -> visible(owner.get(), original.getAsLong(), spell, recast[0], next));
      s.action(spell + "_retrack", any, 0.0F, (mc, a) -> {
         ClientCasts.conceal(owner.get().getId());
         HageQa.result(a, spell + "_cache_empty", CloverActiveCasts.get(owner.get().getId(), original.getAsLong(), spell) == null, "viewer cache cleared");
         HageQa.onServer(mc, p -> {
            NeoForge.EVENT_BUS.post(new StartTracking(p, (Entity)owner.get()));
            return null;
         });
      });
      s.waitFor(spell + "_both_restored", any, 0.0F, 4.0F, mc -> visible(owner.get(), original.getAsLong(), spell, recast[0], next));
      if (spell.equals("bandit_flame_rope")) {
         s.action(spell + "_escape", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            HageQa.result(a, spell + "_bound_before_escape", Binds.isBound(p), "released after tracking snapshot");
            Binds.free(p);
            return null;
         }));
         s.waitFor(
            spell + "_escape_opens_coil",
            any,
            0.0F,
            4.0F,
            mc -> mc.level.getEntity(owner.get().getId()) instanceof Mob caster && FighterBindView.of(caster).entityId() < 0
         );
      }
   }

   private static boolean visible(Mob owner, long original, String spell, long recast, String next) {
      CloverActiveCasts.Cast primary = CloverActiveCasts.get(owner.getId());
      return primary != null
         && primary.move().id().equals(next)
         && primary.startTick() == recast
         && CloverActiveCasts.get(owner.getId(), original, spell) != null;
   }
}
