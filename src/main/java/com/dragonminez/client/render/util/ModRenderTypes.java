package com.dragonminez.client.render.util;

import com.dragonminez.client.events.ModClientEvents;
import com.dragonminez.client.render.shader.DMZShaders;
import com.dragonminez.client.render.shader.TransformationMaskRenderState;
import com.dragonminez.mixin.client.CompositeRenderTypeAccessor;
import com.dragonminez.mixin.client.CompositeStateAccessor;
import com.dragonminez.mixin.client.TextureStateShardInvoker;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

public class ModRenderTypes extends RenderType {
    public ModRenderTypes(String pName, VertexFormat pFormat, VertexFormat.Mode pMode, int pBufferSize, boolean pAffectsCrumbling, boolean pSortOnUpload, Runnable pSetupState, Runnable pClearState) {
        super(pName, pFormat, pMode, pBufferSize, pAffectsCrumbling, pSortOnUpload, pSetupState, pClearState);
    }

    public static final RenderStateShard.LayeringStateShard STENCIL_READ_NOTEQUAL = new RenderStateShard.LayeringStateShard("stencil_read_notequal", () -> {
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        RenderSystem.stencilMask(0x00);
        RenderSystem.stencilFunc(GL11.GL_NOTEQUAL, 1, 0xFF);
        RenderSystem.stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
    }, () -> {
        GL11.glDisable(GL11.GL_STENCIL_TEST);
    });

    public static RenderType getCustomAura(ResourceLocation texture) {
        return RenderType.create("dragonminez_custom_aura",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.auraShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(STENCIL_READ_NOTEQUAL)
                        .createCompositeState(false));
    }

    public static RenderType getCustomLightning(ResourceLocation texture) {
        return RenderType.create("dragonminez_custom_lightning",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.lightningShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(STENCIL_READ_NOTEQUAL)
                        .createCompositeState(false));
    }

    public static RenderType getCustomAuraCompat(ResourceLocation texture) {
        return RenderType.create("dragonminez_custom_aura_compat",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.auraShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }
    public static RenderType getCustomAuraDepthTestedCompat(ResourceLocation texture) {
        return RenderType.create("dragonminez_custom_aura_depth_tested_compat",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.auraShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    public static RenderType getCustomLightningCompat(ResourceLocation texture) {
        return RenderType.create("dragonminez_custom_lightning_compat",
                DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.lightningShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private static final RenderStateShard.ShaderStateShard TRANSFORMATION_MASK_SHADER = new RenderStateShard.ShaderStateShard(() -> DMZShaders.outlineShader);
    private static final RenderStateShard.ShaderStateShard TRANSFORMATION_MASK_TEX_SHADER = new RenderStateShard.ShaderStateShard(() -> DMZShaders.outlineMaskTexShader);

    private static final Map<ResourceLocation, RenderType> TEXTURED_MASK_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> RITUAL_SHELL_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> RITUAL_SHELL_VIEW_OFFSET_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> RITUAL_SHELL_SKIN_OVERLAY_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> TEXTURED_MASK_VIEW_OFFSET_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> TEXTURED_MASK_SKIN_OVERLAY_CACHE = new HashMap<>();

    private static final RenderStateShard.OutputStateShard TRANSFORMATION_MASK_TARGET = new RenderStateShard.OutputStateShard(
            "transformation_mask_target",
            TransformationMaskRenderState::bindMaskTarget,
            TransformationMaskRenderState::bindMainTarget
    );

    private static final String VIEW_OFFSET_LAYERING_TOKEN = "view_offset_z_layering";
    private static final String SKIN_OVERLAY_LAYERING_TOKEN = "dmz_skin_overlay_layering";

    public static final RenderStateShard.LayeringStateShard SKIN_OVERLAY_LAYERING = new RenderStateShard.LayeringStateShard(SKIN_OVERLAY_LAYERING_TOKEN, () -> {
        // A model-view scale moves every overlay toward the camera origin and
        // diverges from the body in Iris world and shadow passes. Use the same
        // depth-bias mechanism as vanilla's polygon-offset render types instead.
        RenderSystem.polygonOffset(0.0F, -10.0F);
        RenderSystem.enablePolygonOffset();
    }, () -> {
        RenderSystem.polygonOffset(0.0F, 0.0F);
        RenderSystem.disablePolygonOffset();
    });

    // Body shading belongs below subsequent appearance layers such as fur. Keeping
    // both at the same biased depth lets the translucent muscle pass win depth ties.
    private static final RenderStateShard.LayeringStateShard BODY_SHADOW_LAYERING = new RenderStateShard.LayeringStateShard(SKIN_OVERLAY_LAYERING_TOKEN + "_body_shadow", () -> {
        RenderSystem.polygonOffset(0.0F, -5.0F);
        RenderSystem.enablePolygonOffset();
    }, () -> {
        RenderSystem.polygonOffset(0.0F, 0.0F);
        RenderSystem.disablePolygonOffset();
    });

    private static RenderStateShard.LayeringStateShard skinOverlayLayering(@Nullable ResourceLocation texture) {
        if (texture != null && texture.getNamespace().equals("dragonminez")
                && texture.getPath().startsWith("textures/entity/races/humansaiyan/bodytype")
                && texture.getPath().endsWith("_layer1_shadow.png")) {
            return BODY_SHADOW_LAYERING;
        }
        return SKIN_OVERLAY_LAYERING;
    }

    private static final RenderStateShard.LayeringStateShard MASK_BODY_LAYERING = new RenderStateShard.LayeringStateShard("dmz_mask_body_layering", () -> {
        SKIN_OVERLAY_LAYERING.setupRenderState();
        POLYGON_OFFSET_LAYERING.setupRenderState();
    }, () -> {
        POLYGON_OFFSET_LAYERING.clearRenderState();
        SKIN_OVERLAY_LAYERING.clearRenderState();
    });

    private static RenderStateShard.LayeringStateShard layeringOf(@Nullable RenderType sourceRenderType) {
        String name = sourceRenderType != null ? sourceRenderType.toString() : "";
        if (name.contains(VIEW_OFFSET_LAYERING_TOKEN)) return VIEW_OFFSET_Z_LAYERING;
        if (name.contains(SKIN_OVERLAY_LAYERING_TOKEN)) return skinOverlayLayering(resolveSourceTexture(sourceRenderType));
        return MASK_BODY_LAYERING;
    }

    private static final RenderType TRANSFORMATION_MASK = create(
            "transformation_mask",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            CompositeState.builder()
                    .setShaderState(TRANSFORMATION_MASK_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setLayeringState(MASK_BODY_LAYERING)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(TRANSFORMATION_MASK_TARGET)
                    .createCompositeState(false)
    );

    private static final RenderType TRANSFORMATION_MASK_VIEW_OFFSET = create(
            "transformation_mask_view_offset",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            CompositeState.builder()
                    .setShaderState(TRANSFORMATION_MASK_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(TRANSFORMATION_MASK_TARGET)
                    .createCompositeState(false)
    );

    private static final RenderType TRANSFORMATION_MASK_SKIN_OVERLAY = create(
            "transformation_mask_skin_overlay",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            CompositeState.builder()
                    .setShaderState(TRANSFORMATION_MASK_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .setLayeringState(SKIN_OVERLAY_LAYERING)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(TRANSFORMATION_MASK_TARGET)
                    .createCompositeState(false)
    );

    private static final Function<ResourceLocation, RenderType> GLOW = Util.memoize((pLocation) ->
            create("glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeItemEntityTranslucentCullShader))
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true)));

    private static final Function<ResourceLocation, RenderType> GLOW_KI = Util.memoize((pLocation) ->
            create("glow_ki", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENERGY_SWIRL_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> ENERGY = Util.memoize((pLocation) ->
            create("energy", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, true, true))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> LIGHTNING = Util.memoize((pLocation) ->
            create("lightning", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, true, true))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> WHITE_FLASH = Util.memoize((pLocation) ->
            create("dmz_white_flash", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_OUTLINE_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> KI_BLAST = Util.memoize((pLocation) ->
            create("ki_blastw", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_BEACON_BEAM_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, true, true))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> KI_RENDERTYPE = Util.memoize((pLocation) ->
            create("ki_rendertype", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, true, true))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    // Shader JSON blend settings are no longer applied by ShaderInstance in 1.21.
    // Preserve the original ki_blade shader's alpha factors for its bloom mask.
    private static final TransparencyStateShard KI_BLADE_TRANSPARENCY = new TransparencyStateShard("dmz_ki_blade_transparency", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    private static final RenderType KI_BLADE = create("dmz_ki_blade", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.kiBladeShader))
            .setTransparencyState(KI_BLADE_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false));

    private static final RenderType SOLARIS_SMOKE = create("dmz_solaris_smoke", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(() -> DMZShaders.solarisSmokeShader))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setWriteMaskState(COLOR_DEPTH_WRITE)
            .createCompositeState(false));

    private static final Function<ResourceLocation, RenderType> ENERGY2 = Util.memoize((pLocation) ->
            create("energy2", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, true, true))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> SKIN_OVERLAY_CUTOUT = Util.memoize((pLocation) ->
            create("dmz_skin_overlay_cutout", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setLayeringState(skinOverlayLayering(pLocation))
                    .createCompositeState(true)));

    private static final Function<ResourceLocation, RenderType> SKIN_OVERLAY_TRANSLUCENT = Util.memoize((pLocation) ->
            create("dmz_skin_overlay_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setLayeringState(skinOverlayLayering(pLocation))
                    .createCompositeState(true)));

    private static final Function<ResourceLocation, RenderType> SKIN_PAINT_PICK = Util.memoize((pLocation) ->
            create("dmz_skin_paint_pick", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENERGY_SWIRL_SHADER)
                    .setTexturingState(DEFAULT_TEXTURING)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> SCOUTER_LENS = Util.memoize((pLocation) ->
            create("dmz_scouter_lens", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true)));

    private static final Function<ResourceLocation, RenderType> AURA_BILLBOARD = Util.memoize((pLocation) ->
            create("aura_billboard", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                    .setTextureState(new TextureStateShard(pLocation, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false)));

    public static RenderType getKiLightning(ResourceLocation location) {
        return RenderType.create("ki_lightning",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setTextureState(new RenderStateShard.TextureStateShard(location, false, false))
                        .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setLayeringState(STENCIL_READ_NOTEQUAL)
                        .createCompositeState(false));
    }

    private static final RenderType GOO_BLOB = create(
            "dmz_goo_blob",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            4096,
            false,
            false,
            CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    /** Opaque, vertex-coloured, double-sided geometry used for the Majin absorption gum blob. */
    public static RenderType gooBlob() { return GOO_BLOB; }

    public static RenderType glow(ResourceLocation pLocation) { return GLOW.apply(pLocation); }
    public static RenderType glow_ki(ResourceLocation pLocation) { return GLOW_KI.apply(pLocation); }
    public static RenderType energy(ResourceLocation pLocation) { return ENERGY.apply(pLocation); }
    public static RenderType energy2(ResourceLocation pLocation) { return ENERGY2.apply(pLocation); }
    public static RenderType kiBlade() { return KI_BLADE; }
    public static RenderType solarisSmoke() { return SOLARIS_SMOKE; }
    public static RenderType auraBillboard(ResourceLocation pLocation) { return AURA_BILLBOARD.apply(pLocation); }
    public static RenderType scouterLens(ResourceLocation pLocation) { return SCOUTER_LENS.apply(pLocation); }
    public static RenderType skinOverlayCutout(ResourceLocation pLocation) { return SKIN_OVERLAY_CUTOUT.apply(pLocation); }
    public static RenderType skinOverlayTranslucent(ResourceLocation pLocation) { return SKIN_OVERLAY_TRANSLUCENT.apply(pLocation); }
    public static RenderType skinPaintPick(ResourceLocation pLocation) { return SKIN_PAINT_PICK.apply(pLocation); }
    public static RenderType lightning(ResourceLocation pLocation) { return LIGHTNING.apply(pLocation); }
    public static RenderType kiblast(ResourceLocation pLocation) { return KI_BLAST.apply(pLocation); }
    public static RenderType whiteFlash(ResourceLocation pLocation) { return WHITE_FLASH.apply(pLocation); }
    public static RenderType ki_rendertype(ResourceLocation pLocation) { return KI_RENDERTYPE.apply(pLocation); }

    public static boolean hasTransformationMaskShader() {
        return DMZShaders.outlineShader != null;
    }

    @Nullable
    public static RenderType transformationMask(RenderType sourceRenderType) {
        if (isGlint(sourceRenderType)) return null;
        ResourceLocation texture = resolveSourceTexture(sourceRenderType);
        RenderStateShard.LayeringStateShard layering = layeringOf(sourceRenderType);
        if (texture != null) {
            Map<ResourceLocation, RenderType> cache = layering == VIEW_OFFSET_Z_LAYERING ? TEXTURED_MASK_VIEW_OFFSET_CACHE
                    : (layering == SKIN_OVERLAY_LAYERING || layering == BODY_SHADOW_LAYERING) ? TEXTURED_MASK_SKIN_OVERLAY_CACHE
                    : TEXTURED_MASK_CACHE;
            return cache.computeIfAbsent(texture, t -> buildTexturedMask(t, layering));
        }
        if (layering == VIEW_OFFSET_Z_LAYERING) return TRANSFORMATION_MASK_VIEW_OFFSET;
        if (layering == SKIN_OVERLAY_LAYERING) return TRANSFORMATION_MASK_SKIN_OVERLAY;
        return TRANSFORMATION_MASK;
    }

    private static boolean isGlint(@Nullable RenderType sourceRenderType) {
        if (!(sourceRenderType instanceof CompositeRenderTypeAccessor accessor)) return false;
        RenderType.CompositeState state = accessor.dmz$state();
        return state != null && ((CompositeStateAccessor) (Object) state).dmz$transparencyState() == GLINT_TRANSPARENCY;
    }

    @Nullable
    private static ResourceLocation resolveSourceTexture(@Nullable RenderType sourceRenderType) {
        if (!(sourceRenderType instanceof CompositeRenderTypeAccessor accessor)) return null;
        RenderType.CompositeState state = accessor.dmz$state();
        if (state == null) return null;
        RenderStateShard.EmptyTextureStateShard textureState = ((CompositeStateAccessor) (Object) state).dmz$textureState();
        if (textureState == null) return null;
        return ((TextureStateShardInvoker) (Object) textureState).dmz$cutoutTexture().orElse(null);
    }

    private static RenderType buildTexturedMask(ResourceLocation texture, RenderStateShard.LayeringStateShard layering) {
        CompositeState.CompositeStateBuilder builder = CompositeState.builder()
                .setShaderState(TRANSFORMATION_MASK_TEX_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                .setTransparencyState(NO_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setLightmapState(NO_LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_WRITE)
                .setOutputState(TRANSFORMATION_MASK_TARGET)
                .setLayeringState(layering);

        return create(
                "transformation_mask_tex",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                false,
                builder.createCompositeState(false)
        );
    }

    private static final String POLYGON_OFFSET_LAYERING_TOKEN = "polygon_offset_layering";

    private static final RenderStateShard.ShaderStateShard AFTERIMAGE_SHADER = new RenderStateShard.ShaderStateShard(() -> DMZShaders.afterimageShader);

    private static final Function<ResourceLocation, RenderType> AFTERIMAGE = Util.memoize((pLocation) -> buildAfterimage(pLocation, null, "dmz_afterimage"));
    private static final Function<ResourceLocation, RenderType> AFTERIMAGE_OFFSET = Util.memoize((pLocation) -> buildAfterimage(pLocation, POLYGON_OFFSET_LAYERING, "dmz_afterimage_offset"));
    private static final Function<ResourceLocation, RenderType> AFTERIMAGE_SKIN_OVERLAY = Util.memoize((pLocation) -> buildAfterimage(pLocation, skinOverlayLayering(pLocation), "dmz_afterimage_skin_overlay"));

    private static RenderType buildAfterimage(ResourceLocation texture, @Nullable RenderStateShard.LayeringStateShard layering, String name) {
        CompositeState.CompositeStateBuilder builder = CompositeState.builder()
                .setShaderState(AFTERIMAGE_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setLightmapState(LIGHTMAP)
                .setWriteMaskState(COLOR_DEPTH_WRITE);
        if (layering != null) builder.setLayeringState(layering);

        return create(
                name,
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                false,
                builder.createCompositeState(false)
        );
    }

    @Nullable
    public static RenderType afterimage(@Nullable RenderType sourceRenderType, boolean customShader) {
        if (sourceRenderType == null || sourceRenderType.format() != DefaultVertexFormat.NEW_ENTITY) return null;
        if (sourceRenderType.mode() != VertexFormat.Mode.QUADS) return null;
        ResourceLocation texture = resolveSourceTexture(sourceRenderType);
        if (texture == null) return null;
        if (!customShader) return RenderType.entityTranslucent(texture);
        String sourceName = sourceRenderType.toString();
        if (sourceName.contains(SKIN_OVERLAY_LAYERING_TOKEN)) return AFTERIMAGE_SKIN_OVERLAY.apply(texture);
        if (sourceName.contains(POLYGON_OFFSET_LAYERING_TOKEN)) return AFTERIMAGE_OFFSET.apply(texture);
        return AFTERIMAGE.apply(texture);
    }

    @Nullable
    public static RenderType ritualShell(@Nullable RenderType sourceRenderType) {
        if (sourceRenderType == null || sourceRenderType.format() != DefaultVertexFormat.NEW_ENTITY) return null;
        if (sourceRenderType.mode() != VertexFormat.Mode.QUADS || isGlint(sourceRenderType)) return null;
        ResourceLocation texture = resolveSourceTexture(sourceRenderType);
        if (texture == null) return null;
        RenderStateShard.LayeringStateShard layering = layeringOf(sourceRenderType);
        Map<ResourceLocation, RenderType> cache = layering == VIEW_OFFSET_Z_LAYERING ? RITUAL_SHELL_VIEW_OFFSET_CACHE
                : (layering == SKIN_OVERLAY_LAYERING || layering == BODY_SHADOW_LAYERING) ? RITUAL_SHELL_SKIN_OVERLAY_CACHE
                : RITUAL_SHELL_CACHE;
        return cache.computeIfAbsent(texture, t -> buildRitualShell(t, layering));
    }

    private static RenderType buildRitualShell(ResourceLocation texture, RenderStateShard.LayeringStateShard layering) {
        return create(
                "dmz_ritual_shell",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_OUTLINE_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(layering)
                        .createCompositeState(false)
        );
    }

    private static final RenderStateShard.ShaderStateShard ASSIMILATION_SKETCH_SHADER = new RenderStateShard.ShaderStateShard(() -> DMZShaders.assimilationSketchShader);
    private static final Map<ResourceLocation, RenderType> ASSIMILATION_SKETCH_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> ASSIMILATION_SKETCH_VIEW_OFFSET_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> ASSIMILATION_SKETCH_SKIN_OVERLAY_CACHE = new HashMap<>();

    public static boolean hasAssimilationSketchShader() {
        return DMZShaders.assimilationSketchShader != null;
    }

    @Nullable
    public static RenderType assimilationSketch(@Nullable RenderType sourceRenderType) {
        if (sourceRenderType == null || sourceRenderType.format() != DefaultVertexFormat.NEW_ENTITY) return null;
        if (sourceRenderType.mode() != VertexFormat.Mode.QUADS || isGlint(sourceRenderType)) return null;
        String sourceName = sourceRenderType.toString();
        if (sourceName.contains("shadow")) return null;
        ResourceLocation texture = resolveSourceTexture(sourceRenderType);
        if (texture == null) return null;
        RenderStateShard.LayeringStateShard layering = sourceName.contains(VIEW_OFFSET_LAYERING_TOKEN) ? VIEW_OFFSET_Z_LAYERING
                : sourceName.contains(SKIN_OVERLAY_LAYERING_TOKEN) ? skinOverlayLayering(texture)
                : null;
        Map<ResourceLocation, RenderType> cache = layering == VIEW_OFFSET_Z_LAYERING ? ASSIMILATION_SKETCH_VIEW_OFFSET_CACHE
                : (layering == SKIN_OVERLAY_LAYERING || layering == BODY_SHADOW_LAYERING) ? ASSIMILATION_SKETCH_SKIN_OVERLAY_CACHE
                : ASSIMILATION_SKETCH_CACHE;
        return cache.computeIfAbsent(texture, t -> buildAssimilationSketch(t, layering));
    }

    private static RenderType buildAssimilationSketch(ResourceLocation texture, @Nullable RenderStateShard.LayeringStateShard layering) {
        CompositeState.CompositeStateBuilder builder = CompositeState.builder()
                .setShaderState(ASSIMILATION_SKETCH_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(NO_OVERLAY)
                .setWriteMaskState(COLOR_DEPTH_WRITE);
        if (layering != null) builder.setLayeringState(layering);

        return create(
                "dmz_assimilation_sketch",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                true,
                true,
                builder.createCompositeState(true)
        );
    }

    public static RenderType transformationMask() {
        return TRANSFORMATION_MASK;
    }

    public static RenderType transformationMaskViewOffset() {
        return TRANSFORMATION_MASK_VIEW_OFFSET;
    }

}
