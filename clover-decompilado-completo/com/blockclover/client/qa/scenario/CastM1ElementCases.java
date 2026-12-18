package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.PlayerContextPose;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverModeRules;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.EnemyProfile;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

final class CastM1ElementCases {
   private static final Class<?> GAME = ClientAudit.InGame.class;

   private CastM1ElementCases() {
   }

   static void add(List<CastM1Case> rows) {
      for (String move : CloverYunoKit.PAGES) {
         rows.add(CastM1Case.page("yuno", move));
      }

      rows.add(modeActivation("yuno", "yuno_spirit_dive"));

      for (String move : CloverYunoKit.PAGES) {
         CastM1Case row = modeFists(
            CastM1Case.page("yuno", move)
               .named("spirit_" + move.substring("yuno_".length()))
               .prepare(held("yuno_spirit_dive"))
               .ongoing(p -> CloverModeService.held(p, "yuno_spirit_dive"))
         );
         rows.add(move.equals("yuno_wind_blades_shower") ? contact(row, "yuno_spirit_dive") : row);
      }

      rows.add(
         modeFists(
            CastM1Case.page("yuno", "yuno_wind_blades_shower")
               .named("spirit_shower_late_input")
               .prepare(held("yuno_spirit_dive"))
               .ongoing(p -> CloverModeService.held(p, "yuno_spirit_dive"))
               .bufferControl("spirit_wind_blades_shower", 3)
         )
      );
      rows.add(modeEnding("yuno", "yuno_spirit_dive"));
      rows.add(dismiss("yuno", "yuno_spirit_dive"));
      bronze(rows);
      water(rows);
      plant(rows);
   }

   private static void bronze(List<CastM1Case> rows) {
      rows.add(CastM1Case.page("sekke", "sekke_mana_blast"));
      rows.add(CastM1Case.page("sekke", "sekke_poison_lizard"));
      rows.add(CastM1Case.page("sekke", "sekke_magnum_cannonball").ongoing(p -> CloverSekkeStatus.of(p).ward() > 0.0F));
      rows.add(CastM1Case.page("sekke", "sekke_mana_whip"));
      CloverSekkeKit.Lash firstLash = CloverSekkeKit.page("sekke_mana_whip").lashes().getFirst();
      rows.add(
         CastM1Case.page("sekke", "sekke_mana_whip")
            .named("whip_sprint_cancel")
            .during(once(firstLash.contact() + 3, mc -> CastM1Scenario.key(mc, mc.options.keySprint, true)))
            .cleanup(releaseSprint())
      );
   }

   private static void water(List<CastM1Case> rows) {
      rows.add(CastM1Case.page("noelle", "noelle_sea_dragons_waterball"));
      rows.add(
         CastM1Case.page("noelle", "noelle_water_shield")
            .named("shield_enemy")
            .distance(2.15)
            .ready(shieldAim(false))
            .ongoing(
               p -> CloverNoelleStatus.of(p).shieldTarget() == CastM1Scenario.target(p).getId()
                  && CloverNoelleStatus.of(CastM1Scenario.target(p)).drownUntil() > p.level().getGameTime()
            )
      );
      rows.add(
         CastM1Case.page("noelle", "noelle_water_shield")
            .named("shield_boss")
            .distance(2.15)
            .ready(shieldAim(false))
            .prepare(s -> s.action("set_boss_profile", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
               CastM1Scenario.target(p).setData(CloverAttachments.ENEMY_PROFILE, new EnemyProfile(1, "boss"));
               return null;
            })))
            .ongoing(
               p -> CloverNoelleStatus.of(CastM1Scenario.target(p)).slowed()
                  && CloverNoelleStatus.of(CastM1Scenario.target(p)).drownUntil() <= p.level().getGameTime()
            )
      );
      rows.add(
         CastM1Case.page("noelle", "noelle_water_shield")
            .named("shield_self")
            .ready(shieldAim(true))
            .prepare(aimAway("self_shield", false))
            .during(once(3, CastM1ElementCases::faceTarget))
            .ongoing(p -> CloverNoelleStatus.of(p).shieldPool() > 0.0F)
      );
      String[] formerTeam = new String[]{null};
      rows.add(
         CastM1Case.page("noelle", "noelle_water_shield")
            .named("shield_ally")
            .distance(2.15)
            .ready(shieldAim(false))
            .prepare(s -> team(s, true, formerTeam))
            .cleanup(s -> team(s, false, formerTeam))
            .ongoing(p -> CloverNoelleStatus.of(CastM1Scenario.target(p)).shieldPool() > 0.0F)
      );
      rows.add(CastM1Case.page("noelle", "noelle_sea_dragons_nest").named("nest_held").ongoing(CloverNoelleCombat::holdingNest));
      rows.add(
         CastM1Case.page("noelle", "noelle_sea_dragons_nest")
            .named("nest_release")
            .during(sneak(CloverNoelleKit.page("noelle_sea_dragons_nest").busyTo() + 8))
            .legal(p -> CastM1Scenario.fistsLegal(p) && !CloverNoelleCombat.holdingNest(p))
            .cleanup(releaseShift())
      );
   }

   private static void plant(List<CastM1Case> rows) {
      rows.add(CastM1Case.page("mimosa", "mimosa_flower_of_truth"));
      rows.add(CastM1Case.page("mimosa", "mimosa_magic_flower_guidepost"));
      boolean[] healing = new boolean[]{false};
      rows.add(
         CastM1Case.page("mimosa", "mimosa_healing_flower_touch")
            .named("touch_manual_sustain")
            .input(mc -> CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, "mimosa_healing_flower_touch"), true))
            .during(once(30, mc -> healing[0] = HageQa.onServer(mc, CloverMimosaCombat::handsBusy)))
            .ongoing(p -> healing[0] && !CloverMimosaCombat.handsBusy(p))
            .cleanup(releasePage("mimosa_healing_flower_touch"))
      );
      String[] healTeam = new String[]{null};
      boolean[] allyHealed = new boolean[]{false};
      rows.add(
         CastM1Case.page("mimosa", "mimosa_healing_flower_touch")
            .named("touch_ally_release")
            .distance(2.15)
            .ready(
               mc -> {
                  LivingEntity ally = CastM1Scenario.target(mc);
                  if (ally == null) {
                     return false;
                  } else {
                     ShoulderAimScenario.aimAt(mc, ally.getEyePosition(), new int[1]);
                     return serverCheck(
                        mc,
                        p -> {
                           LivingEntity target = CastM1Scenario.target(p);
                           Vec3 aim = CloverAimServer.aimPoint(p);
                           Vec3 direction = aim == null ? p.getLookAngle() : aim.subtract(p.getEyePosition()).normalize();
                           return p.isAlliedTo(target)
                              && SpellClip.sees(p, target)
                              && direction.dot(target.getEyePosition().subtract(p.getEyePosition()).normalize())
                                 >= Math.cos(Math.toRadians(CloverMimosaKit.page("mimosa_healing_flower_touch").catchCone()));
                        }
                     );
                  }
               }
            )
            .prepare(s -> {
               team(s, true, healTeam);
               s.action("injure_heal_recipient", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
                  LivingEntity ally = CastM1Scenario.target(p);
                  ally.setHealth(ally.getMaxHealth() / 2.0F);
                  return null;
               }));
            })
            .input(mc -> CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, "mimosa_healing_flower_touch"), true))
            .during(
               once(
                  37,
                  mc -> {
                     allyHealed[0] = HageQa.onServer(
                        mc, p -> CloverMimosaCombat.handsBusy(p) && CloverMimosaStatus.of(CastM1Scenario.target(p)).healingUntil() > p.level().getGameTime()
                     );
                     CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, "mimosa_healing_flower_touch"), false);
                  }
               )
            )
            .ongoing(p -> allyHealed[0] && !CloverMimosaCombat.handsBusy(p))
            .cleanup(s -> team(s, false, healTeam))
      );
      rows.add(
         CastM1Case.page("mimosa", "mimosa_healing_flower_touch")
            .named("touch_release_windup")
            .input(mc -> CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, "mimosa_healing_flower_touch"), true))
            .during(once(6, mc -> CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, "mimosa_healing_flower_touch"), false)))
            .ongoing(p -> !CloverMimosaCombat.sustaining(p))
      );
      rows.add(
         CastM1Case.page("mimosa", "mimosa_dream_healing_flower_basket")
            .named("basket_occupant_sneak_exit")
            .ready(basketReady(false))
            .during(sneak(CloverMimosaKit.page("mimosa_dream_healing_flower_basket").castAt() + 8))
            .legal(p -> CastM1Scenario.fistsLegal(p) && !CloverMimosaCombat.occupied(p))
            .cleanup(releaseShift())
      );
      rows.add(
         CastM1Case.page("mimosa", "mimosa_dream_healing_flower_basket")
            .named("basket_placed")
            .ready(basketReady(true))
            .prepare(aimAway("place_basket", true))
            .during(once(3, mc -> {
               CastM1Scenario.key(mc, mc.options.keyShift, false);
               faceTarget(mc);
            }))
            .ongoing(p -> !CloverMimosaStatus.of(p).sheltered())
      );
      rows.add(modeActivation("mimosa", "mimosa_princess_healing_flower_robe"));
      rows.add(
         modeFists(
            CastM1Case.page("mimosa", "mimosa_healing_flower_touch")
               .named("robe_automatic_touch")
               .prepare(held("mimosa_princess_healing_flower_robe"))
               .ongoing(p -> CloverMimosaCombat.worn(p) && CloverMimosaStatus.of(p).healingUntil() > p.level().getGameTime())
         )
      );

      for (String move : List.of("mimosa_flower_of_truth", "mimosa_magic_flower_guidepost")) {
         CastM1Case row = modeFists(
            CastM1Case.page("mimosa", move)
               .named("robe_" + move.substring("mimosa_".length()))
               .prepare(held("mimosa_princess_healing_flower_robe"))
               .ongoing(CloverMimosaCombat::worn)
         );
         rows.add(move.equals("mimosa_flower_of_truth") ? contact(row, "mimosa_princess_healing_flower_robe") : row);
      }

      rows.add(
         modeFists(
               CastM1Case.page("mimosa", "mimosa_dream_healing_flower_basket")
                  .named("robe_basket_exit")
                  .ready(basketReady(false))
                  .prepare(held("mimosa_princess_healing_flower_robe"))
                  .during(sneak(CloverMimosaKit.page("mimosa_dream_healing_flower_basket").castAt() + 8))
                  .cleanup(releaseShift())
            )
            .legal(p -> modeFistsLegal(p) && !CloverMimosaCombat.occupied(p))
            .ongoing(CloverMimosaCombat::worn)
      );
      rows.add(modeFists(CastM1Case.page("mimosa", "mimosa_dream_healing_flower_basket").named("robe_basket_placed").ready(basketReady(true)).prepare(s -> {
         held("mimosa_princess_healing_flower_robe").accept(s);
         aimAway("place_robe_basket", true).accept(s);
      }).during(once(3, mc -> {
         CastM1Scenario.key(mc, mc.options.keyShift, false);
         faceTarget(mc);
      })).ongoing(p -> CloverMimosaCombat.worn(p) && !CloverMimosaCombat.occupied(p))));
      rows.add(modeEnding("mimosa", "mimosa_princess_healing_flower_robe"));
      rows.add(dismiss("mimosa", "mimosa_princess_healing_flower_robe"));
   }

   private static Consumer<ClientAudit.Script> held(String mode) {
      return s -> {
         s.waitFor(
            mode + "_available",
            GAME,
            0.0F,
            40.0F,
            mc -> {
               ClientModes.Mode active = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
               return active == null
                  ? serverCheck(
                     mc,
                     p -> !CloverModeService.active(p.getUUID())
                        && (!mode.equals("mimosa_princess_healing_flower_robe") || CloverMimosaCombat.allows(p, mode, p.position()))
                  )
                  : mode.equals(active.state().moveId()) && active.state().held();
            }
         );
         s.action(mode + "_transform", GAME, 0.0F, (mc, a) -> {
            if (ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null) {
               CastM1Scenario.tap(mc, ClientModes.SPIRIT_DIVE);
            }
         });
         s.waitFor(mode + "_held", GAME, 0.0F, 15.0F, mc -> {
            ClientModes.Mode active = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
            return active != null && mode.equals(active.state().moveId()) && active.phase(mc.level.getGameTime()) == ClientModes.Phase.HELD;
         });
      };
   }

   private static CastM1Case modeFists(CastM1Case row) {
      return row.legal(CastM1ElementCases::modeFistsLegal)
         .strike(
            (p, now) -> {
               CloverComboService.Running nativeStep = CloverComboService.running(p);
               return nativeStep != null && "basic_brawl".equals(nativeStep.comboId())
                  ? new CastM1Case.Strike(nativeStep.step(), nativeStep.startTick(), nativeStep.comboId())
                  : CastM1Case.Strike.NONE;
            }
         )
         .body(CastM1ElementCases::legacyPose);
   }

   private static boolean modeFistsLegal(ServerPlayer p) {
      return CloverModeService.active(p.getUUID()) && HitStun.canAct(p) && CloverCastService.casting(p) == null;
   }

   private static CastM1Case contact(CastM1Case row, String mode) {
      ArrayList<CastM1ElementCases.Contact> geometry = new ArrayList<>();
      return row.distance(1.5)
         .strikeContactsAndReturn(mode)
         .ready(
            mc -> {
               faceTarget(mc);
               return CloverShoulderAim.pick(mc.player, 6.0, 6.0, 1.0F) instanceof EntityHitResult hit
                  && hit.getEntity() == CastM1Scenario.target(mc)
                  && serverCheck(mc, p -> SpellClip.sees(p, CastM1Scenario.target(p)));
            }
         )
         .during(
            (mc, age) -> {
               CastM1ElementCases.Contact snapshot = HageQa.onServer(
                  mc,
                  p -> {
                     LivingEntity target = CastM1Scenario.target(p);
                     CloverComboService.Running run = CloverComboService.running(p);
                     if (target != null && (run != null || age <= 2)) {
                        BlockHitResult clip = SpellClip.clip(p.level(), p.getEyePosition(), target.getBoundingBox().getCenter(), p);
                        return new CastM1ElementCases.Contact(
                           p.level().getGameTime(),
                           target.getId(),
                           p.position().toString(),
                           target.position().toString(),
                           target.getHealth(),
                           run == null ? -1 : run.step(),
                           run == null ? -1L : run.startTick(),
                           run == null ? p.getYRot() : run.yaw(),
                           clip.getType().name() + " " + clip.getBlockPos(),
                           p.level().getBlockState(target.blockPosition().above()).toString()
                        );
                     } else {
                        return null;
                     }
                  }
               );
               if (snapshot != null) {
                  geometry.add(snapshot);
               }
            }
         )
         .cleanup(
            s -> s.action(
               row.label + "_contact_geometry",
               GAME,
               0.0F,
               (mc, a) -> Files.writeString(
                  a.output().resolve("contact-" + row.label + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(geometry)
               )
            )
         );
   }

   private static boolean legacyPose(Minecraft mc, int step, String clip, ComboOneMotion.Pose submitted) {
      double partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      double tick = mc.level.getGameTime() + partial;
      ClientCombos.Run run = ClientCombos.current(mc.player.getId(), tick);
      if (run != null
         && "basic_brawl".equals(run.start.comboId())
         && step == run.start.step()
         && submitted != null
         && !(Math.abs(run.local(tick) - run.step.hits()[0]) > 2.0)) {
         ComboOneMotion.Pose reference = PlayerContextPose.fromKeyed(run.pose(tick), mc.player.tickCount + partial);

         for (int joint : new int[]{3, 5}) {
            if (Math.abs(reference.boneRotation(joint).dot(submitted.boneRotation(joint))) < Math.cos(Math.toRadians(5.0))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static CastM1Case modeEnding(String book, String mode) {
      return modeFists(
         CastM1Case.page(book, mode)
            .named("mode_dismissal_start")
            .prepare(held(mode))
            .input(mc -> CastM1Scenario.tap(mc, ClientModes.SPIRIT_DIVE))
            .castStart(
               (mc, after) -> {
                  ClientModes.Mode active = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
                  return active != null && mode.equals(active.state().moveId()) && !active.state().held() && active.state().endTick() >= after - 1L
                     ? active.state().endTick()
                     : -1L;
               }
            )
      );
   }

   private static CastM1Case modeActivation(String book, String mode) {
      return modeFists(
         CastM1Case.page(book, mode).named("mode_activation").input(mc -> CastM1Scenario.tap(mc, ClientModes.SPIRIT_DIVE)).castStart((mc, after) -> {
            ClientModes.Mode active = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
            return active != null && mode.equals(active.state().moveId()) && active.state().startTick() >= after - 1L ? active.state().startTick() : -1L;
         })
      );
   }

   private static CastM1Case dismiss(String book, String mode) {
      long[] end = new long[]{-1L};
      return CastM1Case.page(book, mode)
         .named("mode_dismissal_complete")
         .prepare(held(mode))
         .input(mc -> CastM1Scenario.tap(mc, ClientModes.SPIRIT_DIVE))
         .castStart((mc, after) -> {
            long now = mc.level.getGameTime();
            ClientModes.Mode active = ClientModes.get(mc.player.getId(), now);
            if (active != null && mode.equals(active.state().moveId()) && !active.state().held() && active.state().endTick() >= after - 1L) {
               end[0] = active.state().endTick() + CloverModeRules.endTicks(active.def());
            }

            if (active == null && end[0] >= after && now >= end[0]) {
               IntegratedServer server = mc.getSingleplayerServer();
               UUID id = mc.player.getUUID();
               return (Long)server.submit(() -> {
                  ServerPlayer p = server.getPlayerList().getPlayer(id);
                  return p != null && !CloverModeService.active(id) && CastM1Scenario.fistsLegal(p) ? p.level().getGameTime() : -1L;
               }).join();
            } else {
               return -1L;
            }
         })
         .ongoing(p -> !CloverModeService.active(p.getUUID()));
   }

   private static CastM1Case.During once(final int at, final CastM1Case.Input action) {
      return new CastM1Case.During() {
         private boolean sent;

         @Override
         public void tick(Minecraft mc, int age) throws Exception {
            if (!this.sent && age >= at) {
               action.press(mc);
               this.sent = true;
            }
         }
      };
   }

   private static CastM1Case.During sneak(int tick) {
      CastM1Case.During down = once(tick, mc -> CastM1Scenario.key(mc, mc.options.keyShift, true));
      CastM1Case.During up = once(tick + 5, mc -> CastM1Scenario.key(mc, mc.options.keyShift, false));
      return (mc, age) -> {
         down.tick(mc, age);
         up.tick(mc, age);
      };
   }

   private static Consumer<ClientAudit.Script> aimAway(String label, boolean placed) {
      return s -> {
         if (placed) {
            s.action(label + "_crouch", GAME, 0.0F, (mc, a) -> CastM1Scenario.key(mc, mc.options.keyShift, true));
         }

         int[] stable = new int[]{0};
         s.waitFor(label + "_aim", GAME, 0.0F, 6.0F, mc -> {
            Vec3 point = mc.player.position().add(3.0, placed ? 0.0 : 2.0, 0.0);
            return (!placed || mc.player.isShiftKeyDown()) && ShoulderAimScenario.aimAt(mc, point, stable);
         });
      };
   }

   private static void faceTarget(Minecraft mc) {
      LivingEntity target = CastM1Scenario.target(mc);
      if (target != null) {
         ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), new int[1]);
      }
   }

   private static boolean serverCheck(Minecraft mc, Predicate<ServerPlayer> condition) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      return (Boolean)server.submit(() -> {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         return p != null && condition.test(p);
      }).join();
   }

   private static Predicate<Minecraft> shieldAim(boolean self) {
      int[] streak = new int[]{0};
      return mc -> {
         if (!self) {
            faceTarget(mc);
         }

         boolean ready = serverCheck(mc, p -> CloverNoelleCombat.shieldTarget(p, CloverCastService.aim(p, p.level())) == (self ? p : CastM1Scenario.target(p)));
         streak[0] = ready ? streak[0] + 1 : 0;
         return streak[0] >= 3;
      };
   }

   private static Predicate<Minecraft> basketReady(boolean placed) {
      return mc -> {
         if (placed) {
            ShoulderAimScenario.aimAt(mc, mc.player.position().add(3.0, -0.05, 0.0), new int[1]);
         }

         return serverCheck(
            mc, p -> p.isShiftKeyDown() == placed && CloverMimosaCombat.allows(p, "mimosa_dream_healing_flower_basket", CloverCastService.aim(p, p.level()))
         );
      };
   }

   private static void team(ClientAudit.Script s, boolean join, String[] formerTeam) {
      String name = "cloverQaM1Water";
      if (join) {
         s.action("tag_shield_recipient", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            formerTeam[0] = p.getTeam() == null ? null : p.getTeam().getName();
            return CastM1Scenario.target(p).addTag("clover_qa_m1_water");
         }));
         s.command("create_shield_team", GAME, 0.0F, "team add " + name);
         s.command("shield_recipient_is_ally", GAME, 0.0F, "team join " + name + " @e[tag=clover_qa_m1_water]");
         s.command("shield_caster_is_ally", GAME, 0.0F, "team join " + name + " @a[limit=1]");
      } else {
         s.command("remove_shield_team", GAME, 0.0F, "team remove " + name);
         s.action("restore_shield_caster_team", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            ServerScoreboard board = p.level().getScoreboard();
            PlayerTeam previous = formerTeam[0] == null ? null : board.getPlayerTeam(formerTeam[0]);
            if (previous != null) {
               board.addPlayerToTeam(p.getScoreboardName(), previous);
            }

            return null;
         }));
      }
   }

   private static Consumer<ClientAudit.Script> releasePage(String page) {
      return s -> s.action("release_" + page, GAME, 0.0F, (mc, a) -> CastM1Scenario.key(mc, CastM1Scenario.pageKey(mc, page), false));
   }

   private static Consumer<ClientAudit.Script> releaseShift() {
      return s -> s.action("release_sneak", GAME, 0.0F, (mc, a) -> CastM1Scenario.key(mc, mc.options.keyShift, false));
   }

   private static Consumer<ClientAudit.Script> releaseSprint() {
      return s -> s.action("release_sprint", GAME, 0.0F, (mc, a) -> CastM1Scenario.key(mc, mc.options.keySprint, false));
   }

   private record Contact(
      long tick, int target, String casterFeet, String targetFeet, float health, int step, long start, float yaw, String wall, String headBlock
   ) {
   }
}
