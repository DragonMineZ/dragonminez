package com.dragonminez.common.util;

import com.dragonminez.Env;
import com.dragonminez.LogUtil;
import net.minecraft.util.RandomSource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class BetaWhitelist {
	public static final String DEV_USERNAME = "Dev";
	public static final String WHITELIST_URL = "https://raw.githubusercontent.com/DragonMineZ/.github/refs/heads/main/allowed_betatesters.txt";
	private static final List<String> FALLBACK_LIST = Arrays.asList("Dev", "ImYuseix", "ezShokkoh");
	/**
	 * Written by {@link #reload()} on a background task and read by the server thread, so it is
	 * volatile - a plain reference could be observed half-published (or never updated) forever.
	 * The list itself is never mutated after publication.
	 */
	private static volatile List<String> activeList = new ArrayList<>(FALLBACK_LIST);

	public static void reload() {
		LogUtil.info(Env.SERVER, "Fetching remote whitelist from GitHub...");
		CompletableFuture.runAsync(() -> {
			try {
				URL url = new URL(WHITELIST_URL);
				BufferedReader in = new BufferedReader(new InputStreamReader(url.openStream()));
				List<String> downloadedList = new ArrayList<>();
				String line;
				while ((line = in.readLine()) != null) {
					String name = line.trim();
					if (!name.isEmpty() && !name.startsWith("#")) {
						downloadedList.add(name.toLowerCase());
					}
				}
				in.close();
				if (!downloadedList.isEmpty()) {
					activeList = List.copyOf(downloadedList);
					LogUtil.info(Env.SERVER, "Whitelist updated! Loaded {} users.", activeList.size());
				}
			} catch (Exception e) {
				LogUtil.error(Env.SERVER, "Failed to fetch remote whitelist. Using fallback list. Error: " + e.getMessage());
			}
		});
	}

	public static boolean isAllowed(String username) {
		return activeList.contains(username.toLowerCase());
	}

	public static List<String> getSkinCandidates() {
		List<String> active = activeList;
		List<String> candidates = new ArrayList<>(active.size());
		for (String name : active) if (!name.equalsIgnoreCase(DEV_USERNAME)) candidates.add(name);
		return candidates;
	}

	public static String getRandomBetatester(RandomSource random) {
		List<String> candidates = getSkinCandidates();
		if (candidates.isEmpty()) return "";
		return candidates.get(random.nextInt(candidates.size()));
	}
}
