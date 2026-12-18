package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.SpellCancel;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.ModeTogglePayload;
import com.blockclover.network.TestSwordSwingPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.FighterBrain;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class PreludeCombatScenario implements ClientQaScenario {
   private final int part;
   private static final Logger LOG = LogUtils.getLogger();
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 CENTRE = new Vec3(600.5, -60.0, 600.5);
   private static final Set<String> BLOWS = Set.of("charge", "pounce", "gore", "bite", "stomp", "combo", "cast");
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private static final String WIND = "yuno_wind_blades_shower";
   private static final String SWORD = "asta_demon_slayer_sword";
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String NPC_COMBO = "fighter_greatsword";
   private ClientAudit.Script script;
   private MinecraftServer server;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private final List<PreludeCombatScenario.Step> steps = new ArrayList<>();
   private int at;
   private int age;
   private final List<PreludeCombatScenario.Hit> hits = new ArrayList<>();
   private final List<PreludeCombatScenario.Beaten> beaten = new ArrayList<>();
   private final List<UUID> lost = new ArrayList<>();
   private int cancelled;
   private final List<Mob> fighters = new ArrayList<>();
   private final List<PreludeCombatScenario.Shot> shots = new ArrayList<>();
   private final Map<String, String> articulated = new ConcurrentHashMap<>();
   private boolean hug;
   private boolean heal;
   private long xpBefore;
   private long expected;
   private volatile boolean running;
   private volatile boolean done;
   private volatile int watch = -1;
   private volatile boolean walk;
   private volatile boolean jump;
   private volatile boolean sawLock;
   private volatile String now = "";
   private final ConcurrentLinkedQueue<Consumer<Minecraft>> client = new ConcurrentLinkedQueue<>();
   private final int[] aimStreak = new int[1];
   private static final int FIRST_CONTACT_TICKS = (int)Math.round((ComboOneChain.contactFrame(0) - ComboOneChain.startFrame(0)) / 60.0 * 20.0);

   public PreludeCombatScenario() {
      this(0);
   }

   public PreludeCombatScenario(int part) {
      this.part = part;
   }

   private boolean in(int which) {
      return this.part == 0 || this.part == which;
   }

   @Override
   public String description() {
      return "Prelude combat: every kit's fight, spars, the chain bind, page locks, the player's grimoires, spell cancel, allies";
   }

   @Override
   public long timeoutSeconds() {
      return 3000L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      this.script = script;
      script.action(
         "prepare",
         GAME,
         1.0F,
         (mc, s) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.server = mc.getSingleplayerServer();
            NeoForge.EVENT_BUS.addListener(this::onServerTick);
            NeoForge.EVENT_BUS.addListener(this::onDamage);
            FighterEvents.onDefeated(
               (level, fighter, owner, killer, beatenKit) -> this.beaten.add(new PreludeCombatScenario.Beaten(fighter.getUUID(), owner, killer, beatenKit))
            );
            FighterEvents.onSparLost((player, fighter, sparKit) -> this.lost.add(fighter.getUUID()));
            SpellCancel.onCancelled((level, caster, holder, moveId, where) -> this.cancelled++);
            this.plan();
            this.running = true;
         }
      );
      script.waitFor("cases", GAME, 1.5F, 2900.0F, this::clientTick);
      script.done(GAME, 2.0F);
   }

   private void step(String name, int max, BooleanSupplier run) {
      this.steps.add(new PreludeCombatScenario.Step(name, max, true, run));
   }

   private void act(String name, Runnable run) {
      this.step(name, 1, () -> {
         run.run();
         return true;
      });
   }

   private void pause(int ticks) {
      this.steps.add(new PreludeCombatScenario.Step("", ticks + 5, false, () -> this.age >= ticks));
   }

   private void onServerTick(Post event) {
      if (this.running && !this.done) {
         ServerPlayer player = this.player();
         if (this.heal) {
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
         }

         if (this.age % 20 == 0) {
            for (Mob stray : player.level()
               .getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60.0, 30.0, 60.0), m -> !(m instanceof CloverFighter))) {
               stray.discard();
            }
         }

         for (Mob f : this.now.endsWith("stepped_aside") ? List.of() : this.fighters) {
            this.shots.removeIf(shot -> f.isAlive() && shot.when().test(f) && this.shoot(shot.name()));
         }

         if (this.at >= this.steps.size()) {
            this.done = true;
         } else {
            PreludeCombatScenario.Step step = this.steps.get(this.at);
            this.now = step.name();

            boolean reached;
            try {
               reached = step.run().getAsBoolean();
            } catch (RuntimeException var6) {
               this.fail(step.name() + " threw " + var6 + " at " + (var6.getStackTrace().length > 0 ? var6.getStackTrace()[0] : "?"));
               reached = true;
            }

            this.age++;
            if (reached || this.age > step.max()) {
               if (!reached && step.required()) {
                  this.fail(step.name() + " not reached in " + step.max() + " ticks; " + this.state());
               } else if (!step.name().isEmpty()) {
                  this.log(step.name() + " after " + this.age + " ticks");
               }

               this.at++;
               this.age = 0;
            }
         }
      }
   }

   private String state() {
      StringBuilder s = new StringBuilder("player " + at(this.player().position()));

      for (Mob f : this.fighters) {
         KitBrain.View v = view(f);
         s.append(" | ")
            .append(Combat.kitOf(f))
            .append(' ')
            .append(at(f.position()))
            .append(" hp ")
            .append(f.getHealth())
            .append(f.isAlive() ? "" : " dead")
            .append(
               v == null
                  ? ""
                  : " " + v.state() + " " + v.band() + " " + v.option() + " " + v.phase() + " tokens " + v.attackToken() + v.tellToken() + " why " + v.why()
            );
      }

      return s.toString();
   }

   private static String at(Vec3 p) {
      return String.format(Locale.ROOT, "(%.1f %.1f %.1f)", p.x, p.y, p.z);
   }

   private void result(String name, boolean ok, String detail) {
      HageQa.result(this.script, name, ok, detail);
      LOG.info("QA rule {} {} {}", new Object[]{name, ok, detail});
   }

   private void log(String line) {
      this.script.log(line);
      LOG.info("QA {}", line);
   }

   private void fail(String line) {
      this.script.fail(line);
      LOG.info("QA FAIL {}", line);
   }

   private boolean shoot(String name) {
      this.client.add(mc -> {
         Screenshot.grab(this.script.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
         FighterPoses.Shown shown = FighterPoses.shown(this.watch);
         boolean posed = shown != null && mc.level.getGameTime() - shown.gameTick() < 3.0;
         Entity foe = mc.level.getEntity(this.watch);
         if (foe instanceof CloverPerson) {
            this.articulated.put(name, posed ? shown.clip() : "not posed");
         }
      });
      this.log("shot " + name + " during " + this.now);
      return true;
   }

   private boolean clientTick(Minecraft mc) {
      Entity foe = mc.level.getEntity(this.watch);
      if (foe != null) {
         if (mc.gameRenderer.mainCamera().isDetached()) {
            ShoulderAimScenario.aimAt(mc, foe.getBoundingBox().getCenter(), this.aimStreak);
         } else {
            Vec3 to = foe.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-to.x, to.z)));
            mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)))));
         }
      }

      mc.options.keyUp.setDown(this.walk);
      mc.options.keyJump.setDown(this.jump && mc.level.getGameTime() % 4L < 2L);
      this.sawLock = this.sawLock | ClientControlLock.bound();

      Consumer<Minecraft> todo;
      while ((todo = this.client.poll()) != null) {
         todo.accept(mc);
      }

      return this.done;
   }

   private void onDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.running && !event.getEntity().level().isClientSide() && event.getSource().getEntity() != null && event.getInflictedDamage() > 0.0F) {
         this.hits
            .add(
               new PreludeCombatScenario.Hit(
                  event.getEntity().level().getGameTime(), event.getEntity().getUUID(), event.getSource().getEntity().getUUID(), event.getInflictedDamage()
               )
            );
      }
   }

   private ServerPlayer player() {
      return (ServerPlayer)this.server.getPlayerList().getPlayers().getFirst();
   }

   private ServerLevel level() {
      return this.server.overworld();
   }

   private void command(String command) {
      this.server.getCommands().performPrefixedCommand(this.server.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private long tick() {
      return this.level().getGameTime();
   }

   @Nullable
   private static KitBrain.View view(Mob f) {
      return ((CloverFighter)f).brain() instanceof McBrain b ? b.kit().view() : null;
   }

   @Nullable
   private static FighterDef.Option option(Mob f) {
      KitBrain.View v = view(f);
      FighterDef def = FighterDefs.get().kit(Combat.kitOf(f));
      return v != null && def != null && !v.option().isEmpty() ? def.option(v.option()) : null;
   }

   @Nullable
   private static FighterDef.Option blow(Mob f) {
      FighterDef.Option o = option(f);
      return o != null && BLOWS.contains(o.kind()) && view(f).phase() != Action.Phase.RECOVERY ? o : null;
   }

   private static boolean doing(Mob f, String option, Action.Phase phase, int from) {
      KitBrain.View v = view(f);
      return v != null && v.option().equals(option) && v.phase() == phase && v.phaseTick() >= from;
   }

   private void move(Vec3 to) {
      this.player().teleportTo(this.level(), to.x, to.y, to.z, Set.of(), this.player().getYRot(), this.player().getXRot(), true);
   }

   private Vec3 flat(Vec3 v) {
      Vec3 f = new Vec3(v.x, 0.0, v.z);
      return f.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : f.normalize();
   }

   private void stand(Mob f, double distance) {
      Vec3 out = this.flat(this.player().position().subtract(f.position()));
      this.move(new Vec3(f.getX(), CENTRE.y, f.getZ()).add(out.scale(distance)));
   }

   private boolean hurt(UUID victim, UUID attacker, long since) {
      return this.hits.stream().anyMatch(h -> h.tick() >= since && h.victim().equals(victim) && h.attacker().equals(attacker));
   }

   private boolean playerHurt(long since) {
      return this.fighters.stream().anyMatch(f -> this.hurt(this.player().getUUID(), f.getUUID(), since));
   }

   private long totalXp() {
      PlayerStats stats = CloverStats.stats(this.player());
      return LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
   }

   @Nullable
   private Mob body(String of, Vec3 pos, float yaw) {
      String look = FighterLooks.look(of);
      if (look == null) {
         return CloverNpcs.spawnBeast(this.level(), (EntityType<CloverBeast>)(FighterLooks.wolf(of) ? CloverNpcs.WOLF : CloverNpcs.BOAR).get(), pos, yaw, true);
      } else {
         CloverPerson person = CloverNpcs.spawnPerson(this.level(), "", pos, yaw, true);
         if (person != null) {
            person.setLook(look);
         }

         return person;
      }
   }

   private Mob spawn(String of, int lv, Vec3 pos, float yaw) {
      Mob mob = this.body(of, pos, yaw);
      boolean attached = mob != null && FighterKits.attach(mob, of, lv, this.player().getUUID());
      this.result(
         of + "_attached",
         attached && ((CloverFighter)mob).brain() instanceof McBrain && of.equals(Combat.kitOf(mob)) && mob.getHealth() == mob.getMaxHealth(),
         attached ? "health " + mob.getHealth() : "not attached"
      );
      this.fighters.add(mob);
      return mob;
   }

   private Mob still(String of, Vec3 pos) {
      Mob mob = this.body(of, pos, 180.0F);
      Combat.claim(mob, of, 5, this.player().getUUID(), false);
      ((CloverFighter)mob).setBrain(new PreludeCombatScenario.Still());
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
      mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      mob.setHealth(400.0F);
      this.fighters.add(mob);
      this.watch = mob.getId();
      return mob;
   }

   private void clear() {
      this.fighters.clear();
      this.shots.clear();
      this.hits.clear();
      this.beaten.clear();
      this.lost.clear();
      this.watch = -1;
      this.hug = this.walk = this.jump = this.sawLock = false;
      this.heal = true;
      this.command("time set noon");
      List<Entity> old = new ArrayList<>();
      this.level().getAllEntities().forEach(e -> {
         if (e instanceof CloverFighter) {
            old.add(e);
         }
      });
      old.forEach(Entity::discard);
      ServerPlayer player = this.player();
      Binds.free(player);
      player.getInventory().clearContent();
      player.setGameMode(GameType.SURVIVAL);
      player.clearFire();
      this.move(CENTRE);
   }

   private void levelTo(int lv) {
      this.command("clover stats level @a " + lv);
      this.command("clover stats resetpoints @a");
   }

   private void plan() {
      this.act("world", () -> {
         this.command("gamerule spawn_mobs false");
         this.command("weather clear");
         this.savedDifficulty = this.server.getWorldData().getDifficulty();
         this.server.setDifficulty(Difficulty.NORMAL, true);
         this.command("clover stats race @a human commoner");
         this.command("clover stats grimoire @a none");
         this.player().getInventory().setSelectedSlot(0);
         this.clear();
      });
      this.step(
         "arena", 400, () -> this.level().getBlockState(BlockPos.containing(CENTRE.x, -61.0, CENTRE.z)).isSolid() && this.player().onGround() && this.age > 60
      );
      if (this.in(1)) {
         this.fight("boar", 3, 1);
         this.fight("boar_matriarch", 7, 1);
         this.fight("wolf", 6, 2);
      }

      if (this.in(2)) {
         this.fight("bandit", 7, 2);
         this.fight("bandit_leader", 8, 1);
         this.fight("chain_bandit", 5, 1);
      }

      if (this.in(3)) {
         this.fight("asta", 8, 1);
         this.fight("yuno", 8, 1);
      }

      if (this.in(4)) {
         this.pages();
         this.cancel();
         this.allies();
      }

      this.act("tidy", () -> {
         this.clear();
         this.player().setGameMode(GameType.CREATIVE);
         this.server.setDifficulty(this.savedDifficulty, true);
         this.command("gamerule spawn_mobs true");
      });
      this.pause(10);
   }

   private void fight(String id, int lv, int count) {
      boolean spar = id.equals("asta") || id.equals("yuno");
      this.act(id, () -> {
         this.clear();
         this.levelTo(lv);
      });
      this.pause(20);
      this.act(id + "_spawn", () -> {
         for (int i = 0; i < count; i++) {
            this.spawn(id, lv, CENTRE.add((i - (count - 1) / 2.0) * 3.0, 0.0, 7.0), 180.0F);
         }

         this.watch = this.fighters.getFirst().getId();
         this.wanted(id);
      });
      this.step(id + "_notices", 120, () -> this.fighters.stream().anyMatch(f -> this.player().getUUID().equals(view(f).target())));
      this.step(id + "_starts_an_attack", 400, () -> this.fighters.stream().anyMatch(f -> blow(f) != null));
      long[] from = new long[1];
      this.act(id + "_stand", () -> from[0] = this.tick());
      this.step(id + "_hits_standing_player", 1600, () -> {
         this.keepNear();
         return this.playerHurt(from[0]);
      });
      if (id.equals("chain_bandit")) {
         this.chain();
      }

      this.dodge(id);
      Set<String> used = new LinkedHashSet<>();
      this.steps.add(new PreludeCombatScenario.Step(id + "_photographed", 1600, false, () -> {
         this.keepNear();
         this.fighters.stream().map(PreludeCombatScenario::option).filter(o -> o != null).forEach(o -> used.add(o.id()));
         return this.shots.isEmpty();
      }));
      this.act(
         id + "_options",
         () -> {
            this.articulated.forEach((shot, clip) -> this.result(shot + "_articulated", !clip.equals("not posed"), clip));
            this.articulated.clear();
            this.log(
               id
                  + " used while watched: "
                  + used
                  + (this.shots.isEmpty() ? "" : "; NOT photographed " + this.shots.stream().map(PreludeCombatScenario.Shot::name).toList())
            );
            this.shots.clear();
         }
      );
      this.stun(id);
      this.kill(id, lv, count, spar);
      if (spar) {
         this.sparLost(id, lv);
      }
   }

   private void wanted(String id) {
      switch (id) {
         case "boar":
            this.shots.add(new PreludeCombatScenario.Shot("boar_charge_tell", f -> doing(f, "charge", Action.Phase.WINDUP, 31)));
            break;
         case "boar_matriarch":
            this.hug = true;
            this.shots.add(new PreludeCombatScenario.Shot("matriarch_stomp_tell", f -> doing(f, "stomp", Action.Phase.WINDUP, 22)));
            break;
         case "bandit":
            this.shots.add(this.contact("bandit_brawl", "fighter_brawl"));
            this.shots.add(new PreludeCombatScenario.Shot("bandit_guard", f -> doing(f, "guard", Action.Phase.ACTIVE, 6)));
            this.shots
               .add(
                  new PreludeCombatScenario.Shot(
                     "bandit_hit", f -> this.hits.stream().anyMatch(h -> h.victim().equals(f.getUUID()) && this.tick() - h.tick() == 4L)
                  )
               );
            break;
         case "bandit_leader":
            this.shots.add(this.contact("leader_string", "fighter_brawl"));
            this.shots.add(cast("mana_lash_windup", "bandit_mana_lash", c -> this.tick() >= c.startTick() + 14L && this.tick() < c.launchTick()));
            this.shots.add(cast("mana_lash", "bandit_mana_lash", c -> this.tick() == c.impactTick() + 2L));
            break;
         case "chain_bandit":
            this.shots.add(this.contact("chain_kick", "fighter_kick"));
            this.shots.add(new PreludeCombatScenario.Shot("chain_parry", f -> doing(f, "chain_counter", Action.Phase.ACTIVE, 4)));
            this.shots.add(cast("revchi_cast", "revchi_iron_chain_binding", c -> this.tick() >= c.launchTick() - 3L));
            this.shots
               .add(cast("revchi_bind_circle", "revchi_iron_chain_binding", c -> this.tick() >= c.startTick() + 37L && this.tick() < c.startTick() + 42L));
            break;
         case "asta":
            this.shots
               .add(
                  new PreludeCombatScenario.Shot(
                     "asta_sword",
                     f -> {
                        CloverComboService.Running c = CloverComboService.running(f);
                        return c != null
                           && c.comboId().equals("fighter_greatsword")
                           && this.tick() - c.startTick() == CloverComboService.hitTick("fighter_greatsword", c.step());
                     }
                  )
               );
            break;
         case "yuno":
            this.shots
               .add(
                  new PreludeCombatScenario.Shot(
                     "yuno_stance",
                     f -> f.hasData(CloverAttachments.FIGHTER_STANCE)
                        && ((FighterStance)f.getData(CloverAttachments.FIGHTER_STANCE)).engaged()
                        && Math.hypot(f.getX() - f.xo, f.getZ() - f.zo) > 0.08
                  )
               );
      }
   }

   private PreludeCombatScenario.Shot contact(String name, String combo) {
      return new PreludeCombatScenario.Shot(name, f -> {
         CloverComboService.Running c = CloverComboService.running(f);
         return c != null && c.comboId().equals(combo) && this.tick() - c.startTick() == CloverComboService.hitTick(combo, c.step());
      });
   }

   private static PreludeCombatScenario.Shot cast(String name, String move, Predicate<CloverCastService.Running> when) {
      return new PreludeCombatScenario.Shot(name, f -> {
         CloverCastService.Running c = CloverCastService.casting(f);
         return c != null && c.moveId().equals(move) && when.test(c);
      });
   }

   private void keepNear() {
      Mob f = this.fighters.getFirst();
      double d = f.position().subtract(this.player().position()).horizontalDistance();
      if (!Binds.isBound(this.player()) && blow(f) == null && (this.hug ? d > 2.6 || d < 1.0 : d > 11.0)) {
         this.stand(f, this.hug ? 2.2 : 5.0);
      }
   }

   private void dodge(String id) {
      Mob[] by = new Mob[1];
      String[] what = new String[1];
      long[] since = new long[1];
      int[] count = new int[2];
      boolean[] bound = new boolean[1];
      this.step(
         id + "_misses_stepped_aside",
         2400,
         () -> {
            if (by[0] != null) {
               bound[0] |= Binds.isBound(this.player());
               KitBrain.View v = view(by[0]);
               boolean over = !by[0].isAlive() || !v.option().equals(what[0]) || v.phase() == Action.Phase.RECOVERY;
               if (over) {
                  boolean hit = this.hurt(this.player().getUUID(), by[0].getUUID(), since[0]) || bound[0];
                  this.log(id + " dodge of " + what[0] + ": " + (hit ? "HIT" : "missed"));
                  count[hit ? 1 : 0]++;
                  by[0] = null;
               }

               if (count[0] + count[1] < 3) {
                  return false;
               } else {
                  this.result(id + "_dodged", count[0] >= 2 && count[1] == 0, count[0] + " missed, " + count[1] + " hit");
                  return true;
               }
            } else {
               for (Mob f : this.fighters) {
                  FighterDef.Option o = blow(f);
                  KitBrain.View vx = view(f);
                  boolean locked = o != null
                     && (
                        o.kind().equals("cast")
                           ? vx.phase() == Action.Phase.ACTIVE
                           : vx.phase() == Action.Phase.WINDUP && vx.phaseTick() >= o.prep() + o.windup() - 3
                     );
                  if (locked && !Binds.isBound(this.player()) && (!id.equals("wolf") || !(f.position().distanceTo(this.player().position()) > 8.0))) {
                     Vec3 out = this.flat(this.player().position().subtract(f.position()));
                     Vec3 side = new Vec3(-out.z, 0.0, out.x);
                     this.move(new Vec3(this.player().getX(), CENTRE.y, this.player().getZ()).add(side.scale(5.0)));
                     by[0] = f;
                     what[0] = o.id();
                     since[0] = this.tick();
                     bound[0] = false;
                     return false;
                  }
               }

               this.keepNear();
               return false;
            }
         }
      );
   }

   private void stun(String id) {
      long[] last = new long[1];
      float[] before = new float[1];
      this.step(id + "_stunned_when_struck", 1200, () -> {
         Mob f = this.fighters.getFirst();
         if (this.tick() - last[0] < 20L) {
            return false;
         } else {
            this.stand(f, 2.0);
            if (HitStun.canAct(this.player()) && !HitStun.armoured(f) && !HitStun.guarding(f) && !HitStun.parrying(f) && HitStun.canAct(f)) {
               last[0] = this.tick();
               before[0] = f.getHealth();
               this.player().attack(f);
               boolean stunned = HitStun.isStunned(f);
               if (stunned) {
                  this.log(String.format(Locale.ROOT, "%s punched for %.1f, stunned", id, before[0] - f.getHealth()));
               }

               return stunned && f.getHealth() < before[0];
            } else {
               return false;
            }
         }
      });
   }

   private void kill(String id, int lv, int count, boolean spar) {
      this.act(id + "_count", () -> {
         this.beaten.clear();
         this.xpBefore = this.totalXp();
         this.expected = spar ? 0L : this.pacedKills(id, lv, count);
      });
      this.step(id + (spar ? "_yields" : "_dies"), 2400, () -> {
         boolean all = true;

         for (Mob f : this.fighters) {
            boolean out = spar ? Combat.claimOf(f).over() : !f.isAlive();
            all &= out;
            if (!out && this.age % 8 == 0) {
               this.watch = f.getId();
               Combat.strike(this.player(), f, Strike.hand(12.0, 7, 0.2));
            }

            if (!out && spar && !f.isAlive()) {
               this.fail(id + " died in a spar");
               return true;
            }
         }

         return all;
      });
      this.pause(4);
      this.act(
         id + "_beaten",
         () -> {
            if (spar) {
               Mob f = this.fighters.getFirst();
               float floor = f.getHealth();

               for (int i = 0; i < 4; i++) {
                  Combat.strike(this.player(), f, Strike.hand(50.0, 7, 0.0));
               }

               this.result(
                  id + "_yielded_alive", f.isAlive() && f.getHealth() >= 1.0F && f.getHealth() == floor, "health " + f.getHealth() + " of " + f.getMaxHealth()
               );
            }

            boolean once = this.beaten.size() == count
               && this.beaten.stream().map(PreludeCombatScenario.Beaten::fighter).distinct().count() == count
               && this.beaten
                  .stream()
                  .allMatch(b -> b.kit().equals(id) && this.player().getUUID().equals(b.owner()) && this.player().getUUID().equals(b.killer()));
            this.result(id + "_event_once", once, this.beaten.toString());
            long gained = this.totalXp() - this.xpBefore;
            this.result(id + "_xp", gained == this.expected, "gained " + gained + ", expected " + this.expected);
         }
      );
   }

   private long killXp(String id, int playerLevel, int lv) {
      return Math.round(LevelRules.killXp(CloverStats.table(), playerLevel, lv, CombatTable.get().kit(id).kind()) * CloverServerConfig.xpRate());
   }

   private long pacedKills(String id, int lv, int count) {
      PlayerStats stats = CloverStats.stats(this.player());
      int level = stats.level();
      long xp = stats.xp();
      long total = 0L;

      for (int i = 0; i < count; i++) {
         long paid = CloverStats.paced(this.player(), level, xp, this.killXp(id, level, lv));
         total += paid;
         LevelRules.XpState next = LevelHolds.addXp(CloverStats.table(), level, xp, paid, stats.gatesCleared());
         level = next.level();
         xp = next.xp();
      }

      return total;
   }

   private void sparLost(String id, int lv) {
      this.act(id + "_second_bout", () -> {
         this.beaten.clear();
         this.lost.clear();
         this.heal = false;
         Mob f = this.fighters.getFirst();
         this.result(id + "_attached_again", FighterKits.attach(f, id, lv, this.player().getUUID()) && !Combat.claimOf(f).over(), "health " + f.getHealth());
         this.watch = f.getId();
         this.stand(f, 4.0);
      });
      this.step(id + "_spar_lost", 2000, () -> {
         if (this.player().getHealth() > 2.0F) {
            this.player().setHealth(2.0F);
         }

         this.keepNear();
         return !this.lost.isEmpty() || !this.player().isAlive();
      });
      this.pause(5);
      this.act(
         id + "_player_dies",
         () -> {
            Mob f = this.fighters.getFirst();
            this.result(
               id + "_player_dies_rival_yields",
               this.player().isDeadOrDying() && this.lost.size() == 1 && this.beaten.isEmpty() && f.isAlive() && Combat.claimOf(f).over(),
               "health " + this.player().getHealth() + ", lost " + this.lost.size() + ", beaten " + this.beaten + ", rival over " + Combat.claimOf(f).over()
            );
         }
      );
      this.step(id + "_respawned", 400, () -> this.player().isAlive() && this.age > 20);
      this.step(id + "_back_in_arena", 200, () -> {
         Vec3 spot = CENTRE.add(0.7, 0.0, 0.7);
         if (this.player().position().distanceTo(spot) < 2.0) {
            return this.age > 10;
         } else {
            if (this.age % 10 == 0) {
               this.move(spot);
            }

            return false;
         }
      });
      this.act(id + "_resume", () -> this.heal = true);
   }

   private void chain() {
      long[] from = new long[1];
      int[] held = new int[2];
      Vec3[] where = new Vec3[1];

      for (int i = 0; i < 2; i++) {
         int n = i;
         this.step(
            "chain_bind_" + (n == 0 ? "holds" : "broken_by_jumping"),
            3600,
            () -> {
               boolean bound = Binds.isBound(this.player());
               if (from[0] == 0L && bound) {
                  from[0] = this.tick();
                  where[0] = this.player().position();
                  this.sawLock = false;
                  this.walk = n == 0;
                  this.jump = n == 1;
                  if (n == 0) {
                     this.shots.add(new PreludeCombatScenario.Shot("chain_bind_notice", f -> Binds.isBound(this.player()) && this.tick() - from[0] >= 6L));
                  }
               } else {
                  if (from[0] != 0L && !bound) {
                     held[n] = (int)(this.tick() - from[0]);
                     double moved = this.player().position().subtract(where[0]).horizontalDistance();
                     this.walk = this.jump = false;
                     if (n == 0) {
                        this.result(
                           "chain_bind_locks_input",
                           this.sawLock && moved < 0.8,
                           "held " + held[0] + " ticks, moved " + String.format(Locale.ROOT, "%.2f", moved) + ", client locked " + this.sawLock
                        );
                     } else {
                        this.result("chain_bind_jump_frees", held[1] < held[0] - 4, "held " + held[0] + " without, " + held[1] + " with jump presses");
                     }

                     from[0] = 0L;
                     return true;
                  }

                  if (!bound) {
                     this.keepNear();
                  }
               }

               return false;
            }
         );
      }
   }

   private ItemStack bookOf(String move) {
      return new ItemStack(
         (ItemLike)CloverItems.GRIMOIRES
            .stream()
            .map(i -> (CloverGrimoireItem)i.get())
            .filter(i -> i.book().page(move) != null || move.equals(i.book().mode()))
            .findFirst()
            .orElseThrow()
      );
   }

   private int page(String move) {
      CloverGrimoires.Book book = ((CloverGrimoireItem)this.player().getMainHandItem().getItem()).book();
      return book.moves().indexOf(book.page(move));
   }

   private void hold(String move) {
      this.act("hold_" + move, () -> {
         this.player().getInventory().setItem(0, this.bookOf(move));
         this.player().getInventory().setSelectedSlot(0);
         this.client.add(mc -> mc.player.getInventory().setSelectedSlot(0));
      });
      this.pause(25);
   }

   private void use(String move) {
      this.client.add(mc -> HageQa.castPage(mc, move));
   }

   private void cast(String move, Supplier<Vec3> target) {
      long[] from = new long[1];
      boolean[] seen = new boolean[1];
      this.act("pick_" + move, () -> {
         Mob dummy = this.fighters.getFirst();
         Vec3 to = target.get();
         dummy.teleportTo(to.x, to.y, to.z);
         dummy.setHealth(dummy.getMaxHealth());
         CloverMovePickRules.Refusal r = CloverPages.pick(this.player(), this.page(move));
         this.result("pick_" + move, r == CloverMovePickRules.Refusal.NONE, r.toString());
         from[0] = this.tick();
      });
      this.pause(15);
      this.step("cast_" + move + "_hits", 400, () -> {
         CloverCastService.Running c = CloverCastService.casting(this.player());
         seen[0] |= c != null && c.moveId().equals(move);
         if (!seen[0] && this.age % 15 == 0) {
            this.use(move);
         }

         return seen[0] && this.hurt(this.fighters.getFirst().getUUID(), this.player().getUUID(), from[0]);
      });
      this.act(
         "",
         () -> this.log(
            move
               + " did "
               + String.format(
                  Locale.ROOT,
                  "%.1f",
                  this.hits
                     .stream()
                     .filter(h -> h.tick() >= from[0] && h.attacker().equals(this.player().getUUID()))
                     .mapToDouble(PreludeCombatScenario.Hit::amount)
                     .sum()
               )
         )
      );
      this.step("cast_" + move + "_over", 300, () -> CloverCastService.casting(this.player()) == null && this.age > 30);
   }

   private void pages() {
      this.act("pages", () -> {
         this.clear();
         this.levelTo(8);
         this.client.add(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      });
      this.pause(20);
      this.act("pages_dummy", () -> this.still("boar", CENTRE.add(0.0, 0.0, 7.0)));
      this.hold("yuno_wind_blades_shower");
      this.pause(10);
      this.act(
         "wind_blades_locked",
         () -> {
            CloverMovePickRules.Refusal r = CloverPages.pick(this.player(), this.page("yuno_wind_blades_shower"));
            CloverGrimoires.Move picked = CloverPages.move(this.player(), ((CloverGrimoireItem)this.player().getMainHandItem().getItem()).book());
            this.result(
               "survival_refuses_wind_blades",
               r == CloverMovePickRules.Refusal.LOCKED && (picked == null || !picked.id().equals("yuno_wind_blades_shower")),
               r + ", picked " + (picked == null ? "nothing" : picked.id())
            );
            this.client.add(mc -> {
               this.result("client_knows_wind_blades_locked", !CloverPages.unlocked(mc.player, "yuno_wind_blades_shower"), "synced page locks");
               tap(mc, BattleMode.KEY.getKey().getValue());
            });
         }
      );
      this.pause(30);
      this.act("locked_key", () -> this.client.add(mc -> {
         this.result("battle_bar_open", BattleMode.on(), "Z");
         tap(mc, 49 + lockedPage(mc));
      }));
      this.pause(6);
      this.act("battle_bar_locked", () -> this.shoot("battle_bar_locked"));
      this.pause(10);
      this.act("close_bar", () -> this.client.add(mc -> tap(mc, BattleMode.KEY.getKey().getValue())));
      this.pause(10);
      Supplier<Vec3> far = () -> CENTRE.add(0.0, 0.0, 7.0);
      this.act("open_pages_for_cast_checks", () -> CloverPages.qaOpenAll(this.player()));
      this.cast("yuno_towering_tornado", far);
      this.cast("yuno_swift_white_hawk", far);
      this.act("creative", () -> this.player().setGameMode(GameType.CREATIVE));
      this.pause(20);
      this.cast("yuno_wind_blades_shower", far);
      this.act("survival", () -> this.player().setGameMode(GameType.SURVIVAL));
      this.pause(20);
      this.hold("hage_three_leaf_mana_bolt");
      this.cast("hage_three_leaf_mana_bolt", far);
      this.hold("asta_demon_slayer_sword");
      this.step("sword_drawn", 300, () -> {
         if (this.age % 40 == 0 && !CloverModeService.in(this.player(), "asta_demon_slayer_sword")) {
            this.client.add(mc -> ClientPacketDistributor.sendToServer(ModeTogglePayload.SLOT, new CustomPacketPayload[0]));
         }

         return CloverModeService.held(this.player(), "asta_demon_slayer_sword");
      });
      long[] from = new long[1];
      this.act("combo_start", () -> {
         Vec3 to = CENTRE.add(0.0, 0.0, 2.2);
         this.fighters.getFirst().teleportTo(to.x, to.y, to.z);
         this.fighters.getFirst().setHealth(400.0F);
         this.move(CENTRE);
         from[0] = this.tick();
      });
      this.pause(10);
      Set<Integer> seen = new LinkedHashSet<>();
      this.step("combo_hits", 200, () -> {
         int strike = CloverUnrealSword.start(this.player()).strike();
         if (strike >= 0) {
            seen.add(strike);
         }

         if (this.age % 4 == 0) {
            this.client.add(PreludeCombatScenario::swordClick);
         }

         return seen.size() >= 3 && this.hits.stream().filter(h -> h.tick() >= from[0] && h.attacker().equals(this.player().getUUID())).count() >= 3L;
      });
      this.step("combo_over", 120, () -> CloverUnrealSword.start(this.player()).strike() < 0 && this.age > 5);
      this.act(
         "",
         () -> this.log("combo steps " + seen + ", hits " + this.hits.stream().filter(h -> h.tick() >= from[0]).map(PreludeCombatScenario.Hit::amount).toList())
      );
      this.cast("asta_demon_slayer_leap_slam", () -> {
         this.move(CENTRE);
         return CloverSwordAbility.of("asta_demon_slayer_leap_slam").aim(CENTRE, 0.0);
      });
   }

   private static void swordClick(Minecraft mc) {
      ClientPacketDistributor.sendToServer(
         new TestSwordSwingPayload(mc.player.getYRot(), mc.player.getInventory().getSelectedSlot(), ClientComboOne.equipmentEpoch(mc.player)),
         new CustomPacketPayload[0]
      );
   }

   private static int lockedPage(Minecraft mc) {
      List<CloverGrimoires.Move> moves = ((CloverGrimoireItem)mc.player.getMainHandItem().getItem()).book().moves();

      for (int i = 0; i < moves.size(); i++) {
         if (moves.get(i).id().equals("yuno_wind_blades_shower")) {
            return i;
         }
      }

      return 0;
   }

   private static void tap(Minecraft mc, int key) {
      try {
         ClientAudit.Script.tapKey(mc, key);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void cancel() {
      this.act("cancel", () -> {
         this.fighters.forEach(Entity::discard);
         this.fighters.clear();
         this.hits.clear();
         this.move(CENTRE);
         this.still("bandit", CENTRE.add(0.0, 0.0, 8.0));
      });
      this.pause(20);
      int[] before = new int[1];
      boolean[] swung = new boolean[1];
      this.act(
         "bolt_thrown",
         () -> {
            before[0] = this.cancelled;
            this.result("sword_still_held", CloverModeService.held(this.player(), "asta_demon_slayer_sword"), "");
            ServerPlayer player = this.player();
            this.result(
               "npc_bolt_cast",
               CloverCastService.tryCastNpc((LivingEntity)this.fighters.getFirst(), "hage_three_leaf_mana_bolt", () -> player.position().add(0.0, 1.0, 0.0)),
               ""
            );
         }
      );
      this.step("sword_cancels_bolt", 120, () -> {
         CloverCastService.Running c = CloverCastService.casting((LivingEntity)this.fighters.getFirst());
         if (c != null && !swung[0] && this.tick() >= c.impactTick() - FIRST_CONTACT_TICKS - 2L) {
            swung[0] = true;
            this.client.add(PreludeCombatScenario::swordClick);
         }

         return this.cancelled > before[0];
      });
      this.pause(15);
      this.act("", () -> this.result("cut_bolt_does_nothing", !this.playerHurt(0L), this.hits.toString()));
      this.step("bolt_over", 120, () -> CloverCastService.casting((LivingEntity)this.fighters.getFirst()) == null);
      this.act(
         "bolt_again",
         () -> {
            this.hits.clear();
            ServerPlayer player = this.player();
            this.result(
               "npc_bolt_again",
               CloverCastService.tryCastNpc((LivingEntity)this.fighters.getFirst(), "hage_three_leaf_mana_bolt", () -> player.position().add(0.0, 1.0, 0.0)),
               ""
            );
         }
      );
      this.step("uncut_bolt_hits", 120, () -> this.playerHurt(0L));
   }

   private void allies() {
      Map<String, Mob> who = new HashMap<>();
      this.act("allies", () -> {
         this.clear();
         this.levelTo(8);
         this.client.add(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      });
      this.pause(20);
      this.act(
         "allies_spawn",
         () -> {
            who.put("asta_ally", this.spawn("asta_ally", 8, CENTRE.add(-2.0, 0.0, 0.0), 0.0F));
            who.put("yuno_ally", this.spawn("yuno_ally", 8, CENTRE.add(2.0, 0.0, 0.0), 0.0F));
            who.put("bandit", this.spawn("bandit", 7, CENTRE.add(0.0, 0.0, 9.0), 180.0F));
            this.watch = who.get("bandit").getId();
            this.xpBefore = this.totalXp();
            this.expected = this.pacedKills("bandit", 7, 1);

            for (String ally : List.of("asta_ally", "yuno_ally")) {
               Mob a = who.get(ally);
               this.result(
                  ally + "_and_owner_safe",
                  !Combat.canHarm(a, this.player())
                     && !Combat.canHarm(this.player(), a)
                     && !Combat.strike(this.player(), a, Strike.hand(20.0, 7, 0.0))
                     && a.getHealth() == a.getMaxHealth()
                     && !Combat.strike(a, this.player(), Strike.hand(20.0, 7, 0.0)),
                  "refused both ways"
               );
            }
         }
      );
      Map<String, Boolean> hit = new LinkedHashMap<>();
      this.step(
         "allies_fight_the_bandit",
         2400,
         () -> {
            Mob bandit = who.get("bandit");
            bandit.setHealth(bandit.getMaxHealth());

            for (String ally : List.of("asta_ally", "yuno_ally")) {
               if (this.hurt(bandit.getUUID(), who.get(ally).getUUID(), 0L)) {
                  hit.put(ally, true);
               }
            }

            return hit.size() == 2
               && this.hits.stream().filter(h -> h.victim().equals(bandit.getUUID())).mapToDouble(PreludeCombatScenario.Hit::amount).sum()
                  > bandit.getMaxHealth() * 0.6;
         }
      );
      this.act("bandit_weak", () -> who.get("bandit").setHealth(1.0F));
      this.step("ally_finishes_the_bandit", 1200, () -> !who.get("bandit").isAlive());
      this.pause(4);
      this.act(
         "allies_result",
         () -> {
            boolean hurtOwner = this.hurt(this.player().getUUID(), who.get("asta_ally").getUUID(), 0L)
               || this.hurt(this.player().getUUID(), who.get("yuno_ally").getUUID(), 0L);
            this.result("allies_never_hurt_owner", !hurtOwner, this.hits.size() + " hits in all");
            this.result(
               "ally_kill_credits_owner",
               this.beaten.size() == 1
                  && this.beaten.getFirst().kit().equals("bandit")
                  && this.player().getUUID().equals(this.beaten.getFirst().killer())
                  && this.player().getUUID().equals(this.beaten.getFirst().owner()),
               this.beaten.toString()
            );
            long gained = this.totalXp() - this.xpBefore;
            this.result("ally_kill_xp", gained == this.expected, "gained " + gained + ", expected " + this.expected);
         }
      );
   }

   private record Beaten(UUID fighter, @Nullable UUID owner, @Nullable UUID killer, String kit) {
   }

   private record Hit(long tick, UUID victim, UUID attacker, float amount) {
   }

   private record Shot(String name, Predicate<Mob> when) {
   }

   private record Step(String name, int max, boolean required, BooleanSupplier run) {
   }

   private static final class Still implements FighterBrain {
      @Override
      public void tick() {
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }
}
