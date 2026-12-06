package com.dragonminez.common.network.S2C;

import com.dragonminez.common.network.ClientPacketHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class RadarSyncS2C {
	private final List<BlockPos> earthPositions;
	private final List<BlockPos> namekPositions;
	private final Map<String, List<BlockPos>> positionsBySet;

	public RadarSyncS2C(List<BlockPos> earthPositions, List<BlockPos> namekPositions) {
		this(earthPositions, namekPositions, Map.of("earth", earthPositions, "namek", namekPositions));
	}

	public RadarSyncS2C(List<BlockPos> earthPositions, List<BlockPos> namekPositions, Map<String, List<BlockPos>> positionsBySet) {
		this.earthPositions = earthPositions;
		this.namekPositions = namekPositions;
		this.positionsBySet = positionsBySet;
	}

	/**
	 * A stable identity for the radar's entire state, so the server can tell that a
	 * re-broadcast would carry nothing new (issue HexaHexes/dragonminez#105).
	 *
	 * <p>Set ids are sorted because {@link #positionsBySet} is a {@link HashMap}: iteration
	 * order is an implementation detail of the map, not part of the state being compared, and
	 * two equal radars must produce equal signatures.
	 */
	public String stateSignature() {
		StringBuilder sb = new StringBuilder();
		appendPositions(sb, "earth", earthPositions);
		appendPositions(sb, "namek", namekPositions);
		List<String> setIds = new ArrayList<>(positionsBySet.keySet());
		Collections.sort(setIds);
		for (String setId : setIds) appendPositions(sb, setId, positionsBySet.get(setId));
		return sb.toString();
	}

	private static void appendPositions(StringBuilder sb, String setId, List<BlockPos> positions) {
		sb.append(setId).append('=');
		if (positions != null) {
			for (BlockPos pos : positions) {
				sb.append(pos.getX()).append(',').append(pos.getY()).append(',').append(pos.getZ()).append(';');
			}
		}
		sb.append('|');
	}

	public static void encode(RadarSyncS2C msg, FriendlyByteBuf buf) {
		buf.writeCollection(msg.earthPositions, FriendlyByteBuf::writeBlockPos);
		buf.writeCollection(msg.namekPositions, FriendlyByteBuf::writeBlockPos);
		buf.writeInt(msg.positionsBySet.size());
		for (Map.Entry<String, List<BlockPos>> entry : msg.positionsBySet.entrySet()) {
			buf.writeUtf(entry.getKey());
			buf.writeCollection(entry.getValue(), FriendlyByteBuf::writeBlockPos);
		}
	}

	public static RadarSyncS2C decode(FriendlyByteBuf buf) {
		List<BlockPos> earth = buf.readList(FriendlyByteBuf::readBlockPos);
		List<BlockPos> namek = buf.readList(FriendlyByteBuf::readBlockPos);
		int size = buf.readInt();
		Map<String, List<BlockPos>> positionsBySet = new HashMap<>();
		for (int i = 0; i < size; i++) {
			positionsBySet.put(buf.readUtf(), buf.readList(FriendlyByteBuf::readBlockPos));
		}
		positionsBySet.put("earth", earth);
		positionsBySet.put("namek", namek);
		return new RadarSyncS2C(earth, namek, positionsBySet);
	}

	public static void handle(RadarSyncS2C msg, Supplier<NetworkEvent.Context> ctx) {
		ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
				() -> () -> ClientPacketHandler.handleRadarSyncPacket(msg.earthPositions, msg.namekPositions, msg.positionsBySet)));
		ctx.get().setPacketHandled(true);
	}
}
