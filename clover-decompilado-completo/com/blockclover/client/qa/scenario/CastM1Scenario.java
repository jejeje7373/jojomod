package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientMeleeCombo;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class CastM1Scenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static int targetId;
   private final String selector;
   private final List<Map<String, Object>> results = new ArrayList<>();
   private final Consumer<Post> serverListener = this::serverTick;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damageListener = this::damage;
   private final Map<KeyMapping, CastM1Scenario.Binding> bindings = new LinkedHashMap<>();
   private final Map<BlockPos, BlockState> fixtureFloor = new LinkedHashMap<>();
   private volatile CastM1Scenario.Trial current;
   private ServerPlayer player;
   private Vec3 lane;
   private Vec3 home;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private float health;
   private int food;
   private double mana;
   private GameType mode;
   private Difficulty difficulty;
   private CameraType camera;
   private boolean battle;
   private boolean flying;
   private ItemStack hand;
   private ItemStack offhand;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;

   public CastM1Scenario(String selector) {
      this.selector = selector;
   }

   @Override
   public String description() {
      return "Physical spell-to-M1 and next-link timing and submitted avatar pose: " + this.selector;
   }

   @Override
   public long timeoutSeconds() {
      return 1800L;
   }

   static LivingEntity target(Minecraft mc) {
      return (LivingEntity)mc.level.getEntity(targetId);
   }

   static LivingEntity target(ServerPlayer p) {
      return (LivingEntity)p.level().getEntity(targetId);
   }

   static void key(Minecraft mc, KeyMapping key, boolean down) throws ReflectiveOperationException {
      ClientAudit.Script.keyEvent(mc, key.getKey().getValue(), down);
   }

   static void tap(Minecraft mc, KeyMapping key) throws ReflectiveOperationException {
      ClientAudit.Script.tapKey(mc, key);
   }

   static KeyMapping pageKey(Minecraft mc, String move) {
      String edition = CloverPlayerGrimoire.equipped(mc.player).id();
      return BattleMode.slotKey(GrimoireUnlockRules.slotOfPage(edition, HageQa.page(mc, move)));
   }

   static void physicalPage(Minecraft mc, String move) throws ReflectiveOperationException {
      tap(mc, pageKey(mc, move));
   }

   static boolean fistsLegal(ServerPlayer p) {
      return CloverMeleeCombo.canUseFistCombo(p);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            }

            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.gui.screen() == null && mc.player.isAlive();
         }
      });
      s.action("read_native_player_page_inventory", GAME, 0.0F, (mc, a) -> inventory(mc, a));
      if (this.selector.equals("inventory")) {
         s.done(GAME, 0.0F);
      } else {
         ArrayList<CastM1Case> rows = new ArrayList<>();
         CastM1OtherCases.add(rows);
         CastM1ElementCases.add(rows);
         CastM1WeaponCases.add(rows);
         rows.add(
            CastM1Case.page("hage_three_leaf", "hage_three_leaf_mana_bolt")
               .named("hage_mana_bolt_no_auto_replay")
               .noReplayControl("hage_three_leaf_mana_bolt", 8)
         );
         rows.add(CastM1Case.page("hage_three_leaf", "hage_three_leaf_mana_bolt").named("hage_mana_bolt_buffer").bufferControl("hage_three_leaf_mana_bolt", 3));
         String[] filter = this.selector.split("__", 2);
         rows.removeIf(r -> !r.book.equals(filter[0]));
         if (filter.length > 1) {
            String baseline = rows.stream().filter(r -> r.label.equals(filter[1])).map(r -> r.calibrationCase).filter(Objects::nonNull).findFirst().orElse("");
            rows.removeIf(r -> !r.label.equals(filter[1]) && !r.label.equals(baseline));
         }

         if (rows.isEmpty()) {
            throw new IllegalArgumentException("No cast-to-M1 cases for " + this.selector);
         } else {
            HageQa.allPages(s);
            s.action("save_player_and_register_observers", GAME, 0.0F, (mc, a) -> this.setup(mc, filter[0]));
            s.waitFor(
               "player_tracking_fixture_chunk",
               GAME,
               0.0F,
               15.0F,
               mc -> mc.level.hasChunkAt(BlockPos.containing(this.lane))
                  && mc.player.position().distanceTo(this.lane) < 0.25
                  && mc.player.onGround()
                  && CloverPlayerGrimoire.is(mc.player, filter[0])
            );

            for (CastM1Case row : rows) {
               this.add(s, row);
            }

            s.action("restore_game_and_controls", GAME, 0.0F, (mc, a) -> this.restore(mc));
            s.done(GAME, 0.1F);
         }
      }
   }

   private static void inventory(Minecraft mc, ClientAudit.Script a) throws Exception {
      LinkedHashMap<String, Object> inventory = HageQa.onServer(mc, p -> {
         LinkedHashMap<String, Object> out = new LinkedHashMap<>();

         for (CloverGrimoires.Book book : CloverGrimoires.books()) {
            LinkedHashMap<String, Object> entry = new LinkedHashMap<>();
            LinkedHashMap<String, Integer> pages = new LinkedHashMap<>();

            for (int i = 0; i < book.moves().size(); i++) {
               pages.put(book.moves().get(i).id(), GrimoireUnlockRules.slotOfPage(book.id(), i) + 1);
            }

            entry.put("battleSlots", pages);
            entry.put("mode", book.mode());
            entry.put("unlockPath", CloverPages.steps(p, book.id()));
            out.put(book.id(), entry);
         }

         out.put("npcOnlyEditions", CloverGrimoires.npcBooks().stream().map(CloverGrimoires.Book::id).toList());
         return out;
      });
      Files.writeString(a.output().resolve("native-grimoire-inventory.json"), new GsonBuilder().setPrettyPrinting().create().toJson(inventory));
      a.log("Native player catalog " + inventory.keySet());
   }

   private void setup(Minecraft mc, String edition) throws Exception {
      this.camera = mc.options.getCameraType();
      this.battle = BattleMode.on();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

      for (int i = 0; i < 9; i++) {
         KeyMapping mapping = BattleMode.slotKey(i);
         this.bindings.put(mapping, new CastM1Scenario.Binding(mapping.getKey(), mapping.getKeyModifier()));
         mapping.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(321 + i));
      }

      KeyMapping.resetMapping();
      HageQa.onServer(mc, p -> {
         this.player = p;
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mana = CloverMana.current(p);
         this.mode = p.gameMode();
         this.health = p.getHealth();
         this.food = p.getFoodData().getFoodLevel();
         this.flying = p.getAbilities().flying;
         this.hand = p.getMainHandItem().copy();
         this.offhand = p.getOffhandItem().copy();
         this.books = CloverPlayerGrimoire.of(p);
         this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         HashSet<String> quiet = new HashSet<>(this.marks.books());
         quiet.remove(edition);
         p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(quiet, this.marks.known(), this.marks.fresh(), List.of()));
         MinecraftServer server = p.level().getServer();
         this.difficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.NORMAL, true);
         ServerLevel flat = server.overworld();
         int x = 1800;
         int z = 1816;
         int floor = Integer.MIN_VALUE;

         for (int gx = x - 6; gx <= x + 6; gx++) {
            for (int gz = z - 7; gz <= z + 12; gz++) {
               LevelChunk chunk = flat.getChunk(gx >> 4, gz >> 4);
               floor = Math.max(floor, chunk.getHeight(Types.WORLD_SURFACE, gx & 15, gz & 15) + 1);
            }
         }

         for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -7; dz <= 12; dz++) {
               BlockPos pos = new BlockPos(x + dx, floor, z + dz);
               this.fixtureFloor.put(pos, flat.getBlockState(pos));
               flat.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
            }
         }

         this.lane = new Vec3(x + 0.5, floor + 1, z + 0.5);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book(edition));
         CloverPages.refresh(p);
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         return p.teleportTo(flat, this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 0.0F, true);
      });
      CharacterRenderer.observeAvatarDraws(this::draw);
      ClientCombos.observeMeleeInput((physical, aim) -> {
         CastM1Scenario.Trial t = this.current;
         if (t != null) {
            t.dispatch.add(mc.level.getGameTime() + ": physical=" + physical + " target=" + aim.targetId());
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, this.serverListener);
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damageListener);
   }

   private void add(ClientAudit.Script s, CastM1Case row) {
      CastM1Scenario.Trial t = new CastM1Scenario.Trial(row);
      t.waitAfterUnlock = row.calibrationCase != null && row.bufferLead == 0;
      s.action(row.label + "_stage", GAME, 0.0F, (mc, a) -> this.stage(mc, row));
      s.waitFor(
         row.label + "_equipped_and_grounded",
         GAME,
         0.0F,
         8.0F,
         mc -> target(mc) != null && mc.player.onGround() && mc.player.position().distanceTo(this.lane) < 0.25 && CloverPlayerGrimoire.is(mc.player, row.book)
      );
      s.action(
         row.label + "_above_ground_and_visible",
         GAME,
         0.0F,
         (mc, a) -> {
            t.stageGeometry = HageQa.onServer(mc, CastM1Scenario::geometry);
            CastM1Scenario.Geometry g = t.stageGeometry;
            HageQa.result(
               a,
               row.label + "_unobstructed_fixture",
               g != null && g.casterClear && g.targetClear && g.visible && Math.abs(g.casterY - this.lane.y) < 0.03 && Math.abs(g.targetY - this.lane.y) < 0.03,
               "lane=" + this.lane + ", " + g
            );
         }
      );
      s.action(row.label + "_battle", GAME, 0.0F, (mc, a) -> {
         if (!BattleMode.on()) {
            tap(mc, BattleMode.KEY);
         }
      });
      int[] streak = new int[2];
      s.waitFor(row.label + "_aim", GAME, 0.0F, 5.0F, mc -> {
         if (BattleMode.on() && target(mc) != null) {
            boolean centered = ShoulderAimScenario.aimAt(mc, target(mc).getBoundingBox().getCenter(), streak);
            boolean hits = CloverShoulderAim.pick(mc.player, 6.0, 6.0, 1.0F) instanceof EntityHitResult hit && hit.getEntity().getId() == targetId;
            streak[1] = hits ? streak[1] + 1 : 0;
            return centered || streak[1] >= 3;
         } else {
            return false;
         }
      });
      row.prepare.accept(s);
      s.waitFor(row.label + "_prerequisites", GAME, 0.0F, 25.0F, row.ready);
      s.action(
         row.label + "_physical_cast",
         GAME,
         0.0F,
         (mc, a) -> {
            t.pressed = mc.level.getGameTime();
            LivingEntity foe = target(mc);
            CloverGrimoires.Book held = CloverPlayerGrimoire.equipped(mc.player);
            t.castGeometry = HageQa.onServer(mc, CastM1Scenario::geometry);
            a.log(
               row.label
                  + " physical cast player="
                  + mc.player.position()
                  + " onGround="
                  + mc.player.onGround()
                  + " equipped="
                  + (held == null ? "" : held.id())
                  + " lane="
                  + this.lane
                  + " target="
                  + targetId
                  + " targetPos="
                  + (foe == null ? "missing" : foe.position())
                  + " aimStreak="
                  + streak[1]
            );
            if (row.calibrationCase != null) {
               this.results.stream().filter(r -> row.calibrationCase.equals(r.get("case"))).findFirst().ifPresent(r -> {
                  long legal = (Long)r.get("firstLegalServerTick");
                  long start = (Long)r.get("serverCastStart");
                  if (legal > start) {
                     t.calibratedUnlockAge = legal - start;
                     t.deniedAtAge = Math.max(0L, legal - start - (t.waitAfterUnlock ? row.rejectedLead : row.bufferLead));
                  }
               });
               if (t.calibratedUnlockAge < 0L) {
                  t.error = "Could not measure the opening from " + row.calibrationCase;
               }
            }

            this.current = t;

            try {
               if (row.input != null) {
                  row.input.press(mc);
               } else {
                  physicalPage(mc, row.move);
               }
            } catch (Exception var9) {
               t.error = "cast input: " + var9;
            }
         }
      );
      s.waitFor(row.label + "_handoff", GAME, 0.0F, Math.max(15.0F, row.maxTicks / 20.0F + 4.0F), mc -> this.drive(mc, t));
      s.action(row.label + "_score", GAME, 0.0F, (mc, a) -> {
         this.current = null;
         HageQa.onServer(mc, p -> null);
         this.score(mc, a, t);
         Files.writeString(a.output().resolve("cast-m1-" + this.selector + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.results));
      });
      row.cleanup.accept(s);
   }

   private void stage(Minecraft mc, CastM1Case row) throws Exception {
      HageQa.onServer(mc, p -> {
         if (target(p) != null) {
            target(p).discard();
         }

         CloverMeleeCombo.stop(p);
         CloverComboService.stop(p);
         CloverCastService.cancel(p);
         if (row.book.equals("luck")) {
            CloverLuckCombat.forget(p);
         }

         if (row.book.equals("mars")) {
            CloverMarsCombat.forget(p);
         }

         for (CloverGrimoires.Move page : CloverGrimoires.book(row.book).moves()) {
            p.getCooldowns().removeCooldown(BlockClover.id(page.id()));
         }

         CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
         CloverMana.fill(p);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         p.teleportTo(p.level(), this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         Husk foe = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         foe.setNoAi(true);
         foe.setPersistenceRequired();
         foe.setSilent(true);
         foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(650.0);
         foe.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
         foe.setHealth(foe.getMaxHealth());
         foe.snapTo(this.lane.x, this.lane.y, this.lane.z + row.distance, 180.0F, 0.0F);
         p.level().addFreshEntity(foe);
         targetId = foe.getId();
         return null;
      });
   }

   private void serverTick(Post event) {
      CastM1Scenario.Trial t = this.current;
      if (t != null && this.player != null) {
         long now = this.player.level().getGameTime();
         MeleeComboChain.State fists = CloverMeleeCombo.state(this.player);
         CloverComboService.Running legacy = CloverComboService.running(this.player);
         CloverUnrealSword.Start sword = CloverUnrealSword.start(this.player);
         CloverLuckStatus luck = CloverLuckStatus.of(this.player);
         CastM1Case.Strike strike = t.row.strike.read(this.player, now);
         boolean ongoing = strike.step() >= 0 && (t.row.ongoing == null || t.row.ongoing.test(this.player));
         CastM1Scenario.Sample sample = new CastM1Scenario.Sample(
            now,
            t.row.legal.test(this.player),
            strike,
            fists.active(now) ? fists.startTick() : -1L,
            legacy == null ? -1L : legacy.startTick(),
            sword.strike() < 0 ? -1L : sword.strikeTick(),
            luck.meleeStep() < 0 ? -1L : luck.meleeStart(),
            ongoing
         );
         t.samples.add(sample);
         t.latest = sample;
         if (!t.openingScheduled && t.row.calibrationCase == null && t.cast >= 0L && now > t.cast && sample.legal) {
            t.openingScheduled = true;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
               CastM1Scenario.Sample latest = t.latest;
               if (this.current == t && t.legalClick < 0L && t.error == null && latest != null && latest.legal) {
                  try {
                     observeOpening(t, latest);
                     this.firstPress(mc, t, latest, "first_legal");
                     t.pressedFromOpening = true;
                  } catch (ReflectiveOperationException var5x) {
                     t.error = var5x.toString();
                  }
               }
            });
         }
      }
   }

   private static CastM1Scenario.Geometry geometry(ServerPlayer p) {
      LivingEntity foe = target(p);
      if (foe == null) {
         return null;
      } else {
         ServerLevel level = p.level();
         return new CastM1Scenario.Geometry(
            p.getY(),
            foe.getY(),
            !level.getBlockCollisions(p, p.getBoundingBox().deflate(0.001)).iterator().hasNext(),
            !level.getBlockCollisions(foe, foe.getBoundingBox().deflate(0.001)).iterator().hasNext(),
            p.hasLineOfSight(foe)
         );
      }
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
      CastM1Scenario.Trial t = this.current;
      if (t != null && e.getSource().getEntity() == this.player && e.getEntity().getId() == targetId) {
         t.hits.add(new CastM1Scenario.Damage(this.player.level().getGameTime(), e.getSource().getMsgId(), e.getHealthDamage()));
      }
   }

   private void draw(int id, double tick, float yaw, String clip, ComboOneMotion.Pose pose, float partial, Vec3 feet) {
      CastM1Scenario.Trial t = this.current;
      if (t != null && t.legalClick >= 0L && pose != null) {
         Minecraft mc = Minecraft.getInstance();
         if (id == mc.player.getId()) {
            CastStartPayload cast = ClientCasts.active(id, (long)tick);
            CastM1Case.Body gate = t.row.body;
            boolean customFirst = gate != null && gate.drawn(mc, t.row.first, clip, pose);
            boolean customNext = gate != null && gate.drawn(mc, t.row.second, clip, pose);
            double error = -1.0;
            if (normalStrike(clip)) {
               ClientSwordLocomotion.Frame reference = ClientMeleeCombo.frame(mc.player, partial);
               if (reference != null && clip.equals(reference.clipId())) {
                  error = 0.0;

                  for (int joint : new int[]{3, 4, 5, 6, 8, 10}) {
                     double dot = Math.min(1.0F, Math.abs(reference.pose().boneRotation(joint).dot(pose.boneRotation(joint))));
                     error = Math.max(error, Math.toDegrees(2.0 * Math.acos(dot)));
                  }
               }
            }

            t.draws
               .add(
                  new CastM1Scenario.Draw(
                     tick,
                     clip,
                     cast == null ? "" : cast.moveId(),
                     cast == null ? -1L : cast.startTick(),
                     cast == null ? -1.0 : tick - cast.startTick(),
                     customFirst,
                     customNext,
                     error
                  )
               );
         }
      }
   }

   private CastM1Scenario.Press mouse(Minecraft mc, CastM1Scenario.Trial t, String action) throws ReflectiveOperationException {
      CastM1Scenario.Sample latest = t.latest;
      CastM1Scenario.Press press = new CastM1Scenario.Press(action, mc.level.getGameTime(), latest == null ? -1L : latest.tick);
      t.presses.add(press);
      YardCombatCases.clickAttack(mc);
      if (t.row.acceptDelay > 0) {
         mc.options.keyAttack.setDown(true);
      }

      return press;
   }

   private static void observeOpening(CastM1Scenario.Trial t, CastM1Scenario.Sample sample) {
      if (sample.legal && t.firstLegal < 0L) {
         long lastBlocked = t.samples
            .stream()
            .filter(f -> f.tick > t.cast && !f.legal && f.tick <= sample.tick)
            .mapToLong(CastM1Scenario.Sample::tick)
            .max()
            .orElse(t.cast);
         t.firstLegal = t.samples.stream().filter(f -> f.tick > lastBlocked && f.legal).mapToLong(CastM1Scenario.Sample::tick).min().orElse(sample.tick);
      }
   }

   private void firstPress(Minecraft mc, CastM1Scenario.Trial t, CastM1Scenario.Sample sample, String action) throws ReflectiveOperationException {
      t.prePressSamples = t.samples.size();
      t.firstPrePressStart = sample.strike.started();
      CastM1Scenario.Press press = this.mouse(mc, t, action);
      t.firstPressServer = press.serverTick;
      t.legalClick = press.clientTick;
   }

   private boolean drive(Minecraft mc, CastM1Scenario.Trial t) {
      if (t.error != null) {
         return true;
      } else {
         long now = mc.level.getGameTime();
         if (now == t.lastTick) {
            return false;
         } else {
            t.lastTick = now;

            try {
               if (t.cast < 0L) {
                  t.cast = t.row.castStart.read(mc, t.pressed);
               }

               if (t.cast < 0L) {
                  return now - t.pressed > 70L;
               } else {
                  t.row.during.tick(mc, (int)(now - t.cast));
                  CastM1Scenario.Sample s = t.latest;
                  if (s != null && s.tick > t.cast) {
                     boolean buffered = t.row.bufferLead > 0;
                     if (!buffered && !t.row.buffersEveryPress && !s.legal && t.early < 0L && t.legalClick < 0L && s.tick - t.cast >= t.deniedAtAge) {
                        CastM1Scenario.Press press = this.mouse(mc, t, "denied");
                        t.early = press.clientTick;
                        t.earlyPressServer = press.serverTick;
                     }

                     observeOpening(t, s);
                     boolean bufferedPress = buffered && !s.legal && s.tick - t.cast >= t.deniedAtAge;
                     boolean directPress = !buffered && s.legal && t.firstLegal >= 0L && (!t.waitAfterUnlock || s.tick >= t.firstLegal + 8L);
                     if (t.legalClick < 0L && (bufferedPress || directPress)) {
                        this.firstPress(mc, t, s, buffered ? "intentional_buffer" : (t.waitAfterUnlock ? "fresh_after_eight_legal_ticks" : "first_legal"));
                     }

                     if (t.legalClick >= 0L
                        && t.firstStart < 0L
                        && s.strike.step() == t.row.first
                        && s.strike.started() > t.firstPrePressStart
                        && s.strike.started() >= t.firstPressServer) {
                        t.firstStart = s.strike.started();
                     }

                     if (t.firstStart >= 0L && t.nextClick < 0L && now >= t.firstStart + t.row.followup) {
                        t.nextPrePressStart = s.strike.started();
                        CastM1Scenario.Press press = this.mouse(mc, t, "next_link");
                        t.nextClick = press.clientTick;
                        t.nextPressServer = press.serverTick;
                     }

                     if (t.nextClick >= 0L
                        && t.nextStart < 0L
                        && s.strike.step() == t.row.second
                        && s.strike.started() > t.firstStart
                        && s.strike.started() > t.nextPrePressStart
                        && s.strike.started() >= t.nextPressServer) {
                        t.nextStart = s.strike.started();
                     }

                     CastM1Case.ExternalBody ext = t.row.externalBody;
                     if (ext != null && t.firstStart >= 0L && t.externalFirst < 0L && ext.drawn(mc, t.row.first, t.firstStart)) {
                        t.externalFirst = now;
                     }

                     if (ext != null && t.nextStart >= 0L && t.externalNext < 0L && ext.drawn(mc, t.row.second, t.nextStart)) {
                        t.externalNext = now;
                     }

                     return t.nextStart >= 0L && now - t.nextStart >= 17L
                        || t.legalClick >= 0L && t.firstStart < 0L && now - t.legalClick > 20L
                        || t.nextClick >= 0L && now - t.nextClick > 80L
                        || now - t.pressed > t.row.maxTicks;
                  } else {
                     return false;
                  }
               }
            } catch (Exception var10) {
               t.error = var10.toString();
               return true;
            }
         }
      }
   }

   private static boolean normalStrike(String clip) {
      for (int i = 0; i < 5; i++) {
         if (MeleeComboChain.clip(i).equals(clip)) {
            return true;
         }
      }

      return false;
   }

   private static boolean submitted(CastM1Scenario.Trial t, CastM1Scenario.Draw d, CastM1Case.Strike strike, boolean first) {
      if (d.tick < strike.started() - 1L || d.tick > strike.started() + 40L) {
         return false;
      } else if (first && t.nextStart >= 0L && d.tick >= t.nextStart) {
         return false;
      } else if (t.row.body != null) {
         return first ? d.customFirst : d.customNext;
      } else {
         return !strike.clip().equals(d.clip) ? false : !normalStrike(strike.clip()) || d.fistPoseError >= 0.0 && d.fistPoseError < 2.0;
      }
   }

   private void score(Minecraft mc, ClientAudit.Script audit, CastM1Scenario.Trial t) {
      CastM1Case row = t.row;
      Stream<CastM1Scenario.Sample> beforePositive = t.samples.stream().limit(t.legalClick < 0L ? t.samples.size() : t.prePressSamples);
      Optional<CastM1Scenario.Sample> earlier = beforePositive.filter(
            f -> t.earlyPressServer >= 0L && f.tick >= t.earlyPressServer && f.anyStart() >= t.earlyPressServer
         )
         .findFirst();
      Optional<CastM1Scenario.Sample> first = t.samples
         .stream()
         .filter(f -> t.firstStart >= 0L && f.strike.started() == t.firstStart && f.strike.step() == row.first)
         .findFirst();
      Optional<CastM1Scenario.Sample> second = t.samples
         .stream()
         .filter(f -> t.nextStart >= 0L && f.strike.started() == t.nextStart && f.strike.step() == row.second)
         .findFirst();
      Optional<CastM1Scenario.Draw> firstDraw = first.flatMap(f -> t.draws.stream().filter(d -> submitted(t, d, f.strike, true)).findFirst());
      Optional<CastM1Scenario.Draw> nextDraw = second.flatMap(f -> t.draws.stream().filter(d -> submitted(t, d, f.strike, false)).findFirst());
      LinkedHashMap<String, Object> result = new LinkedHashMap<>();
      result.put("book", row.book);
      result.put("page", row.move);
      result.put("case", row.label);
      result.put("stageGeometry", t.stageGeometry);
      result.put("castGeometry", t.castGeometry);
      result.put("castInputKey", row.input == null ? pageKey(mc, row.move).getKey().getName() : "custom_physical");
      result.put("castInputTick", t.pressed);
      result.put("serverCastStart", t.cast);
      result.put("firstLegalServerTick", t.firstLegal);
      result.put("pressedFromServerOpeningCallback", t.pressedFromOpening);
      if (row.calibrationCase != null) {
         result.put("calibratedUnlockTick", t.cast + t.calibratedUnlockAge);
      }

      result.put("unlockToClientPressTicks", t.legalClick < 0L ? -1L : t.legalClick - t.firstLegal);
      result.put("unlockToPressServerTicks", t.firstPressServer < 0L ? -1L : t.firstPressServer - t.firstLegal);
      result.put("pressToServerStrikeTicks", t.firstStart < 0L ? -1L : t.firstStart - t.firstPressServer);
      result.put("nextPressToServerStrikeTicks", t.nextStart < 0L ? -1L : t.nextStart - t.nextPressServer);
      result.put("presses", t.presses);
      result.put("meleePacketAim", t.dispatch);
      result.put("error", t.error);
      result.put("deniedWindowObserved", t.early >= 0L);
      result.put("earlyAutomaticStrike", earlier.orElse(null));
      result.put("firstAccepted", first.orElse(null));
      result.put("secondAccepted", second.orElse(null));
      result.put("firstSubmitted", firstDraw.orElse(null));
      result.put("secondSubmitted", nextDraw.orElse(null));
      result.put("firstExternalDraw", t.externalFirst);
      result.put("nextExternalDraw", t.externalNext);
      result.put("observedCastTargetDamage", t.hits);
      result.put("server", t.samples);
      result.put("body", t.draws);
      if (row.returnToMode != null) {
         Optional<CastM1Scenario.Damage> firstHit = t.hits.stream().filter(h -> t.firstStart >= 0L && contactsAt(h, t.firstStart + 3L)).findFirst();
         Optional<CastM1Scenario.Damage> secondHit = t.hits
            .stream()
            .filter(h -> t.nextStart >= 0L && contactsAt(h, t.nextStart + 4L) && firstHit.<Boolean>map(prior -> prior.tick < h.tick).orElse(false))
            .findFirst();
         Optional<CastM1Scenario.Draw> returned = nextDraw.flatMap(
            strike -> t.draws
               .stream()
               .filter(d -> d.tick > strike.tick && d.tick > t.nextStart + 9L && ("move:" + row.returnToMode).equals(d.clip))
               .findFirst()
         );
         result.put("firstStrikeContact", firstHit.orElse(null));
         result.put("secondStrikeContact", secondHit.orElse(null));
         result.put("resumedFormDraw", returned.orElse(null));
         HageQa.result(
            audit, row.label + "_two_legacy_strike_impacts", firstHit.isPresent() && secondHit.isPresent(), "first=" + firstHit + ", next=" + secondHit
         );
         HageQa.result(audit, row.label + "_resumed_form", returned.isPresent(), "returned=" + returned);
      }

      this.results.add(result);
      long expectedInput = t.firstLegal + (t.waitAfterUnlock ? 8 : 0);
      boolean pressedAtOpening = t.legalClick >= 0L && (Math.abs(t.legalClick - expectedInput) <= 1L || Math.abs(t.firstPressServer - expectedInput) <= 1L);
      boolean timely = pressedAtOpening && t.firstStart >= t.firstPressServer && t.firstStart <= t.firstPressServer + 3L + row.acceptDelay;
      if (row.bufferLead > 0) {
         long opening = t.cast + t.calibratedUnlockAge;
         timely = t.firstPressServer >= opening - row.bufferLead && t.firstPressServer < opening && t.firstStart >= opening && t.firstStart <= opening + 2L;
      }

      HageQa.result(
         audit,
         row.label + "_cast_and_first_legal",
         t.error == null && t.cast >= t.pressed - 1L && first.isPresent() && timely,
         "start="
            + t.cast
            + ", first legal="
            + t.firstLegal
            + ", input client="
            + t.legalClick
            + ", input server="
            + t.firstPressServer
            + ", accepted="
            + t.firstStart
            + ", "
            + t.error
      );
      if (t.early >= 0L || t.waitAfterUnlock) {
         HageQa.result(
            audit,
            row.label + "_no_auto_replay",
            t.early >= 0L && earlier.isEmpty(),
            "blocked input=" + t.early + ", first legal=" + t.firstLegal + ", next physical input=" + t.legalClick + ", prior accepted=" + earlier
         );
      }

      HageQa.result(audit, row.label + "_first_pose", firstDraw.isPresent() || t.externalFirst >= 0L, firstDraw + " external=" + t.externalFirst);
      HageQa.result(
         audit,
         row.label + "_physical_next_and_pose",
         second.isPresent() && (nextDraw.isPresent() || t.externalNext >= 0L),
         "input=" + t.nextClick + ", accepted=" + t.nextStart + ", draw=" + nextDraw + ", external=" + t.externalNext
      );
      if (row.ongoing != null) {
         HageQa.result(audit, row.label + "_ongoing_effect", first.map(CastM1Scenario.Sample::ongoing).orElse(false), "at first accepted state " + first);
      }
   }

   private static boolean contactsAt(CastM1Scenario.Damage damage, long impact) {
      return damage.amount > 0.0F && damage.source.equals("blockclover.strike") && Math.abs(damage.tick - impact) <= 1L;
   }

   private void restore(Minecraft mc) throws Exception {
      this.current = null;
      CharacterRenderer.observeAvatarDraws(null);
      ClientCombos.observeMeleeInput(null);
      NeoForge.EVENT_BUS.unregister(this.serverListener);
      NeoForge.EVENT_BUS.unregister(this.damageListener);
      if (BattleMode.on() != this.battle) {
         tap(mc, BattleMode.KEY);
      }

      this.bindings.forEach((mapping, b) -> mapping.setKeyModifierAndCode(b.modifier, b.key));
      KeyMapping.resetMapping();
      mc.options.setCameraType(this.camera);
      HageQa.onServer(mc, p -> {
         CloverMeleeCombo.stop(p);
         CloverComboService.stop(p);
         CloverCastService.cancel(p);
         if (target(p) != null) {
            target(p).discard();
         }

         p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         p.setHealth(this.health);
         p.getFoodData().setFoodLevel(this.food);
         CloverMana.set(p, this.mana);
         CloverPages.refresh(p);
         MinecraftServer server = p.level().getServer();
         server.setDifficulty(this.difficulty, true);
         this.fixtureFloor.forEach((pos, state) -> server.overworld().setBlockAndUpdate(pos, state));
         this.fixtureFloor.clear();
         return p.teleportTo(server.getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
   }

   private record Binding(Key key, KeyModifier modifier) {
   }

   private record Damage(long tick, String source, float amount) {
   }

   private record Draw(double tick, String clip, String cast, long castStart, double castAge, boolean customFirst, boolean customNext, double fistPoseError) {
   }

   private record Geometry(double casterY, double targetY, boolean casterClear, boolean targetClear, boolean visible) {
   }

   private record Press(String action, long clientTick, long serverTick) {
   }

   private record Sample(long tick, boolean legal, CastM1Case.Strike strike, long fists, long legacy, long sword, long luck, boolean ongoing) {
      long anyStart() {
         return Math.max(this.strike.started(), Math.max(Math.max(this.fists, this.legacy), Math.max(this.sword, this.luck)));
      }
   }

   private static final class Trial {
      final CastM1Case row;
      final List<CastM1Scenario.Sample> samples = new CopyOnWriteArrayList<>();
      final List<CastM1Scenario.Damage> hits = new CopyOnWriteArrayList<>();
      final List<CastM1Scenario.Draw> draws = new ArrayList<>();
      final List<CastM1Scenario.Press> presses = new ArrayList<>();
      final List<String> dispatch = new ArrayList<>();
      long pressed;
      long lastTick = -1L;
      long early = -1L;
      long legalClick = -1L;
      long nextClick = -1L;
      volatile long cast = -1L;
      long firstLegal = -1L;
      long firstStart = -1L;
      long nextStart = -1L;
      long externalFirst = -1L;
      long externalNext = -1L;
      long firstPrePressStart = -1L;
      long nextPrePressStart = -1L;
      long earlyPressServer = -1L;
      long firstPressServer = -1L;
      long nextPressServer = -1L;
      int prePressSamples;
      boolean waitAfterUnlock;
      boolean openingScheduled;
      boolean pressedFromOpening;
      long deniedAtAge;
      long calibratedUnlockAge = -1L;
      volatile CastM1Scenario.Sample latest;
      CastM1Scenario.Geometry stageGeometry;
      CastM1Scenario.Geometry castGeometry;
      String error;

      Trial(CastM1Case row) {
         this.row = row;
      }
   }
}
