package com.dragonminez.client.render.layer;

import com.dragonminez.client.render.DMZRendererCache;
import com.dragonminez.client.render.VanillaModelSync;
import com.dragonminez.common.compat.EnhancedEquipmentDisplayCompat;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.mixin.client.LivingEntityRendererAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.List;
import java.util.Set;

public class DMZThirdPartyLayerForwarder<T extends AbstractClientPlayer & GeoAnimatable> extends GeoRenderLayer<T> {

	private static final Set<Class<?>> VANILLA_LAYER_CLASSES = Set.of(
			HumanoidArmorLayer.class,
			ItemInHandLayer.class,
			PlayerItemInHandLayer.class,
			ArrowLayer.class,
			Deadmau5EarsLayer.class,
			CapeLayer.class,
			CustomHeadLayer.class,
			ElytraLayer.class,
			ParrotOnShoulderLayer.class,
			SpinAttackEffectLayer.class,
			BeeStingerLayer.class
	);

	public DMZThirdPartyLayerForwarder(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	@SuppressWarnings({"rawtypes", "unchecked"})
	public void renderForBone(PoseStack poseStack, T animatable, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (!"root".equals(bone.getName())) return;
		if (animatable instanceof DMZRendererCache.NpcPuppet) return;
		var stats = StatsProvider.get(StatsCapability.INSTANCE, animatable).orElse(new StatsData(animatable));
		if (stats.getCharacter().isOozaruCached()) return;

		var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
		var vanillaRenderer = dispatcher.getSkinMap().get(animatable.getModelName());
		if (!(vanillaRenderer instanceof PlayerRenderer playerRenderer)) return;

		List<RenderLayer<?, ?>> layers;
		try {
			layers = ((LivingEntityRendererAccessor) playerRenderer).dragonminez$getLayers();
		} catch (Exception e) {
			return;
		}

		if (layers == null || layers.isEmpty()) return;

		BakedGeoModel geoModel = this.getRenderer().getGeoModel().getBakedModel(this.getRenderer().getGeoModel().getModelResource(animatable));
		PlayerModel<AbstractClientPlayer> vanillaModel = playerRenderer.getModel();
		if (geoModel == null) return;

		VanillaModelSync.sync(geoModel, vanillaModel, animatable);
		vanillaModel.attackTime = animatable.getAttackAnim(partialTick);
		vanillaModel.riding = animatable.isPassenger();
		vanillaModel.young = false;

		float bodyYaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot);
		float headYaw = Mth.rotLerp(partialTick, animatable.yHeadRotO, animatable.yHeadRot);
		float netHeadYaw = headYaw - bodyYaw;
		float headPitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
		float limbSwing = animatable.walkAnimation.position(partialTick);
		float limbSwingAmount = animatable.walkAnimation.speed(partialTick);
		float ageInTicks = animatable.tickCount + partialTick;

		poseStack.pushPose();

		poseStack.scale(-1.0F, -1.0F, 1.0F);
		poseStack.translate(0.0F, -1.501F, 0.0F);

		// Must run before the loop below: Enhanced Equipment Display's VisualEquipmentLayer is one
		// of the layers we forward, it caches its placement list, and it consults its blacklist
		// before groupFor - so the ids have to be in place before that layer first computes.
		EnhancedEquipmentDisplayCompat.hideOurBodyWeapons(animatable);

		for (RenderLayer layer : layers) {
			Class<?> layerClass = layer.getClass();
			if (VANILLA_LAYER_CLASSES.contains(layerClass)) continue;
			// Third-party mods may replace a vanilla layer with a subclass instead of
			// adding a new one (Enhanced Equipment Display swaps PlayerItemInHandLayer
			// for OffHandShieldLayer). Exact-class matching above would forward that
			// subclass and draw the held item a second time, so match by type here.
			if (layer instanceof ItemInHandLayer) continue;

			String className = layerClass.getName().toLowerCase();
			if (className.contains("cosmeticarmor") || className.contains("cosarmor")) continue;

			poseStack.pushPose();
			try {
				RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> typedLayer =
						(RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>) layer;

				typedLayer.render(poseStack, bufferSource, packedLight, animatable,
						limbSwing, limbSwingAmount, partialTick, ageInTicks,
						netHeadYaw, headPitch);
			} catch (Exception ignore) {
			}
			poseStack.popPose();
		}

		bufferSource.getBuffer(renderType);
		poseStack.popPose();
	}
}

