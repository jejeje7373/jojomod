package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.combat.WitchPresentation;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterStance;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

final class NpcBookQa {
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private final List<CloverPerson> actors = new ArrayList<>();
   private final List<Long> frames = new ArrayList<>();
   private final List<Long> encode = new ArrayList<>();
   private long previous;
   private boolean recording;
   private Vec3 origin;
   private float yaw;
   private float pitch;
   private GameType previousMode;
   private int fov;
   private long witchDraws;
   private int fallen;
   private int witch;
   private double floorY;
   private static final List<NpcBookQa.Named> NAMED = List.of(
      new NpcBookQa.Named("yuno_ally", "yuno"),
      new NpcBookQa.Named("asta_ally", "asta"),
      new NpcBookQa.Named("lily", "lily"),
      new NpcBookQa.Named("magna", "magna"),
      new NpcBookQa.Named("chain_bandit", "revchi"),
      new NpcBookQa.Named("sekke", "sekke"),
      new NpcBookQa.Named("mimosa", "mimosa"),
      new NpcBookQa.Named("lotus", "lotus"),
      new NpcBookQa.Named("noelle", "noelle"),
      new NpcBookQa.Named("heath", "heath"),
      new NpcBookQa.Named("luck", "luck"),
      new NpcBookQa.Named("mars", "mars"),
      new NpcBookQa.Named("road_mage_water", "hedge_one_leaf"),
      new NpcBookQa.Named("hage_camp_ember", "hedge_one_leaf"),
      new NpcBookQa.Named("hage_camp_gale", "hedge_one_leaf"),
      new NpcBookQa.Named("hage_stronghold_boss", "hedge_one_leaf"),
      new NpcBookQa.Named("hage_trial_knight", "knight_light"),
      new NpcBookQa.Named("hage_final_knight", "knight_light")
   );
   private CameraType camera;
   private final Consumer<Post> sample = event -> {
      if (this.recording) {
         long now = System.nanoTime();
         if (this.previous > 0L) {
            this.frames.add(now - this.previous);
            this.encode.add(NpcBooks.counts().encodeNanos());
         }

         this.previous = now;
      }
   };

   static void append(ClientAudit.Script s) {
      new NpcBookQa().build(s);
   }

   private void build(ClientAudit.Script s) {
      s.action("book_crowd_setup", WORLD, 0.0F, (mc, a) -> {
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(80);
         HageQa.onServer(mc, p -> {
            this.origin = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.previousMode = p.gameMode.getGameModeForPlayer();
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(p.level(), this.origin.x, this.origin.y + 6.0, this.origin.z, Set.of(), 0.0F, 12.0F, true);

            for (int i = 0; i < 100; i++) {
               CloverPerson mage = (CloverPerson)((EntityType)CloverNpcs.PERSON.get()).create(p.level(), EntitySpawnReason.COMMAND);
               mage.setNpc("bandit");
               mage.setNoAi(true);
               mage.setNoGravity(true);
               mage.setSilent(true);
               int col = i % 10;
               int row = i / 10;
               mage.snapTo(this.origin.x + (col - 4.5) * 1.5, this.origin.y + row * 0.22, this.origin.z + 13.0 + row * 1.65, 180.0F, 0.0F);
               mage.setYBodyRot(180.0F);
               mage.setYHeadRot(180.0F);
               p.level().addFreshEntity(mage);
               if (!FighterKits.attach(mage, "bandit", 5, null, "", null, false)) {
                  throw new IllegalStateException("QA bandit kit");
               }

               mage.setBrain(null);
               mage.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE.engaged(true));
               this.actors.add(mage);
            }

            return null;
         });
         NeoForge.EVENT_BUS.addListener(Post.class, this.sample);
      });
      s.waitFor("book_crowd_tracked", WORLD, 0.2F, 30.0F, mc -> NpcBooks.counts().closed() >= 100);

      for (boolean base : List.of(true, false)) {
         String label = base ? "base" : "new";
         s.action("book_crowd_enable_" + label, WORLD, 0.0F, (mc, a) -> NpcBooks.auditBaseline(base));
         s.waitFor("book_crowd_settle_" + label, WORLD, 0.8F, 15.0F, mc -> base ? NpcBooks.counts().closed() == 0 : NpcBooks.counts().closed() >= 100);
         s.capture("npc_books_100_" + label, WORLD, 0.15F);
         s.action("book_crowd_start_" + label, WORLD, 0.3F, (mc, a) -> {
            this.previous = 0L;
            this.frames.clear();
            this.encode.clear();
            this.recording = true;
         });
         s.waitFor("book_crowd_frames_" + label, WORLD, 0.0F, 25.0F, mc -> this.frames.size() >= 40);
         s.action(
            "book_crowd_cost_" + label,
            WORLD,
            0.0F,
            (mc, a) -> {
               this.recording = false;
               NpcBooks.Counts c = NpcBooks.counts();
               HageQa.result(
                  a,
                  "native_book_draws_" + label,
                  base ? c.closed() == 0 : c.closed() >= 100 && c.animated() == 0 && c.batches() == 1 && c.encodeNanos() > 0L,
                  String.format(
                     Locale.ROOT,
                     "%d books, %d animated, %d batches, %d vertices; %d frames, frame median %.3f ms, p95 %.3f ms, book vertex encoding median %.3f ms",
                     c.closed(),
                     c.animated(),
                     c.batches(),
                     c.vertices(),
                     this.frames.size(),
                     quantile(this.frames, 0.5),
                     quantile(this.frames, 0.95),
                     quantile(this.encode, 0.5)
                  )
               );
            }
         );
      }

      s.action("hundred_simultaneous_warnings", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         int casts = 0;

         for (CloverPerson mage : this.actors) {
            Vec3 mark = mage.position().add(0.0, 0.0, -5.0);
            if (CloverCastService.tryCastNpc(mage, "bandit_thunder_ball", () -> mark)) {
               casts++;
            }
         }

         HageQa.result(a, "crowd_cast_count", casts == 100, casts + " simultaneous Thunder Ball casts");
         return null;
      }));
      s.waitFor("overflow_ground_warnings", WORLD, 0.0F, 10.0F, mc -> ClientTells.auditPeakFallbacks() >= 68);
      s.action("count_overflow_warnings", WORLD, 0.0F, (mc, a) -> {
         int peak = ClientTells.auditPeakFallbacks();
         HageQa.result(a, "overflow_ground_marks", peak >= 68, peak + " ground marks submitted beyond the cast budget");
      });
      this.special(s);
      s.action("book_crowd_cleanup", WORLD, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.sample);
         NpcBooks.auditBaseline(false);
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.fov);
         HageQa.onServer(mc, p -> {
            for (CloverPerson actor : this.actors) {
               actor.discard();
            }

            p.setGameMode(this.previousMode);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), this.yaw, this.pitch, true);
            return null;
         });
      });
   }

   private void special(ClientAudit.Script s) {
      s.waitFor("landed_witch_clock", WORLD, 0.0F, 30.0F, mc -> mc.level.getGameTime() > 300L);
      s.action("named_book_lineup", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.actors.forEach(Entity::discard);
         this.actors.clear();

         for (int i = 0; i < NAMED.size(); i++) {
            NpcBookQa.Named n = NAMED.get(i);
            Vec3 at = this.origin.add((i % 6 - 2.5) * 1.8, i / 6 * 0.35, 12.0 + i / 6 * 2.2);
            CloverPerson npc;
            if (n.identity().equals("hage_trial_knight")) {
               npc = (CloverPerson)FighterKits.spawn(p.level(), n.identity(), at, 180.0F);
               if (npc == null || !FighterKits.attach(npc, n.identity(), 8, null, "", null, false)) {
                  throw new IllegalStateException("knight QA kit");
               }

               npc.setBrain(null);
            } else {
               npc = CloverNpcs.spawnPerson(p.level(), n.identity(), at, 180.0F, true);
            }

            npc.setNoAi(true);
            npc.setNoGravity(true);
            this.actors.add(npc);
         }

         CloverPerson witchActor = CloverNpcs.spawnPerson(p.level(), "event_witch", this.origin.add(0.0, 0.0, 9.0), 180.0F, true);
         witchActor.setLook("event_witch_thread");
         witchActor.setNoAi(true);
         witchActor.setNoGravity(true);
         witchActor.setWitchFlight(1, p.level().getGameTime() - 300L);
         this.witch = witchActor.getId();
         this.actors.add(witchActor);
         CloverPerson bandit = (CloverPerson)FighterKits.spawn(p.level(), "bandit", this.origin.add(-2.0, 3.0, 9.0), 180.0F);
         if (bandit != null && FighterKits.attach(bandit, "bandit", 5, null, "", null, false)) {
            bandit.setBrain(null);
            bandit.setNoAi(true);
            bandit.setNoGravity(true);
            this.fallen = bandit.getId();
            this.actors.add(bandit);
            return null;
         } else {
            throw new IllegalStateException("defeat fixture");
         }
      }));
      s.action("witch_book_counter", WORLD, 0.0F, (mc, a) -> this.witchDraws = WitchPresentation.propFrames());
      s.waitFor(
         "named_editions_on_actors",
         WORLD,
         0.15F,
         20.0F,
         mc -> {
            for (int i = 0; i < NAMED.size(); i++) {
               NpcBooks.Sample sample = NpcBooks.sample(this.actors.get(i).getId());
               if (sample == null || !sample.edition().equals(NAMED.get(i).book())) {
                  return false;
               }
            }

            return NpcBooks.sample(this.fallen) != null
               && mc.level.getEntity(this.witch) instanceof CloverPerson actor
               && !actor.bearsGrimoire("common_three_leaf_a")
               && NpcBooks.sample(this.witch) == null
               && WitchPresentation.propFrames() > this.witchDraws;
         }
      );
      s.capture("npc_books_named_and_landed_witch", WORLD, 0.25F);
      s.action(
         "landed_witch_curse",
         WORLD,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Entity actor = p.level().getEntity(this.witch);
               Vec3 pos = actor.position();
               CastStartPayload cast = new CastStartPayload(
                  this.witch, "witch_curse_bloom", p.level().getGameTime() - 4L, pos, 180.0F, 0.0F, pos.add(0.0, 0.0, -4.0), pos.y, 1
               );
               PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, cast, new CustomPacketPayload[0]);
               return null;
            }
         )
      );
      s.waitFor("landed_witch_own_book_smoke", WORLD, 0.0F, 8.0F, mc -> {
         CloverBookAuraPose light = CloverBookAura.lastDrawn(this.witch);
         return light != null && light.element().equals("smoke") && light.strength() > 0.25 && NpcBooks.sample(this.witch) == null;
      });
      s.capture("npc_book_landed_witch_cast", WORLD, 0.0F);
      s.action("book_defeat_over_real_ground", WORLD, 0.0F, (mc, a) -> {
         NpcBooks.Sample book = NpcBooks.sample(this.fallen);
         HageQa.onServer(mc, p -> {
            CloverPerson mage = this.actors.getLast();
            BlockHitResult ray = p.level().clip(new ClipContext(book.position(), book.position().add(0.0, -64.0, 0.0), Block.COLLIDER, Fluid.NONE, mage));
            if (ray.getType() != Type.BLOCK) {
               throw new IllegalStateException("QA needs solid ground");
            } else {
               this.floorY = ray.getLocation().y;
               mage.kill(p.level());
               return null;
            }
         });
      });
      s.waitFor("book_reaches_surface", WORLD, 0.0F, 10.0F, mc -> {
         NpcBooks.Sample book = NpcBooks.sample(this.fallen);
         return book != null && book.state().equals("defeat") && book.position().y >= this.floorY && book.position().y < this.floorY + 0.08;
      });
      s.capture("npc_book_defeat_landing", WORLD, 0.0F);
      s.waitFor("book_lingers_after_body_then_fades", WORLD, 0.0F, 8.0F, mc -> {
         NpcBooks.Sample book = NpcBooks.sample(this.fallen);
         return mc.level.getEntity(this.fallen) == null && book != null && book.alpha() > 0.0 && book.alpha() < 0.95;
      });
      s.capture("npc_book_defeat_fade", WORLD, 0.0F);
      s.waitFor("defeated_book_gone", WORLD, 0.0F, 8.0F, mc -> NpcBooks.sample(this.fallen) == null);
   }

   private static double quantile(List<Long> ns, double q) {
      List<Long> sorted = ns.stream().sorted().toList();
      return sorted.isEmpty() ? 0.0 : sorted.get((int)Math.floor((sorted.size() - 1) * q)).longValue() * 1.0E-6;
   }

   private record Named(String identity, String book) {
   }
}
