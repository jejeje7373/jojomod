package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeContactRules;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverMeleeTarget;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class M1ContactScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1520;
   private static final String TAG = "clover_qa_m1_contact";
   private static final int SWING_BEFORE = 6;
   private static final int SWING_AFTER = 4;
   private final List<M1ContactScenario.Case> cases = new ArrayList<>();
   private final Map<Long, M1ContactScenario.Strike> strikes = new LinkedHashMap<>();
   private final List<String> rows = new ArrayList<>();
   private final Consumer<Post> clientTick = this::clientTick;
   private final Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post> serverTick = this::serverTick;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = this::damage;
   private volatile M1ContactScenario.Case current;
   private volatile Mob target;
   private volatile int targetId = -1;
   private volatile boolean running;
   private volatile boolean moving;
   private volatile int captureStep = -1;
   private volatile boolean captureReady;
   private int tick;
   private int t0 = -1;
   private Vec3 arena;
   private ServerPlayer owner;
   private CameraType camera;
   private Difficulty difficulty;
   private int pass;
   private int fail;
   private final List<String> presses = new ArrayList<>();
   private String lastFocus = "";
   final List<String> focus = new ArrayList<>();

   public M1ContactScenario() {
      Vec3 c = new Vec3(0.0, 0.18, 0.0);
      int[] one = new int[]{0};
      int[] queued = new int[]{0, 3, 7, 12, 17};
      int[] late = new int[]{0, 7, 14, 21, 28};
      this.add("stand_single", EntityTypes.HUSK, 0.0, 1.23, c, 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("stand_chain_queued", EntityTypes.HUSK, 0.0, 1.23, c, 0.0, 0.0, "", 0.0, queued, false, -1);
      this.add("stand_chain_late", EntityTypes.HUSK, 0.0, 1.23, c, 0.0, 0.0, "", 0.0, late, false, -1);
      this.add("chain_knockback", EntityTypes.HUSK, 0.0, 1.23, c, 0.0, 0.0, "", 0.0, queued, true, -1);
      this.add("close_single", EntityTypes.HUSK, 0.0, 0.75, c, 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("diagonal_single", EntityTypes.HUSK, 0.85, 0.95, c, 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("edge_2.0", EntityTypes.HUSK, 0.0, 2.0, c, 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("edge_2.4", EntityTypes.HUSK, 0.0, 2.4, c, 0.0, 0.0, "", 0.0, one, false, 0);
      this.add("unfocused_chain", EntityTypes.HUSK, 0.0, 1.3, new Vec3(-0.65, 0.18, 0.0), 0.0, 0.0, "", 0.0, queued, false, 1);
      this.add("edge_2.8", EntityTypes.HUSK, 0.0, 2.8, c, 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("player_strafe_left", EntityTypes.HUSK, 0.0, 1.4, c, 0.0, 0.0, "left", 0.0, new int[]{4, 7, 13}, false, -1);
      this.add("player_strafe_right", EntityTypes.HUSK, 0.0, 1.4, c, 0.0, 0.0, "right", 0.0, new int[]{4, 7, 13}, false, -1);
      this.add("player_approach", EntityTypes.HUSK, 0.0, 4.0, c, 0.0, 0.0, "up", 2.0, new int[]{0, 3, 9}, false, -1);
      this.add("target_strafe", EntityTypes.HUSK, 0.0, 1.4, c, 0.08, 0.0, "", 0.0, new int[]{0, 3, 9}, false, -1);
      this.add("target_approach", EntityTypes.HUSK, 0.0, 3.2, c, 0.0, -0.1, "", 2.0, new int[]{0, 3, 9}, false, 0);
      this.add("unfocused_beside", EntityTypes.HUSK, 0.0, 1.3, new Vec3(-0.65, 0.18, 0.0), 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("unfocused_over_head", EntityTypes.HUSK, 0.0, 1.3, new Vec3(0.0, 1.4, 0.0), 0.0, 0.0, "", 0.0, one, false, -1);
      this.add("wolf_single", EntityTypes.WOLF, 0.0, 1.1, new Vec3(0.0, 0.0, 0.0), 0.0, 0.0, "", 0.0, new int[]{0, 3}, false, -1);
      this.add("held_attack", EntityTypes.HUSK, 0.0, 1.23, c, 0.0, 0.0, "attack", 0.0, one, false, -1);
   }

   private void add(
      String name,
      EntityType<? extends Mob> type,
      double dx,
      double dz,
      Vec3 aim,
      double vx,
      double vz,
      String keys,
      double trigger,
      int[] clicks,
      boolean knockback,
      int capture
   ) {
      this.cases.add(new M1ContactScenario.Case(name, type, dx, dz, aim, vx, vz, keys, trigger, clicks, knockback, capture));
   }

   @Override
   public String description() {
      return "Record drawn fist, drawn target and server contact for ordinary unarmed M1s in the shoulder view";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 1.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });

      for (String command : List.of("gamerule spawn_mobs false", "weather clear", "time set noon", "gamerule advance_time false")) {
         s.command(command, GAME, 0.5F, command);
      }

      s.action("stage", GAME, 0.5F, (mc, a) -> {
         this.camera = mc.options.getCameraType();
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.owner = p;
            this.difficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            ServerLevel level = p.level();
            int y = level.getChunk(95, 95).getHeight(Types.MOTION_BLOCKING, 0, 0) + 1;
            this.arena = new Vec3(1520.5, y, 1520.5);

            for (int x = -6; x <= 6; x++) {
               for (int z = -4; z <= 8; z++) {
                  level.setBlockAndUpdate(new BlockPos(1520 + x, y - 1, 1520 + z), Blocks.GRASS_BLOCK.defaultBlockState());

                  for (int h = 0; h < 4; h++) {
                     level.setBlockAndUpdate(new BlockPos(1520 + x, y + h, 1520 + z), Blocks.AIR.defaultBlockState());
                  }
               }
            }

            for (Mob old : level.getEntitiesOfClass(Mob.class, new AABB(this.arena, this.arena).inflate(40.0))) {
               old.discard();
            }

            return null;
         });
         NeoForge.EVENT_BUS.addListener(this.clientTick);
         NeoForge.EVENT_BUS.addListener(this.serverTick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
         CombatSwings.probeMelee(this::probe);
         CharacterRenderer.observeSwordDraws(this::drawn);
      });

      for (M1ContactScenario.Case c : this.cases) {
         this.run(s, c, "former_");
         this.run(s, c, "");
      }

      s.action("bind_book_for_battle", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("lotus"));
         return null;
      }));
      HageQa.drawBook(s, "battle", "lotus");

      for (M1ContactScenario.Case c : List.of(
         this.cases.get(0), this.cases.get(1), this.cases.stream().filter(cx -> cx.name().equals("wolf_single")).findFirst().orElseThrow()
      )) {
         this.run(s, c, "battle_former_");
         this.run(s, c, "battle_");
      }

      s.action("restore_and_report", GAME, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.clientTick);
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.damage);
         CombatSwings.probeMelee(null);
         CharacterRenderer.observeSwordDraws(null);
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.camera);
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.level().getServer().setDifficulty(this.difficulty, true);
            return null;
         });
         a.log("M1 contact summary: " + this.pass + " expected, " + this.fail + " drawn-overlap misses");
         Files.write(a.output().resolve("m1_contact.tsv"), this.rows);
      });
      s.done(GAME, 0.25F);
   }

   private void run(ClientAudit.Script s, M1ContactScenario.Case c, String prefix) {
      String label = prefix + c.name();
      s.action(label + "_place", GAME, 0.1F, (mc, a) -> {
         releaseKeys(mc);
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            CloverMeleeCombo.stop(p);
            p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            Mob mob = (Mob)c.type().create(p.level(), EntitySpawnReason.COMMAND);
            mob.addTag("clover_qa_m1_contact");
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
            if (!c.knockback()) {
               mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            }

            mob.setHealth(mob.getMaxHealth());
            mob.snapTo(this.arena.x + c.dx(), this.arena.y, this.arena.z + c.dz(), 180.0F, 0.0F);
            p.level().addFreshEntity(mob);
            this.target = mob;
            this.targetId = mob.getId();
            return null;
         });
         synchronized (this.strikes) {
            this.strikes.clear();
         }

         this.current = c;
         this.moving = false;
         this.t0 = -1;
         this.tick = 0;
         this.captureReady = false;
         this.captureStep = c.capture();
         MeleeContactRules.qaFormerWindow = prefix.contains("former");
         MeleeContactRules.qaMainOnly = prefix.contains("former");
      });
      int[] steady = new int[]{0, 0};
      boolean focused = c.aim().x == 0.0 && c.aim().y < 1.0;
      s.waitFor(
         label + "_ready",
         GAME,
         0.2F,
         8.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.targetId);
            if (foe != null
               && mc.player.onGround()
               && !(mc.player.position().distanceTo(this.arena) > 0.3)
               && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())) {
               track(mc, foe.getBoundingBox().getCenter().add(c.aim()), 30.0F);
               boolean on = mc.hitResult instanceof EntityHitResult e && e.getEntity().getId() == this.targetId;
               steady[0] = on == focused ? steady[0] + 1 : 0;
               if (steady[0] >= 3) {
                  return true;
               } else if (++steady[1] <= 100) {
                  return false;
               } else {
                  float[] look = CloverAimMath.rotation(foe.getBoundingBox().getCenter().subtract(mc.player.getEyePosition()));
                  mc.player.setYRot(look[0]);
                  mc.player.yRotO = look[0];
                  mc.player.setYHeadRot(look[0]);
                  mc.player.setXRot(look[1]);
                  mc.player.xRotO = look[1];
                  return true;
               }
            } else {
               return false;
            }
         }
      );
      s.action(
         label + "_go",
         GAME,
         0.0F,
         (mc, a) -> {
            a.log(
               "M1AIM "
                  + label
                  + " settled "
                  + (steady[0] >= 3)
                  + " yaw "
                  + f(mc.player.getYRot())
                  + " pitch "
                  + f(mc.player.getXRot())
                  + " pick "
                  + (mc.hitResult instanceof EntityHitResult e ? "entity " + e.getEntity().getId() : String.valueOf(mc.hitResult.getType()))
            );
            this.presses.clear();
            synchronized (this.focus) {
               this.focus.clear();
            }

            this.lastFocus = "";
            this.running = true;
         }
      );
      if (c.capture() >= 0 && !prefix.startsWith("battle")) {
         s.waitFor(label + "_drawn_contact", GAME, 0.0F, 6.0F, mc -> this.captureReady);
         s.capture("m1_" + label, GAME, 0.0F);
      }

      int last = c.clicks()[c.clicks().length - 1];
      s.waitFor(
         label + "_finished",
         GAME,
         0.0F,
         12.0F,
         mc -> this.t0 >= 0 && this.tick - this.t0 > last + 40 && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
      s.action(label + "_record", GAME, 0.0F, (mc, a) -> {
         this.running = false;
         this.moving = false;
         releaseKeys(mc);
         HageQa.onServer(mc, p -> null);
         MeleeContactRules.qaFormerWindow = false;
         MeleeContactRules.qaMainOnly = false;
         this.report(a, label, c);
      });
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keyUp.setDown(false);
      mc.options.keyAttack.setDown(false);
   }

   private void clientTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      M1ContactScenario.Case c = this.current;
      if (this.running && c != null && mc.player != null && mc.level != null) {
         this.tick++;
         Entity foe = mc.level.getEntity(this.targetId);
         if (foe != null) {
            if (c.tracks()) {
               track(mc, foe.getBoundingBox().getCenter().add(c.aim()), 6.0F);
            }

            String since = c.keys();
            switch (since) {
               case "left":
                  mc.options.keyLeft.setDown(true);
                  break;
               case "right":
                  mc.options.keyRight.setDown(true);
                  break;
               case "up":
                  mc.options.keyUp.setDown(true);
            }

            if (this.t0 < 0) {
               double distance = Math.hypot(foe.getX() - mc.player.getX(), foe.getZ() - mc.player.getZ());
               if (c.trigger() > 0.0 && distance > c.trigger() && this.tick < 80) {
                  if (c.vz() != 0.0 && !this.moving) {
                     this.moving = true;
                  }

                  return;
               }

               if (!c.keys().isEmpty() && !c.keys().equals("up") && !c.keys().equals("attack") && this.tick < 4) {
                  return;
               }

               this.t0 = this.tick;
               this.moving = c.vx() != 0.0 || c.vz() != 0.0;
            }

            int since = this.tick - this.t0;

            for (int at : c.clicks()) {
               if (at == since) {
                  CloverShoulderAim.StrikeAim aim = CloverShoulderAim.strikeAim(mc.player);
                  String pick = mc.hitResult instanceof EntityHitResult e
                     ? "entity " + e.getEntity().getId()
                     : String.valueOf(mc.hitResult == null ? null : mc.hitResult.getType());
                  this.presses
                     .add(
                        "t"
                           + since
                           + " f"
                           + mc.level.getGameTime() * 3L
                           + " look "
                           + f(mc.player.getYRot())
                           + " aimYaw "
                           + f(aim.yaw())
                           + " aimTarget "
                           + aim.targetId()
                           + " pick "
                           + pick
                           + " feet "
                           + v(mc.player.position())
                           + " foe "
                           + v(foe.position())
                     );
                  if (c.keys().equals("attack")) {
                     mc.options.keyAttack.setDown(true);
                  }

                  KeyMapping.click(mc.options.keyAttack.getKey());
               }
            }

            if (c.keys().equals("attack") && since > 20) {
               mc.options.keyAttack.setDown(false);
            }
         }
      }
   }

   private static void track(Minecraft mc, Vec3 point, float maxStep) {
      LocalPlayer player = mc.player;
      float yaw = player.getYRot();
      float pitch = player.getXRot();
      ShoulderAimScenario.aimAt(mc, point, new int[]{0}, false);
      float y = yaw + Math.clamp(Mth.wrapDegrees(player.getYRot() - yaw), -maxStep, maxStep);
      float x = pitch + Math.clamp(player.getXRot() - pitch, -maxStep, maxStep);
      player.setYRot(y);
      player.yRotO = y;
      player.setYHeadRot(y);
      player.setXRot(x);
      player.xRotO = x;
   }

   private void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      M1ContactScenario.Case c = this.current;
      Mob mob = this.target;
      if (this.running && this.owner != null && mob != null) {
         this.focusTrace(this.owner, mob);
      }

      if (this.moving && c != null && mob != null && mob.isAlive()) {
         mob.setPos(mob.getX() + c.vx(), mob.getY(), mob.getZ() + c.vz());
      }
   }

   private void focusTrace(ServerPlayer p, Mob mob) {
      MeleeComboChain.State st = CloverMeleeCombo.state(p);
      String key = st.step() + "/" + st.startFrame() + "/" + st.queued() + "/" + st.targetId() + "/" + st.queuedTargetId();
      if (!key.equals(this.lastFocus)) {
         this.lastFocus = key;
         if (st.step() < 0) {
            synchronized (this.focus) {
               this.focus.add("f" + p.level().getGameTime() * 3L + " idle");
            }
         } else {
            long frame = p.level().getGameTime() * 3L;
            AABB box = mob.getBoundingBox();
            Vec3 eye = p.getEyePosition();
            double horizontal = Math.hypot(box.getCenter().x - eye.x, box.getCenter().z - eye.z);
            double half = Math.toDegrees(Math.asin(Math.min(1.0, 0.5 * Math.hypot(box.getXsize(), box.getZsize()) / Math.max(0.001, horizontal))));
            String line = "f"
               + frame
               + " step "
               + st.step()
               + " start "
               + st.startFrame()
               + " handoff "
               + st.handoffFrame()
               + " queued "
               + st.queued()
               + " target "
               + st.targetId()
               + " queuedTarget "
               + st.queuedTargetId()
               + " prevForPress "
               + st.previousTargetForPress(frame)
               + " continue "
               + (CloverMeleeTarget.continueTarget(p, mob.getId(), false) != null)
               + " heading "
               + f(CloverMeleeTarget.yaw(p, mob, 0.0F))
               + " look "
               + f(p.getYRot())
               + "/"
               + f(p.getXRot())
               + " halfAngle "
               + f(half)
               + " feet "
               + v(p.position());
            synchronized (this.focus) {
               this.focus.add(line);
            }
         }
      }
   }

   private M1ContactScenario.Strike strike(long start, int step) {
      synchronized (this.strikes) {
         return this.strikes.computeIfAbsent(start, k -> new M1ContactScenario.Strike(start, step));
      }
   }

   private void probe(ServerPlayer p, int step, List<MeleeContactShape.Box> sweep) {
      Mob mob = this.target;
      if (mob != null && p == this.owner) {
         MeleeComboChain.State state = CloverMeleeCombo.state(p);
         M1ContactScenario.Strike st = this.strike(state.startFrame(), step);
         st.contact = true;
         AABB box = mob.getBoundingBox();

         for (MeleeContactShape.Box shape : sweep) {
            st.touched = st.touched | shape.touches(box);
            double d = distance(box, shape.center());
            if (!(d >= st.serverGap)) {
               st.serverGap = d;
               st.fistY = shape.center().y - box.minY;
               st.los = SpellClip.clear(p.level(), p.getEyePosition(), box.getCenter(), p);
               st.serverFeet = p.position();
               st.serverTarget = mob.position();
            }
         }

         st.serverYaw = state.yaw();
         st.serverTargetId = state.targetId();
      }
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (event.getEntity() == this.target && event.getSource().getEntity() == this.owner && !(event.getInflictedDamage() <= 0.0F)) {
         MeleeComboChain.State state = CloverMeleeCombo.state(this.owner);
         this.strike(state.startFrame(), state.step()).hit = true;
      }
   }

   private void drawn(double gameTick, float bodyYaw, @Nullable String clip, @Nullable ComboOneMotion.Pose pose, float partial) {
      Minecraft mc = Minecraft.getInstance();
      int step = MeleeComboChain.stepOf(clip);
      if (this.running && clip != null && pose != null && mc.player != null && step >= 0) {
         Entity foe = mc.level.getEntity(this.targetId);
         if (foe != null) {
            MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
            long start = state.queued() && gameTick * 3.0 >= state.handoffFrame() ? state.handoffFrame() : state.startFrame();
            double local = (gameTick * 3.0 - start) * MeleeComboChain.playerRate();
            if (!(local < 0.0) && !(local > MeleeComboChain.durationFrames(step))) {
               Vec3 feet = mc.player.getPosition(partial);
               AABB body = foe.getBoundingBox().move(foe.getPosition(partial).subtract(foe.position()));
               MeleeContactShape.Box fist = MeleeContactShape.at(pose, step, feet, bodyYaw, mc.player.getScale());
               M1ContactScenario.Strike st = this.strike(start, step);
               double d = distance(body, fist.center());
               if (fist.touches(body)) {
                  int contact = MeleeComboChain.contactFrame(step);
                  (local >= contact - 6 && local <= contact + 4 ? st.overlap : st.other).add(Math.round(local * 10.0) / 10.0);
               }

               if (d < st.drawnGap) {
                  st.drawnGap = d;
                  st.drawnGapFrame = local;
               }

               double delta = Math.abs(local - MeleeComboChain.contactFrame(step));
               if (delta < st.drawnContactDelta) {
                  st.drawnContactDelta = delta;
                  st.drawnFeet = feet;
                  st.drawnTarget = foe.getPosition(partial);
                  st.drawnFist = fist.center();
               }

               if (this.captureStep == step && local >= MeleeComboChain.contactFrame(step) - 1) {
                  this.captureReady = true;
                  this.captureStep = -1;
               }
            }
         }
      }
   }

   private void report(ClientAudit.Script a, String label, M1ContactScenario.Case c) {
      List<M1ContactScenario.Strike> list;
      synchronized (this.strikes) {
         list = new ArrayList<>(this.strikes.values());
      }

      if (this.rows.isEmpty()) {
         this.rows
            .add(
               "case\tstep\tstart\tpress\tsrvTarget\tsrvYaw\tsrvFeet\tsrvFoe\tsrvTouch\tsrvGap\tfistY\tlos\thit\tdrawnSwingOverlap\tdrawnOtherOverlap\tdrawnGap@frame\tcontactFrame\tdrawnFeet\tdrawnFoe\tdrawnFist\tverdict"
            );
      }

      int index = 0;

      for (M1ContactScenario.Strike st : list) {
         index++;
         boolean overlapped = !st.overlap.isEmpty();
         String verdict = st.hit ? (overlapped ? "HIT" : "HIT_NOT_DRAWN") : (overlapped ? "MISS_DRAWN_OVERLAP" : "MISS");
         boolean diagnosticFormer = label.contains("former_");
         if (!diagnosticFormer) {
            if (verdict.equals("MISS_DRAWN_OVERLAP")) {
               this.fail++;
            } else {
               this.pass++;
            }
         }

         String row = label
            + "\t"
            + st.step
            + "\t"
            + st.start
            + "\t"
            + String.join(" ; ", this.presses)
            + "\t"
            + st.serverTargetId
            + "\t"
            + f(st.serverYaw)
            + "\t"
            + v(st.serverFeet)
            + "\t"
            + v(st.serverTarget)
            + "\t"
            + st.touched
            + "\t"
            + f(st.serverGap)
            + "\t"
            + f(st.fistY)
            + "\t"
            + st.los
            + "\t"
            + st.hit
            + "\t"
            + st.overlap
            + "\t"
            + st.other
            + "\t"
            + f(st.drawnGap)
            + "@"
            + f(st.drawnGapFrame)
            + "\t"
            + MeleeComboChain.contactFrame(st.step)
            + "\t"
            + v(st.drawnFeet)
            + "\t"
            + v(st.drawnTarget)
            + "\t"
            + v(st.drawnFist)
            + "\t"
            + verdict;
         this.rows.add(row);
         a.log("M1ROW " + row.replace('\t', '|'));
         if (!diagnosticFormer) {
            HageQa.result(
               a,
               label + "_strike_" + index + "_step_" + st.step,
               !verdict.equals("MISS_DRAWN_OVERLAP"),
               verdict
                  + ", server touch "
                  + st.touched
                  + " gap "
                  + f(st.serverGap)
                  + ", drawn gap "
                  + f(st.drawnGap)
                  + " at frame "
                  + f(st.drawnGapFrame)
                  + " (contact "
                  + MeleeComboChain.contactFrame(st.step)
                  + ")"
            );
         }
      }

      if (list.isEmpty()) {
         a.log("M1ROW " + label + "|no strike started");
      }

      synchronized (this.focus) {
         for (String line : this.focus) {
            a.log("M1FOCUS " + label + " " + line);
         }
      }
   }

   private static double distance(AABB box, Vec3 p) {
      double dx = Math.max(0.0, Math.max(box.minX - p.x, p.x - box.maxX));
      double dy = Math.max(0.0, Math.max(box.minY - p.y, p.y - box.maxY));
      double dz = Math.max(0.0, Math.max(box.minZ - p.z, p.z - box.maxZ));
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private static String f(double d) {
      return String.format("%.3f", d);
   }

   private static String v(@Nullable Vec3 p) {
      return p == null ? "-" : String.format("(%.3f,%.3f,%.3f)", p.x, p.y, p.z);
   }

   private record Case(
      String name,
      EntityType<? extends Mob> type,
      double dx,
      double dz,
      Vec3 aim,
      double vx,
      double vz,
      String keys,
      double trigger,
      int[] clicks,
      boolean knockback,
      int capture
   ) {
      boolean tracks() {
         return this.vx != 0.0 || this.vz != 0.0 || this.keys.equals("left") || this.keys.equals("right") || this.keys.equals("up");
      }
   }

   private static final class Strike {
      final long start;
      final int step;
      boolean contact;
      boolean touched;
      boolean los;
      boolean hit;
      double serverGap = Double.NaN;
      double fistY;
      Vec3 serverFeet;
      Vec3 serverTarget;
      float serverYaw;
      int serverTargetId = -2;
      final List<Double> overlap = new ArrayList<>();
      final List<Double> other = new ArrayList<>();
      double drawnGap = Double.POSITIVE_INFINITY;
      double drawnGapFrame = Double.NaN;
      double drawnContactDelta = Double.POSITIVE_INFINITY;
      Vec3 drawnFeet;
      Vec3 drawnTarget;
      Vec3 drawnFist;

      Strike(long start, int step) {
         this.start = start;
         this.step = step;
      }
   }
}
