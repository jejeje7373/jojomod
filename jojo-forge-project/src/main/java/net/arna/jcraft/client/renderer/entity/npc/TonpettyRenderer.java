package net.arna.jcraft.client.renderer.entity.npc;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.npc.TonpettyEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class TonpettyRenderer extends SpecUserRenderer<TonpettyEntity> {
   public static final String ID = "tonpetty";

   public TonpettyRenderer(@NonNull Context context) {
      super(context, JCraft.id("geo/hamon_monk.geo.json"), JCraft.id("textures/entity/%s.png".formatted("tonpetty")));
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
