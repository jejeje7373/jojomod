package com.blockclover.client.qa.scenario;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.SoftWallRules;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl;

public final class SoftWallScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private double x0 = 1652.0;
   private double wallX = this.x0 + 4.0;
   private int transfers;
   private Entity boss;
   private Vec3 centre;

   @Override
   public String description() {
      return "Fog gate stops motion at contact, permits inward travel and re-admits a late roster member";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.2F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("lane", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane")));
      s.command("hold_time", GAME, 0.5F, "gamerule advance_time false");
      s.action("wall_up", GAME, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
         for (double x = 1600.0; x < 1720.0; x++) {
            double y = ground(p, x).y;
            boolean level = true;

            for (int i = 1; i <= 10 && level; i++) {
               level = ground(p, x + i).y == y;
            }

            if (level) {
               this.x0 = x + 0.5;
               this.wallX = this.x0 + 4.0;
               break;
            }
         }

         Vec3 at = ground(p, this.x0);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setDeltaMovement(Vec3.ZERO);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 10.0F, true);
         SoftWallRules.Wall gate = new SoftWallRules.Wall(ground(p, this.wallX), (float) (Math.PI / 2), 7.0F, true, false);
         SoftWalls.apply(p, List.of(gate));
         return null;
      }));
      s.waitFor("client_sees_seal", GAME, 0.2F, 10.0F, mc -> ClientFightGroups.softWallCount() == 1);
      s.waitFor(
         "settled_at_start",
         GAME,
         0.5F,
         12.0F,
         mc -> !mc.player.getAbilities().flying
            && Math.abs(mc.player.getX() - this.x0) < 0.1
            && mc.level.hasChunkAt(BlockPos.containing(this.wallX, mc.player.getY(), -200.5))
            && !mc.level.getBlockState(mc.player.blockPosition().below()).isAir()
      );
      s.capture("soft_wall_seal", GAME, 0.65F);
      s.action("walk_out", GAME, 0.85F, (mc, audit) -> {
         this.transfers = 0;
         ClientFightGroups.observePositions((before, after) -> {
            this.transfers++;
            audit.log("position during sprint " + before + " to " + after);
         });
         mc.options.keySprint.setDown(true);
         mc.options.keyUp.setDown(true);
      });
      s.action("held_against_gate", GAME, 2.6F, (mc, audit) -> {
         Vec3 pos = HageQa.onServer(mc, Entity::position);
         double edge = mc.player.getBoundingBox().maxX;
         boolean stopped = contact(mc.player, this.wallX) && Math.abs(pos.x - mc.player.getX()) < 0.002 && mc.player.horizontalCollision;
         record(audit, new SoftWallScenario.Probe("held_sprint", stopped, "client edge=" + edge + " server x=" + pos.x + " gate=" + this.wallX));
         int corrections = this.transfers;
         HageQa.result(audit, "no_repeated_correction", corrections == 0, "corrections=" + corrections);
         this.transfers = 0;
         ClientFightGroups.observePositions((before, after) -> {
            if (Math.abs(after.x - this.x0) < 0.1 && before.distanceTo(after) > 2.0) {
               this.transfers++;
            }
         });
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      s.capture("soft_wall_contact", GAME, 2.7F);
      s.action("reset_lane", GAME, 3.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = ground(p, this.x0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 10.0F, true);
         return null;
      }));
      s.waitFor("lane_reset", GAME, 0.2F, 8.0F, mc -> Math.abs(mc.player.getX() - this.x0) < 0.1);
      s.action(
         "probe_contact",
         GAME,
         0.45F,
         (mc, audit) -> {
            ClientFightGroups.observePositions(null);
            HageQa.result(audit, "observed_scripted_reset", this.transfers > 0, "transfers=" + this.transfers);
            this.probes(audit, mc.player, "client");

            for (SoftWallScenario.Probe result : HageQa.onServer(
               mc,
               p -> {
                  ArrayList<SoftWallScenario.Probe> results = new ArrayList<>();
                  this.moves(results, p, "server");
                  Vec3 from = p.position();
                  Vec3 to = from.add(16.0, 0.0, 0.0);
                  ThrownEnderpearl pearl = new ThrownEnderpearl(EntityTypes.ENDER_PEARL, p.level());
                  BlockHitResult hit = BlockHitResult.miss(to, Direction.WEST, BlockPos.containing(to));
                  EnderPearl event = EventHooks.onEnderPearlLand(p, to.x, to.y, to.z, pearl, 5.0F, hit);
                  results.add(new SoftWallScenario.Probe("pearl", event.isCanceled(), "canceled=" + event.isCanceled()));
                  p.connection.handleMovePlayer(new Pos(new Vec3(this.wallX - 0.02, from.y, from.z), true, false));
                  results.add(new SoftWallScenario.Probe("late_packet", contact(p, this.wallX), "leading edge=" + p.getBoundingBox().maxX));
                  p.setPos(from);
                  p.connection
                     .teleport(
                        new PositionMoveRotation(new Vec3(16.0, 0.0, 0.0), Vec3.ZERO, 0.0F, 0.0F),
                        Set.of(Relative.X, Relative.Y, Relative.Z, Relative.Y_ROT, Relative.X_ROT)
                     );
                  results.add(
                     new SoftWallScenario.Probe(
                        "blink", contact(p, this.wallX) && p.level().noCollision(p, p.getBoundingBox()), "leading edge=" + p.getBoundingBox().maxX
                     )
                  );
                  p.teleportTo(p.level(), from.x, from.y, from.z, Set.of(), -90.0F, 10.0F, true);
                  return results;
               }
            )) {
               record(audit, result);
            }
         }
      );
      s.action("go_outside", GAME, 1.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = ground(p, this.wallX + 3.0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 90.0F, 10.0F, true);
         return null;
      }));
      s.waitFor("scripted_exit", GAME, 0.2F, 8.0F, mc -> mc.player.getX() > this.wallX + 2.0);
      s.action("walk_in", GAME, 0.0F, (mc, audit) -> mc.options.keyUp.setDown(true));
      s.waitFor("walked_in", GAME, 0.0F, 8.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> p.getX() < this.wallX - 1.0);
         } catch (Exception var3) {
            return false;
         }
      });
      s.action("stop_in", GAME, 0.0F, (mc, audit) -> mc.options.keyUp.setDown(false));
      s.action("wall_down", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         SoftWalls.clear(p);
         return null;
      }));
      s.waitFor("client_seal_gone", GAME, 0.2F, 10.0F, mc -> ClientFightGroups.softWallCount() == 0);
      s.action("open_again", GAME, 0.0F, (mc, audit) -> {
         boolean client = this.free(mc.player);
         HageQa.result(audit, "clear_releases_both", client && HageQa.onServer(mc, this::free), "gate removed");
      });
      s.action("boss", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = ground(p, this.x0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 10.0F, true);
         CloverPerson actor = CloverNpcs.spawnPerson(p.level(), "", ground(p, this.x0 + 6.0), 90.0F, true);
         if (actor == null) {
            throw new IllegalStateException("Missing boss");
         } else {
            actor.setNoAi(true);
            FightGroups.claimBoss(actor, p);
            this.boss = actor;
            this.centre = FightGroups.arenaCenter(actor).orElseThrow();
            return null;
         }
      }));
      s.waitFor("admitted", GAME, 0.2F, 10.0F, mc -> this.admitted(mc, true));
      s.action("boss_perimeter", GAME, 0.3F, (mc, audit) -> {
         record(audit, this.perimeter(mc.player, "client"));
         record(audit, HageQa.onServer(mc, p -> this.perimeter(p, "server")));
      });
      s.action("roster_without_player", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         FightGroups.setRoster(this.boss, Set.of(UUID.nameUUIDFromBytes("soft-wall-qa".getBytes())));
         return null;
      }));
      s.action(
         "roster_state",
         GAME,
         0.2F,
         (mc, audit) -> audit.log(
            HageQa.onServer(
               mc,
               p -> "roster="
                  + FightGroups.roster(this.boss)
                  + " bossCentre="
                  + FightGroups.arenaCenter(this.boss).orElse(null)
                  + " admittedCentre="
                  + FightGroups.admittedArenaCenter(p)
                  + " player="
                  + p.getUUID()
            )
         )
      );
      s.waitFor("not_admitted", GAME, 0.2F, 10.0F, mc -> this.admitted(mc, false));
      s.action("roster_releases", GAME, 0.2F, (mc, audit) -> {
         SoftWallScenario.Probe client = this.perimeter(mc.player, "client");
         SoftWallScenario.Probe server = HageQa.onServer(mc, p -> this.perimeter(p, "server"));
         HageQa.result(audit, "roster_free", !client.held && !server.held, client.detail + " " + server.detail);
      });
      s.action("roster_with_player", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         FightGroups.setRoster(this.boss, Set.of(p.getUUID(), UUID.nameUUIDFromBytes("soft-wall-qa".getBytes())));
         return null;
      }));
      s.waitFor("admitted_again", GAME, 0.2F, 10.0F, mc -> this.admitted(mc, true));
      s.action("late_join_boundary", GAME, 0.2F, (mc, audit) -> {
         record(audit, this.perimeter(mc.player, "late_client"));
         record(audit, HageQa.onServer(mc, p -> this.perimeter(p, "late_server")));
      });
      s.check(
         "centre_kept_owner_handed_on",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc, p -> FightGroups.arenaCenter(this.boss).orElse(Vec3.ZERO).equals(this.centre) && FightGroups.roster(this.boss).size() == 2
               );
            } catch (Exception var3) {
               return false;
            }
         }
      );
      s.action("cleanup", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.boss.discard();
         return null;
      }));
      s.done(GAME, 0.2F);
   }

   private static void record(ClientAudit.Script audit, SoftWallScenario.Probe probe) {
      HageQa.result(audit, probe.name, probe.held, "held=" + probe.held + " " + probe.detail);
   }

   private static boolean contact(Entity p, double x) {
      return Math.abs(p.getBoundingBox().maxX - x) < 0.002;
   }

   private void probes(ClientAudit.Script audit, Player player, String side) {
      ArrayList<SoftWallScenario.Probe> results = new ArrayList<>();
      this.moves(results, player, side);

      for (SoftWallScenario.Probe result : results) {
         record(audit, result);
      }
   }

   private void moves(List<SoftWallScenario.Probe> results, Player p, String side) {
      Vec3 saved = p.position();
      Vec3 speed = p.getDeltaMovement();
      boolean grounded = p.onGround();

      try {
         for (String test : List.of("walk", "sprint", "dodge", "dash", "knockback", "graze", "direct")) {
            double gap = switch (test) {
               case "walk" -> 0.04;
               case "sprint" -> 0.15;
               default -> 0.6;
            };
            p.setPos(this.wallX - p.getBbWidth() * 0.5 - gap, saved.y, saved.z);
            Vec3 var18 = new Vec3;

            var18./* $VF: Unable to resugar constructor */<init>(switch (test) {
               case "walk" -> 0.1;
               case "sprint" -> 0.35;
               case "dodge" -> 1.5;
               default -> 13.0;
            }, 0.0, test.equals("graze") ? 0.35 : 0.0);
            Vec3 delta = var18;
            if (test.equals("knockback")) {
               p.setDeltaMovement(Vec3.ZERO);
               p.knockback(2.0, -1.0, 0.0, p.damageSources().generic(), 1.0F);
               delta = p.getDeltaMovement();
            }

            if (test.equals("direct")) {
               p.setPos(p.position().add(delta));
            } else {
               p.move(MoverType.SELF, delta);
            }

            boolean ok = contact(p, this.wallX) && (test.equals("direct") || p.horizontalCollision) && Math.abs(p.getZ() - saved.z - delta.z) < 0.002;
            results.add(new SoftWallScenario.Probe(side + "_" + test, ok, "leading edge=" + p.getBoundingBox().maxX + " gate=" + this.wallX));
         }

         p.setPos(saved);
         p.setPos(saved.add(13.0, -1.0, 0.0));
         results.add(
            new SoftWallScenario.Probe(
               side + "_unsafe_landing", p.position().distanceToSqr(saved) < 1.0E-8 && p.level().noCollision(p, p.getBoundingBox()), "position=" + p.position()
            )
         );
      } finally {
         p.setPos(saved);
         p.setDeltaMovement(speed);
         p.setOnGround(grounded);
      }
   }

   private boolean free(Player p) {
      Vec3 start = p.position();

      boolean var3;
      try {
         p.move(MoverType.SELF, new Vec3(this.wallX + 1.0 - p.getX(), 0.0, 0.0));
         var3 = p.getX() > this.wallX + 0.5;
      } finally {
         p.setPos(start);
      }

      return var3;
   }

   private SoftWallScenario.Probe perimeter(Player player, String side) {
      Vec3 saved = player.position();
      Vec3 velocity = player.getDeltaMovement();
      boolean grounded = player.onGround();

      SoftWallScenario.Probe var8;
      try {
         player.setPos(this.centre.add(23.0, 8.0, 0.0));
         player.move(MoverType.SELF, new Vec3(15.0, 0.0, 0.0));
         double reach = player.getBoundingBox().maxX - this.centre.x;
         var8 = new SoftWallScenario.Probe(side + "_boss_edge", reach > 23.9 && reach <= 24.001 && player.horizontalCollision, "radius=" + reach);
      } finally {
         player.setPos(saved);
         player.setDeltaMovement(velocity);
         player.setOnGround(grounded);
      }

      return var8;
   }

   private boolean admitted(Minecraft mc, boolean expected) {
      try {
         return HageQa.onServer(mc, p -> {
            Vec3 centre = FightGroups.arenaCenter(this.boss).orElse(null);
            return (centre != null && centre.equals(FightGroups.admittedArenaCenter(p))) == expected;
         });
      } catch (Exception var4) {
         return false;
      }
   }

   private static Vec3 ground(ServerPlayer p, double x) {
      p.level().getChunk((int)Math.floor(x) >> 4, (int)Math.floor(-200.5) >> 4);
      return new Vec3(x, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(-200.5)), -200.5);
   }

   private record Probe(String name, boolean held, String detail) {
   }
}
