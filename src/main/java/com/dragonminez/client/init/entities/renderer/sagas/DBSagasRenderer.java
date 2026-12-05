package com.dragonminez.client.init.entities.renderer.sagas;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.Reference;
import com.dragonminez.common.util.ResourceIdentifiers;
import com.dragonminez.client.init.entities.model.sagas.DBSagaModel;
import com.dragonminez.client.init.entities.renderer.sagas.layer.DMZSagaItemInHandLayer;
import com.dragonminez.client.render.DMZPlayerRenderer;
import com.dragonminez.client.render.effects.Aura3DRenderer;
import com.dragonminez.client.render.effects.AuraBorderRenderer;
import com.dragonminez.client.render.effects.AuraModeState;
import com.dragonminez.client.render.effects.AuraRenderer;
import com.dragonminez.client.render.effects.AuraTrailRenderer;
import com.dragonminez.client.render.effects.LightningBoltRenderer;
import com.dragonminez.client.init.entities.renderer.sagas.layer.DMZSagaArmorLayer;
import com.dragonminez.client.init.entities.renderer.sagas.layer.SagaDragonBallLayer;
import com.dragonminez.client.init.entities.renderer.sagas.layer.SagaHaloLayer;
import com.dragonminez.client.init.entities.renderer.sagas.layer.SagaSupervillainLayer;
import com.dragonminez.client.render.shader.DMZShaders;
import com.dragonminez.client.render.shader.TransformationMaskBufferSource;
import com.dragonminez.client.render.shader.TransformationPostShaderManager;
import com.dragonminez.client.render.util.AuraMeshFactory;
import com.dragonminez.client.render.util.IrisCompat;
import com.dragonminez.client.render.util.PlayerEffectQueue;
import com.dragonminez.client.util.ColorUtils;
import com.dragonminez.common.init.entities.ShadowDummyEntity;
import com.dragonminez.common.init.entities.sagas.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.concurrent.atomic.AtomicBoolean;


public class DBSagasRenderer<T extends DBSagasEntity> extends GeoEntityRenderer<T> {

    private static final ResourceLocation NAPPA_NORMAL = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/sagas/saga_nappa.png");
    private static final ResourceLocation NAPPA_DAMAGED = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/sagas/saga_nappa2.png");
    private static final float MOTION_TRAIL_ALPHA = 0.55F;
    private static final int MOTION_TRAIL_SAMPLES = 26;
    private static final float FLIGHT_TRAIL_ALPHA = 0.55F;
    private static final float FLIGHT_TRAIL_ANCHOR_BACK = 0.75F;
    private static final float AURA_2D_SCALE = 2.2F;

    public DBSagasRenderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, new DBSagaModel<>());
        this.shadowRadius = 0.4f;

        this.addRenderLayer(new DMZSagaItemInHandLayer<>(this));
        this.addRenderLayer(new DMZSagaArmorLayer<>(this));
        this.addRenderLayer(new SagaSupervillainLayer<>(this));
        this.addRenderLayer(new SagaHaloLayer<>(this));
        this.addRenderLayer(new SagaDragonBallLayer<>(this));
        this.addRenderLayer(new com.dragonminez.client.render.effects.KiWeaponRenderer.SagaBladeLayer<>(this));
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        if (animatable instanceof ShadowDummyEntity) {
            return RenderType.entityTranslucent(texture);
        }
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        boolean mysticBall = entity.isComboing() && !entity.isStrikeRushing()
                && entity.getComboId() == DBSagasEntity.ComboType.MYSTIC_BALL.getId();
        DMZPlayerRenderer.submitMysticBallTrail(entity, mysticBall, poseStack, partialTick);
        int trailColor = entity.getMotionTrailColor();
        if (trailColor >= 0) {
            AuraTrailRenderer.submitEntityTrail(entity, poseStack.last().pose(), partialTick, ColorUtils.rgbIntToFloat(trailColor), MOTION_TRAIL_ALPHA,
                    MOTION_TRAIL_SAMPLES, entity.getBbWidth() * 0.6F, 0.0F, entity.getBbHeight() * 0.5F, entity.isMotionTrailActive());
        } else if (!DMZPlayerRenderer.hasMysticBallTrail(entity)) {
            AuraTrailRenderer.submitFlightTrail(entity, poseStack.last().pose(), partialTick, ColorUtils.rgbIntToFloat(entity.getAuraColor()),
                    FLIGHT_TRAIL_ALPHA, FLIGHT_TRAIL_ANCHOR_BACK, entity.getBbHeight() * 0.5F, isFlightPose(entity));
        }
        poseStack.pushPose();
        DMZPlayerRenderer.applyMysticBallSmear(entity, poseStack, partialTick);
        float sc = entity.getScale();

        poseStack.scale(sc,sc,sc);

        boolean captureMask = !IrisCompat.isShaderPackInUse() || TransformationPostShaderManager.isShaderpackMainPass();
        TransformationPostShaderManager.MaskData maskData = captureMask ? TransformationPostShaderManager.getEntityMaskData(entity) : null;
        TransformationMaskBufferSource maskBufferSource = null;
        MultiBufferSource renderSource = bufferSource;
        if (maskData != null) {
            maskBufferSource = TransformationPostShaderManager.getMaskBufferSource();
            maskBufferSource.setEntityColors(maskData.primaryR(), maskData.primaryG(), maskData.primaryB(),
                    maskData.secondaryR(), maskData.secondaryG(), maskData.secondaryB());
            maskBufferSource.wrap(bufferSource);
            maskBufferSource.setForceCaptureAll(true);
            renderSource = maskBufferSource;
        }

        MultiBufferSource borderSource = AuraBorderRenderer.begin(entity, renderSource, SagaSupervillainLayer.borderColor(entity),
                SagaSupervillainLayer.borderInnerColor(entity), partialTick);
        try {
            poseStack.pushPose();
            if (isFlightPose(entity)) {
                float pivotY = modelHeight(entity) / 2.0f;
                float pitch = entity.getViewXRot(partialTick);
                poseStack.translate(0.0f, pivotY, 0.0f);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entityYaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
                poseStack.mulPose(Axis.YP.rotationDegrees(-(180.0f - entityYaw)));
                poseStack.translate(0.0f, -pivotY, 0.0f);
            }
            super.render(entity, entityYaw, partialTick, poseStack, borderSource, packedLight);
            poseStack.popPose();
        } finally {
            AuraBorderRenderer.end(borderSource);
            if (maskBufferSource != null) {
                maskBufferSource.setForceCaptureAll(false);
                maskBufferSource.setMaskCaptureEnabled(true);
            }
        }


        boolean showAura = entity.isTransforming() || entity.isCharge() || entity.isStrikeRushing() || entity.isStrikeClashing();
        boolean showLightning = entity.isLightning();

        if ((showAura || showLightning) && !com.dragonminez.client.render.effects.AfterimageEffect.isRendering()) {
            if (IrisCompat.isShaderPackInUse()) {
                Matrix4f captured = new Matrix4f(poseStack.last().pose());
                float pt = partialTick;
                boolean drawAura = showAura;
                boolean drawLightning = showLightning;
                PlayerEffectQueue.addEntityEffect(() -> drawEffects(entity, captured, pt, drawAura, drawLightning));
            } else {
                drawEffectsInline(entity, poseStack, partialTick, showAura, showLightning);
            }
        }

        poseStack.popPose();

    }

    private void drawEffects(T entity, Matrix4f baseMatrix, float partialTick, boolean showAura, boolean showLightning) {
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(baseMatrix);
        drawEffectsInline(entity, poseStack, partialTick, showAura, showLightning);
    }

    private void drawEffectsInline(T entity, PoseStack poseStack, float partialTick, boolean showAura, boolean showLightning) {
        Minecraft mc = Minecraft.getInstance();

        poseStack.pushPose();

        if (showAura) {
            boolean use3D = Aura3DRenderer.isAvailable() && AuraModeState.entityPreference();

            if (entity.onGround()) {
                poseStack.pushPose();
                poseStack.translate(0.0, 0.05, 0.0);
                if (use3D) drawPulseAura3D(entity, poseStack, partialTick);
                else renderPulseAura(entity, poseStack, mc, partialTick);
                poseStack.popPose();
            }

            poseStack.pushPose();
            if (use3D) {
                if (isFlightPose(entity)) {
                    float height = modelHeight(entity);
                    AuraRenderer.layEntityAuraForFlight(poseStack, entity.getAuraType3D(), height / STANDARD_PLAYER_HEIGHT, height,
                            Mth.lerp(partialTick, entity.yRotO, entity.getYRot()), entity.getViewXRot(partialTick));
                }
                drawAura3D(entity, poseStack, partialTick);
            } else if (isFlightPose(entity)) {
                executeFlightAuraShaderDraw(entity, poseStack, mc, partialTick);
            } else {
                executeAuraShaderDraw(entity, poseStack, mc, partialTick);
            }
            poseStack.popPose();
        }

        if (showLightning) {
            poseStack.pushPose();
            executeLightningShaderDraw(entity, poseStack, partialTick);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T animatable) {

        if (animatable instanceof SagaNappaEntity nappa) {
            if (nappa.isBattleDamaged()) {
                return NAPPA_DAMAGED;
            }
            return NAPPA_NORMAL;

        }

        return super.getTextureLocation(animatable);
    }


    @Override
    public Color getRenderColor(T animatable, float partialTick, int packedLight) {

        if (animatable instanceof ShadowDummyEntity) {
            return Color.ofRGBA(1.0f, 1.0f, 1.0f, 0.7f);
        }

        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    private static final float STANDARD_PLAYER_HEIGHT = 1.8f;

    private static float modelHeight(DBSagasEntity animatable) {
        return animatable.getVisualHeight() / Math.max(animatable.getScale(), 0.01f);
    }

    private void drawAura3D(T animatable, PoseStack poseStack, float partialTick) {
        Aura3DRenderer.drawEntity(poseStack, RenderSystem.getProjectionMatrix(), animatable.getAuraType3D(),
                ColorUtils.rgbIntToFloat(animatable.getAuraColor()), animatable.tickCount + partialTick,
                modelHeight(animatable) / STANDARD_PLAYER_HEIGHT);
    }

    private void drawPulseAura3D(T animatable, PoseStack poseStack, float partialTick) {
        float height = modelHeight(animatable) / STANDARD_PLAYER_HEIGHT;
        float age = animatable.tickCount + partialTick;
        float[] color = ColorUtils.rgbIntToFloat(animatable.getAuraColor());
        float spin = age * 2.5f;

        float phase = (age * 0.02f) % 1.0f;
        drawPulseInstance3D(animatable, poseStack, height, color, age, spin, phase);
        drawPulseInstance3D(animatable, poseStack, height, color, age, spin, (phase + 0.5f) % 1.0f);
    }

    private void drawPulseInstance3D(T animatable, PoseStack poseStack, float height, float[] color,
                                     float age, float spin, float progress) {
        float expansion = 1.0f + (3.0f * progress);
        float alphaCurve = (float) Math.sin(progress * Math.PI);

        String type = animatable.getAuraType3D();
        Aura3DRenderer.drawEntityGroundPulse(poseStack, RenderSystem.getProjectionMatrix(), type,
                color, alphaCurve * 0.5f, age,
                height * Aura3DRenderer.widthFactor(type) * expansion * 0.75f, height * 0.22f, spin);
    }

    private void renderPulseAura(T animatable, PoseStack poseStack, Minecraft mc, float partialTick) {
        float time = (animatable.tickCount + partialTick) * 0.02f;
        float progress1 = time % 1.0f;
        float progress2 = (progress1 + 0.5f) % 1.0f;

        drawSinglePulse(animatable, poseStack, mc, partialTick, progress1);
        drawSinglePulse(animatable, poseStack, mc, partialTick, progress2);
    }

    private void drawSinglePulse(T animatable, PoseStack poseStack, Minecraft mc, float partialTick, float progress) {
        float expansion = 1.0f + (6.0f * progress);
        float alphaCurve = (float) Math.sin(progress * Math.PI);

        String auraType = safeAuraType(animatable);
        ResourceLocation crossTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/" + auraType + "_cross.png");

        ShaderInstance shader = DMZShaders.auraShader;
        if (shader == null) return;
        Matrix4f projectionMatrix = RenderSystem.getProjectionMatrix();

        poseStack.pushPose();

        float cameraPitch = mc.gameRenderer.getMainCamera().getXRot();
        if (cameraPitch < 0.0f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        }

        float scaleMultiplier = 0.7f;
        float sX = expansion * scaleMultiplier;
        float sZ = expansion * scaleMultiplier;

        poseStack.scale(sX, 1.0f, sZ);

        float animSpeed = (animatable.tickCount + partialTick) * 0.5f;
        shader.safeGetUniform("speed").set(animSpeed);
        shader.safeGetUniform("ProjMat").set(projectionMatrix);
        shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());

        float[] color = ColorUtils.rgbIntToFloat(animatable.getAuraColor());
        AuraRenderer.applyAuraColors(shader, color);

        shader.safeGetUniform("alp1").set(alphaCurve * 0.6f);

        RenderType pulseRender = AuraRenderer.auraType(crossTex);
        AuraRenderer.customSetup(pulseRender, crossTex, shader);

        shader.apply();

        VertexBuffer mesh = AuraMeshFactory.getGroundQuad();
        mesh.bind();
        mesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
        AuraRenderer.captureAuraBloom(mesh, crossTex, poseStack.last().pose(), projectionMatrix, color, alphaCurve * 0.6f, animSpeed);

        AuraRenderer.customClear(pulseRender);
        VertexBuffer.unbind();
        shader.clear();

        poseStack.popPose();
    }

    private void executeAuraShaderDraw(T animatable, PoseStack poseStack, Minecraft mc, float partialTick) {
        ShaderInstance shader = DMZShaders.auraShader;
        if (shader == null) return;

        Matrix4f projectionMatrix = RenderSystem.getProjectionMatrix();

        String auraType = safeAuraType(animatable);
        ResourceLocation mainTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/" + auraType + "_aura.png");
        ResourceLocation crossTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/" + auraType + "_cross.png");
        ResourceLocation sparkingTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/sparking_effects.png");

        float animSpeed = (animatable.tickCount + partialTick) * 0.5f;
        shader.safeGetUniform("speed").set(animSpeed);
        shader.safeGetUniform("ProjMat").set(projectionMatrix);

        float[] color = ColorUtils.rgbIntToFloat(animatable.getAuraColor());

        AuraRenderer.applyAuraColors(shader, color);

        float cameraPitch = mc.gameRenderer.getMainCamera().getXRot();
        float cameraYaw = mc.gameRenderer.getMainCamera().getYRot();
        float absPitch = Math.abs(cameraPitch);
        float crossFactor = 0.0f;
        float pitchSquash = 1.0f;

        if (absPitch > 45.0f) {
            crossFactor = (float) Math.pow((absPitch - 45.0f) / 45.0f, 2.0);
            pitchSquash = 1.0f - (crossFactor * 0.5f);
        }

        float scaleMultiplier = 2.2f;
        VertexBuffer mesh = AuraMeshFactory.getBillboardQuad();

        if (crossFactor < 1.0f) {
            poseStack.pushPose();

            poseStack.translate(0.0, modelHeight(animatable) / 2.0f + 0.8f, 0.0);

            poseStack.mulPose(Axis.YP.rotationDegrees(-cameraYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(cameraPitch));

            poseStack.scale(scaleMultiplier, scaleMultiplier * pitchSquash, scaleMultiplier);

            shader.safeGetUniform("alp1").set(1.0f - crossFactor);
            shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());

            RenderType mainRender = AuraRenderer.auraType(mainTex);
            AuraRenderer.customSetup(mainRender, mainTex, shader);
            shader.apply();
            mesh.bind();
            mesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
            AuraRenderer.captureAuraBloom(mesh, mainTex, poseStack.last().pose(), projectionMatrix, color, 1.0f - crossFactor, animSpeed);
            AuraRenderer.customClear(mainRender);

            poseStack.pushPose();
            float sparkingPulse = 1.0f + (float) Math.sin((animatable.tickCount + partialTick) * 0.2f) * 0.05f;
            poseStack.scale(0.8f * sparkingPulse, 0.65f * sparkingPulse, 0.8f * sparkingPulse);
            poseStack.translate(0.0, -0.25, 0.0);

            RenderType sparkingRender = AuraRenderer.auraType(sparkingTex);
            AuraRenderer.customSetup(sparkingRender, sparkingTex, shader);
            shader.safeGetUniform("alp1").set((1.0f - crossFactor) * 0.8f);
            shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());
            shader.apply();
            mesh.bind();
            mesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
            AuraRenderer.captureAuraBloom(mesh, sparkingTex, poseStack.last().pose(), projectionMatrix, color, (1.0f - crossFactor) * 0.8f, animSpeed);
            AuraRenderer.customClear(sparkingRender);
            poseStack.popPose();

            poseStack.popPose();
        }

        if (crossFactor > 0.0f) {
            poseStack.pushPose();

            poseStack.translate(0.0, 0.05, 0.0);
            poseStack.mulPose(Axis.YP.rotationDegrees(-cameraYaw));

            if (cameraPitch < 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            }

            poseStack.scale(scaleMultiplier, 1.0f, scaleMultiplier);

            shader.safeGetUniform("alp1").set(crossFactor);
            shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());

            RenderType crossRender = AuraRenderer.auraType(crossTex);
            AuraRenderer.customSetup(crossRender, crossTex, shader);
            shader.apply();

            VertexBuffer groundMesh = AuraMeshFactory.getGroundQuad();
            groundMesh.bind();
            groundMesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
            AuraRenderer.captureAuraBloom(groundMesh, crossTex, poseStack.last().pose(), projectionMatrix, color, crossFactor, animSpeed);
            AuraRenderer.customClear(crossRender);

            poseStack.popPose();
        }

        VertexBuffer.unbind();
        shader.clear();
    }

    private static boolean isFlightPose(DBSagasEntity entity) {
        if (com.dragonminez.common.init.entities.ki.GumBindEntity.isClientBound(entity)) return false;
        return entity.isStrikeRushing() || (entity.isFlying() && entity.isFlyingFast());
    }

    private void executeFlightAuraShaderDraw(T animatable, PoseStack poseStack, Minecraft mc, float partialTick) {
        ShaderInstance shader = DMZShaders.auraShader;
        if (shader == null) return;

        Matrix4f projectionMatrix = RenderSystem.getProjectionMatrix();

        String auraType = safeAuraType(animatable);
        ResourceLocation mainTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/" + auraType + "_aura.png");
        ResourceLocation crossTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/" + auraType + "_cross.png");
        ResourceLocation sparkingTex = ResourceLocation.fromNamespaceAndPath(Reference.MOD_ID, "textures/entity/races/aura/sparking_effects.png");

        float animSpeed = (animatable.tickCount + partialTick) * 0.5f;
        shader.safeGetUniform("speed").set(animSpeed);
        shader.safeGetUniform("ProjMat").set(projectionMatrix);

        float[] color = ColorUtils.rgbIntToFloat(animatable.getAuraColor());
        AuraRenderer.applyAuraColors(shader, color);

        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 look = animatable.getViewVector(partialTick);
        Vec3 axis = look.lengthSqr() < 1.0e-6 ? new Vec3(0.0, 1.0, 0.0) : look.normalize().scale(-1.0);
        double worldScale = Math.max(animatable.getScale(), 0.01f);
        double baseLift = modelHeight(animatable) * 0.5;
        Vec3 centre = animatable.getPosition(partialTick).subtract(camera.getPosition())
                .add(0.0, baseLift * worldScale, 0.0)
                .add(axis.scale(AuraRenderer.AURA_2D_FLIGHT_OFFSET * AURA_2D_SCALE * worldScale));

        float crossFactor = 0.0f;
        float pitchSquash = 1.0f;
        float alignment = (float) Math.abs(new Vec3(camera.getLookVector()).dot(axis));
        if (alignment > 0.707f) {
            crossFactor = (float) Math.pow((alignment - 0.707f) / 0.293f, 2.0);
            pitchSquash = 1.0f - (crossFactor * 0.5f);
        }

        VertexBuffer mesh = AuraMeshFactory.getBillboardQuad();

        if (crossFactor < 1.0f) {
            poseStack.pushPose();
            poseStack.translate(0.0, baseLift, 0.0);
            if (AuraRenderer.applyAxisBillboard(poseStack, camera, axis, centre, AuraRenderer.cameraTilt(axis, centre), 0.0)) {
                poseStack.scale(AURA_2D_SCALE, AURA_2D_SCALE * pitchSquash, AURA_2D_SCALE);
                poseStack.translate(0.0, AuraRenderer.AURA_2D_FLIGHT_OFFSET, 0.0);

                shader.safeGetUniform("alp1").set(1.0f - crossFactor);
                shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());
                RenderType mainRender = AuraRenderer.auraType(mainTex);
                AuraRenderer.customSetup(mainRender, mainTex, shader);
                shader.apply();
                mesh.bind();
                mesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
                AuraRenderer.captureAuraBloom(mesh, mainTex, poseStack.last().pose(), projectionMatrix, color, 1.0f - crossFactor, animSpeed);
                AuraRenderer.customClear(mainRender);

                poseStack.pushPose();
                float sparkingPulse = 1.0f + (float) Math.sin((animatable.tickCount + partialTick) * 0.2f) * 0.05f;
                poseStack.scale(0.8f * sparkingPulse, 0.65f * sparkingPulse, 0.8f * sparkingPulse);
                poseStack.translate(0.0, -0.25, 0.0);

                RenderType sparkingRender = AuraRenderer.auraType(sparkingTex);
                AuraRenderer.customSetup(sparkingRender, sparkingTex, shader);
                shader.safeGetUniform("alp1").set((1.0f - crossFactor) * 0.8f);
                shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());
                shader.apply();
                mesh.bind();
                mesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
                AuraRenderer.captureAuraBloom(mesh, sparkingTex, poseStack.last().pose(), projectionMatrix, color, (1.0f - crossFactor) * 0.8f, animSpeed);
                AuraRenderer.customClear(sparkingRender);
                poseStack.popPose();
            }
            poseStack.popPose();
        }

        if (crossFactor > 0.0f) {
            poseStack.pushPose();
            poseStack.translate(0.0, baseLift, 0.0);
            if (AuraRenderer.applyAxisBillboard(poseStack, camera, axis, new Vec3(camera.getLookVector()), 0.0f, 0.0)) {
                poseStack.scale(AURA_2D_SCALE, 1.0f, AURA_2D_SCALE);

                shader.safeGetUniform("alp1").set(crossFactor);
                shader.safeGetUniform("modelMatrix").set(poseStack.last().pose());
                RenderType crossRender = AuraRenderer.auraType(crossTex);
                AuraRenderer.customSetup(crossRender, crossTex, shader);
                shader.apply();
                VertexBuffer groundMesh = AuraMeshFactory.getGroundQuad();
                groundMesh.bind();
                groundMesh.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
                AuraRenderer.captureAuraBloom(groundMesh, crossTex, poseStack.last().pose(), projectionMatrix, color, crossFactor, animSpeed);
                AuraRenderer.customClear(crossRender);
            }
            poseStack.popPose();
        }

        VertexBuffer.unbind();
        shader.clear();
    }

    private void executeLightningShaderDraw(T animatable, PoseStack poseStack, float partialTick) {
        float scale = Math.max(animatable.getScale(), 0.01f);
        float height = animatable.getVisualHeight() / scale;
        float radius = Math.max(LightningBoltRenderer.PLAYER_RADIUS * height / STANDARD_PLAYER_HEIGHT, animatable.getBbWidth() / scale);
        boolean charged = animatable.isCharge() || animatable.isTransforming();

        LightningBoltRenderer.draw(poseStack.last().pose(), RenderSystem.getProjectionMatrix(), animatable.getId(),
                animatable.tickCount + partialTick, height * 1.05f, radius, ColorUtils.rgbIntToFloat(animatable.getLightningColor()),
                charged, 1.0f, 1.0f);
    }

    private static final AtomicBoolean AURA_TYPE_LOGGED = new AtomicBoolean();

    /**
     * Aura type comes from synced entity data, so it is attacker-controllable input and is
     * interpolated straight into a {@link ResourceLocation} path. A value with a slash, a
     * colon or a traversal segment used to escape the aura folder (or make the
     * ResourceLocation constructor throw mid-frame); it now falls back to the default and
     * logs once, since this runs every frame for every aura.
     */
    private static String safeAuraType(DBSagasEntity animatable) {
        String raw = animatable.getAuraType();
        if (raw == null || raw.isEmpty()) return "kakarot";
        String lower = raw.toLowerCase();
        if (ResourceIdentifiers.isValidResourceName(lower)) return lower;
        if (AURA_TYPE_LOGGED.compareAndSet(false, true)) {
            LogUtil.warn(Env.CLIENT, "DBSagas: ignoring invalid aura type \"{}\"; using default", raw);
        }
        return "kakarot";
    }

    @Override
    public void renderRecursively(com.mojang.blaze3d.vertex.PoseStack poseStack, T animatable, software.bernie.geckolib.cache.object.GeoBone bone,
                                  net.minecraft.client.renderer.RenderType renderType, net.minecraft.client.renderer.MultiBufferSource bufferSource,
                                  com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender, float partialTick,
                                  int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        float[] fistPose = com.dragonminez.client.render.effects.DimensionalFistEffect.beginBonePose(bone);
        try {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick,
                    packedLight, packedOverlay, red, green, blue, alpha);
        } finally {
            com.dragonminez.client.render.effects.DimensionalFistEffect.endBonePose(bone, fistPose);
        }
    }
}
