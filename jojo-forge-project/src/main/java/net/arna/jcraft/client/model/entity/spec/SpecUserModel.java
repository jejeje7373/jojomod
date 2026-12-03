package net.arna.jcraft.client.model.entity.spec;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.spec.SpecUserMob;
import net.minecraft.resources.ResourceLocation;

public abstract class SpecUserModel<T extends SpecUserMob> {
   protected static final ResourceLocation GENERIC_ANIMATIONS = JCraft.id("animations/spec/spec_user.animation.json");
}
