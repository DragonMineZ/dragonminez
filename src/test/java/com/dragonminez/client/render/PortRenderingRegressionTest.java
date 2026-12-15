package com.dragonminez.client.render;

import com.dragonminez.client.render.effects.KiWeaponRenderer;
import com.dragonminez.client.render.util.PlayerEffectQueue;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class PortRenderingRegressionTest {
    @Test
    void queuedWeaponCapturesTheWorldViewIncludingRollExactlyOnce() throws Exception {
        var renderThread = RenderSystem.class.getDeclaredField("renderThread");
        renderThread.setAccessible(true);
        Object previousThread = renderThread.get(null);
        renderThread.set(null, Thread.currentThread());
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        try {
            view.identity().rotateXYZ(.3f, .7f, -.4f);
            RenderSystem.applyModelViewMatrix();
            PoseStack entity = new PoseStack();
            entity.translate(3, 2, -8);
            entity.scale(1.2f, .9f, 1.1f);
            Matrix4f expected = new Matrix4f(view).mul(entity.last().pose());
            PlayerEffectQueue.getAndClearWeapons();
            PlayerEffectQueue.addWeapon(null, null, entity, "scythe", new float[]{1, 0, 1}, 0, 0);
            Matrix4f captured = PlayerEffectQueue.getAndClearWeapons().getFirst().poseMatrix();
            assertTrue(expected.equals(captured, 1e-5f), "Deferred geometry lost or duplicated the actual camera view");
            entity.translate(100, 0, 0);
            assertTrue(expected.equals(captured, 1e-5f), "Queued pose aliases the later entity/UI pose");
        } finally {
            PlayerEffectQueue.getAndClearWeapons();
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            renderThread.set(null, previousThread);
        }
    }

    @Test
    void scytheBladeStaysInTheArmPlaneWhenTheCameraOrbits() throws Exception {
        var method = KiWeaponRenderer.class.getDeclaredMethod("renderAxisWeapon", Matrix4f.class, VertexConsumer.class,
                Vector3f.class, Vector3f.class, Vector3f.class, float.class, float.class, float.class, float.class,
                float.class, float.class, Vector3f.class, float[].class, float.class);
        method.setAccessible(true);
        for (float orbit : new float[]{-.8f, -.2f, .4f, 1.1f}) {
            Matrix4f pose = new Matrix4f().translate(0, 0, -6).rotateY(orbit).rotateZ(.35f);
            RecordingVertices vertices = new RecordingVertices();
            method.invoke(null, pose, vertices, new Vector3f(), new Vector3f(0, 2, 0), new Vector3f(1, 0, 0),
                    0f, 2f, -1f, 1f, 0f, 0f, null, new float[]{1, 0, 1}, .5f);
            assertEquals(4, vertices.points.size());
            Matrix4f inverse = new Matrix4f(pose).invert();
            Vector3f left = inverse.transformPosition(new Vector3f(vertices.points.get(0)));
            Vector3f right = inverse.transformPosition(new Vector3f(vertices.points.get(1)));
            Vector3f side = right.sub(left).normalize();
            assertEquals(1f, side.x, 1e-5f, "Scythe hook rotated to face the camera instead of following the arm");
            assertEquals(0f, side.z, 1e-5f);
        }
    }

    @Test
    void originalPositionTextureShadersUseMinecraft121UvBindings() throws Exception {
        for (String name : new String[]{"aura", "blue_hurricane", "charge_rays", "claw_slash", "impact_burst", "shockwave"}) {
            var config = JsonParser.parseString(shader(name + ".json")).getAsJsonObject();
            var attributes = config.getAsJsonArray("attributes");
            assertTrue(attributes.asList().stream().anyMatch(v -> "UV0".equals(v.getAsString())), name + " lost its vertex-format UV0 binding");
            assertFalse(attributes.asList().stream().anyMatch(v -> "UV".equals(v.getAsString())), name);
        }
        for (String name : new String[]{"aura", "blue_hurricane", "shockwave"}) {
            assertTrue(shader(name + ".vsh").contains("in vec2 UV0;"), name);
        }
    }

    private static String shader(String name) throws Exception {
        try (var stream = PortRenderingRegressionTest.class.getResourceAsStream("/assets/dragonminez/shaders/core/" + name)) {
            assertNotNull(stream, name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static final class RecordingVertices implements VertexConsumer {
        final ArrayList<Vector3f> points = new ArrayList<>();
        public VertexConsumer addVertex(float x, float y, float z) { points.add(new Vector3f(x,y,z)); return this; }
        public VertexConsumer setColor(int r,int g,int b,int a) { return this; }
        public VertexConsumer setUv(float u,float v) { return this; }
        public VertexConsumer setUv1(int u,int v) { return this; }
        public VertexConsumer setUv2(int u,int v) { return this; }
        public VertexConsumer setNormal(float x,float y,float z) { return this; }
    }
}
