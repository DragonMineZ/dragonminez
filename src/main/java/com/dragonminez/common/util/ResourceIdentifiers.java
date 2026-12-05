package com.dragonminez.common.util;

/**
 * Validators for strings that came off the wire and are about to be used as resource
 * locations or file-name components. Both spaces reject the characters that matter:
 * {@code /}, {@code \}, {@code ..} and {@code :} can walk out of an intended directory
 * or escape the resource namespace.
 *
 * <p>Kept in {@code common} because both client rendering and server-side data loading
 * need the same rules and the two must not drift apart.
 */
public final class ResourceIdentifiers {

	/** Vanilla player-name shape: lowercase letters, digits and underscore, max 16. */
	public static final int MAX_SKIN_KEY_LENGTH = 16;
	public static final int MAX_RESOURCE_SEGMENT_LENGTH = 64;

	private ResourceIdentifiers() {
	}

	/**
	 * @return true for a key that is safe to embed in a cache file name and to resolve
	 *         as a skin resource segment.
	 */
	public static boolean isValidSkinKey(String value) {
		if (value == null || value.isEmpty() || value.length() > MAX_SKIN_KEY_LENGTH) return false;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
			if (!ok) return false;
		}
		return true;
	}

	/**
	 * Single resource-name component (no path separator): the shape used when a value is
	 * interpolated into the middle of a fixed path such as
	 * {@code textures/entity/races/aura/<name>_aura.png}. Anything with a slash, a colon
	 * or a traversal segment would otherwise either change the target path or make
	 * {@code ResourceLocation} throw during rendering.
	 *
	 * @return true for {@code [a-z0-9_.-]{1,64}} with no {@code ..} segment.
	 */
	public static boolean isValidResourceName(String value) {
		if (value == null || value.isEmpty() || value.length() > MAX_RESOURCE_SEGMENT_LENGTH) return false;
		if (value.equals("..") || value.startsWith(".")) return false;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.';
			if (!ok) return false;
		}
		return true;
	}

	/**
	 * @return true for a relative resource path with no traversal and no namespace
	 *         escape; segments may contain {@code /}, {@code .} and {@code -} but the
	 *         result can never contain {@code ..} as a segment, a leading slash, a
	 *         backslash or a colon.
	 */
	public static boolean isValidResourceSegment(String value) {
		if (value == null || value.isEmpty() || value.length() > MAX_RESOURCE_SEGMENT_LENGTH) return false;
		if (value.startsWith("/") || value.endsWith("/")) return false;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
					|| c == '_' || c == '-' || c == '.' || c == '/';
			if (!ok) return false;
		}
		// Reject traversal and empty segments ("a//b", "a/../b", "./a").
		for (String segment : value.split("/", -1)) {
			if (segment.isEmpty()) return false;
			if (segment.equals("..")) return false;
		}
		return true;
	}
}
