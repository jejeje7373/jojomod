package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class NpcBookCloseQa implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private final NpcBookCloseQa.Plates plates;
   private static final List<NpcBookCloseQa.Book> COMMON = List.of(
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_a", "fire", "fire", "bandit_flame_rope"),
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_b", "wind", "wind", "bandit_wind_cutter"),
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_c", "water", "water", "bandit_water_bullet"),
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_d", "lightning", "amber_lightning", "bandit_thunder_ball"),
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_a", "earth", "earth", "bandit_rock_wall"),
      new NpcBookCloseQa.Book("bandit", "common_three_leaf_b", "ice", "ice", "bandit_frost_patch")
   );
   private static final List<NpcBookCloseQa.Book> NAMED = List.of(
      new NpcBookCloseQa.Book("yuno_ally", "yuno", "wind", "wind", "yuno_wind_blades_shower"),
      new NpcBookCloseQa.Book("magna", "magna", "fire", "fire", "magna_exploding_fireball"),
      new NpcBookCloseQa.Book("chain_bandit", "revchi", "chain", "chain", "revchi_iron_chain_binding"),
      new NpcBookCloseQa.Book("road_mage_fire", "hedge_one_leaf", "fire", "fire", "mage_ember_bolt"),
      new NpcBookCloseQa.Book("road_mage_gale", "hedge_one_leaf", "wind", "wind", "mage_gale_fan"),
      new NpcBookCloseQa.Book("road_mage_water", "hedge_one_leaf", "water", "water", "mage_water_lash"),
      new NpcBookCloseQa.Book("hage_camp_ember", "hedge_one_leaf", "fire", "fire", "mage_ember_bolt"),
      new NpcBookCloseQa.Book("hage_camp_gale", "hedge_one_leaf", "wind", "wind", "mage_gale_fan"),
      new NpcBookCloseQa.Book("hage_stronghold_boss", "hedge_one_leaf", "fire", "fire", "mage_blaze_lance"),
      new NpcBookCloseQa.Book("asta_ally", "asta", "anti_magic"),
      new NpcBookCloseQa.Book("lily", "lily", "water"),
      new NpcBookCloseQa.Book("sekke", "sekke", "bronze"),
      new NpcBookCloseQa.Book("mimosa", "mimosa", "plant"),
      new NpcBookCloseQa.Book("lotus", "lotus", "smoke"),
      new NpcBookCloseQa.Book("noelle", "noelle", "water"),
      new NpcBookCloseQa.Book("heath", "heath", "ice"),
      new NpcBookCloseQa.Book("luck", "luck", "lightning"),
      new NpcBookCloseQa.Book("mars", "mars", "mineral"),
      new NpcBookCloseQa.Book("hage_trial_knight", "knight_light", "light"),
      new NpcBookCloseQa.Book("hage_final_knight", "knight_light", "light")
   );
   private CloverPerson mage;
   private Vec3 site;
   private Vec3 originalPosition;
   private Vec3 eye;
   private Vec3 focus;
   private GameType originalMode;
   private BlockPos lamp;
   private BlockState oldBlock;
   private int originalFov;
   private int clock;
   private long originalTime;
   private long until;
   private float originalYaw;
   private float originalPitch;
   private boolean hidden;
   private boolean advanceTime;
   private boolean active;
   private CameraType camera;

   public NpcBookCloseQa() {
      this(NpcBookCloseQa.Plates.ALL);
   }

   public NpcBookCloseQa(NpcBookCloseQa.Plates plates) {
      this.plates = plates;
   }

   @Override
   public String description() {
      return "Native cover and wearer portraits in fixed daylight and night lighting";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("close_world", WORLD, 0.0F, 60.0F, mc -> mc.player != null && mc.level != null && mc.gui.screen() == null && mc.getSingleplayerServer() != null);
      s.action("close_setup", WORLD, 0.0F, (mc, a) -> {
         this.originalFov = (Integer)mc.options.fov().get();
         this.camera = mc.options.getCameraType();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            this.originalTime = level.getDefaultClockTime();
            this.advanceTime = (Boolean)level.getGameRules().get(GameRules.ADVANCE_TIME);
            this.originalPosition = p.position();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.originalMode = p.gameMode.getGameModeForPlayer();
            level.getChunk(61, 61);
            this.site = new Vec3(980.5, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 980, 980), 980.5);
            this.lamp = BlockPos.containing(this.site.add(-2.0, 0.0, 2.0));
            this.oldBlock = level.getBlockState(this.lamp);
            level.setBlockAndUpdate(this.lamp, Blocks.LANTERN.defaultBlockState());
            level.getGameRules().set(GameRules.ADVANCE_TIME, false, level.getServer());
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(level, this.site.x - 2.0, this.site.y, this.site.z + 3.0, Set.of(), 148.0F, 4.0F, true);
            return null;
         });
         this.active = true;
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(35);
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }
      });

      for (String light : List.of("day", "night")) {
         int solar = light.equals("day") ? 6000 : 18000;
         s.command(light + "_sun", WORLD, 0.0F, "time set " + solar);
         s.waitFor(light + "_fixed_clock", WORLD, 0.15F, 10.0F, mc -> Math.floorMod(mc.level.getDefaultClockTime(), 24000) == solar);
         s.action(light + "_record_clock", WORLD, 0.0F, (mc, a) -> this.clock = solar);
         if (this.plates == NpcBookCloseQa.Plates.ALL || this.plates == NpcBookCloseQa.Plates.HIP) {
            for (NpcBookCloseQa.Book book : COMMON) {
               this.sequence(s, light, book);
            }
         }

         if (this.plates != NpcBookCloseQa.Plates.HIP) {
            for (NpcBookCloseQa.Book book : NAMED) {
               if ((this.plates != NpcBookCloseQa.Plates.KNIGHTS || book.knight()) && (this.plates == NpcBookCloseQa.Plates.ALL || book.spell() == null)) {
                  this.sequence(s, light, book);
               }
            }
         }
      }

      s.action("close_restore", WORLD, 0.0F, (mc, a) -> this.restore(mc));
      if (this.plates == NpcBookCloseQa.Plates.ALL) {
         BanditGroupCloseQa.append(s);
      }

      s.done(WORLD, 0.0F);
   }

   private void sequence(ClientAudit.Script s, String light, NpcBookCloseQa.Book book) {
      String label = "book_" + light + "_" + book.label();
      s.action(label + "_spawn", WORLD, 0.0F, (mc, a) -> {
         mc.particleEngine.clearParticles();
         this.context(mc);
         HageQa.onServer(mc, p -> {
            if (this.mage != null && !this.mage.isRemoved()) {
               this.mage.discard();
            }

            if (book.rolled()) {
               this.mage = this.rolled(p, book);
               this.mage.setBrain(null);
            } else {
               this.mage = CloverNpcs.spawnPerson(p.level(), book.npc(), this.site, 0.0F, true);
               String look = book.look();
               if (look != null) {
                  this.mage.setLook(look);
               }
            }

            this.mage.setNoAi(true);
            this.mage.setNoGravity(true);
            this.mage.setYRot(0.0F);
            this.mage.setYHeadRot(0.0F);
            this.mage.setYBodyRot(0.0F);
            this.mage.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE);
            return null;
         });
      });
      s.waitFor(
         label + "_tracks",
         WORLD,
         0.15F,
         12.0F,
         mc -> {
            NpcBooks.Sample b = NpcBooks.sample(this.mage.getId());
            return book.rolled() || mc.level.getEntity(this.mage.getId()) instanceof CloverPerson actor && Objects.equals(actor.look(), book.look())
               ? b != null && b.edition().equals(book.edition()) && b.state().equals("calm") && b.open() == 0.0
               : false;
         }
      );
      s.action(label + "_hold", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(true);
         return null;
      }));
      if (book.rolled()) {
         this.photograph(s, label, book, "calm");
      }

      if (this.plates == NpcBookCloseQa.Plates.HIP) {
         this.finish(s, label);
      } else {
         this.advance(
            s,
            label + "_raise",
            12,
            p -> {
               this.mage.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE.engaged(true));
               if (book.knight()) {
                  int phase = book.npc().equals("hage_final_knight") ? 1 : 0;
                  this.mage
                     .setData(CloverAttachments.FIGHTER_PHASE, new FighterPhase(book.npc(), phase, phase == 0 ? "" : "serious", p.level().getGameTime(), null));
               }
            }
         );
         if (!book.rolled()) {
            this.photograph(s, label, book, "portrait");
         }

         this.photograph(s, label, book, book.rolled() ? "alert" : "cover");
         if (this.plates == NpcBookCloseQa.Plates.KNIGHTS && book.npc().equals("hage_final_knight")) {
            this.advance(
               s,
               label + "_enrage",
               16,
               p -> this.mage.setData(CloverAttachments.FIGHTER_PHASE, new FighterPhase(book.npc(), 2, "enraged", p.level().getGameTime(), null))
            );
            s.waitFor(label + "_is_enraged", WORLD, 0.0F, 8.0F, mc -> {
               NpcBooks.Sample sample = NpcBooks.sample(this.mage.getId());
               return sample != null && sample.state().equals("knight_enraged") && sample.aura() > 0.95;
            });
            this.photograph(s, label + "_enraged", book, "portrait");
            this.photograph(s, label + "_enraged", book, "cover");
         }

         if (book.spell() == null) {
            this.finish(s, label);
         } else {
            int castingTick = book.rolled() ? 11 : (book.edition().equals("revchi") ? 42 : 15);
            this.advance(s, label + "_begin_spell", castingTick, p -> {
               if (!CloverCastService.tryCastNpc(this.mage, book.spell(), () -> this.site.add(0.0, 1.0, 6.0))) {
                  throw new IllegalStateException("Cast refused for " + book.npc() + " " + book.spell());
               }
            });
            this.photograph(s, label, book, book.rolled() ? "turn_early" : "casting");
            if (book.rolled()) {
               this.advance(s, label + "_turn_pages", 6, p -> {});
               this.photograph(s, label, book, "turn_late");
               this.advance(s, label + "_defeat", 10, p -> this.mage.kill(p.level()));
               this.photograph(s, label, book, "dropped");
               this.advance(s, label + "_fade", 13, p -> {});
               this.photograph(s, label, book, "fading");
            }

            this.finish(s, label);
         }
      }
   }

   private void finish(ClientAudit.Script s, String label) {
      s.action(label + "_finish", WORLD, 0.0F, (mc, a) -> {
         this.context(mc);
         HageQa.onServer(mc, p -> {
            this.mage.discard();
            p.level().getServer().tickRateManager().setFrozen(false);
            this.until = p.level().getGameTime() + 24L;
            return null;
         });
      });
      s.waitFor(label + "_clear_stage", WORLD, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.until && NpcBooks.sample(this.mage.getId()) == null);
   }

   private CloverPerson rolled(ServerPlayer player, NpcBookCloseQa.Book book) {
      for (int trial = 0; trial < 1024; trial++) {
         CloverPerson actor = (CloverPerson)((EntityType)CloverNpcs.PERSON.get()).create(player.level(), EntitySpawnReason.COMMAND);
         if (actor == null) {
            throw new IllegalStateException("Bandit spawn");
         }

         actor.setNpc("bandit");
         actor.snapTo(this.site.x, this.site.y, this.site.z, 0.0F, 0.0F);
         if (!FighterKits.attach(actor, "bandit", 5, null, "", null, false)) {
            throw new IllegalStateException("Bandit kit");
         }

         BanditRoll roll = BanditMagic.roll(actor);
         if (roll.cover().equals(book.edition()) && roll.spells().contains(book.spell())) {
            player.level().addFreshEntity(actor);
            return actor;
         }

         actor.discard();
      }

      throw new IllegalStateException("Could not roll " + book.edition() + " with " + book.spell());
   }

   private void advance(ClientAudit.Script s, String label, int ticks, Consumer<ServerPlayer> change) {
      s.action(label, WORLD, 0.0F, (mc, a) -> {
         this.context(mc);
         HageQa.onServer(mc, p -> {
            change.accept(p);
            this.until = p.level().getGameTime() + ticks;
            if (!p.level().getServer().tickRateManager().stepGameIfPaused(ticks)) {
               throw new IllegalStateException("QA clock must be frozen");
            } else {
               return null;
            }
         });
      });
      s.waitFor(label + "_tick", WORLD, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.until);
   }

   private void photograph(ClientAudit.Script s, String label, NpcBookCloseQa.Book book, String phase) {
      String id = label + "_" + phase;
      boolean pages = phase.startsWith("turn") || phase.equals("casting");
      s.waitFor(id + "_pose", WORLD, 0.0F, 8.0F, mc -> this.matches(book, phase));
      s.action(id + "_camera", WORLD, 0.0F, (mc, a) -> {
         if (phase.equals("fading")) {
            mc.particleEngine.clearParticles();
         }

         if (pages) {
            this.openCamera(mc, CloverBookAura.lastDrawn(this.mage.getId()));
         } else if (phase.equals("portrait")) {
            NpcBooks.CoverFrame board = NpcBooks.coverFrame(this.mage.getId());
            this.focus = board.center().lerp(this.site.add(0.0, 1.48, 0.0), 0.58);
            this.eye = this.focus.add(-1.03, 0.18, 2.35);
            this.place(mc);
         } else if (book.knight()) {
            List<List<Vector3f>> surfaces = CloverBookAura.lastDrawn(this.mage.getId()).surfaces();
            List<Vector3f> front = surfaces.get(1);
            Vec3 a0 = new Vec3((Vector3fc)front.get(0));
            Vec3 b = new Vec3((Vector3fc)front.get(1));
            Vec3 corner = new Vec3((Vector3fc)front.get(3));
            Vec3 mid = a0.lerp(new Vec3((Vector3fc)front.get(2)), 0.5);
            List<Vector3f> back = surfaces.get(0);
            Vec3 backMid = new Vec3((Vector3fc)back.get(0)).lerp(new Vec3((Vector3fc)back.get(2)), 0.5);
            Vec3 out = b.subtract(a0).cross(corner.subtract(a0)).normalize();
            if (out.dot(mid.subtract(backMid)) < 0.0) {
               out = out.reverse();
            }

            this.focus = mc.gameRenderer.mainCamera().position().add(mid);
            this.eye = this.focus.add(out.scale(1.23)).add(0.0, 0.06, 0.0);
            this.place(mc);
         } else {
            NpcBooks.CoverFrame board = NpcBooks.coverFrame(this.mage.getId());
            Vec3 outward = board.normal();
            this.focus = board.center();
            this.eye = this.focus.add(outward.scale(1.13)).add(0.0, 0.16, 0.0);
            this.focus = this.focus.lerp(this.site.add(0.0, this.focus.y - this.site.y, 0.0), 0.08);
            this.place(mc);
         }
      });
      s.waitFor(id + "_composed", WORLD, 0.12F, 8.0F, mc -> this.matches(book, phase) && mc.gameRenderer.mainCamera().position().distanceTo(this.eye) < 0.08);
      s.action(
         id + "_measure",
         WORLD,
         0.0F,
         (mc, a) -> {
            NpcBooks.Sample sample = NpcBooks.sample(this.mage.getId());
            NpcBooks.CoverFrame cover = NpcBooks.coverFrame(this.mage.getId());
            CloverBookAuraPose lit = CloverBookAura.lastDrawn(this.mage.getId());
            long time = Math.floorMod(mc.level.getDefaultClockTime(), 24000);
            HageQa.result(
               a,
               id + "_frame",
               time == this.clock && this.matches(book, phase),
               String.format(
                  Locale.ROOT,
                  "edition=%s phase=%s sun=%d gameTick=%d eye=%s target=%s state=%s open=%.3f turn=%.3f alpha=%.3f aura=%s strength=%.3f leaves=0x%x",
                  book.edition(),
                  phase,
                  time,
                  mc.level.getGameTime(),
                  this.eye,
                  this.focus,
                  sample == null ? "authored" : sample.state(),
                  sample == null ? -1.0 : sample.open(),
                  cover == null ? -1.0 : cover.turn(),
                  sample == null ? 1.0 : sample.alpha(),
                  lit == null ? "none" : lit.element(),
                  lit == null ? 0.0F : lit.strength(),
                  lit == null ? 0 : lit.exposedLeaves()
               )
            );
         }
      );
      s.capture(id, WORLD, 0.0F);
   }

   private boolean matches(NpcBookCloseQa.Book book, String phase) {
      int id = this.mage.getId();
      NpcBooks.Sample sample = NpcBooks.sample(id);
      NpcBooks.CoverFrame board = NpcBooks.coverFrame(id);
      CloverBookAuraPose light = CloverBookAura.lastDrawn(id);
      if (phase.equals("casting")) {
         return light != null && light.element().equals(book.aura()) && light.strength() > 0.15;
      } else if (sample != null && board != null && sample.edition().equals(book.edition())) {
         if (!book.knight() || !phase.equals("cover") && !phase.equals("portrait")) {
            return switch (phase) {
               case "calm" -> sample.state().equals("calm") && sample.open() == 0.0;
               case "alert", "cover", "portrait" -> sample.state().equals("alert") && sample.open() == 0.0 && sample.position().y > this.site.y + 1.32;
               case "dropped" -> sample.state().equals("defeat") && sample.position().y < this.site.y + 0.08 && sample.alpha() > 0.94;
               case "fading" -> sample.state().equals("defeat") && sample.position().y < this.site.y + 0.08 && sample.alpha() > 0.1 && sample.alpha() < 0.88;
               case "turn_early", "turn_late" -> light != null
                  && light.element().equals(book.aura())
                  && light.strength() > 0.5
                  && sample.state().equals("cast")
                  && sample.open() > 0.95
                  && (phase.equals("turn_early") ? board.turn() >= 1.0 && board.turn() < 6.0 : board.turn() >= 7.0 && board.turn() < 12.0);
               default -> false;
            };
         } else {
            return sample.state().startsWith("knight_") && sample.open() > 0.95 && light != null && light.element().equals("light");
         }
      } else {
         return false;
      }
   }

   private void openCamera(Minecraft mc, CloverBookAuraPose pose) {
      Vec3[] mid = new Vec3[2];
      Vec3[] normals = new Vec3[2];

      for (int i = 0; i < 2; i++) {
         List<Vector3f> q = pose.surfaces().get(i);
         Vec3 a = new Vec3((Vector3fc)q.get(0));
         Vec3 b = new Vec3((Vector3fc)q.get(1));
         Vec3 d = new Vec3((Vector3fc)q.get(3));
         mid[i] = a.add(new Vec3((Vector3fc)q.get(2))).scale(0.5);
         normals[i] = b.subtract(a).cross(d.subtract(a)).normalize();
      }

      for (int i = 0; i < 2; i++) {
         if (normals[i].dot(mid[1 - i].subtract(mid[i])) < 0.0) {
            normals[i] = normals[i].reverse();
         }
      }

      Vec3 out = normals[0].add(normals[1]).normalize();
      this.focus = mc.gameRenderer.mainCamera().position().add(mid[0].lerp(mid[1], 0.5));
      if (out.lengthSqr() < 0.1) {
         out = new Vec3(0.0, 0.55, 1.0).normalize();
      }

      this.eye = this.focus.add(out.scale(1.22)).add(0.0, 0.15, 0.0);
      if (this.eye.subtract(this.site).horizontalDistance() < 0.48 && this.eye.y < this.site.y + 1.95) {
         this.eye = this.eye.add(0.0, 0.72, 0.0);
      }

      this.place(mc);
   }

   private void context(Minecraft mc) {
      this.focus = this.site.add(-0.35, 1.03, 0.0);
      this.eye = this.site.add(-2.4, 1.85, 2.8);
      this.place(mc);
   }

   private void place(Minecraft mc) {
      ArmorStand lens = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      float[] look = CloverAimMath.rotation(this.focus.subtract(this.eye));
      lens.snapTo(this.eye.x, this.eye.y - lens.getEyeHeight(), this.eye.z, look[0], look[1]);
      lens.setYHeadRot(look[0]);
      mc.setCameraEntity(lens);
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.active) {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.originalFov);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(false);
         HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level();
               if (this.mage != null) {
                  this.mage.discard();
               }

               level.getServer().tickRateManager().setFrozen(false);
               level.setBlockAndUpdate(this.lamp, this.oldBlock);
               level.getServer()
                  .getCommands()
                  .performPrefixedCommand(
                     level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set " + Math.floorMod(this.originalTime, 24000)
                  );
               level.getGameRules().set(GameRules.ADVANCE_TIME, this.advanceTime, level.getServer());
               p.setGameMode(this.originalMode);
               p.teleportTo(
                  level, this.originalPosition.x, this.originalPosition.y, this.originalPosition.z, Set.of(), this.originalYaw, this.originalPitch, true
               );
               return null;
            }
         );
         this.active = false;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      BanditGroupCloseQa.cleanupActive(mc);
      if (this.active && mc.player != null && mc.getSingleplayerServer() != null) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Close book fixture cleanup", var3);
         }
      }
   }

   private record Book(String npc, String edition, String element, String aura, String spell) {
      Book(String npc, String edition, String element) {
         this(npc, edition, element, element, null);
      }

      boolean knight() {
         return this.edition.equals("knight_light");
      }

      String look() {
         return this.knight() ? "knight" : FighterLooks.look(this.npc);
      }

      boolean rolled() {
         return this.npc.equals("bandit");
      }

      String label() {
         return this.rolled() ? this.element + "_" + this.edition.charAt(this.edition.length() - 1) : this.npc;
      }
   }

   public static enum Plates {
      ALL,
      ADDED_EDITIONS,
      HIP,
      KNIGHTS;
   }
}
