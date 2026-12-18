package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.network.CloverLuckEventPayload;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;

final class CastM1LuckCases {
   private static final Class<?> GAME = ClientAudit.InGame.class;

   private CastM1LuckCases() {
   }

   static void add(List<CastM1Case> rows) {
      rows.add(equipped(page("luck_thunder_god_boots", "equip_boots"), 2));
      boolean[] sprintSeen = new boolean[]{false};
      rows.add(
         equipped(
               page("luck_thunder_god_boots", "equip_boots_sprint_to_kick")
                  .distance(7.0)
                  .prepare(s -> s.action("run_into_boots_cast", GAME, 0.0F, (mc, a) -> CastM1WeaponCases.run(mc, true)))
                  .ready(mc -> {
                     if (!mc.player.isSprinting()) {
                        return false;
                     } else {
                        try {
                           return HageQa.onServer(mc, p -> p.isSprinting() && p.getLastClientInput().forward());
                        } catch (Exception var2) {
                           throw new IllegalStateException(var2);
                        }
                     }
                  }),
               2
            )
            .during((mc, age) -> {
               if (CloverLuckStatus.of(mc.player).meleeForm() == 4) {
                  sprintSeen[0] = true;
               }

               if (sprintSeen[0]) {
                  CastM1WeaponCases.run(mc, false);
               }
            })
            .expectedSteps(0, 0)
            .followup(CloverLuckKit.DATA.combos().sprint().chain() + 1)
            .ongoing(p -> CloverLuckStatus.of(p).meleeForm() == 4)
            .cleanup(s -> s.action("release_sprint", GAME, 0.0F, (mc, a) -> CastM1WeaponCases.run(mc, false)))
      );
      rows.add(equipped(page("luck_thunder_god_gloves", "equip_gloves"), 1));
      rows.add(equipped(page("luck_thunder_god_boots", "full_charge").input(CastM1LuckCases::full), 3));
      rows.add(equipped(page("luck_thunder_god_boots", "boots_over_gloves").prepare(s -> equip(s, 1)), 3));
      rows.add(equipped(page("luck_thunder_god_gloves", "gloves_over_boots").prepare(s -> equip(s, 2)), 3));
      rows.add(page("luck_thunder_god_boots", "release_boots").prepare(s -> equip(s, 2)).castStart((mc, t) -> off(mc, "luck_thunder_god_boots", t)));
      rows.add(page("luck_thunder_god_gloves", "release_gloves").prepare(s -> equip(s, 1)).castStart((mc, t) -> off(mc, "luck_thunder_god_gloves", t)));
      rows.add(
         equipped(
            page("luck_thunder_god_boots", "release_boots_keep_gloves").prepare(s -> equip(s, 3)).castStart((mc, t) -> off(mc, "luck_thunder_god_boots", t)), 1
         )
      );
      rows.add(
         equipped(
            page("luck_thunder_god_gloves", "release_gloves_keep_boots").prepare(s -> equip(s, 3)).castStart((mc, t) -> off(mc, "luck_thunder_god_gloves", t)),
            2
         )
      );
      rows.add(
         page("luck_thunder_god_boots", "release_full_charge")
            .prepare(s -> equip(s, 3))
            .input(CastM1LuckCases::full)
            .castStart((mc, t) -> off(mc, "luck_thunder_god_boots", t))
      );

      for (int form : List.of(0, 1, 2, 3)) {
         String suffix = switch (form) {
            case 1 -> "gloves";
            case 2 -> "boots";
            case 3 -> "both";
            default -> "bare";
         };

         for (String id : List.of("luck_lightning_blitz", "luck_mana_sense_flicker", "luck_thunderclap_crumbling_orb")) {
            CastM1Case row = page(
               id, (id.equals("luck_lightning_blitz") ? "blitz_hit_" : (id.equals("luck_thunderclap_crumbling_orb") ? "orb_" : "flicker_whiff_")) + suffix
            );
            if (form != 0) {
               row.prepare(s -> equip(s, form));
               equipped(row, form);
               if (id.equals("luck_lightning_blitz")) {
                  row.expectedSteps(1, 2);
               }
            }

            if (id.equals("luck_lightning_blitz")) {
               positiveBlitz(row, form);
            }

            rows.add(row);
         }
      }

      for (boolean ranged : List.of(false, true)) {
         for (int form : List.of(0, 3)) {
            AtomicLong landed = new AtomicLong(-1L);
            CastM1Case counter = page("luck_mana_sense_flicker", "flicker_" + (ranged ? "ranged" : "close") + (form == 0 ? "_bare" : "_full"));
            if (form != 0) {
               equipped(counter.prepare(s -> equip(s, form)), form);
            }

            counter.during((mc, age) -> {
               if (age >= 2 && age < 12 && landed.get() < 0L) {
                  landed.set(counterHit(mc, ranged));
               }

               if (landed.get() >= 0L) {
                  ShoulderAimScenario.aimAt(mc, CastM1Scenario.target(mc).getBoundingBox().getCenter(), new int[1]);
               }
            }).ongoing(p -> landed.get() >= 0L && matched(CloverLuckStatus.of(p), form));
            rows.add(counter);
         }
      }

      for (int form : List.of(0, 3)) {
         AtomicBoolean missed = new AtomicBoolean();
         CastM1Case rowx = page("luck_lightning_blitz", "blitz_miss_" + (form == 0 ? "bare" : "full"))
            .distance(CloverLuckCombat.blitzRange(form == 3, false) + 3.0);
         if (form == 3) {
            equipped(rowx.prepare(s -> equip(s, form)), form);
         }

         rows.add(rowx.during((mc, age) -> {
            CloverLuckEventPayload cast = ClientLuckEffects.latest(mc.player.getId(), "luck_lightning_blitz");
            if (cast != null) {
               missed.set(ClientLuckEffects.events(mc.player.getId(), cast.start(), "luck_lightning_blitz").stream().anyMatch(e -> e.event().equals("miss")));
            }
         }).ongoing(p -> missed.get() && matched(CloverLuckStatus.of(p), form)));
      }

      for (String move : List.of("luck_lightning_blitz", "luck_thunderclap_crumbling_orb")) {
         AtomicBoolean chargedCast = new AtomicBoolean();
         CastM1Case rowx = equipped(
            page(move, move.equals("luck_lightning_blitz") ? "blitz_overcharged" : "orb_overcharged").prepare(CastM1LuckCases::charge), 3
         );
         if (move.equals("luck_lightning_blitz")) {
            rowx.expectedSteps(1, 2);
         }

         if (move.equals("luck_lightning_blitz")) {
            rowx.ready(CastM1WeaponCases.aimAtLivingTarget());
         }

         rows.add(rowx.during((mc, age) -> {
            CloverLuckEventPayload cast = ClientLuckEffects.latest(mc.player.getId(), move);
            chargedCast.set(cast != null && cast.overcharged());
         }).ongoing(p -> chargedCast.get() && CloverLuckStatus.of(p).fullCharge() && CloverLuckStatus.of(p).staticStacks() == 0));
      }
   }

   private static void positiveBlitz(CastM1Case row, int form) {
      AtomicBoolean contact = new AtomicBoolean();
      row.distance(3.5)
         .ready(CastM1WeaponCases.aimAtLivingTarget())
         .during(
            (mc, age) -> {
               CloverLuckEventPayload cast = ClientLuckEffects.latest(mc.player.getId(), "luck_lightning_blitz");
               LivingEntity foe = CastM1Scenario.target(mc);
               if (cast != null
                  && foe != null
                  && ClientLuckEffects.events(mc.player.getId(), cast.start(), "luck_lightning_blitz")
                     .stream()
                     .anyMatch(e -> e.event().equals("hit") && e.targetId() == foe.getId())) {
                  contact.set(true);
               }
            }
         )
         .ongoing(p -> contact.get() && matched(CloverLuckStatus.of(p), form));
   }

   private static long counterHit(Minecraft mc, boolean ranged) throws Exception {
      return HageQa.onServer(mc, p -> {
         if (!CloverLuckCombat.inFlicker(p)) {
            return -1L;
         } else {
            LivingEntity foe = CastM1Scenario.target(p);
            p.invulnerableTime = 0;
            if (ranged) {
               Arrow arrow = (Arrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
               arrow.setOwner(foe);
               p.hurtServer(p.level(), p.damageSources().arrow(arrow, foe), 1.0F);
               arrow.discard();
            } else {
               p.hurtServer(p.level(), p.damageSources().mobAttack(foe), 1.0F);
            }

            return !CloverLuckCombat.inFlicker(p) ? p.level().getGameTime() : -1L;
         }
      });
   }

   private static void charge(ClientAudit.Script s) {
      equip(s, 3);
      s.action("flicker_for_static", GAME, 0.0F, (mc, a) -> key(mc, "luck_mana_sense_flicker"));
      s.waitFor("counter_window_open", GAME, 0.0F, 5.0F, mc -> CloverLuckStatus.of(mc.player).flickerUntil() > mc.level.getGameTime());
      s.action("earn_counter_static", GAME, 0.0F, (mc, a) -> counterHit(mc, false));
      s.waitFor("static_after_counter", GAME, 0.0F, 4.0F, mc -> CloverLuckStatus.of(mc.player).staticStacks() >= 2);
      s.waitFor("aim_at_sparring_target", GAME, 0.3F, 6.0F, CastM1WeaponCases.aimAtLivingTarget());
      s.action("earn_third_static_from_strike", GAME, 0.0F, (mc, a) -> YardCombatCases.clickAttack(mc));
      s.waitFor(
         "charged_and_strike_finished",
         GAME,
         0.0F,
         6.0F,
         mc -> CloverLuckStatus.of(mc.player).staticStacks() == 3 && CloverLuckStatus.of(mc.player).meleeStep() < 0
      );
   }

   private static CastM1Case page(String move, String name) {
      return CastM1Case.page("luck", move).named(name).castStart((mc, after) -> {
         CloverLuckEventPayload cast = ClientLuckEffects.latest(mc.player.getId(), move);
         return cast != null && cast.start() >= after - 1L ? cast.start() : -1L;
      });
   }

   private static long off(Minecraft mc, String move, long after) {
      CloverLuckEventPayload cast = ClientLuckEffects.latest(mc.player.getId(), move);
      if (cast != null) {
         ClientLuckEffects.Run run = ClientLuckEffects.run(mc.player.getId(), cast.start(), move);
         if (run != null && run.off != null && run.off.tick() >= after - 1L) {
            return run.off.tick();
         }
      }

      return -1L;
   }

   private static CastM1Case equipped(CastM1Case row, int form) {
      return row.legal(p -> matched(CloverLuckStatus.of(p), form) && CloverLuckCombat.handlesMelee(p) && !CloverLuckCombat.busy(p) && HitStun.canAct(p))
         .strike(CastM1LuckCases::strike)
         .ongoing(p -> matched(CloverLuckStatus.of(p), form));
   }

   private static CastM1Case.Strike strike(ServerPlayer p, long now) {
      CloverLuckStatus state = CloverLuckStatus.of(p);
      int step = state.meleeStep();
      if (step < 0) {
         return CastM1Case.Strike.NONE;
      } else {
         CloverLuckKit.Combos moves = CloverLuckKit.DATA.combos();

         CloverLuckKit.ComboStep def = switch (state.meleeForm()) {
            case 1 -> (CloverLuckKit.ComboStep)moves.gloves().get(step);
            case 2 -> (CloverLuckKit.ComboStep)moves.boots().get(step);
            case 3 -> (CloverLuckKit.ComboStep)moves.both().get(step);
            case 4 -> moves.sprint();
            default -> null;
         };
         return def == null
            ? CastM1Case.Strike.NONE
            : new CastM1Case.Strike(step, state.meleeStart(), def.clip() != null ? def.clip() : "luck_kick_" + def.step());
      }
   }

   static void full(Minecraft mc) throws ReflectiveOperationException {
      ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE);
   }

   static void key(Minecraft mc, String move) throws ReflectiveOperationException {
      int slot = GrimoireUnlockRules.slotOfPage("luck", HageQa.page(mc, move));
      ClientAudit.Script.tapKey(mc, BattleMode.slotKey(slot));
   }

   static void equip(ClientAudit.Script s, int form) {
      s.action("activate_luck_gear", GAME, 0.0F, (mc, a) -> {
         if (form == 3) {
            full(mc);
         } else {
            key(mc, form == 1 ? "luck_thunder_god_gloves" : "luck_thunder_god_boots");
         }
      });
      s.waitFor("gear_ready", GAME, 0.0F, 8.0F, mc -> {
         if (!matched(CloverLuckStatus.of(mc.player), form)) {
            return false;
         } else {
            try {
               return HageQa.onServer(mc, p -> !CloverLuckCombat.busy(p));
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         }
      });
   }

   private static boolean matched(CloverLuckStatus st, int form) {
      return st.boots() == (form == 2 || form == 3) && st.gloves() == (form == 1 || form == 3);
   }
}
