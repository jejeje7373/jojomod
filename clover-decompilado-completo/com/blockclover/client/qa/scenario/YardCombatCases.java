package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MoveHits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class YardCombatCases {
   private YardCombatCases() {
   }

   static void add(List<YardCastCase> out) {
      out.add(YardCastCase.page("yuno", "yuno_towering_tornado", 6.0, 84, 24));
      hawkDirect(out);
      out.add(YardCastCase.page("yuno", "yuno_wind_blades_shower", 7.0, 90, 27));
      hawkBurst(out);
      boolean[] held = new boolean[]{false};
      out.add(new YardCastCase("yuno", "spirit_dive_wind_blades_shower", 7.0, 158, 3, (mc, tick) -> {
         if (tick == 0) {
            KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
         }

         YardCastCase.aim(mc, 3);
         if (tick == 63) {
            long now = mc.level.getGameTime();
            ClientModes.Mode mode = ClientModes.get(mc.player.getId(), now);
            held[0] = mode != null && mode.phase(now) == ClientModes.Phase.HELD;
            HageQa.castPage(mc, "yuno_wind_blades_shower");
         }
      }).after(80).confirmedBy(() -> held[0]));
      out.add(YardCastCase.page("revchi", "revchi_iron_chain_binding", 7.0, 64, 27).after(22));
      out.add(YardCastCase.page("revchi", "revchi_pitless_viper", 7.0, 56, 31).after(24));
      mars(out);
      luck(out);

      for (int i = 0; i < 5; i++) {
         fists(out, i);
      }

      YardAstaCases.add(out);
   }

   private static void hawkDirect(List<YardCastCase> out) {
      String move = "yuno_swift_white_hawk";
      ArrayList<String> shapes = new ArrayList<>();
      boolean[] direct = new boolean[]{false};
      out.add(new YardCastCase("yuno", move, 8.0, 84, 45, (mc, t) -> {
         YardCastCase.aim(mc, Math.max(0, 45 - t));
         if (t == 0) {
            int id = YardCastCase.target(mc).getId();
            HageQa.onServer(mc, p -> {
               MoveHits.observePractice((caster, attack, shape, face, at) -> {
                  if (caster == p && attack.equals(move) && face.getId() == id) {
                     shapes.add(shape);
                  }
               });
               return null;
            });
            HageQa.castPage(mc, move);
         }

         if (t == 82) {
            direct[0] = HageQa.onServer(mc, p -> {
               MoveHits.observePractice(null);
               BlockClover.LOGGER.info("Yard hawk direct verification: shapes {}", shapes);
               return shapes.equals(List.of("path"));
            });
         }
      }).after(38).confirmedBy(() -> direct[0]));
   }

   private static void hawkBurst(List<YardCastCase> out) {
      String move = "yuno_swift_white_hawk";
      int[] press = new int[]{-1};
      long[] start = new long[]{-1L};
      ArrayList<String> shapes = new ArrayList<>();
      boolean[] terminal = new boolean[]{false};
      out.add(new YardCastCase("yuno", "swift_white_hawk_terminal", 8.0, 140, 0, (mc, t) -> {
         DrillProp goal = YardCastCase.target(mc);
         DrillProp neighbor = null;

         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING && prop.spot() == 1) {
               neighbor = prop;
            }
         }

         if (neighbor != null) {
            ShoulderAimScenario.aimAt(mc, neighbor.getBoundingBox().getCenter(), new int[1]);
            if (t == 0) {
               int propId = goal.getId();
               HageQa.onServer(mc, p -> {
                  MoveHits.observePractice((caster, attack, shape, face, at) -> {
                     if (caster == p && move.equals(attack) && face.getId() == propId) {
                        shapes.add(shape);
                     }
                  });
                  return null;
               });
            }

            long now = mc.level.getGameTime();
            if (press[0] < 0 && t >= 9 && t < 78) {
               double separation = Math.abs(faceAt(neighbor, now + 39L).z - faceAt(goal, now + 46L).z);
               if (separation >= 1.76 && separation <= 1.94) {
                  HageQa.castPage(mc, move);
                  press[0] = t;
               }
            }

            CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
            if (cast != null && cast.moveId().equals(move)) {
               start[0] = cast.startTick();
            }

            if (t == 138) {
               terminal[0] = HageQa.onServer(mc, p -> {
                  MoveHits.observePractice(null);
                  BlockClover.LOGGER.info("Yard hawk terminal verification: press {}, shapes {}", press[0], shapes);
                  return shapes.equals(List.of("column"));
               });
            }
         }
      }).impactAt(() -> start[0] + 45L).confirmedBy(() -> terminal[0]));
   }

   private static Vec3 faceAt(DrillProp plate, long tick) {
      double angle = DrillRules.swing(tick, plate.spot());
      return plate.position().add(0.0, -1.125 * Math.cos(angle), -1.125 * Math.sin(angle));
   }

   static void groundedTalos(ClientAudit.Script s) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      long[] start = new long[]{-1L};
      int[] initial = new int[]{0};
      int[] steady = new int[]{0};
      int[] dummyId = new int[]{-1};
      s.action("talos_grounded_dummy_setup", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverMarsCombat.forget(p);
         CloverMana.fill(p);
         p.getCooldowns().removeCooldown(BlockClover.id("mars_talos_puppet_cluster"));
         Vec3 at = SiteGround.anchor("yard", "dummy_1").add(-5.3, 0.0, 0.0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
         DrillProp dummy = Drills.props(p, DrillProp.Kind.DUMMY).stream().filter(e -> e.spot() == 0).findFirst().orElseThrow();
         dummyId[0] = dummy.getId();
         initial[0] = QuestService.state(p).drillHits.getOrDefault("dummies", Map.of()).getOrDefault(0, 0);
         return null;
      }));
      s.waitFor("talos_aim_at_straw", game, 0.5F, 12.0F, mc -> {
         Entity dummy = mc.level.getEntity(dummyId[0]);
         return dummy != null && ShoulderAimScenario.aimAt(mc, dummy.getBoundingBox().getCenter(), steady);
      });
      s.action("talos_normal_page_key", game, 0.0F, (mc, log) -> HageQa.castPage(mc, "mars_talos_puppet_cluster"));
      s.waitFor("talos_observe_order", game, 0.0F, 6.0F, mc -> {
         CloverMarsEventPayload cast = ClientMarsEffects.latest(mc.player.getId(), "mars_talos_puppet_cluster");
         if (cast != null && mc.level.getGameTime() - cast.start() <= 35L) {
            start[0] = cast.start();
            return true;
         } else {
            return false;
         }
      });
      s.action(
         "talos_grounded_fist_contact",
         game,
         4.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               DrillProp dummy = (DrillProp)p.level().getEntity(dummyId[0]);
               long impact = p.level().getGameTime() - dummy.sinceHit();
               int credit = QuestService.state(p).drillHits.getOrDefault("dummies", Map.of()).getOrDefault(0, 0);
               int cap = CloverMarsKit.page("mars_talos_puppet_cluster").targetCap();
               boolean onBeat = impact == start[0] + CloverMarsGeometry.puppetHit(2);
               HageQa.result(
                  log,
                  "talos_hit_grounded_straw_on_punch",
                  dummy.sinceHit() >= 0L && onBeat && credit == initial[0] + cap,
                  "start=" + start[0] + ", impact=" + impact + ", credit=" + initial[0] + " -> " + credit + ", bounds=" + dummy.getBoundingBox()
               );
               return null;
            }
         )
      );
   }

   static void equip(Minecraft mc, int form) throws Exception {
      HageQa.onServer(mc, p -> {
         CloverLuckCombat.forget(p);
         CloverMana.fill(p);
         return null;
      });
      switch (form) {
         case 1:
            HageQa.castPage(mc, "luck_thunder_god_gloves");
            break;
         case 2:
         case 4:
            HageQa.castPage(mc, "luck_thunder_god_boots");
            break;
         case 3:
            KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      }
   }

   private static void luck(List<YardCastCase> out) {
      for (String page : List.of("luck_lightning_blitz", "luck_thunderclap_crumbling_orb")) {
         boolean orb = page.equals("luck_thunderclap_crumbling_orb");

         for (int form : List.of(0, orb ? 1 : 2)) {
            int lead = orb ? (form == 0 ? 23 : 17) : 10;
            boolean[] equipped = new boolean[]{false};
            out.add(
               new YardCastCase("luck", page + (form == 0 ? "" : (orb ? "_gloves" : "_boots")), orb ? 7.0 : (form == 0 ? 4.0 : 6.0), 55, lead, (mc, t) -> {
                  YardCastCase.aim(mc, Math.max(0, lead - t));
                  if (t == 0) {
                     CloverLuckStatus status = CloverLuckStatus.of(mc.player);
                     equipped[0] = status.boots() == (form == 2) && status.gloves() == (form == 1);
                     HageQa.castPage(mc, page);
                  }
               }).withSetup(mc -> equip(mc, form)).after(orb ? 13 : 5).confirmedBy(() -> equipped[0])
            );
         }
      }

      for (int form : List.of(2, 1, 3)) {
         String name = switch (form) {
            case 1 -> "gloves";
            case 2 -> "boots";
            default -> "both";
         };

         for (int i = 0; i < 4; i++) {
            if (i != 3 || form != 1 && form != 3) {
               luckChain(out, name, i, form);
            } else {
               YardLuckFourthStrike.add(out, form);
            }
         }
      }

      sprint(out);
      bufferedPlate(out);

      for (String id : List.of("blitz_overcharged", "orb_overcharged", "orb_overcharged_splash", "m1_overcharged_finisher_arc")) {
         charged(out, id);
      }

      out.add(YardCastCase.page("luck", "luck_mana_sense_flicker", 5.0, 42, 0).withSetup(mc -> equip(mc, 0)).withoutCredit());
   }

   private static void stand(Minecraft mc, Vec3 point) throws Exception {
      HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), point.x, point.y, point.z, Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      });
   }

   static void clickAttack(Minecraft mc) throws ReflectiveOperationException {
      Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
      button.setAccessible(true);
      MouseButtonInfo left = new MouseButtonInfo(0, 0);
      button.invoke(mc.mouseHandler, mc.getWindow().handle(), left, 1);
      button.invoke(mc.mouseHandler, mc.getWindow().handle(), left, 0);
   }

   private static void luckChain(List<YardCastCase> out, String name, int step, int form) {
      CloverLuckKit.Combos kit = CloverLuckKit.DATA.combos();

      List<CloverLuckKit.ComboStep> sequence = switch (form) {
         case 1 -> kit.gloves();
         case 2 -> kit.boots();
         default -> kit.both();
      };
      Vec3[] origin = new Vec3[]{Vec3.ZERO};
      int[] lastCommanded = new int[]{0};
      int[] returnedAt = new int[]{-1};
      int[] started = new int[]{-1};
      long[] impact = new long[]{-1L};
      int lead = sequence.get(step).hit();

      for (int prior = 0; prior < step; prior++) {
         lead += sequence.get(prior).chain();
      }

      int plannedLead = lead;
      int phaseStart = form == 2 && step == 3 ? 32 : 10;
      boolean[] sampled = new boolean[]{false};
      out.add(
         new YardCastCase(
               "luck",
               name + "_m1_" + (step + 1),
               2.15,
               132,
               0,
               (mc, t) -> {
                  if (t == 0 && step > 0) {
                     stand(mc, origin[0].add(-12.0, 0.0, 0.0));
                  }

                  YardCastCase.aim(mc, 0);
                  CloverLuckStatus state = CloverLuckStatus.of(mc.player);
                  if (started[0] < 0) {
                     boolean ready = state.boots() == (form != 1) && state.gloves() == (form != 2);
                     if (!ready && t == 15) {
                        equip(mc, form);
                     }

                     long phase = Math.floorMod(mc.level.getGameTime() + plannedLead + 2L, 64L);
                     if (t >= 7 && ready && phase >= phaseStart && phase <= phaseStart + 2) {
                        clickAttack(mc);
                        started[0] = t;
                     }
                  } else if (state.meleeForm() == form && state.meleeStep() >= 0) {
                     int current = state.meleeStep();
                     if (current == step) {
                        impact[0] = state.meleeStart() + sequence.get(step).hit();
                        if (!sampled[0] && mc.level.getGameTime() >= impact[0]) {
                           int plateId = YardCastCase.target(mc).getId();
                           HageQa.onServer(
                              mc,
                              p -> {
                                 DrillProp plate = (DrillProp)p.level().getEntity(plateId);
                                 AABB box = plate.getBoundingBox();
                                 BlockClover.LOGGER
                                    .info(
                                       "Yard Luck impact: {} {} tick {} expected {}, yaw {}, feet {}, face {}, nearest eye {}, visible {}, sinceHit {}",
                                       new Object[]{
                                          name,
                                          step + 1,
                                          p.level().getGameTime(),
                                          impact[0],
                                          CloverLuckStatus.of(p).meleeYaw(),
                                          p.position(),
                                          box.getCenter(),
                                          Math.sqrt(box.distanceToSqr(p.getEyePosition())),
                                          plate.visibleFrom(p),
                                          plate.sinceHit()
                                       }
                                    );
                                 return null;
                              }
                           );
                           sampled[0] = true;
                        }
                     } else if (current < step && current + 1 > lastCommanded[0]) {
                        long age = mc.level.getGameTime() - state.meleeStart();
                        if (current + 1 == step) {
                           if (returnedAt[0] < 0) {
                              if (age < sequence.get(current).hit() + 1) {
                                 return;
                              }

                              int plateId = YardCastCase.target(mc).getId();
                              HageQa.onServer(mc, p -> {
                                 CloverLuckStatus previous = CloverLuckStatus.of(p);
                                 long handoff = Math.max(p.level().getGameTime() + 2L, previous.meleeStart() + sequence.get(current).chain());
                                 Vec3 face = faceAt((DrillProp)p.level().getEntity(plateId), handoff + sequence.get(step).hit());
                                 p.teleportTo(p.level(), origin[0].x, origin[0].y, face.z, Set.of(), -90.0F, 0.0F, true);
                                 p.setDeltaMovement(Vec3.ZERO);
                                 return null;
                              });
                              returnedAt[0] = t;
                              return;
                           }

                           if (t <= returnedAt[0]) {
                              return;
                           }

                           CloverShoulderAim.StrikeAim sight = CloverShoulderAim.strikeAim(mc.player);
                           if (sight.targetId() != YardCastCase.target(mc).getId() && age + 5L < sequence.get(current).length()) {
                              return;
                           }

                           BlockClover.LOGGER
                              .info(
                                 "Yard Luck link: {} {} previous age {} aimed {} plate {}",
                                 new Object[]{name, step + 1, age, sight.targetId(), YardCastCase.target(mc).getId()}
                              );
                        }

                        clickAttack(mc);
                        lastCommanded[0] = current + 1;
                     }
                  }
               }
            )
            .withSetup(mc -> {
               origin[0] = mc.player.position();
               equip(mc, form);
            })
            .confirmedBy(() -> impact[0] >= 0L)
            .impactAt(() -> impact[0])
      );
   }

   private static void fists(List<YardCastCase> out, int step) {
      int[] presses = new int[step + 1];
      presses[0] = 7;

      for (int i = 1; i <= step; i++) {
         presses[i] = presses[i - 1] + (int)Math.ceil(MeleeComboChain.chainFrames(i - 1) / 3.0) + 1;
      }

      if (step > 0) {
         presses[step] += 4;
      }

      int finalPress = presses[step];
      int lead = (MeleeComboChain.contactFrame(step) + 2) / 3;
      Vec3[] origin = new Vec3[]{Vec3.ZERO};
      long[] impact = new long[]{-1L};
      out.add(new YardCastCase("unarmed", "fists_m1_" + (step + 1), 2.0, finalPress + 56, lead, (mc, t) -> {
         if (t == 0 && step > 0) {
            stand(mc, origin[0].add(-12.0, 0.0, 0.0));
         }

         if (t == finalPress - 3 && step > 0) {
            stand(mc, origin[0]);
         }

         YardCastCase.aim(mc, Math.max(0, finalPress + lead - t));

         for (int press : presses) {
            if (t == press) {
               KeyMapping.click(mc.options.keyAttack.getKey());
            }
         }

         if (t > finalPress && t <= finalPress + lead + 12) {
            MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
            if (state.active(mc.level.getGameTime()) && state.step() == step) {
               impact[0] = (state.startFrame() + MeleeComboChain.contactFrame(step) + 2L) / 3L;
            }
         }
      }).withSetup(mc -> origin[0] = mc.player.position()).after(finalPress).confirmedBy(() -> impact[0] >= 0L).impactAt(() -> impact[0]));
   }

   private static void bufferedPlate(List<YardCastCase> out) {
      int[] first = new int[]{-1};
      int[] queued = new int[]{-1};
      boolean[] approached = new boolean[]{false};
      boolean[] released = new boolean[]{false};
      long[] previous = new long[]{-1L};
      long[] impact = new long[]{-1L};
      List<CloverLuckKit.ComboStep> chain = CloverLuckKit.DATA.combos().boots();
      out.add(
         new YardCastCase(
               "luck",
               "boots_buffered_disc",
               5.0,
               115,
               0,
               (mc, t) -> {
                  DrillProp prop = YardCastCase.target(mc);
                  CloverLuckStatus state = CloverLuckStatus.of(mc.player);
                  if (queued[0] >= 0 && t > queued[0] + 1) {
                     ShoulderAimScenario.aimAt(mc, mc.player.getEyePosition().add(-4.0, 0.0, 3.0), new int[1]);
                  } else {
                     YardCastCase.aim(mc, 0);
                  }

                  int target = CloverShoulderAim.strikeAim(mc.player).targetId();
                  if (first[0] < 0) {
                     if (!state.boots() && t == 17) {
                        equip(mc, 2);
                     }

                     if (t >= 16 && state.boots() && target == prop.getId() && Math.floorMod(mc.level.getGameTime(), 32L) < 7L) {
                        first[0] = t;
                        KeyMapping.click(mc.options.keyAttack.getKey());
                     }
                  } else {
                     if (state.meleeForm() == 2 && state.meleeStep() == 0) {
                        previous[0] = state.meleeStart();
                        if (queued[0] < 0 && target == prop.getId() && mc.level.getGameTime() < previous[0] + chain.getFirst().chain() - 1L) {
                           queued[0] = t;
                           KeyMapping.click(mc.options.keyAttack.getKey());
                        }
                     }

                     if (queued[0] >= 0 && t > queued[0] + 1 && target != prop.getId()) {
                        released[0] = true;
                     }

                     if (queued[0] >= 0 && !approached[0]) {
                        int plateId = prop.getId();
                        approached[0] = HageQa.onServer(mc, p -> {
                           if (p.level().getGameTime() <= previous[0] + chain.getFirst().hit()) {
                              return false;
                           } else {
                              DrillProp plate = (DrillProp)p.level().getEntity(plateId);
                              Vec3 face = faceAt(plate, previous[0] + chain.getFirst().chain() + chain.get(1).hit());
                              p.teleportTo(p.level(), plate.getX() - 1.85, p.getY(), face.z, Set.of(), 90.0F, 0.0F, true);
                              p.setDeltaMovement(Vec3.ZERO);
                              return true;
                           }
                        });
                     }

                     if (state.meleeForm() == 2 && state.meleeStep() == 1 && previous[0] >= 0L && state.meleeStart() == previous[0] + chain.getFirst().chain()) {
                        impact[0] = state.meleeStart() + chain.get(1).hit();
                     }

                     if (t == 90) {
                        BlockClover.LOGGER
                           .info(
                              "Yard Luck buffer first {} queued {} approached {} released {} previous {} required {}",
                              new Object[]{first[0], queued[0], approached[0], released[0], previous[0], impact[0]}
                           );
                     }
                  }
               }
            )
            .withSetup(mc -> equip(mc, 2))
            .confirmedBy(() -> queued[0] >= 0 && released[0] && approached[0] && impact[0] >= 0L)
            .impactAt(() -> impact[0])
      );
   }

   private static void sprint(List<YardCastCase> out) {
      boolean[] seen = new boolean[]{false};
      int press = 16;
      out.add(new YardCastCase("luck", "boots_flying_blitz_strike", 3.4, press + 48, 0, (mc, t) -> {
         YardCastCase.aim(mc, 0);
         if (t == press - 5) {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
         }

         if (t == press) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         if (t == press + 1) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
         }

         if (t > press && t < press + 18) {
            seen[0] |= CloverLuckStatus.of(mc.player).meleeForm() == 4;
         }
      }).withSetup(mc -> equip(mc, 2)).after(press).confirmedBy(() -> seen[0]));
   }

   static void finisherComparison(List<YardCastCase> out) {
      charged(out, "m1_overcharged_finisher_arc");
      charged(out, "m1_overcharged_finisher_arc_blocked");
   }

   private static void charged(List<YardCastCase> out, String id) {
      boolean finisher = id.startsWith("m1");
      boolean splash = id.endsWith("splash") || finisher;
      boolean blocked = id.endsWith("_blocked");
      String move = finisher ? "luck_melee" : (id.startsWith("orb") ? "luck_thunderclap_crumbling_orb" : "luck_lightning_blitz");
      Vec3[] stand = new Vec3[]{Vec3.ZERO};
      Vec3[] practice = new Vec3[]{Vec3.ZERO};
      int[] enemy = new int[]{-1};
      boolean[] charged = new boolean[]{false};
      boolean[] confirmed = new boolean[]{false};
      boolean[] ring = new boolean[]{false};
      long[] swingStart = new long[]{-1L};
      int[] returned = new int[]{-1};
      int[] phaseStart = new int[]{-1};
      int last = finisher ? 119 : 84;
      YardCastCase row = new YardCastCase(
            "luck",
            id,
            finisher ? 2.7 : 6.0,
            last + 56 + (finisher ? 65 : 0),
            4,
            (mc, inputAge) -> {
               int t = inputAge;
               if (finisher) {
                  if (phaseStart[0] < 0 && Math.floorMod(mc.level.getGameTime(), 64) == 5) {
                     phaseStart[0] = inputAge;
                  }

                  if (phaseStart[0] < 0) {
                     return;
                  }

                  t = inputAge - phaseStart[0];
               }

               if (t == 0) {
                  practice[0] = stand[0].add(-14.0, 0.0, 0.0);
                  stand(mc, practice[0]);
                  int idPlate = YardCastCase.target(mc).getId();
                  enemy[0] = HageQa.onServer(mc, p -> {
                     if (splash) {
                        CloverLuckCombat.observePracticeBurst((caster, prop, meleex) -> {
                           if (caster == p && prop.getId() == idPlate && meleex == finisher) {
                              ring[0] = true;
                              if (finisher) {
                                 YardLuckFinisherTrace.ring(caster, prop);
                              }
                           }
                        });
                     }

                     Mob mobx = sparringOpponent(p);
                     mobx.setNoAi(true);
                     mobx.setPersistenceRequired();
                     mobx.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
                     mobx.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                     mobx.setHealth(180.0F);
                     mobx.snapTo(practice[0].x + 1.75, practice[0].y, practice[0].z, 90.0F, 0.0F);
                     p.level().addFreshEntity(mobx);
                     if (finisher) {
                        YardLuckFinisherTrace.begin(p, mobx.getId(), idPlate);
                     }

                     return mobx.getId();
                  });
               }

               Entity mob = mc.level.getEntity(enemy[0]);
               if (t < 48 && mob != null) {
                  ShoulderAimScenario.aimAt(mc, mob.getBoundingBox().getCenter(), new int[1]);
               }

               if (t == 6) {
                  HageQa.castPage(mc, "luck_mana_sense_flicker");
               }

               if (t == 12) {
                  HageQa.onServer(mc, p -> {
                     Mob attacker = (Mob)p.level().getEntity(enemy[0]);
                     p.invulnerableTime = 0;
                     p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 1.0F);
                     return null;
                  });
               }

               if (t == 28) {
                  stand(mc, practice[0]);
               }

               if (t == 35) {
                  if (finisher) {
                     clickAttack(mc);
                  } else {
                     KeyMapping.click(mc.options.keyAttack.getKey());
                  }
               }

               if (t == 58) {
                  charged[0] = CloverLuckStatus.of(mc.player).staticStacks() == 3;
                  stand(mc, finisher ? practice[0] : stand[0]);
               }

               if (finisher && (t == 89 || t == 99 || t == 107)) {
                  ShoulderAimScenario.aimAt(mc, mc.player.getEyePosition().add(-6.0, 0.0, 0.0), new int[1]);
                  clickAttack(mc);
               }

               CloverLuckStatus melee = CloverLuckStatus.of(mc.player);
               if (finisher
                  && returned[0] < 0
                  && t >= 110
                  && melee.meleeStep() == 2
                  && mc.level.getGameTime() - melee.meleeStart() >= CloverLuckKit.DATA.combos().both().get(2).hit() + 1) {
                  double lane = YardCastCase.target(mc).getZ() + (blocked ? -1.76 : -0.36);
                  stand(mc, new Vec3(stand[0].x, stand[0].y, lane + 0.08));
                  returned[0] = t;
               }

               if (t == (finisher ? 101 : last - 4)) {
                  int plateId = YardCastCase.target(mc).getId();
                  HageQa.onServer(mc, p -> {
                     Entity target = p.level().getEntity(enemy[0]);
                     if (!splash) {
                        target.discard();
                        return null;
                     } else {
                        Entity plate = p.level().getEntity(plateId);
                        Vec3 center = faceAt((DrillProp)plate, p.level().getGameTime() + (finisher ? 32 : 22));
                        double z = finisher ? plate.getZ() + (blocked ? -1.76 : -0.36) : center.z;
                        target.snapTo(center.x - (finisher ? 0.68 : 0.72), stand[0].y, z, 90.0F, 0.0F);
                        return null;
                     }
                  });
               }

               if (finisher && t >= 84 && t <= last + 18) {
                  CloverLuckStatus state = CloverLuckStatus.of(mc.player);
                  if (t <= last && state.staticStacks() == 3) {
                     charged[0] = true;
                  }

                  if (state.meleeStart() != swingStart[0]) {
                     swingStart[0] = state.meleeStart();
                     BlockClover.LOGGER
                        .info(
                           "Yard Full Charge finisher: input age {} step {} start {} Static {} feet {}",
                           new Object[]{t, state.meleeStep(), state.meleeStart(), state.staticStacks(), mc.player.position()}
                        );
                  }
               }

               if (t >= (finisher ? last - 10 : last - 3) && t <= last + 22) {
                  if (splash && mob != null) {
                     ShoulderAimScenario.aimAt(mc, mob.getBoundingBox().getCenter(), new int[1]);
                  } else {
                     YardCastCase.aim(mc, Math.max(0, last + 5 - t));
                  }
               }

               if (finisher && returned[0] >= 0 && t == returned[0] + 1) {
                  clickAttack(mc);
               }

               if (!finisher && t == last) {
                  HageQa.castPage(mc, move);
               }

               if (finisher && t > last && t <= last + 39 && melee.meleeStep() == 3 && melee.staticStacks() == 0) {
                  YardLuckFinisherTrace.recordUpkeep(melee.zeroUpkeepUntil(), mc.level.getGameTime());
               }

               if (finisher && t == last + 12) {
                  HageQa.onServer(
                     mc,
                     p -> {
                        Entity target = p.level().getEntity(enemy[0]);
                        CloverLuckStatus status = CloverLuckStatus.of(p);
                        BlockClover.LOGGER
                           .info(
                              "Yard finisher contact: caster={} actor={} yaw={} hp={} static={} step={} zeroUpkeep={}",
                              new Object[]{
                                 p.position(),
                                 target.position(),
                                 status.meleeYaw(),
                                 ((Mob)target).getHealth(),
                                 status.staticStacks(),
                                 status.meleeStep(),
                                 status.zeroUpkeepUntil()
                              }
                           );
                        return null;
                     }
                  );
               }

               if (!finisher && t > last && t <= last + 39) {
                  CloverLuckEventPayload event = ClientLuckEffects.latest(mc.player.getId(), move);
                  if (event != null
                     && event.overcharged()
                     && (
                        !splash
                           || ClientLuckEffects.events(mc.player.getId(), event.start(), move)
                              .stream()
                              .anyMatch(e -> e.event().equals("hit") && e.targetId() == enemy[0])
                     )) {
                     confirmed[0] = true;
                  }
               }

               if (t == last + 40 && splash) {
                  CloverLuckEventPayload event = ClientLuckEffects.latest(mc.player.getId(), move);
                  if (event != null) {
                     for (CloverLuckEventPayload hit : ClientLuckEffects.events(mc.player.getId(), event.start(), move)) {
                        if (hit.event().equals("hit")) {
                           BlockClover.LOGGER
                              .info(
                                 "Yard charged impact: {} at {} hit {} on actor {} face {}",
                                 new Object[]{move, hit.tick(), hit.pos(), hit.targetId(), faceAt(YardCastCase.target(mc), hit.tick())}
                              );
                        }
                     }
                  }
               }

               if (t == last + 50 && splash) {
                  HageQa.onServer(mc, p -> {
                     CloverLuckCombat.observePracticeBurst(null);
                     if (finisher) {
                        YardLuckFinisherTrace.finish(p);
                     }

                     Entity target = p.level().getEntity(enemy[0]);
                     if (target != null) {
                        target.discard();
                     }

                     return null;
                  });
               }
            }
         )
         .withSetup(mc -> {
            stand[0] = mc.player.position();
            equip(mc, 3);
         })
         .after(last)
         .confirmedBy(() -> charged[0] && (finisher ? YardLuckFinisherTrace.confirmed(blocked) : confirmed[0] && (!splash || ring[0])));
      if (finisher && !blocked) {
         row = row.impactAt(YardLuckFinisherTrace::impactTick);
      }

      out.add(blocked ? row.withoutCredit() : row);
   }

   private static void mars(List<YardCastCase> out) {
      YardHarpeCases.add(out);
      out.add(YardCastCase.page("mars", "mars_talos_puppet_cluster", 6.0, 110, 0).withoutCredit());
      out.add(YardCastCase.page("mars", "mars_nemean_armor", 6.0, 80, 0).withoutCredit());

      for (boolean titan : List.of(false, true)) {
         for (int step = 0; step < 3; step++) {
            marsSwing(out, titan, step, false);
         }
      }

      marsSwing(out, false, 2, true);
   }

   static void titanSlamComparison(List<YardCastCase> rows) {
      marsSwing(rows, true, 2, false, false);
      marsSwing(rows, true, 2, false, true);
   }

   private static void marsSwing(List<YardCastCase> out, boolean titan, int step, boolean offered) {
      marsSwing(out, titan, step, offered, false);
   }

   private static void marsSwing(List<YardCastCase> out, boolean titan, int step, boolean offered, boolean wide) {
      String move = titan ? "mars_heavy_armored_titan" : "mars_laevateinn";
      int[] presses = titan ? new int[]{103, 129, 159} : (offered ? new int[]{103, 133, 160} : new int[]{54, 84, 111});
      int finalPress = presses[step];
      int lead = CloverMarsKit.page(move).windup()[step];
      boolean[] ready = new boolean[]{false};
      boolean hook = titan && step == 1;
      boolean timeContact = !wide && (titan && step >= 1 || offered);
      int[] aimedPress = new int[]{-1};
      double distance = wide ? 9.0 : (titan ? (hook ? 6.35 : 5.6) : 7.0);
      YardCastCase row = new YardCastCase(
            "mars",
            move + "_" + (step + 1) + (offered ? "_offered" : "") + (wide ? "_outside" : ""),
            distance,
            finalPress + lead + (timeContact ? 78 : 19),
            lead,
            (mc, t) -> {
               if (t < finalPress - 4 && step > 0) {
                  ShoulderAimScenario.aimAt(mc, mc.player.getEyePosition().add(-6.0, 0.0, 0.0), new int[1]);
               } else if (titan && step == 1) {
                  DrillProp prop = YardCastCase.target(mc);
                  double phase = DrillRules.swing(mc.level.getGameTime() + Math.max(0, finalPress + lead - t), prop.spot());
                  double z = prop.getZ() - 1.125 * Math.sin(phase);
                  Vec3 center = CloverMarsGeometry.titanCenter(1);
                  Vec3 feet = mc.player.position();
                  double aim = Math.atan2(z - feet.z, prop.getX() - feet.x) - Math.atan2(center.x, -center.z);
                  if (t > finalPress) {
                     aim += Math.toRadians(24.0 * Math.sin((t - finalPress) * 0.19));
                  }

                  ShoulderAimScenario.aimAt(mc, feet.add(6.35 * Math.cos(aim), 1.28, 6.35 * Math.sin(aim)), new int[1]);
               } else {
                  YardCastCase.aim(mc, timeContact && t >= finalPress ? lead : Math.max(0, finalPress + lead - t));
               }

               if (t == 0) {
                  HageQa.castPage(mc, !titan && !offered ? move : "mars_nemean_armor");
               }

               if ((titan || offered) && t == 35 || titan && t == 48) {
                  armorBlow(mc);
               }

               if (titan && t == 56) {
                  KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
               }

               if (offered && t == 49) {
                  HageQa.castPage(mc, move);
               }

               if (offered && t == finalPress - 5) {
                  mc.options.keyShift.setDown(true);
               }

               if (offered && (aimedPress[0] >= 0 && t == aimedPress[0] + 2 || t == finalPress + 58)) {
                  mc.options.keyShift.setDown(false);
               }

               if (timeContact && aimedPress[0] < 0 && t >= finalPress && t < finalPress + 57) {
                  int plateId = YardCastCase.target(mc).getId();
                  if (HageQa.onServer(mc, p -> reachesMovingPlate(p, plateId, move, step, lead, titan))) {
                     aimedPress[0] = t;
                  }
               }

               for (int i = 0; i <= step; i++) {
                  boolean press = t == (i == step && timeContact ? aimedPress[0] : presses[i]);
                  if (press) {
                     CloverMarsStatus status = CloverMarsStatus.of(mc.player);
                     if (i == step) {
                        ready[0] = (titan ? status.titanNext() == step : status.swordNext() == step)
                           && (!offered || mc.player.isShiftKeyDown() && status.facets() > 0);
                     }

                     if (titan) {
                        KeyMapping.click(mc.options.keyAttack.getKey());
                     } else {
                        HageQa.castPage(mc, move);
                     }
                  }
               }
            }
         )
         .withSetup(mc -> HageQa.onServer(mc, p -> {
            CloverMarsCombat.forget(p);
            p.getCooldowns().removeCooldown(BlockClover.id("mars_heavy_armored_titan"));
            return null;
         }))
         .after(finalPress + lead - 2)
         .confirmedBy(() -> ready[0]);
      out.add(wide ? row.withoutCredit() : row);
   }

   private static boolean reachesMovingPlate(ServerPlayer p, int plateId, String move, int step, int windup, boolean titan) {
      DrillProp prop = (DrillProp)p.level().getEntity(plateId);
      Vec3 raw = CloverCastService.aim(p, p.level());
      Vec3 v = raw.subtract(p.position());
      float yaw = (float)Math.toDegrees(Math.atan2(-v.x, v.z));
      AABB box = AABB.ofSize(faceAt(prop, p.level().getGameTime() + 1L + windup), 0.15, 1.0, 1.0);
      if (titan) {
         Vec3 center = CloverMarsGeometry.world(p.position(), yaw, CloverMarsGeometry.titanCenter(step));
         double radius = CloverMarsGeometry.titanRadius(step) - 0.17;
         return box.distanceToSqr(center) < radius * radius;
      } else {
         double reach = Math.min(1.0, CloverMarsKit.page(move).range() / Math.max(1.0E-5, v.horizontalDistance()));
         Vec3 probe = p.position().add(v.scale(reach)).add(0.0, 0.02, 0.0);
         Vec3 aim = new Vec3(probe.x, CloverCastService.ground(p.level(), probe), probe.z);
         Vec3 local = CloverMarsGeometry.local(p.position(), yaw, aim);
         return CloverMarsGeometry.swordHits(step, p.position(), yaw, local, box);
      }
   }

   private static Mob sparringOpponent(ServerPlayer p) {
      Cow mob = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      Combat.claim(mob, "chain_bandit", 1, null, false);
      return mob;
   }

   private static void armorBlow(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         Mob opponent = sparringOpponent(p);
         Vec3 front = p.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(3.0).add(p.position());
         opponent.snapTo(front.x, front.y, front.z, 0.0F, 0.0F);
         p.level().addFreshEntity(opponent);
         p.invulnerableTime = 0;
         p.hurtServer(p.level(), p.damageSources().mobAttack(opponent), 1.0F);
         opponent.discard();
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      });
   }
}
