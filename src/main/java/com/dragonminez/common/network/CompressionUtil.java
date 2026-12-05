package com.dragonminez.common.network;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class CompressionUtil {

	public static byte[] compress(String str) {
		if (str == null || str.isEmpty()) return new byte[0];
		try (ByteArrayOutputStream bos = new ByteArrayOutputStream(str.length());
			 GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
			gzip.write(str.getBytes(StandardCharsets.UTF_8));
			gzip.close();
			return bos.toByteArray();
		} catch (IOException e) {
			throw new RuntimeException("Error compressing packet data", e);
		}
	}

	/**
	 * Decompressed payloads are bounded: a few KB of gzip can expand to gigabytes, and this
	 * runs on the server thread for every inbound packet. Anything past the cap aborts the
	 * packet instead of the JVM.
	 */
	private static final int MAX_DECOMPRESSED_BYTES = 32 * 1024 * 1024;

	public static String decompress(byte[] bytes) {
		if (bytes == null || bytes.length == 0) return "";
		try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
			byte[] out = gis.readNBytes(MAX_DECOMPRESSED_BYTES + 1);
			if (out.length > MAX_DECOMPRESSED_BYTES) {
				throw new IllegalArgumentException("Decompressed payload exceeded " + MAX_DECOMPRESSED_BYTES + " bytes");
			}
			return new String(out, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException("Error decompressing packet data", e);
		}
	}
}