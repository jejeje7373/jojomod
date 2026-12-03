package net.arna.jcraft.client.util;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture.Type;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import dev.architectury.event.events.client.ClientTickEvent.ClientLevel;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.arna.jcraft.client.rendering.CloneSkinTracker;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public class PlayerCloneClientPlayerEntity extends AbstractClientPlayer {
   private static final Set<PlayerCloneClientPlayerEntity> entities = Collections.newSetFromMap(new WeakHashMap<>());
   private static final GameProfile CLONE_PROFILE = new GameProfile(UUID.nameUUIDFromBytes("jcraft$playerClone".getBytes()), null);
   private final PlayerCloneEntity clone;

   public PlayerCloneClientPlayerEntity(PlayerCloneEntity clone) {
      super(Objects.requireNonNull(Minecraft.getInstance().level), CLONE_PROFILE);
      this.clone = clone;
      entities.add(this);
   }

   public boolean isSpectator() {
      return false;
   }

   public boolean isCreative() {
      return false;
   }

   @Nullable
   protected PlayerInfo getPlayerInfo() {
      return null;
   }

   public boolean isSkinLoaded() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.SKIN) != null;
   }

   public ResourceLocation getSkinTextureLocation() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.SKIN);
   }

   public boolean isCapeLoaded() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.CAPE) != null;
   }

   @Nullable
   public ResourceLocation getCloakTextureLocation() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.CAPE);
   }

   public boolean isElytraLoaded() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.ELYTRA) != null;
   }

   @Nullable
   public ResourceLocation getElytraTextureLocation() {
      return CloneSkinTracker.getSkinFor(this.clone, Type.ELYTRA);
   }

   public String getModelName() {
      return CloneSkinTracker.getModelFor(this.clone);
   }

   public boolean shouldShowName() {
      return false;
   }

   public void tick() {
      super.tick();
      this.tickCount++;
      this.setMainArm(this.clone.isLeftHanded() ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
      this.entityData.set(Player.DATA_PLAYER_MODE_CUSTOMISATION, this.clone.getPartMask());
      this.swingingArm = this.clone.swingingArm;
      this.setArrowCount(this.clone.getArrowCount());
      this.setStingerCount(this.clone.getStingerCount());

      for (EquipmentSlot slot : EquipmentSlot.values()) {
         this.setItemSlot(slot, this.clone.getItemBySlot(slot));
      }
   }

   public boolean hurt(DamageSource source, float amount) {
      return false;
   }

   public void updateData() {
      this.xo = this.clone.xo;
      this.yo = this.clone.yo;
      this.zo = this.clone.zo;
      this.setPosRaw(this.clone.getX(), this.clone.getY(), this.clone.getZ());
      this.yBodyRotO = this.clone.yBodyRotO;
      this.yBodyRot = this.clone.yBodyRot;
      this.yHeadRotO = this.clone.yHeadRotO;
      this.yHeadRot = this.clone.yHeadRot;
      this.hurtTime = this.clone.hurtTime;
      this.hurtDuration = this.clone.hurtDuration;
      this.swinging = this.clone.swinging;
      this.oAttackAnim = this.clone.oAttackAnim;
      this.attackAnim = this.clone.attackAnim;
      this.swingTime = this.clone.swingTime;
      this.deathTime = this.clone.deathTime;
      this.dead = this.clone.isDeadOrDying();
   }

   static {
      ClientTickEvent.CLIENT_LEVEL_POST
         .register((ClientLevel)world -> entities.stream().filter(LivingEntity::isAlive).forEach(PlayerCloneClientPlayerEntity::tick));
      ClientTickEvent.CLIENT_POST.register((Client)client -> {
         if (client.level == null) {
            entities.clear();
         }
      });
   }
}
