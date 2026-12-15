package com.dragonminez.client.render.shader;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.dragonminez.client.render.util.AuraMeshFactory;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class BloomPipeline {
	private static final int LEVELS = 3;
	private static final float[] LEVEL_RADIUS = {6.0f, 8.0f, 10.0f};
	private static final float INTENSITY = 1.0f;
	private static final float SPREAD = 0.6f;
	private static final float[] TRANSPARENT = {0.0f, 0.0f, 0.0f, 0.0f};
	private static final int[] REDRAW_BUFFERS = {GL30.GL_COLOR_ATTACHMENT0};
	private static final int MAX_FAILURES = 3;

	private static TextureTarget mask;
	private static TextureTarget skyVisibility;
	private static final TextureTarget[] levels = new TextureTarget[LEVELS];
	private static final TextureTarget[] scratch = new TextureTarget[LEVELS];

	private static int redrawFramebuffer = -1;
	private static boolean redrawAttached;
	private static boolean redrawUnsupported;
	private static int redrawFailures;

	private static boolean maskCleared;
	private static boolean pending;
	private static boolean maskAuraBloomAgainstSky;
	private static boolean skyVisibilityReady;
	private static int restoreFramebuffer;

	private BloomPipeline() {}

	public static void resetFrame() {
		pending = false;
		maskAuraBloomAgainstSky = false;
		skyVisibilityReady = false;
		maskCleared = false;
		redrawAttached = false;
	}

	public static boolean hasPendingBloom() {
		return pending;
	}

	public static int prepareAuraSkyVisibility(RenderTarget main) {
		int depthTexture = main.getDepthTextureId();
		ShaderInstance skyMask = DMZShaders.bloomSkyMaskShader;
		if (depthTexture <= 0 || skyMask == null) return 0;

		int bound = GlStateManager.getBoundFramebuffer();
		if (mask == null || mask.width != main.width || mask.height != main.height) {
			ensureTargets(main, bound);
			skyVisibilityReady = false;
		}
		if (!skyVisibilityReady) {
			boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
			boolean stencilTest = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
			boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
			boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
			boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
			RenderSystem.disableDepthTest();
			RenderSystem.disableBlend();
			RenderSystem.disableCull();
			GL11.glDisable(GL11.GL_STENCIL_TEST);
			RenderSystem.depthMask(false);
			skyVisibility.bindWrite(true);
			skyMask.setSampler("SceneDepth", depthTexture);
			drawQuad(skyMask, AuraMeshFactory.getFullscreenQuad());
			main.bindWrite(false);
			if (depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
			if (stencilTest) GL11.glEnable(GL11.GL_STENCIL_TEST); else GL11.glDisable(GL11.GL_STENCIL_TEST);
			if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
			if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
			RenderSystem.depthMask(depthMask);
			skyVisibilityReady = true;
		}
		maskAuraBloomAgainstSky = true;
		return skyVisibility.getColorTextureId();
	}

	public static void maskAuraBloomFromSky() {
		maskAuraBloomAgainstSky = true;
	}

	public static boolean beginRedraw(RenderTarget main) {
		if (!shadersReady() || redrawUnsupported) return false;

		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
		try {
			return bindRedraw(main);
		} finally {
			if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
		}
	}

	private static boolean bindRedraw(RenderTarget main) {
		int bound = GlStateManager.getBoundFramebuffer();
		if (ensureTargets(main, bound)) redrawAttached = false;
		if (!redrawAttached) {
			if (!attachRedraw(main)) {
				if (++redrawFailures >= MAX_FAILURES) {
					redrawUnsupported = true;
					LogUtil.warn(Env.CLIENT, "Bloom redraw framebuffer is not supported by this driver; effects draw without bloom");
				}
				GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, bound);
				return false;
			}
			redrawAttached = true;
			redrawFailures = 0;
		}

		restoreFramebuffer = bound;
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, redrawFramebuffer);
		clearMaskOnce(0);
		pending = true;
		return true;
	}

	private static boolean attachRedraw(RenderTarget main) {
		if (redrawFramebuffer < 0) redrawFramebuffer = GlStateManager.glGenFramebuffers();
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, redrawFramebuffer);
		GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, mask.getColorTextureId(), 0);
		GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
		int depth = main.getDepthTextureId();
		if (depth > 0) {
			int point = main.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT;
			GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, depth, 0);
		}
		GL20.glDrawBuffers(REDRAW_BUFFERS);
		return GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
	}

	public static void endRedraw() {
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, restoreFramebuffer);
	}

	public static int bindMainIfFabulousLayer() {
		if (!Minecraft.useShaderTransparency()) return -1;
		Minecraft mc = Minecraft.getInstance();
		RenderTarget main = mc.getMainRenderTarget();
		int bound = GlStateManager.getBoundFramebuffer();
		if (bound == main.frameBufferId || sceneTarget(mc, main, bound) == null) return -1;
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
		return bound;
	}

	public static void restoreFramebuffer(int framebuffer) {
		if (framebuffer >= 0) GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
	}

	public static void downsampleBlur(RenderTarget source, TextureTarget out, TextureTarget scratch, float radius) {
		ShaderInstance down = DMZShaders.bloomDownShader;
		ShaderInstance blur = DMZShaders.bloomBlurShader;
		if (down == null || blur == null) return;
		VertexBuffer quad = AuraMeshFactory.getFullscreenQuad();

		out.bindWrite(true);
		down.setSampler("Source", source);
		down.safeGetUniform("SourceTexel").set(1.0f / source.width, 1.0f / source.height);
		drawQuad(down, quad);

		blurInto(blur, quad, out, scratch, 1.0f, 0.0f, radius);
		blurInto(blur, quad, scratch, out, 0.0f, 1.0f, radius);
	}

	public static void resolve(RenderTarget main) {
		if (!pending) return;
		pending = false;
		maskCleared = false;

		ShaderInstance composite = DMZShaders.bloomCompositeShader;
		ShaderInstance skyMask = DMZShaders.bloomSkyMaskShader;
		if (!shadersReady() || mask == null || skyMask == null) return;
		if (mask.width != main.width || mask.height != main.height) return;

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableCull();
		RenderSystem.disableBlend();
		VertexBuffer quad = AuraMeshFactory.getFullscreenQuad();
		int skyVisibilityTexture = maskAuraBloomAgainstSky ? prepareAuraSkyVisibility(main) : 0;
		boolean shouldMaskSky = skyVisibilityTexture > 0;

		RenderTarget source = mask;
		for (int i = 0; i < LEVELS; i++) {
			downsampleBlur(source, levels[i], scratch[i], LEVEL_RADIUS[i]);
			source = levels[i];
		}

		main.bindWrite(true);
		composite.setSampler("Bloom0", levels[0]);
		composite.setSampler("Bloom1", levels[1]);
		composite.setSampler("Bloom2", levels[2]);
		composite.setSampler("SkyVisibility", skyVisibility);
		composite.safeGetUniform("Intensity").set(INTENSITY);
		composite.safeGetUniform("Spread").set(SPREAD);
		composite.safeGetUniform("MaskSky").set(shouldMaskSky ? 1.0f : 0.0f);
		composite.apply();
		RenderSystem.enableBlend();
		RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
		drawQuad(composite, quad);

		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableCull();
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		main.bindWrite(false);
	}

	public static void reset() {
		if (mask != null) mask.destroyBuffers();
		mask = null;
		if (skyVisibility != null) skyVisibility.destroyBuffers();
		skyVisibility = null;
		for (int i = 0; i < LEVELS; i++) {
			if (levels[i] != null) levels[i].destroyBuffers();
			if (scratch[i] != null) scratch[i].destroyBuffers();
			levels[i] = null;
			scratch[i] = null;
		}
		if (redrawFramebuffer >= 0) GlStateManager._glDeleteFramebuffers(redrawFramebuffer);
		redrawFramebuffer = -1;
		redrawAttached = false;
		pending = false;
		maskCleared = false;
		redrawFailures = 0;
	}

	private static boolean shadersReady() {
		return DMZShaders.bloomDownShader != null && DMZShaders.bloomBlurShader != null && DMZShaders.bloomCompositeShader != null;
	}

	private static void clearMaskOnce(int drawBuffer) {
		if (maskCleared) return;
		RenderSystem.colorMask(true, true, true, true);
		GL30.glClearBufferfv(GL11.GL_COLOR, drawBuffer, TRANSPARENT);
		maskCleared = true;
	}

	private static void blurInto(ShaderInstance blur, VertexBuffer quad, RenderTarget input, RenderTarget output,
								 float dirX, float dirY, float radius) {
		output.bindWrite(true);
		blur.setSampler("Source", input);
		blur.safeGetUniform("Texel").set(1.0f / input.width, 1.0f / input.height);
		blur.safeGetUniform("Direction").set(dirX, dirY);
		blur.safeGetUniform("Radius").set(radius);
		drawQuad(blur, quad);
	}

	private static void drawQuad(ShaderInstance shader, VertexBuffer quad) {
		shader.apply();
		quad.bind();
		quad.draw();
		VertexBuffer.unbind();
		shader.clear();
	}

	private static RenderTarget sceneTarget(Minecraft mc, RenderTarget main, int bound) {
		if (bound == main.frameBufferId) return main;
		LevelRenderer level = mc.levelRenderer;
		if (level == null) return null;
		if (matches(level.getWeatherTarget(), bound, main)) return level.getWeatherTarget();
		if (matches(level.getParticlesTarget(), bound, main)) return level.getParticlesTarget();
		if (matches(level.getTranslucentTarget(), bound, main)) return level.getTranslucentTarget();
		if (matches(level.getItemEntityTarget(), bound, main)) return level.getItemEntityTarget();
		if (matches(level.getCloudsTarget(), bound, main)) return level.getCloudsTarget();
		return null;
	}

	private static boolean matches(RenderTarget target, int bound, RenderTarget main) {
		return target != null && target.frameBufferId == bound && target.width == main.width && target.height == main.height;
	}

	private static boolean ensureTargets(RenderTarget main, int bound) {
		if (mask != null && mask.width == main.width && mask.height == main.height) return false;

		mask = resize(mask, main.width, main.height);
		skyVisibility = resize(skyVisibility, main.width, main.height);
		skyVisibilityReady = false;
		for (int i = 0; i < LEVELS; i++) {
			int w = Math.max(1, main.width >> (i + 1));
			int h = Math.max(1, main.height >> (i + 1));
			levels[i] = resize(levels[i], w, h);
			scratch[i] = resize(scratch[i], w, h);
		}
		GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, bound);
		GlStateManager._viewport(0, 0, main.viewWidth, main.viewHeight);
		return true;
	}

	private static TextureTarget resize(TextureTarget target, int width, int height) {
		if (target == null) target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
		else target.resize(width, height, Minecraft.ON_OSX);
		target.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
		target.clear(Minecraft.ON_OSX);
		target.setFilterMode(GL11.GL_LINEAR);
		return target;
	}
}
