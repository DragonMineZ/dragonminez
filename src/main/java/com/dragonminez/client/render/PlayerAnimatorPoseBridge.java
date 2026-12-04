package com.dragonminez.client.render;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraftforge.fml.ModList;
import software.bernie.geckolib.cache.object.GeoBone;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Carries playerAnimator poses onto DragonMineZ's geo model.
 *
 * <h2>Why this exists</h2>
 *
 * <p>playerAnimator drives Better Combat's swings: BC loads its attack animations into a
 * playerAnimator {@code ModifierLayer}, and playerAnimator then pushes the resulting channels onto
 * the vanilla {@code PlayerModel} from its own {@code PlayerRendererMixin} /
 * {@code PlayerModelMixin}. DragonMineZ replaces that renderer with {@link DMZPlayerRenderer}, so
 * neither mixin ever runs for our players and the swing never reaches the model - the animation
 * resolves (see BetterCombatCompat) but nothing visibly moves.
 *
 * <p>This bridge reads the same channels playerAnimator would have written and applies them to geo
 * bones instead. Access is reflective and gated on the mod being present, so playerAnimator stays
 * a soft dependency exactly like Better Combat itself.
 *
 * <h2>How the channels map</h2>
 *
 * <p>playerAnimator's names come from vanilla's part tree, where {@code torso} <em>is</em> vanilla's
 * {@code body} and every limb hangs off it (see its {@code PlayerModelMixin}: it calls
 * {@code updatePart("torso", model.body)}). Our geo tree differs:
 *
 * <pre>
 *   root ── waist ── head / body / right_arm / left_arm
 *        └───────── right_leg / left_leg
 * </pre>
 *
 * <p>So {@code torso} lands on {@code waist} - that is our torso, and putting it there rotates the
 * chest, head and arms together in one write rather than fanning the same channel out to each. The
 * legs are the exception: they hang off {@code root}, so they would never feel the twist and get it
 * added explicitly. {@code body}'s root channel is handled separately in
 * {@link DMZPlayerRenderer#applyRotations}, mirroring playerAnimator's own
 * {@code applyBodyTransforms} exactly.
 *
 * <p>Rotation only: none of Better Combat's attack animations carry a position keyframe, so there
 * is nothing to translate. {@code leftItem}/{@code rightItem} are skipped because DragonMineZ
 * places held items itself from the {@code *_hand_item} bones, and playerAnimator's {@code BEND}
 * channel is not bridged.
 *
 * <h2>Signs</h2>
 *
 * <p>Channels reach our bones through {@link #toChannelFrame}, which negates X and Y and leaves Z —
 * the inverse of {@link VanillaModelSync}'s geo-to-vanilla conversion. Both vanilla and GeckoLib
 * compose Euler angles as {@code Rz·Ry·Rx}, so per-axis signs are exact rather than approximate.
 *
 * <p>The mapping itself is worth the method: it has been wrong twice in opposite directions, once
 * in the javadoc and once in the code, and neither was visible without a live client. See
 * {@link #toChannelFrame} for the full history.
 */
public final class PlayerAnimatorPoseBridge {
	public static final String MOD_ID = "playeranimator";

	private static final String ANIMATED_PLAYER = "dev.kosmx.playerAnim.impl.IAnimatedPlayer";
	private static final String ANIMATION_PROCESSOR = "dev.kosmx.playerAnim.core.impl.AnimationProcessor";
	private static final String TRANSFORM_TYPE = "dev.kosmx.playerAnim.api.TransformType";
	private static final String VEC3F = "dev.kosmx.playerAnim.core.util.Vec3f";

	/** playerAnimator's whole-body channel, applied to the pose stack rather than to a bone. */
	private static final String ROOT_CHANNEL = "body";
	/** playerAnimator's name for vanilla's {@code body} part - our {@code waist}. */
	private static final String TORSO_CHANNEL = "torso";
	/** Y offset playerAnimator pivots the root channel around, from its {@code applyBodyTransforms}. */
	private static final double ROOT_PIVOT = 0.7d;

	/** geo bone -> playerAnimator channel, for bones that are not already covered by the torso. */
	private static final String[][] CHANNELS = {
			{"waist", TORSO_CHANNEL},
			{"head", "head"},
			{"right_arm", "rightArm"},
			{"left_arm", "leftArm"},
			{"right_leg", "rightLeg"},
			{"left_leg", "leftLeg"},
	};
	/** Bones hanging off {@code root} rather than off the torso, which need {@code torso} added. */
	private static final String[] ROOT_HUNG = {"right_leg", "left_leg"};

	private static boolean resolved;
	private static boolean usable;
	private static boolean announced;
	private static boolean channelsDumped;
	private static float loggedPeak;
	private static int flushCount;
	private static float bestMagnitude;
	private static String bestChannels;
	private static Method getAnimationMethod;
	private static Method setTickDeltaMethod;
	private static Method isActiveMethod;
	private static Method getTransformMethod;
	private static Method getXMethod;
	private static Method getYMethod;
	private static Method getZMethod;
	private static Object positionType;
	private static Object rotationType;
	private static Object zeroVector;

	/**
	 * The rotation each bone held before this bridge wrote to it, so a finished swing leaves the
	 * model where it started rather than frozen at its last keyframe. Identity-keyed because
	 * {@link GeoBone} does not override equality.
	 */
	private static final Map<GeoBone, float[]> BASELINE = new IdentityHashMap<>();

	private PlayerAnimatorPoseBridge() {}

	/**
	 * Applies playerAnimator's root channel to the pose stack, mirroring playerAnimator's own
	 * {@code applyBodyTransforms} instruction for instruction.
	 *
	 * @param player      the player being rendered
	 * @param poseStack   the current pose, already through {@code super.applyRotations}
	 * @param partialTick partial tick, which must be pushed to the applier before any channel is read
	 */
	public static void applyRootTransform(AbstractClientPlayer player, PoseStack poseStack, float partialTick) {
		Object applier = activeApplier(player, partialTick);
		if (applier == null) return;

		try {
			float[] offset = transform(applier, ROOT_CHANNEL, positionType);
			poseStack.translate(offset[0], offset[1] + ROOT_PIVOT, offset[2]);

			float[] rotation = transform(applier, ROOT_CHANNEL, rotationType);
			poseStack.mulPose(Axis.ZP.rotation(rotation[2]));
			poseStack.mulPose(Axis.YP.rotation(rotation[1]));
			poseStack.mulPose(Axis.XP.rotation(rotation[0]));

			poseStack.translate(0.0d, -ROOT_PIVOT, 0.0d);
			announceOnce();
		} catch (Throwable failure) {
			disable(failure);
		}
	}

	/**
	 * Writes playerAnimator's channels onto one geo bone.
	 *
	 * <p>Only runs on the main pass: GeckoLib re-enters rendering for layers with
	 * {@code isReRender}, and skipping there is what keeps the posed bone in place long enough for
	 * layer re-renders - such as the held item - to inherit it.
	 *
	 * @param player     the player being rendered
	 * @param bone       the bone about to be rendered
	 * @param isReRender whether this is a layer re-render rather than the main pass
	 * @param partialTick partial tick, pushed to the applier before any channel is read
	 */
	public static void applyBone(AbstractClientPlayer player, GeoBone bone, boolean isReRender, float partialTick) {
		if (isReRender) return;

		String boneName = bone.getName();
		String channel = channelFor(boneName);
		Object applier = channel == null ? null : activeApplier(player, partialTick);
		if (applier == null) {
			// Animation finished: hand the bone back the value it had before we took it over,
			// and emit the peak sample now that the swing is over.
			flushChannels();
			restore(bone);
			return;
		}

		try {
			float[] rotation = transform(applier, channel, rotationType);
			if (isRootHung(boneName)) {
				float[] torso = transform(applier, TORSO_CHANNEL, rotationType);
				rotation[0] += torso[0];
				rotation[1] += torso[1];
				rotation[2] += torso[2];
			}

			saveBaseline(bone);
			bone.setRotX(rotation[0]);
			bone.setRotY(rotation[1]);
			bone.setRotZ(rotation[2]);
			recordChannels(applier);
		} catch (Throwable failure) {
			disable(failure);
			restore(bone);
		}
	}

	/** Drops every bone this bridge is holding, e.g. if playerAnimator's API moves under us. */
	public static void reset() {
		for (Map.Entry<GeoBone, float[]> entry : BASELINE.entrySet()) {
			write(entry.getKey(), entry.getValue());
		}
		BASELINE.clear();
	}

	private static String channelFor(String boneName) {
		for (String[] entry : CHANNELS) {
			if (entry[0].equals(boneName)) return entry[1];
		}
		return null;
	}

	private static boolean isRootHung(String boneName) {
		for (String name : ROOT_HUNG) {
			if (name.equals(boneName)) return true;
		}
		return false;
	}

	/**
	 * Resolves the applier for this player, pushing the tick delta first - without it
	 * {@code get3DTransform} interpolates against the previous frame's position. Returns
	 * {@code null} when the mod is absent, nothing is animating, or reflection has failed once.
	 */
	private static Object activeApplier(AbstractClientPlayer player, float partialTick) {
		if (player == null || !ensureResolved()) return null;

		try {
			Object applier = getAnimationMethod.invoke(player);
			if (applier == null) return null;
			setTickDeltaMethod.invoke(applier, partialTick);
			return Boolean.TRUE.equals(isActiveMethod.invoke(applier)) ? applier : null;
		} catch (Throwable failure) {
			disable(failure);
			return null;
		}
	}

	/**
	 * Reads one channel from the applier and puts it in our model's frame.
	 *
	 * <p>{@code VanillaModelSync} - this codebase's shipped, working geo-to-vanilla conversion, and
	 * what keeps forwarded layers attached to our model during DragonMineZ's own animations - writes
	 * {@code part.xRot = -(parent + bone.xRot)}, {@code part.yRot = -(parent + bone.yRot)} and
	 * {@code part.zRot = +(parent + bone.zRot)}. That map is its own inverse, so to bring a vanilla
	 * channel <em>in</em> the same three signs come back: negate X and Y, leave Z.
	 *
	 * <p>Per-axis signs are exact here rather than an approximation, because both sides compose their
	 * Euler angles in the same order: vanilla's {@code ModelPart.translateAndRotate} calls
	 * {@code Quaternionf.rotationZYX(zRot, yRot, xRot)} and GeckoLib's
	 * {@code RenderUtils.rotateMatrixAroundBone} does {@code mulPose(ZP)} then {@code YP} then
	 * {@code XP} - both {@code Rz·Ry·Rx}. A sign flip per axis commutes with that product, so no
	 * Euler re-extraction is needed.
	 *
	 * <p>History: this method first shipped returning its arguments untouched while the class
	 * javadoc already claimed the negation, so the documented mapping was never actually run. A
	 * follow-up commit then "corrected" it to match the code - making no functional change - and the
	 * javadoc now said the opposite of what the first javadoc said. Two live sessions under that
	 * build reported the pose as mirrored and then as pointing down, both describing the same
	 * unchanged identity mapping. The negation below is the first time it has actually executed.
	 *
	 * @return a fresh {@code {-x, -y, z}}
	 */
	private static float[] toChannelFrame(float x, float y, float z) {
		return new float[]{-x, -y, z};
	}

	private static float[] transform(Object applier, String channel, Object type) throws Throwable {
		Object vector = getTransformMethod.invoke(applier, channel, type, zeroVector);
		if (vector == null) return toChannelFrame(0.0f, 0.0f, 0.0f);
		return toChannelFrame(
				((Number) getXMethod.invoke(vector)).floatValue(),
				((Number) getYMethod.invoke(vector)).floatValue(),
				((Number) getZMethod.invoke(vector)).floatValue());
	}

	/**
	 * Resolves everything reflectively, by name rather than by descriptor where Minecraft types are
	 * involved, so nothing here depends on class names surviving a mapping shift. Runs once.
	 *
	 * @return whether the bridge should run
	 */
	private static boolean ensureResolved() {
		if (resolved) return usable;
		resolved = true;

		if (!ModList.get().isLoaded(MOD_ID)) return false;

		try {
			Class<?> animatedPlayer = Class.forName(ANIMATED_PLAYER);
			getAnimationMethod = animatedPlayer.getMethod("playerAnimator_getAnimation");

			Class<?> transformType = Class.forName(TRANSFORM_TYPE);
			positionType = transformType.getField("POSITION").get(null);
			rotationType = transformType.getField("ROTATION").get(null);

			Class<?> vec3f = Class.forName(VEC3F);
			zeroVector = vec3f.getField("ZERO").get(null);
			getXMethod = vec3f.getMethod("getX");
			getYMethod = vec3f.getMethod("getY");
			getZMethod = vec3f.getMethod("getZ");

			Class<?> processor = Class.forName(ANIMATION_PROCESSOR);
			setTickDeltaMethod = processor.getMethod("setTickDelta", float.class);
			isActiveMethod = processor.getMethod("isActive");
			getTransformMethod = processor.getMethod("get3DTransform", String.class, transformType, vec3f);

			usable = true;
			announceOnce();
		} catch (Throwable failure) {
			usable = false;
			LogUtil.warn(Env.CLIENT,
					"playerAnimator's pose API was not found ({}); Better Combat swings will not animate DragonMineZ's model",
					failure.toString());
		}
		return usable;
	}

	private static void saveBaseline(GeoBone bone) {
		if (BASELINE.containsKey(bone)) return;
		BASELINE.put(bone, new float[]{bone.getRotX(), bone.getRotY(), bone.getRotZ()});
	}

	private static void restore(GeoBone bone) {
		float[] baseline = BASELINE.remove(bone);
		if (baseline != null) write(bone, baseline);
	}

	private static void write(GeoBone bone, float[] rotation) {
		bone.setRotX(rotation[0]);
		bone.setRotY(rotation[1]);
		bone.setRotZ(rotation[2]);
	}

	private static void announceOnce() {
		if (announced) return;
		announced = true;
		LogUtil.info(Env.CLIENT, "playerAnimator pose bridge active: Better Combat swings now drive DragonMineZ's model");
	}

	/**
	 * One-shot sample of the raw channel values as they arrive from playerAnimator.
	 *
	 * <p>Exists because the bone mapping has been corrected three times on visual judgement alone
	 * (identity, then negated X and Y) and produced "points down", then "points up", with no way to
	 * tell whether the swing lives in {@code torso} - where we put it on {@code waist} - or in the
	 * limb channels. The numbers settle which bone is at fault without another blind round.
	 *
	 * <p>It records the <em>largest</em> sample seen across an animation and only logs once the
	 * animation ends. Logging the first active frame instead captured the fade-in, where {@code
	 * torso} was still zero - a sample that looked informative and was not.
	 */
	private static void recordChannels(Object applier) {
		if (channelsDumped) return;

		try {
			float magnitude = 0.0f;
			StringBuilder sample = new StringBuilder();
			for (String channel : new String[]{ROOT_CHANNEL, TORSO_CHANNEL, "head", "rightArm", "rightLeg"}) {
				Object vector = getTransformMethod.invoke(applier, channel, rotationType, zeroVector);
				if (vector == null) continue;
				float x = ((Number) getXMethod.invoke(vector)).floatValue();
				float y = ((Number) getYMethod.invoke(vector)).floatValue();
				float z = ((Number) getZMethod.invoke(vector)).floatValue();
				if (x == 0.0f && y == 0.0f && z == 0.0f) continue;
				magnitude += Math.abs(x) + Math.abs(y) + Math.abs(z);
				if (sample.length() > 0) sample.append(' ');
				sample.append(channel).append(String.format("=(%.2f, %.2f, %.2f)", x, y, z));
			}
			if (magnitude > bestMagnitude) {
				bestMagnitude = magnitude;
				bestChannels = sample.toString();
			}
		} catch (Throwable failure) {
			channelsDumped = true;
			LogUtil.debug(Env.CLIENT, "Could not sample playerAnimator channels: {}", failure.toString());
		}
	}

	private static void flushChannels() {
		if (channelsDumped || bestChannels == null) return;
		// Log only when the peak improves, and never more than a handful of times. An animation can
		// end long before Better Combat's swing starts; stopping at the first end - which is what
		// this originally did - sampled the fade-in, reported an arm peak of five degrees, and sent
		// the investigation down entirely the wrong path.
		if (bestMagnitude <= loggedPeak || flushCount >= 6) return;
		loggedPeak = bestMagnitude;
		flushCount++;
		LogUtil.info(Env.CLIENT, "pose bridge peak channels (radians): " + bestChannels);
	}

	private static void disable(Throwable failure) {
		if (!usable) return;
		usable = false;
		reset();
		LogUtil.warn(Env.CLIENT, "Disabling the playerAnimator pose bridge after an error: {}", failure.toString());
	}
}
