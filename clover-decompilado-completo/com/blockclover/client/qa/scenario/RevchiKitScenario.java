package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverRevchiAudio;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverVfxMove;
import com.blockclover.client.magic.vfx.CloverVfxSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.stats.CloverMana;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class RevchiKitScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1220;
   private static final String TAG = "clover_qa_revchi_kit";
   private int revchiId = -1;
   private int mageId = -1;
   private int breakMageId = -1;
   private Vec3 revchiPos = Vec3.ZERO;
   private Vec3 magePos = Vec3.ZERO;
   private long bindStart = -1L;
   private long viperStart = -1L;
   private long breakBindStart = -1L;
   private int sfxBeforeViper;
   private float hpBeforeViper;
   private int savedFov = 70;
   private CameraType savedCamera = CameraType.FIRST_PERSON;
   private ItemStack savedHand = ItemStack.EMPTY;
   private boolean savedBattleMode;

   @Override
   public String description() {
      return "Revchi Chain Magic full port: Ep. 1 aura VFX, 75-cue Unreal SFX, status marks HUD, and Chain Magic RPG kit";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("flat", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1220.5 -60 1214.5");
      s.command("resume", GAME, 0.0F, "tick unfreeze");
      s.command("light", GAME, 0.0F, "time set noon");
      s.command("weather_clear", GAME, 0.4F, "weather clear");
      s.command("clean_prev", GAME, 0.0F, "kill @e[tag=clover_qa_revchi_kit]");
      s.waitFor("arrive", GAME, 0.2F, 15.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.action(
         "verify_assets_and_spawn",
         GAME,
         0.3F,
         (mc, audit) -> {
            this.savedFov = (Integer)mc.options.fov().get();
            this.savedCamera = mc.options.getCameraType();

            for (String path : List.of(
               "moves/revchi_iron_chain_binding.json",
               "moves/revchi_pitless_viper.json",
               "textures/moves/revchi_iron_chain_binding/summon_aura.png",
               "textures/moves/revchi_iron_chain_binding/aura_spark.png",
               "textures/moves/revchi_iron_chain_binding/aura_wisp.png",
               "textures/moves/revchi_pitless_viper/summon_aura.png",
               "textures/moves/revchi_pitless_viper/aura_spark.png",
               "textures/moves/revchi_pitless_viper/aura_wisp.png",
               "audio/revchi_scores.json",
               "textures/gui/revchi_status.png"
            )) {
               HageQa.result(audit, "asset_" + path, mc.getResourceManager().getResource(BlockClover.id(path)).isPresent(), path);
            }

            Resource statusRes = (Resource)mc.getResourceManager().getResource(BlockClover.id("textures/gui/revchi_status.png")).orElseThrow();

            try (InputStream in = statusRes.open()) {
               NativeImage img = NativeImage.read(in);

               try {
                  HageQa.result(
                     audit, "revchi_status_atlas_dimensions", img.getWidth() == 1313 && img.getHeight() == 224, img.getWidth() + "x" + img.getHeight()
                  );
               } catch (Throwable var19) {
                  if (img != null) {
                     try {
                        img.close();
                     } catch (Throwable var15) {
                        var19.addSuppressed(var15);
                     }
                  }

                  throw var19;
               }

               if (img != null) {
                  img.close();
               }
            } catch (IOException var21) {
               throw new IllegalStateException(var21);
            }

            int decodedAudio = 0;

            for (String clip : CloverRevchiScore.BANK.clips().keySet()) {
               Resource ogg = (Resource)mc.getResourceManager().getResource(BlockClover.id("sounds/" + clip + ".ogg")).orElseThrow();

               try (InputStream in = ogg.open()) {
                  JOrbisAudioStream stream = new JOrbisAudioStream(in);

                  try {
                     AudioFormat fmt = stream.getFormat();
                     if (fmt.getChannels() == 1 && Math.round(fmt.getSampleRate()) == 48000) {
                        decodedAudio++;
                     }
                  } catch (Throwable var16) {
                     try {
                        stream.close();
                     } catch (Throwable var13) {
                        var16.addSuppressed(var13);
                     }

                     throw var16;
                  }

                  stream.close();
               } catch (IOException var18) {
                  throw new IllegalStateException("Bad ogg: " + clip, var18);
               }
            }

            HageQa.result(audit, "unreal_sfx_75_ogg_48k_mono", decodedAudio == 75, decodedAudio + "/75");
            CloverRevchiAudio.resetQa();
            HageQa.onServer(mc, p -> {
               CloverRevchiCombat.resetQa();
               p.setGameMode(GameType.CREATIVE);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               int y = p.level().getChunk(76, 76).getHeight(Types.MOTION_BLOCKING, 1220, 1220) + 1;
               this.revchiPos = new Vec3(1220.5, y, 1220.5);
               this.magePos = new Vec3(1220.5, y, 1227.5);
               p.teleportTo(p.level(), 1208.0, y, 1214.0, Set.of(), -45.0F, 0.0F, true);
               CloverPerson revchi = CloverNpcs.spawnPerson(p.level(), "", this.revchiPos, 0.0F, true);
               if (revchi == null) {
                  throw new IllegalStateException("Failed to spawn Revchi");
               } else {
                  FighterKits.attach(revchi, "chain_bandit", 5, null);
                  revchi.setLook("revchi");
                  revchi.addTag("clover_qa_revchi_kit");
                  revchi.setNoAi(true);
                  revchi.setPersistenceRequired();
                  setHealth(revchi, 200.0);
                  revchi.setYRot(0.0F);
                  revchi.setYBodyRot(0.0F);
                  revchi.setYHeadRot(0.0F);
                  this.revchiId = revchi.getId();
                  CloverPerson mage = CloverNpcs.spawnPerson(p.level(), "", this.magePos, 180.0F, true);
                  if (mage == null) {
                     throw new IllegalStateException("Failed to spawn target mage");
                  } else {
                     FighterKits.attach(mage, "yuno_ally", 5, null);
                     mage.setLook("yuno");
                     mage.addTag("clover_qa_revchi_kit");
                     mage.setNoAi(true);
                     mage.setPersistenceRequired();
                     setHealth(mage, 200.0);
                     mage.setYRot(180.0F);
                     mage.setYBodyRot(180.0F);
                     mage.setYHeadRot(180.0F);
                     this.mageId = mage.getId();
                     return null;
                  }
               }
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
      s.waitFor("actors_tracked", GAME, 0.2F, 10.0F, mc -> mc.level.getEntity(this.revchiId) != null && mc.level.getEntity(this.mageId) != null);
      s.action("cast_binding", GAME, 0.1F, (mc, audit) -> {
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
            LivingEntity mage = (LivingEntity)p.level().getEntity(this.mageId);
            if (revchi != null && mage != null) {
               this.bindStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(revchi, "revchi_iron_chain_binding", mage::position);
            } else {
               return false;
            }
         });
         HageQa.result(audit, "binding_cast_started", started, "revchi_iron_chain_binding");
      });
      s.waitFor("binding_tell_window", GAME, 0.0F, 10.0F, mc -> this.bindStart >= 0L && mc.level.getGameTime() - this.bindStart >= 17L);
      s.action(
         "verify_tell_and_start_enemy_cast",
         GAME,
         0.0F,
         (mc, audit) -> {
            CloverActiveCasts.Cast drawn = CloverActiveCasts.get(this.revchiId, this.bindStart, "revchi_iron_chain_binding");
            RevchiKitScenario.WindupProbe probe = drawn == null ? null : new RevchiKitScenario.WindupProbe(drawn.move());
            double age = mc.level.getGameTime() - this.bindStart;
            if (drawn != null) {
               drawn.source().evaluate(age, probe);
            }

            HageQa.result(
               audit,
               "binding_physical_windup_visible",
               probe != null && probe.solid > 0 && probe.stippled == 0 && age < CloverRevchiKit.binding().commit(),
               "tick=" + age + " stippled=" + (probe == null ? 0 : probe.stippled) + " solid=" + (probe == null ? 0 : probe.solid)
            );
            boolean enemyCast = HageQa.onServer(mc, p -> {
               LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
               LivingEntity mage = (LivingEntity)p.level().getEntity(this.mageId);
               return mage != null && revchi != null && CloverCastService.tryCastNpc(mage, "yuno_wind_blades_shower", revchi::position);
            });
            HageQa.result(audit, "enemy_mage_windup_started", enemyCast, "yuno_wind_blades_shower");
         }
      );
      s.waitFor("binding_impact_landed", GAME, 0.0F, 10.0F, mc -> this.bindStart >= 0L && mc.level.getGameTime() - this.bindStart >= 31L);
      freeze(s, "bind_shot", true);
      s.action(
         "verify_binding_and_frame",
         GAME,
         0.0F,
         (mc, audit) -> {
            long clientNow = mc.level.getGameTime();
            CastStartPayload clientCast = ClientCasts.active(this.revchiId, clientNow);
            HageQa.result(
               audit,
               "binding_client_vfx_active",
               clientCast != null && "revchi_iron_chain_binding".equals(clientCast.moveId()),
               clientCast == null ? "null" : clientCast.moveId()
            );
            int sfxCount = CloverRevchiAudio.playedCount();
            HageQa.result(audit, "binding_unreal_sfx_played", sfxCount >= 8, "count=" + sfxCount + " last=" + CloverRevchiAudio.lastPlayed());
            String[] serverChecks = HageQa.onServer(
               mc,
               p -> {
                  LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
                  LivingEntity mage = (LivingEntity)p.level().getEntity(this.mageId);
                  long now = p.level().getGameTime();
                  CloverRevchiStatus st = CloverRevchiStatus.of(mage);
                  boolean sealedBlocksCast = !CloverCastService.tryCastNpc(mage, "yuno_wind_blades_shower", revchi::position);
                  return new String[]{
                     String.valueOf(CloverRevchiCombat.qaInterrupts()),
                     String.valueOf(Binds.isBound(mage)),
                     String.valueOf(st.bound(now)),
                     String.valueOf(st.manaSealed(now)),
                     String.valueOf(st.manaRead(now)),
                     String.valueOf(st.readMana()),
                     String.valueOf(st.chainHp()),
                     String.valueOf(sealedBlocksCast),
                     String.valueOf(mage.getHealth())
                  };
               }
            );
            HageQa.result(audit, "binding_spell_interrupted", Integer.parseInt(serverChecks[0]) >= 1, "interrupts=" + serverChecks[0]);
            HageQa.result(
               audit,
               "binding_root_applied",
               Boolean.parseBoolean(serverChecks[1]) && Boolean.parseBoolean(serverChecks[2]),
               "binds=" + serverChecks[1] + " status=" + serverChecks[2] + " chainHp=" + serverChecks[6]
            );
            HageQa.result(
               audit,
               "binding_mana_seal_active_and_silences",
               Boolean.parseBoolean(serverChecks[3]) && Boolean.parseBoolean(serverChecks[7]),
               "sealed=" + serverChecks[3] + " blockedFollowup=" + serverChecks[7]
            );
            HageQa.result(
               audit,
               "binding_mana_read_with_interrupt_burn",
               Boolean.parseBoolean(serverChecks[4]) && Integer.parseInt(serverChecks[5]) <= 90,
               "manaRead=" + serverChecks[4] + " readMana=" + serverChecks[5]
            );
            LivingEntity clientMage = (LivingEntity)mc.level.getEntity(this.mageId);
            CombatStatusMarks.Row row = clientMage == null ? CombatStatusMarks.EMPTY : CombatStatusMarks.row(clientMage);
            int paintedPixels = 0;
            if (!row.cells().isEmpty()) {
               CloverTexelSurface surf = new CloverTexelSurface(Math.max(64, row.width() + 4), Math.max(24, row.height() + 4));
               CombatStatusMarks.paint(surf, row, 2, 2);

               for (int px : surf.data) {
                  if ((px >>> 24 & 0xFF) > 0) {
                     paintedPixels++;
                  }
               }
            }

            HageQa.result(
               audit,
               "status_marks_row_populated",
               row.cells().size() >= 3 && paintedPixels >= 150,
               "cells=" + row.cells().size() + " paintedPx=" + paintedPixels + " lines=" + row.mineral()
            );
            lookAt(mc, this.revchiPos.add(-4.4, 2.3, 3.8), this.revchiPos.add(0.0, 1.35, 3.9), 58);
         }
      );
      s.capture("revchi_binding_impact_and_status", GAME, 0.25F);
      freeze(s, "bind_shot", false);
      s.waitFor("ready_for_viper", GAME, 0.0F, 10.0F, mc -> this.bindStart >= 0L && mc.level.getGameTime() - this.bindStart >= 42L);
      s.action("cast_viper", GAME, 0.0F, (mc, audit) -> {
         this.sfxBeforeViper = CloverRevchiAudio.playedCount();
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
            LivingEntity mage = (LivingEntity)p.level().getEntity(this.mageId);
            if (revchi != null && mage != null) {
               this.hpBeforeViper = mage.getHealth();
               this.viperStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(revchi, "revchi_pitless_viper", mage::position);
            } else {
               return false;
            }
         });
         HageQa.result(audit, "viper_cast_started", started, "revchi_pitless_viper");
      });
      s.waitFor("viper_rakes_window", GAME, 0.0F, 10.0F, mc -> this.viperStart >= 0L && mc.level.getGameTime() - this.viperStart >= 33L);
      freeze(s, "viper_rakes", true);
      s.action(
         "frame_viper_rakes",
         GAME,
         0.0F,
         (mc, audit) -> {
            CastStartPayload clientCast = ClientCasts.active(this.revchiId, mc.level.getGameTime());
            HageQa.result(
               audit,
               "viper_client_vfx_active",
               clientCast != null && "revchi_pitless_viper".equals(clientCast.moveId()),
               clientCast == null ? "null" : clientCast.moveId()
            );
            lookAt(mc, this.revchiPos.add(4.6, 2.5, 4.0), this.revchiPos.add(0.0, 1.4, 4.2), 60);
         }
      );
      s.capture("revchi_viper_rakes_vfx", GAME, 0.25F);
      freeze(s, "viper_rakes", false);
      s.waitFor("viper_convergence_landed", GAME, 0.0F, 10.0F, mc -> this.viperStart >= 0L && mc.level.getGameTime() - this.viperStart >= 46L);
      freeze(s, "viper_final", true);
      s.action(
         "verify_viper_and_frame",
         GAME,
         0.0F,
         (mc, audit) -> {
            int viperSfx = CloverRevchiAudio.playedCount() - this.sfxBeforeViper;
            HageQa.result(audit, "viper_unreal_sfx_played", viperSfx >= 10, "delta=" + viperSfx + " last=" + CloverRevchiAudio.lastPlayed());
            String[] checks = HageQa.onServer(
               mc,
               p -> {
                  LivingEntity mage = (LivingEntity)p.level().getEntity(this.mageId);
                  CloverRevchiStatus st = CloverRevchiStatus.of(mage);
                  return new String[]{
                     String.valueOf(CloverRevchiCombat.qaSealedExecutions()),
                     String.valueOf(st.rendStacks()),
                     String.valueOf(st.readMana()),
                     String.valueOf(this.hpBeforeViper - mage.getHealth())
                  };
               }
            );
            HageQa.result(audit, "viper_sealed_execution_triggered", Integer.parseInt(checks[0]) >= 1, "exec=" + checks[0]);
            HageQa.result(audit, "viper_chain_rend_stacked", Integer.parseInt(checks[1]) >= 2, "rendStacks=" + checks[1]);
            HageQa.result(audit, "viper_sealed_mana_shred", Integer.parseInt(checks[2]) <= 78, "readMana=" + checks[2]);
            HageQa.result(audit, "viper_total_damage_dealt", Float.parseFloat(checks[3]) >= 15.0F, "dealt=" + checks[3]);
            lookAt(mc, this.magePos.add(-3.4, 1.9, -2.6), this.magePos.add(0.0, 1.25, 0.0), 54);
         }
      );
      s.capture("revchi_viper_convergence_rend", GAME, 0.25F);
      freeze(s, "viper_final", false);
      s.waitFor("rend_bleed_ticked", GAME, 0.0F, 12.0F, mc -> this.viperStart >= 0L && mc.level.getGameTime() - this.viperStart >= 74L);
      s.action("verify_rend_bleed_and_setup_chain_break", GAME, 0.0F, (mc, audit) -> {
         int rendTicks = HageQa.onServer(mc, p -> CloverRevchiCombat.qaRendTicks());
         HageQa.result(audit, "chain_rend_bleed_ticked", rendTicks >= 1, "rendTicks=" + rendTicks);
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
            Entity oldMage = p.level().getEntity(this.mageId);
            if (oldMage != null) {
               oldMage.discard();
            }

            CloverPerson mage2 = CloverNpcs.spawnPerson(p.level(), "", this.magePos, 180.0F, true);
            if (mage2 != null && revchi != null) {
               FighterKits.attach(mage2, "yuno_ally", 5, null);
               mage2.setLook("yuno");
               mage2.addTag("clover_qa_revchi_kit");
               mage2.setNoAi(true);
               mage2.setPersistenceRequired();
               setHealth(mage2, 200.0);
               this.breakMageId = mage2.getId();
               this.breakBindStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(revchi, "revchi_iron_chain_binding", mage2::position);
            } else {
               return false;
            }
         });
         HageQa.result(audit, "break_test_binding_started", started, "fresh target");
      });
      s.waitFor("break_target_bound", GAME, 0.0F, 10.0F, mc -> this.breakBindStart >= 0L && mc.level.getGameTime() - this.breakBindStart >= 30L);
      s.action(
         "shatter_chains_and_verify_immunity",
         GAME,
         0.0F,
         (mc, audit) -> {
            String[] checks = HageQa.onServer(
               mc,
               p -> {
                  LivingEntity revchi = (LivingEntity)p.level().getEntity(this.revchiId);
                  LivingEntity mage2 = (LivingEntity)p.level().getEntity(this.breakMageId);
                  long now = p.level().getGameTime();
                  boolean boundBefore = Binds.isBound(mage2) && CloverRevchiStatus.of(mage2).bound(now);
                  Combat.strike(revchi, mage2, new Strike(12.0F, 0, 0.0, Strike.Kind.HAND, 0.0, null));
                  boolean ownerPreserved = Binds.isBound(mage2) && CloverRevchiStatus.of(mage2).bound(now);
                  CloverPerson breaker = CloverNpcs.spawnPerson(p.level(), "", mage2.position().add(1.5, 0.0, 0.0), 0.0F, true);
                  if (breaker != null) {
                     FighterKits.attach(breaker, "bandit", 5, null);
                     breaker.setNoAi(true);
                     breaker.addTag("clover_qa_revchi_kit");
                     Combat.strike(breaker, mage2, new Strike(12.0F, 0, 0.0, Strike.Kind.HAND, 0.0, null));
                  }

                  CloverRevchiStatus after = CloverRevchiStatus.of(mage2);
                  long sealLeft = Math.max(0L, after.manaSealUntil() - now);
                  return new String[]{
                     String.valueOf(boundBefore),
                     String.valueOf(Binds.isBound(mage2)),
                     String.valueOf(after.bound(now)),
                     String.valueOf(after.immuneUntil() > now),
                     String.valueOf(sealLeft),
                     String.valueOf(CloverRevchiCombat.qaChainBreaks()),
                     String.valueOf(ownerPreserved)
                  };
               }
            );
            HageQa.result(
               audit,
               "chain_break_shatters_and_grants_immunity",
               Boolean.parseBoolean(checks[0])
                  && Boolean.parseBoolean(checks[6])
                  && !Boolean.parseBoolean(checks[1])
                  && !Boolean.parseBoolean(checks[2])
                  && Boolean.parseBoolean(checks[3])
                  && Long.parseLong(checks[4]) <= 30L
                  && Integer.parseInt(checks[5]) >= 1,
               "before="
                  + checks[0]
                  + " ownerPreserved="
                  + checks[6]
                  + " stillBound="
                  + checks[1]
                  + " immune="
                  + checks[3]
                  + " sealLeft="
                  + checks[4]
                  + " breaks="
                  + checks[5]
            );
         }
      );
      s.action("cleanup", GAME, 0.1F, (mc, audit) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.savedCamera);
         mc.options.fov().set(this.savedFov);
         HageQa.onServer(mc, p -> {
            for (int id : new int[]{this.revchiId, this.mageId, this.breakMageId}) {
               Entity e = p.level().getEntity(id);
               if (e != null) {
                  e.discard();
               }
            }

            return null;
         });
      });
      s.action("equip_playable_chain_book", GAME, 0.0F, (mc, audit) -> {
         this.savedBattleMode = BattleMode.on();
         HageQa.onServer(mc, p -> {
            this.savedHand = p.getMainHandItem().copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("revchi_grimoire"))));
            p.teleportTo(p.level(), this.revchiPos.x + 10.0, this.revchiPos.y, this.revchiPos.z, Set.of(), 0.0F, 19.0F, true);
            CloverMana.fill(p);
            return null;
         });
      });
      HageQa.drawBook(s, "playable_chain_book", "revchi");
      s.action("use_player_binding_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "revchi_iron_chain_binding"));
      s.waitFor(
         "player_binding_windup",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return cast != null
               && cast.moveId().equals("revchi_iron_chain_binding")
               && mc.level.getGameTime() - cast.startTick() >= CloverRevchiKit.binding().tellFrom() + 1;
         }
      );
      s.action(
         "verify_player_endpoint_tell",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               CloverCastService.Running cast = CloverCastService.casting(p);
               TellPayload tell = Tells.active(p);
               CloverRevchiKit.MoveSpec page = CloverRevchiKit.binding();
               Vec3 aim = CloverCastService.aim(p, p.level());
               Vec3 horizontal = new Vec3(aim.x - p.getX(), 0.0, aim.z - p.getZ());
               Vec3 mark = p.position().add(horizontal.normalize().scale(Math.min(page.reach(true), horizontal.length())));
               boolean correct = cast != null
                  && "revchi_iron_chain_binding".equals(cast.moveId())
                  && tell != null
                  && tell.shape().kind() == TellShape.Kind.CIRCLE
                  && Math.abs(tell.shape().radius() - page.radius()) < 0.001
                  && tell.shape().origin().subtract(mark).horizontalDistance() < 0.1
                  && tell.startTick() == cast.startTick() + page.tellFrom()
                  && tell.ticks() == page.impact() - page.tellFrom();
               HageQa.result(audit, "playable_binding_endpoint_tell", correct, "aim=" + aim + " tell=" + tell);
               p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
               return null;
            }
         )
      );
      s.action("restore_battle_mode", GAME, 0.0F, (mc, audit) -> {
         if (BattleMode.on() != this.savedBattleMode) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.done(GAME, 0.3F);
   }

   private static void setHealth(LivingEntity entity, double max) {
      AttributeInstance attr = entity.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.setBaseValue(max);
      }

      entity.setHealth((float)max);
   }

   private static void freeze(ClientAudit.Script s, String name, boolean frozen) {
      s.action(name + (frozen ? "_freeze" : "_thaw"), GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(frozen);
         return null;
      }));
   }

   private static void lookAt(Minecraft mc, Vec3 eye, Vec3 target, int fov) {
      Vec3 delta = target.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
      ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
      camera.setYHeadRot(yaw);
      camera.xRotO = pitch;
      camera.yRotO = yaw;
      camera.yHeadRotO = yaw;
      mc.options.fov().set(fov);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(camera);
   }

   private static final class WindupProbe implements CloverVfxSource.Sink {
      final CloverVfxMove move;
      int solid;
      int stippled;

      WindupProbe(CloverVfxMove move) {
         this.move = move;
      }

      @Override
      public void model(
         int layer,
         double x,
         double y,
         double z,
         double rx,
         double ry,
         double rz,
         boolean facing,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double clipTime,
         int frame,
         String a,
         String b,
         double mix,
         int shift,
         double dissolve
      ) {
         if (scale > 0.0 && this.move.layers().get(layer).id().startsWith("lash_")) {
            if (dissolve >= 0.48 && dissolve < 1.0) {
               this.stippled++;
            }

            if (dissolve < 0.48) {
               this.solid++;
            }
         }
      }

      @Override
      public void particle(
         int i, double x, double y, double z, int size, int frame, String a, String b, double mix, int shift, double dissolve, int seed, int rot, double[] span
      ) {
      }

      @Override
      public void sprite(
         int i,
         double x,
         double y,
         double z,
         int w,
         int h,
         int frame,
         String a,
         String b,
         double mix,
         int shift,
         double dissolve,
         boolean hasSpan,
         double dx,
         double dy,
         double dz,
         double shown
      ) {
      }

      @Override
      public void screen(int i, double x, double y, double z, String mode, double power, double near, double far, double rays) {
      }
   }
}
