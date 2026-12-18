package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.magic.vfx.CloverClashEffects;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class YardElementCases {
   private YardElementCases() {
   }

   static Map<String, Object> evidence(Minecraft mc, YardCastCase row, long inputTick) {
      if (!row.book().equals("sekke") && !row.book().equals("lotus")) {
         return Map.of();
      } else {
         ArrayList<Map<String, Object>> outcomes = new ArrayList<>();

         for (long tick = inputTick; tick <= mc.level.getGameTime(); tick++) {
            if (row.book().equals("lotus")) {
               for (CloverLotusEventPayload event : ClientLotusEffects.events(mc.player.getId(), tick)) {
                  outcomes.add(
                     Map.of(
                        "event",
                        event.event(),
                        "tick",
                        event.tick(),
                        "start",
                        event.start(),
                        "move",
                        event.move(),
                        "target",
                        event.targetId(),
                        "position",
                        List.of(event.pos().x, event.pos().y, event.pos().z)
                     )
                  );
               }
            } else {
               for (CloverSekkeEventPayload event : ClientSekkeEffects.events(mc.player.getId(), tick)) {
                  outcomes.add(
                     Map.of(
                        "event",
                        event.event(),
                        "tick",
                        event.tick(),
                        "start",
                        event.start(),
                        "move",
                        event.move(),
                        "piece",
                        event.index(),
                        "target",
                        event.targetId(),
                        "position",
                        List.of(event.pos().x, event.pos().y, event.pos().z)
                     )
                  );
               }
            }
         }

         DrillProp face = YardCastCase.target(mc);
         int plateId = face == null ? -1 : face.getId();
         return row.id().equals("sekke_magnum_cannonball_lob_floor_splash")
            ? Map.of("outcomes", outcomes, "plateEntity", plateId, "surface", "temporary oak landing one block above the yard floor beneath the swinging disc")
            : Map.of("outcomes", outcomes, "plateEntity", plateId);
      }
   }

   static void add(List<YardCastCase> out) {
      out.add(YardCastCase.page("magna", "magna_exploding_fireball", 6.0, 48, 34).after(30));
      out.add(YardCastCase.page("magna", "magna_exploding_buckshot", 6.0, 60, 43).after(38));
      out.add(YardCastCase.page("magna", "magna_flame_rope_binding", 6.0, 52, 31).after(30));
      out.add(YardCastCase.page("magna", "magna_grand_slam", 6.0, 48, 34).after(30));
      out.add(YardCastCase.page("magna", "magna_prison_kill_buckshot", 6.0, 66, 52).after(50));
      out.add(secondaryHit("magna", "magna_exploding_fireball", "burst", 1.4, 31));
      out.add(secondaryHit("magna", "magna_grand_slam", "downrange", 3.5, 31));
      out.add(unionCannon());
      out.add(YardCastCase.page("mimosa", "mimosa_flower_of_truth", 6.0, 52, 0).after(35));
      out.add(healingTouch());
      out.add(YardCastCase.page("noelle", "noelle_sea_dragons_waterball", 6.0, 52, 37).after(28));
      out.add(secondaryHit("noelle", "noelle_sea_dragons_waterball", "splash", 1.3, 30));
      out.add(YardCastCase.page("noelle", "noelle_water_shield", 6.0, 44, 0).after(28));
      out.add(YardCastCase.page("noelle", "noelle_sea_dragons_nest", 6.0, 55, 0).withoutCredit());
      out.add(YardCastCase.page("lotus", "lotus_smoke_garden", 6.0, 90, 0).after(36));
      out.add(YardCastCase.page("lotus", "lotus_degenerate_kings_smoke_prison", 6.0, 160, 0).after(64));
      out.add(YardCastCase.page("lotus", "lotus_smoke_binding_cross_prison", 4.5, 48, 0).after(26));
      out.add(YardCastCase.page("lotus", "lotus_hermits_thick_smoke", 6.0, 65, 0).withoutCredit());
      out.add(needleBlast());
      out.add(YardCastCase.page("sekke", "sekke_mana_whip", 6.0, 135, 37).after(35));
      out.add(laterLash(2, 58));
      out.add(laterLash(3, 85));
      out.add(laterLash(4, 119));
      out.add(YardCastCase.page("sekke", "sekke_poison_lizard", 5.0, 60, 24).after(38));
      out.add(regularCannon());
      out.add(cannonLob(false));
      out.add(cannonLob(true));
   }

   private static YardCastCase needleBlast() {
      boolean[] fired = new boolean[]{false};
      long[] impact = new long[]{-1L};
      return new YardCastCase("sekke", "sekke_mana_blast", 6.0, 128, 0, (mc, tick) -> {
         YardCastCase.aim(mc, 0);
         if (!fired[0] && Math.floorMod(mc.level.getGameTime(), 64) == 53) {
            HageQa.castPage(mc, "sekke_mana_blast");
            fired[0] = true;
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         DrillProp prop = YardCastCase.target(mc);
         if (cast != null && cast.moveId().equals("sekke_mana_blast") && prop != null) {
            for (CloverSekkeEventPayload event : ClientSekkeEffects.events(mc.player.getId(), cast.startTick())) {
               if (event.event().equals("hit") && event.targetId() == prop.getId()) {
                  impact[0] = event.tick();
               }
            }
         }
      }).after(23).impactAt(() -> impact[0]);
   }

   private static YardCastCase secondaryHit(String book, String move, String shape, double gap, int earliest) {
      int[] victim = new int[]{-1};
      boolean[] hit = new boolean[]{false};
      int window = 68;
      YardCastCase row = new YardCastCase(book, move + "_" + shape, 7.0, window, 0, (mc, tick) -> {
         Entity body = mc.level.getEntity(victim[0]);
         if (body != null) {
            ShoulderAimScenario.aimAt(mc, body.getBoundingBox().getCenter(), new int[1]);
         }

         if (tick == 10) {
            HageQa.castPage(mc, move);
         }

         if (tick == window) {
            HageQa.onServer(mc, p -> {
               Entity fixture = p.level().getEntity(victim[0]);
               if (fixture instanceof LivingEntity living) {
                  hit[0] = living.getHealth() < living.getMaxHealth();
               }

               if (fixture != null) {
                  fixture.discard();
               }

               return null;
            });
         }
      });
      return row.after(10 + earliest).confirmedBy(() -> hit[0]).withSetup(mc -> HageQa.onServer(mc, p -> {
         DrillProp prop = Drills.props(p, DrillProp.Kind.SWING).stream().filter(face -> face.spot() == 0).findFirst().orElseThrow();
         Cow mob = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
         if (mob == null) {
            throw new IllegalStateException("Cannot create the projectile impact fixture");
         } else {
            mob.setNoAi(true);
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            mob.setHealth(100.0F);
            mob.snapTo(prop.getX() - gap, p.getY(), prop.getZ(), 90.0F, 0.0F);
            p.level().addFreshEntity(mob);
            victim[0] = mob.getId();
            return null;
         }
      }));
   }

   private static YardCastCase laterLash(int number, int snap) {
      int[] pressed = new int[]{-1};
      long[] hit = new long[]{-1L};
      List<CloverSekkeKit.Lash> lashes = CloverSekkeKit.page("sekke_mana_whip").lashes();
      int betweenWindupAndSnap = (lashes.get(number - 1).windup() + snap) / 2;
      int previousSnap = lashes.get(number - 2).contact();
      return new YardCastCase("sekke", "sekke_mana_whip_lash_" + number, 6.0, 198, 0, (mc, tick) -> {
         if (pressed[0] < 0 && Math.floorMod(mc.level.getGameTime() + 1L + betweenWindupAndSnap, 64) == 16) {
            HageQa.castPage(mc, "sekke_mana_whip");
            pressed[0] = tick;
         }

         if (pressed[0] >= 0 && tick - pressed[0] > previousSnap + 1) {
            YardCastCase.aim(mc, 0);
         } else {
            Vec3 away = mc.player.getEyePosition().add(0.0, 0.0, 10.0);
            ShoulderAimScenario.aimAt(mc, away, new int[1]);
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         DrillProp face = YardCastCase.target(mc);
         if (cast != null && cast.moveId().equals("sekke_mana_whip") && face != null) {
            for (CloverSekkeEventPayload event : ClientSekkeEffects.events(mc.player.getId(), cast.startTick())) {
               if (event.event().equals("hit") && event.index() == number - 1 && event.targetId() == face.getId()) {
                  hit[0] = event.tick();
               }
            }
         }
      }).after(snap - 1).impactAt(() -> hit[0]);
   }

   private static YardCastCase regularCannon() {
      boolean[] fired = new boolean[]{false};
      long[] impact = new long[]{-1L};
      long[] start = new long[]{-1L};
      YardCastCase row = new YardCastCase("sekke", "sekke_magnum_cannonball", 6.0, 155, 0, (mc, tick) -> {
         YardCastCase.aim(mc, 0);
         if (!fired[0] && Math.floorMod(mc.level.getGameTime() + 46L, 64) == 16) {
            HageQa.castPage(mc, "sekke_magnum_cannonball");
            fired[0] = true;
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (fired[0] && cast != null && cast.moveId().equals("sekke_magnum_cannonball")) {
            start[0] = cast.startTick();
         }

         DrillProp face = YardCastCase.target(mc);
         if (start[0] >= 0L && face != null && impact[0] < 0L) {
            for (CloverSekkeEventPayload event : ClientSekkeEffects.events(mc.player.getId(), start[0])) {
               if (event.index() < 7 && event.event().equals("body") && event.targetId() == face.getId()) {
                  impact[0] = event.tick();
                  break;
               }
            }
         }
      });
      return row.impactAt(() -> impact[0]);
   }

   private static YardCastCase unionCannon() {
      int[] ally = new int[]{-1};
      long[] opened = new long[]{-1L};
      boolean[] orb = new boolean[]{false};
      boolean[] joined = new boolean[]{false};
      YardCastCase row = new YardCastCase(
         "magna",
         "magna_flame_lightning_explosive_cannon",
         6.0,
         62,
         34,
         (mc, tick) -> {
            YardCastCase.aim(mc, Math.max(0, 34 - tick));
            if (tick == 0) {
               HageQa.castPage(mc, "magna_exploding_fireball");
            }

            if (!orb[0] && tick <= 20) {
               HageQa.onServer(mc, p -> {
                  CloverCastService.Running cast = CloverCastService.casting(p);
                  if (cast != null && "magna_exploding_fireball".equals(cast.moveId())) {
                     opened[0] = cast.startTick();
                     if (p.level().getGameTime() - cast.startTick() < 11L) {
                        return null;
                     } else {
                        LivingEntity mage = (LivingEntity)p.level().getEntity(ally[0]);
                        DrillProp target = Drills.props(p, DrillProp.Kind.SWING).stream().filter(face -> face.spot() == 0).findFirst().orElseThrow();
                        orb[0] = CloverCastService.tryCastNpc(mage, "luck_thunderclap_crumbling_orb", () -> target.getBoundingBox().getCenter());
                        return null;
                     }
                  } else {
                     return null;
                  }
               });
            }

            if (orb[0] && !joined[0] && tick >= 28) {
               Field live = CloverClashEffects.class.getDeclaredField("LIVE");
               live.setAccessible(true);

               for (Object key : ((Map)live.get(null)).keySet()) {
                  if (key instanceof SpellContactPayload event
                     && event.kind() == SpellContactPayload.Kind.UNION
                     && (
                        event.a().entity() == mc.player.getId() && event.a().start() == opened[0] && event.b().entity() == ally[0]
                           || event.b().entity() == mc.player.getId() && event.b().start() == opened[0] && event.a().entity() == ally[0]
                     )) {
                     joined[0] = true;
                  }
               }
            }

            if (tick == 62) {
               HageQa.onServer(mc, p -> {
                  Entity mage = p.level().getEntity(ally[0]);
                  if (mage != null) {
                     mage.discard();
                  }

                  return null;
               });
            }
         }
      );
      return row.after(31).confirmedBy(() -> joined[0]).withSetup(mc -> HageQa.onServer(mc, p -> {
         Cow mage = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
         if (mage == null) {
            throw new IllegalStateException("Cannot create the allied Orb caster");
         } else {
            mage.setNoAi(true);
            mage.snapTo(p.getX() - 2.0, p.getY(), p.getZ(), -90.0F, 0.0F);
            mage.setYHeadRot(-90.0F);
            mage.setYBodyRot(-90.0F);
            p.level().addFreshEntity(mage);
            Combat.claim(mage, "asta_ally", 8, p.getUUID());
            ally[0] = mage.getId();
            return null;
         }
      }));
   }

   private static YardCastCase healingTouch() {
      float[] health = new float[1];
      boolean[] healed = new boolean[]{false};
      YardCastCase row = new YardCastCase("mimosa", "mimosa_healing_flower_touch", 6.0, 76, 0, (mc, tick) -> {
         YardCastCase.aim(mc, 0);
         KeyMapping key = BattleMode.slotKey(HageQa.page(mc, "mimosa_healing_flower_touch"));
         if (tick == 0) {
            key.setDown(true);
            HageQa.castPage(mc, "mimosa_healing_flower_touch");
         }

         healed[0] |= CloverMimosaStatus.of(mc.player).healingUntil() > mc.level.getGameTime();
         if (tick == 68) {
            key.setDown(false);
         }

         if (tick == 76) {
            HageQa.onServer(mc, p -> {
               p.setHealth(health[0]);
               return null;
            });
         }
      });
      return row.withoutCredit().confirmedBy(() -> healed[0]).withSetup(mc -> HageQa.onServer(mc, p -> {
         health[0] = p.getHealth();
         p.setHealth(p.getMaxHealth() * 0.4F);
         return null;
      }));
   }

   private static YardCastCase cannonLob(boolean floorSplash) {
      LinkedHashMap<BlockPos, BlockState> original = new LinkedHashMap<>();
      long[] impact = new long[]{-1L};
      long[] start = new long[]{-1L};
      boolean[] fired = new boolean[]{false};
      int window = 242;
      YardCastCase row = new YardCastCase(
         "sekke", "sekke_magnum_cannonball" + (floorSplash ? "_lob_floor_splash" : "_lob"), floorSplash ? 5.5 : 5.6, window, 0, (mc, tick) -> {
            Vec3 heading = floorSplash ? new Vec3(-8.66, 0.0, -5.0) : new Vec3(-8.0, 0.0, -6.0);
            if (start[0] >= 0L && mc.level.getGameTime() - start[0] > 60L) {
               YardCastCase.aim(mc, 0);
            } else {
               ShoulderAimScenario.aimAt(mc, mc.player.getEyePosition().add(heading), new int[1]);
            }

            if (tick >= 8 && !fired[0] && Math.floorMod(mc.level.getGameTime(), 64) == (floorSplash ? 19 : 17)) {
               HageQa.castPage(mc, "sekke_magnum_cannonball");
               fired[0] = true;
            }

            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (fired[0] && cast != null && cast.moveId().equals("sekke_magnum_cannonball")) {
               start[0] = cast.startTick();
            }

            DrillProp prop = YardCastCase.target(mc);
            if (prop != null && start[0] >= 0L) {
               for (CloverSekkeEventPayload event : ClientSekkeEffects.events(mc.player.getId(), start[0])) {
                  if (event.index() == 7) {
                     if (!floorSplash && event.event().equals("body") && event.targetId() == prop.getId()) {
                        impact[0] = event.tick();
                     }

                     if (floorSplash && event.event().equals("ground")) {
                        double angle = DrillRules.swing(event.tick(), prop.spot());
                        Vec3 center = prop.position().add(0.0, -1.125 * Math.cos(angle), -1.125 * Math.sin(angle));
                        AABB face = AABB.ofSize(center, 0.15, 1.0, 1.0);
                        double radius = CloverSekkeKit.page("sekke_magnum_cannonball").splash().lobRadius();
                        if (face.distanceToSqr(event.pos()) <= radius * radius) {
                           impact[0] = event.tick();
                        }
                     }
                  }
               }
            }

            if (tick == window) {
               HageQa.onServer(mc, p -> {
                  original.forEach((at, state) -> p.level().setBlockAndUpdate(at, state));
                  return null;
               });
            }
         }
      );
      return row.impactAt(() -> impact[0]).withSetup(mc -> HageQa.onServer(mc, p -> {
         if (floorSplash) {
            DrillProp prop = Drills.props(p, DrillProp.Kind.SWING).stream().filter(face -> face.spot() == 0).findFirst().orElseThrow();
            BlockPos under = BlockPos.containing(prop.getX(), p.getY(), prop.getZ());

            for (int z = -1; z <= 1; z++) {
               BlockPos at = under.offset(0, 0, z);
               original.put(at, p.level().getBlockState(at));
               p.level().setBlockAndUpdate(at, Blocks.OAK_PLANKS.defaultBlockState());
            }
         }

         BlockPos middle = BlockPos.containing(p.position().add(2.5, 0.0, 0.0));

         for (int z = -2; z <= 2; z++) {
            for (int y = 0; y < 2; y++) {
               BlockPos at = middle.offset(0, y, z);
               original.put(at, p.level().getBlockState(at));
               p.level().setBlockAndUpdate(at, (y == 0 ? Blocks.OAK_PLANKS : Blocks.OAK_SLAB).defaultBlockState());
            }
         }

         return null;
      }));
   }
}
