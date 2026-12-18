package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class CastMeleeHandoffScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1520;
   private final List<CastMeleeHandoffScenario.Case> cases = List.of(
      new CastMeleeHandoffScenario.Case("heath_fang_permit", "heath", "heath_heavenly_ice_fang", false, CastMeleeHandoffScenario.View.SHOULDER, true),
      new CastMeleeHandoffScenario.Case("heath_fang_strafe", "heath", "heath_heavenly_ice_fang", false, CastMeleeHandoffScenario.View.STRAFE, false),
      new CastMeleeHandoffScenario.Case("heath_fang_buffered", "heath", "heath_heavenly_ice_fang", true, CastMeleeHandoffScenario.View.SHOULDER, false),
      new CastMeleeHandoffScenario.Case("heath_fang_side", "heath", "heath_heavenly_ice_fang", false, CastMeleeHandoffScenario.View.SIDE, true),
      new CastMeleeHandoffScenario.Case("heath_fang_first_person", "heath", "heath_heavenly_ice_fang", false, CastMeleeHandoffScenario.View.FIRST, false),
      new CastMeleeHandoffScenario.Case("mars_harpe_permit", "mars", "mars_harpe", false, CastMeleeHandoffScenario.View.SHOULDER, false),
      new CastMeleeHandoffScenario.Case("luck_blitz_permit", "luck", "luck_lightning_blitz", false, CastMeleeHandoffScenario.View.SHOULDER, false)
   );
   private final List<String> rows = new ArrayList<>();
   private final List<String> summary = new ArrayList<>();
   private final Consumer<Post> clientTick = this::clientTick;
   private final Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post> serverTick = this::serverTick;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = this::damage;
   private volatile CastMeleeHandoffScenario.Case current;
   private volatile Mob target;
   private volatile long castStart = -1L;
   private volatile long permitTick = -1L;
   private volatile long serverStart = -1L;
   private volatile long serverStartFrame = -1L;
   private volatile long damageTick = -1L;
   private volatile long latestServerTick = -1L;
   private volatile float hitAmount;
   private volatile float hpAfterHit;
   private volatile int serverStep = -1;
   private volatile boolean idle;
   private long keyTick;
   private long clickTick;
   private long serverAtPress;
   private long receiptTick;
   private long ownerMeleeDrawn;
   private long peerMeleeDrawn;
   private long castLastActive;
   private long fpMeleeTick;
   private double strafeStartX;
   private double strafeDistanceAtPress;
   private boolean observerCastDrawn;
   private boolean clicked;
   private boolean mirrored;
   private String ownerClip = "";
   private String peerClip = "";
   private RemotePlayer peer;
   private ArmorStand sideCamera;
   private CameraType camera;
   private Difficulty difficulty;
   private CastMeleeHandoffScenario.SavedPlayer saved;
   private boolean wasBattle;
   private Vec3 arena;
   private int failures;

   @Override
   public String description() {
      return "Cast a page, M1 when the server permits, and record which pose each drawn frame used (owner and observer)";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 1.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      HageQa.allPages(s);

      for (String command : List.of("gamerule spawn_mobs false", "weather clear", "time set noon", "gamerule advance_time false")) {
         s.command(command, GAME, 0.5F, command);
      }

      s.action(
         "stage",
         GAME,
         0.5F,
         (mc, a) -> {
            this.camera = mc.options.getCameraType();
            this.wasBattle = BattleMode.on();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               p -> {
                  this.saved = new CastMeleeHandoffScenario.SavedPlayer(
                     p.level().dimension(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getAbilities().flying,
                     p.getInventory().getSelectedSlot(),
                     p.getInventory().getItem(0).copy(),
                     p.getOffhandItem().copy(),
                     (CloverPlayerGrimoire)p.getExistingDataOrNull(CloverAttachments.BOUND_GRIMOIRES),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     p.getHealth(),
                     CloverMana.current(p)
                  );
                  this.difficulty = p.level().getServer().getWorldData().getDifficulty();
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getAbilities().flying = false;
                  p.onUpdateAbilities();
                  p.getInventory().setSelectedSlot(0);
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                  ServerLevel level = p.level().getServer().overworld();
                  int y = level.getChunk(95, 95).getHeight(Types.MOTION_BLOCKING, 0, 0) + 1;
                  this.arena = new Vec3(1520.5, y, 1520.5);

                  for (int x = -8; x <= 8; x++) {
                     for (int z = -6; z <= 10; z++) {
                        level.setBlockAndUpdate(new BlockPos(1520 + x, y - 1, 1520 + z), Blocks.GRASS_BLOCK.defaultBlockState());

                        for (int h = 0; h < 5; h++) {
                           level.setBlockAndUpdate(new BlockPos(1520 + x, y + h, 1520 + z), Blocks.AIR.defaultBlockState());
                        }
                     }
                  }

                  p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 8.0F, true);
                  return null;
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
            NeoForge.EVENT_BUS.addListener(this.clientTick);
            NeoForge.EVENT_BUS.addListener(this.serverTick);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
            CharacterRenderer.observeAvatarDraws(this::drawn);
            CharacterRenderer.observeSleeveDraws(this::sleeve);
            this.rows.add("case\twho\ttick\tclip\tcast_active\tmelee_step\tmelee_frames");
         }
      );
      s.waitFor(
         "at_arena",
         GAME,
         0.1F,
         15.0F,
         mc -> mc.level.dimension().equals(Level.OVERWORLD) && mc.player.onGround() && mc.player.position().distanceTo(this.arena) < 0.3
      );
      String book = "";

      for (CastMeleeHandoffScenario.Case c : this.cases) {
         if (!c.book().equals(book)) {
            book = c.book();
            this.bind(s, c.book());
         }

         this.run(s, c);
      }

      s.action("restore_and_report", GAME, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.clientTick);
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.damage);
         CharacterRenderer.observeAvatarDraws(null);
         CharacterRenderer.observeSleeveDraws(null);
         CloverClientConfig.clearFramingPreview();
         mc.options.keyRight.setDown(false);
         if (this.peer != null) {
            this.peer.discard();
         }

         mc.setCameraEntity(mc.player);
         if (BattleMode.on() != this.wasBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.camera);
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            p.setGameMode(this.saved.mode());
            p.getAbilities().flying = this.saved.flying();
            p.onUpdateAbilities();
            p.getInventory().setItem(0, this.saved.first());
            p.setItemInHand(InteractionHand.OFF_HAND, this.saved.off());
            p.getInventory().setSelectedSlot(this.saved.slot());
            if (this.saved.books() == null) {
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            } else {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
            }

            p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.marks());
            CloverPages.refresh(p);
            p.setHealth(this.saved.health());
            CloverMana.set(p, this.saved.mana());
            ServerLevel level = p.level().getServer().getLevel(this.saved.dimension());
            if (level != null) {
               p.teleportTo(level, this.saved.feet().x, this.saved.feet().y, this.saved.feet().z, Set.of(), this.saved.yaw(), this.saved.pitch(), true);
            }

            p.level().getServer().setDifficulty(this.difficulty, true);
            return null;
         });
         mc.player.getInventory().setSelectedSlot(this.saved.slot());
         Files.write(a.output().resolve("cast_melee_frames.tsv"), this.rows);
         Files.write(a.output().resolve("cast_melee_summary.txt"), this.summary);
         a.log("Cast to melee summary: " + this.failures + " late or missing swings");
      });
      s.done(GAME, 0.25F);
   }

   private void bind(ClientAudit.Script s, String edition) {
      s.action("bind_" + edition, GAME, 0.2F, (mc, a) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            CloverGrimoires.Book book = CloverGrimoires.book(edition);
            CloverPlayerGrimoire.bind(p, book);
            UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            if (!marks.pending().isEmpty()) {
               p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
               CloverPages.refresh(p);
            }

            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
            p.inventoryMenu.broadcastChanges();
            return null;
         });
      });
      s.waitFor(edition + "_battle_off", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
      HageQa.drawBook(s, edition, edition);
   }

   private void run(ClientAudit.Script s, CastMeleeHandoffScenario.Case c) {
      String n = c.name();
      s.action(
         n + "_setup",
         GAME,
         0.3F,
         (mc, a) -> {
            this.current = null;
            this.castStart = this.permitTick = this.serverStart = this.serverStartFrame = this.damageTick = -1L;
            this.serverStep = -1;
            this.keyTick = this.clickTick = this.serverAtPress = this.receiptTick = this.ownerMeleeDrawn = this.peerMeleeDrawn = this.castLastActive = this.fpMeleeTick = -1L;
            this.hitAmount = this.hpAfterHit = 0.0F;
            this.clicked = this.mirrored = false;
            this.observerCastDrawn = false;
            this.ownerClip = this.peerClip = "";
            HageQa.onServer(mc, p -> {
               p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 8.0F, true);
               CloverMana.fill(p);
               p.setHealth(p.getMaxHealth());
               if (this.target == null || !this.target.isAlive()) {
                  Husk husk = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                  husk.setNoAi(true);
                  husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
                  husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                  p.level().addFreshEntity(husk);
                  this.target = husk;
               }

               this.target.snapTo(this.arena.x, this.arena.y, this.arena.z + 1.23, 180.0F, 0.0F);
               this.target.setDeltaMovement(Vec3.ZERO);
               this.target.setHealth(this.target.getMaxHealth());
               return null;
            });
            mc.player.setYRot(0.0F);
            mc.player.yRotO = 0.0F;
            mc.player.setXRot(8.0F);
            mc.player.xRotO = 8.0F;
            if (c.observer() && this.peer == null) {
               this.peer = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "HandoffQA"));
               int id = 1200001;

               while (mc.level.getEntity(id) != null) {
                  id++;
               }

               this.peer.setId(id);
               mc.level.addEntity(this.peer);
            }

            if (this.peer != null) {
               this.peer.snapTo(this.arena.x - 2.2, this.arena.y, this.arena.z + 1.2, 0.0F, 0.0F);
               this.peer.syncPacketPositionCodec(this.peer.getX(), this.peer.getY(), this.peer.getZ());
               this.peer.setOnGround(true);
               this.peer.removeData(CloverAttachments.MELEE_COMBO);
            }

            if (c.view() == CastMeleeHandoffScenario.View.SIDE) {
               Vec3 focus = new Vec3(this.arena.x - 1.2, this.arena.y + 1.1, this.arena.z + 1.0);
               this.sideCamera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
               this.sideCamera.snapTo(focus.x + 4.8, focus.y - this.sideCamera.getEyeHeight(), focus.z, 90.0F, 5.0F);
               this.sideCamera.setYHeadRot(90.0F);
               mc.setCameraEntity(this.sideCamera);
            } else {
               mc.setCameraEntity(mc.player);
            }

            if (c.view() == CastMeleeHandoffScenario.View.FIRST) {
               CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
            }

            mc.options.setCameraType(c.view() == CastMeleeHandoffScenario.View.FIRST ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         }
      );
      s.waitFor(
         n + "_page_ready", GAME, 0.2F, 25.0F, mc -> this.idle && (!c.book().equals("heath") || CloverHeathKit.cooldownLeft(mc.player, c.move(), 0.0F) <= 0.0F)
      );
      if (c.view() == CastMeleeHandoffScenario.View.STRAFE) {
         s.action(n + "_right_input", GAME, 0.0F, (mc, a) -> {
            this.strafeStartX = mc.player.getX();
            mc.options.keyRight.setDown(true);
         });
         s.waitFor(n + "_moving", GAME, 0.0F, 3.0F, mc -> Math.abs(mc.player.getX() - this.strafeStartX) > 0.12);
      }

      s.waitFor(n + "_page_key", GAME, 0.5F, 5.0F, mc -> {
         this.current = c;
         this.keyTick = mc.level.getGameTime();
         HageQa.castPage(mc, c.move());
         return true;
      });
      s.waitFor(n + "_server_cast", GAME, 0.0F, 6.0F, mc -> this.castStart >= 0L);
      s.waitFor(
         n + "_strike_drawn_or_timeout",
         GAME,
         0.0F,
         8.0F,
         mc -> (c.view() == CastMeleeHandoffScenario.View.FIRST ? this.fpMeleeTick : this.ownerMeleeDrawn) >= 0L
            || this.clicked && mc.level.getGameTime() > this.clickTick + 40L && this.serverStart < 0L
      );
      if (c.name().equals("heath_fang_permit") || c.view() != CastMeleeHandoffScenario.View.SHOULDER) {
         s.capture(n + "_m1_start", GAME, 0.0F);
         s.waitFor(
            n + "_contact",
            GAME,
            0.0F,
            3.0F,
            mc -> this.serverStartFrame < 0L || mc.level.getGameTime() * 3L >= this.serverStartFrame + MeleeComboChain.contactFrame(this.serverStep) - 2L
         );
         s.capture(n + "_m1_contact", GAME, 0.0F);
      }

      s.waitFor(
         n + "_settled",
         GAME,
         0.0F,
         6.0F,
         mc -> !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime()) && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
      );
      s.action(
         n + "_judge",
         GAME,
         0.0F,
         (mc, a) -> {
            this.current = null;
            mc.options.keyRight.setDown(false);
            if (c.view() == CastMeleeHandoffScenario.View.FIRST) {
               CloverClientConfig.clearFramingPreview();
            }

            if (this.sideCamera != null) {
               mc.setCameraEntity(mc.player);
               this.sideCamera = null;
            }

            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            long contactTick = this.serverStartFrame < 0L ? -1L : (this.serverStartFrame + MeleeComboChain.contactFrame(this.serverStep)) / 3L;
            String line = String.format(
               Locale.ROOT,
               "%s pageKey=%d castStart=%d serverPermit=%d click=%d serverAtPress=%d serverStrike=%d contact=%d damage=%d hitAmount=%.3f hpAfter=%.3f clientReceipt=%d ownerSwingDrawn=%d peerSwingDrawn=%d fpSwing=%d castVisualLastTick=%d",
               n,
               this.keyTick,
               this.castStart,
               this.permitTick,
               this.clickTick,
               this.serverAtPress,
               this.serverStart,
               contactTick,
               this.damageTick,
               this.hitAmount,
               this.hpAfterHit,
               this.receiptTick,
               this.ownerMeleeDrawn,
               this.peerMeleeDrawn,
               this.fpMeleeTick,
               this.castLastActive
            );
            this.summary.add(line);
            a.log("handoff " + line);
            if (this.serverStart >= 0L) {
               long drawn = c.view() == CastMeleeHandoffScenario.View.FIRST ? this.fpMeleeTick : this.ownerMeleeDrawn;
               HageQa.result(
                  a,
                  n + "_swing_drawn_by_contact",
                  drawn >= 0L && drawn <= contactTick,
                  "strike " + this.serverStart + " contact " + contactTick + " drawn " + drawn
               );
               if (drawn < 0L || drawn > contactTick) {
                  this.failures++;
               }

               if (c.book().equals("heath")) {
                  HageQa.result(
                     a,
                     n + "_fang_continues",
                     this.castLastActive >= contactTick,
                     "Fang visuals lasted through " + this.castLastActive + ", punch contact=" + contactTick
                  );
               }

               if (c.view() == CastMeleeHandoffScenario.View.FIRST || c.view() == CastMeleeHandoffScenario.View.SIDE) {
                  HageQa.result(
                     a,
                     n + "_visible_hit",
                     this.hitAmount > 0.0F && drawn >= 0L && drawn <= this.damageTick,
                     "first strike draw=" + drawn + " damaged husk=" + this.damageTick + " HP lost=" + this.hitAmount + " HP remaining=" + this.hpAfterHit
                  );
               }

               if (c.observer()) {
                  HageQa.result(
                     a, n + "_observer_cast_seen", this.mirrored && this.observerCastDrawn, "Observed the remote actor casting before its accepted punch"
                  );
                  HageQa.result(
                     a,
                     n + "_observer_swing_drawn_by_contact",
                     this.peerMeleeDrawn >= 0L && this.peerMeleeDrawn <= contactTick + 1L,
                     "strike " + this.serverStart + " contact " + contactTick + " observer drawn " + this.peerMeleeDrawn
                  );
                  if (this.peerMeleeDrawn < 0L || this.peerMeleeDrawn > contactTick + 1L) {
                     this.failures++;
                  }
               }
            }

            HageQa.result(
               a,
               n + "_server_input",
               c.buffered()
                  ? this.serverAtPress >= this.castStart && this.serverAtPress < this.permitTick && this.serverStart < 0L
                  : this.serverAtPress >= this.permitTick && this.permitTick >= this.castStart && this.serverStart >= this.permitTick,
               "cast="
                  + this.castStart
                  + " clickClient="
                  + this.clickTick
                  + " clickServer="
                  + this.serverAtPress
                  + " permit="
                  + this.permitTick
                  + " strike="
                  + this.serverStart
            );
            if (c.view() == CastMeleeHandoffScenario.View.STRAFE) {
               HageQa.result(
                  a,
                  n + "_moving_input",
                  this.strafeDistanceAtPress > 0.12,
                  "sideways travel with movement held through first legal M1=" + this.strafeDistanceAtPress + " blocks"
               );
            }
         }
      );
   }

   private static boolean busy(ServerPlayer p) {
      return CloverMarsCombat.busy(p) || CloverHeathCombat.busy(p) || CloverLuckCombat.busy(p) || CloverModeService.active(p.getUUID());
   }

   private void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      CastMeleeHandoffScenario.Case c = this.current;
      List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
      if (!players.isEmpty()) {
         ServerPlayer p = players.getFirst();
         this.idle = CloverCastService.casting(p) == null && !busy(p) && CloverMeleeCombo.state(p).step() < 0;
         if (c != null) {
            long now = p.level().getGameTime();
            this.latestServerTick = now;
            CloverCastService.Running running = CloverCastService.casting(p);
            if (this.castStart < 0L && running != null && running.moveId().equals(c.move())) {
               this.castStart = running.startTick();
            }

            if (this.castStart >= 0L && this.permitTick < 0L && running == null && !busy(p) && CloverMeleeCombo.supported(p)) {
               this.permitTick = now;
            }

            MeleeComboChain.State melee = CloverMeleeCombo.state(p);
            if (this.castStart >= 0L && this.serverStart < 0L && melee.step() >= 0 && melee.startTick() >= this.castStart) {
               this.serverStart = melee.startTick();
               this.serverStartFrame = melee.startFrame();
               this.serverStep = melee.step();
            }
         }
      }
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.current != null
         && event.getEntity() == this.target
         && "blockclover.strike".equals(event.getSource().getMsgId())
         && this.serverStart >= 0L
         && this.damageTick < 0L) {
         this.hitAmount = event.getHealthDamage();
         this.hpAfterHit = event.getEntity().getHealth();
         this.damageTick = event.getEntity().level().getGameTime();
      }
   }

   private void clientTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      CastMeleeHandoffScenario.Case c = this.current;
      if (c != null && mc.player != null && mc.level != null) {
         long now = mc.level.getGameTime();
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
         if (cast != null && cast.moveId().equals(c.move())) {
            this.castLastActive = now;
            if (this.castStart < 0L && cast.startTick() >= this.keyTick) {
               this.castStart = cast.startTick();
            }
         }

         if (this.castStart >= 0L && !this.clicked && (c.buffered() ? now >= this.castStart + 6L : this.permitTick >= 0L)) {
            this.clicked = true;
            this.clickTick = now;
            this.serverAtPress = this.latestServerTick;
            if (c.view() == CastMeleeHandoffScenario.View.STRAFE) {
               this.strafeDistanceAtPress = Math.abs(mc.player.getX() - this.strafeStartX);
            }

            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         MeleeComboChain.State melee = CloverMeleeCombo.state(mc.player);
         if (this.receiptTick < 0L && this.castStart >= 0L && melee.step() >= 0 && melee.startTick() >= this.castStart) {
            this.receiptTick = now;
         }

         if (c.view() == CastMeleeHandoffScenario.View.STRAFE && this.receiptTick >= 0L) {
            mc.options.keyRight.setDown(false);
         }

         if (this.peer != null && c.observer()) {
            this.peer.setData(CloverAttachments.MELEE_COMBO, melee);
            if (!this.mirrored && cast != null) {
               for (CloverHeathEventPayload e : ClientHeathEffects.events(mc.player.getId(), cast.startTick())) {
                  if (e.event().equals("cast")) {
                     ClientCasts.heath(
                        new CloverHeathEventPayload(
                           this.peer.getId(),
                           e.move(),
                           e.start(),
                           "cast",
                           e.step(),
                           e.targetId(),
                           e.origin().add(this.peer.position().subtract(mc.player.position())),
                           e.pos().add(this.peer.position().subtract(mc.player.position())),
                           e.yaw(),
                           e.tick(),
                           e.value()
                        )
                     );
                     this.mirrored = true;
                  }
               }
            }
         }
      }
   }

   private void sleeve(String clip, ComboOneMotion.Pose pose, int hand) {
      Minecraft mc = Minecraft.getInstance();
      CastMeleeHandoffScenario.Case c = this.current;
      if (c != null && c.view() == CastMeleeHandoffScenario.View.FIRST && mc.options.getCameraType().isFirstPerson() && this.castStart >= 0L) {
         double at = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         long tick = (long)Math.floor(at);
         MeleeComboChain.State melee = CloverMeleeCombo.state(mc.player);
         if (this.fpMeleeTick < 0L
            && melee.active(at)
            && melee.startTick() >= this.castStart
            && MeleeComboChain.clip(melee.step()).equals(clip)
            && MeleeComboChain.contacts(melee.step()).stream().anyMatch(hit -> {
               if (hit.main()) {
                  switch (hit.limb()) {
                     case LEFT_FIST:
                        if (hand <= 0) {
                           return true;
                        }
                        break;
                     case RIGHT_FIST:
                        if (hand >= 0) {
                           return true;
                        }
                  }
               }

               return false;
            })) {
            this.fpMeleeTick = tick;
         }

         this.rows
            .add(
               c.name()
                  + "\tfirst_person_"
                  + hand
                  + "\t"
                  + at
                  + "\t"
                  + clip
                  + "\t"
                  + (ClientCasts.active(mc.player.getId(), tick) != null)
                  + "\t"
                  + melee.step()
                  + "\t"
                  + melee.localFrames(at)
            );
      }
   }

   private void drawn(int entityId, double at, float bodyYaw, String clip, ComboOneMotion.Pose pose, float partial, Vec3 feet) {
      Minecraft mc = Minecraft.getInstance();
      CastMeleeHandoffScenario.Case c = this.current;
      if (c != null && mc.player != null && this.castStart >= 0L) {
         boolean owner = entityId == mc.player.getId();
         boolean observer = c.observer() && this.peer != null && entityId == this.peer.getId();
         if (owner || observer) {
            String name = clip == null ? "keyed_or_vanilla" : clip;
            MeleeComboChain.State melee = CloverMeleeCombo.state((Player)(owner ? mc.player : this.peer));
            boolean swing = melee.active(at) && melee.startTick() >= this.castStart && name.equals(MeleeComboChain.clip(melee.step()));
            if (observer && this.peerMeleeDrawn < 0L && name.equals("move:" + c.move())) {
               this.observerCastDrawn = true;
            }

            long tick = (long)Math.floor(at);
            if (owner && swing && this.ownerMeleeDrawn < 0L) {
               this.ownerMeleeDrawn = tick;
            }

            if (observer && swing && this.peerMeleeDrawn < 0L) {
               this.peerMeleeDrawn = tick;
            }

            String last = owner ? this.ownerClip : this.peerClip;
            if (!name.equals(last) || melee.step() >= 0 && melee.active(at)) {
               this.rows
                  .add(
                     c.name()
                        + "\t"
                        + (owner ? "owner" : "observer")
                        + "\t"
                        + String.format("%.2f", at)
                        + "\t"
                        + name
                        + "\t"
                        + (ClientCasts.active(entityId, tick) != null)
                        + "\t"
                        + melee.step()
                        + "\t"
                        + String.format("%.1f", melee.localFrames(at))
                  );
            }

            if (owner) {
               this.ownerClip = name;
            } else {
               this.peerClip = name;
            }
         }
      }
   }

   private record Case(String name, String book, String move, boolean buffered, CastMeleeHandoffScenario.View view, boolean observer) {
   }

   private record SavedPlayer(
      ResourceKey<Level> dimension,
      Vec3 feet,
      float yaw,
      float pitch,
      GameType mode,
      boolean flying,
      int slot,
      ItemStack first,
      ItemStack off,
      CloverPlayerGrimoire books,
      UnlockMarks marks,
      float health,
      double mana
   ) {
   }

   private static enum View {
      SHOULDER,
      STRAFE,
      SIDE,
      FIRST;
   }
}
