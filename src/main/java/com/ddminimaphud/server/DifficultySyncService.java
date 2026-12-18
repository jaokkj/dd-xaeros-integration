package com.ddminimaphud.server;

import com.ddminimaphud.DdMinimapHudMod;
import com.ddminimaphud.network.DifficultySnapshot;
import com.ddminimaphud.network.NetworkHandler;
import net.dungeon_difficulty.logic.Difficulty;
import net.dungeon_difficulty.logic.PatternMatching;
import net.dungeon_difficulty.logic.ScalingGoal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Consulta (somente no servidor lógico) a dificuldade de área do Dungeon Difficulty para cada
 * jogador e sincroniza o cliente apenas quando o estado muda.
 *
 * <p>Usa as classes internas do Dungeon Difficulty 3.8.0+1.20.1:
 * {@code PatternMatching.LocationData.create}, {@code PatternMatching.getDifficultyResult} e
 * {@code Difficulty}.</p>
 *
 * <p>O nível exibido é {@code difficulty.level()} (nível base da zona/dimensão), conforme
 * requisito desta versão; {@code entityLevel()} não é usado.</p>
 */
public final class DifficultySyncService {
    /** Intervalo máximo entre consultas por jogador: 10 ticks (0,5 s). */
    public static final int CHECK_INTERVAL_TICKS = 10;

    private static final Map<UUID, PlayerState> PLAYER_STATES = new HashMap<>();
    private static long serverTicks = 0L;
    private static boolean failureLogged = false;

    private DifficultySyncService() {
    }

    public static void onServerTick(MinecraftServer server) {
        serverTicks++;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PlayerState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerState());
            boolean due = state.lastSent == null
                    || state.forceCheck
                    || serverTicks - state.lastCheckedTick >= CHECK_INTERVAL_TICKS;
            if (!due) {
                continue;
            }

            state.lastCheckedTick = serverTicks;
            state.forceCheck = false;

            DifficultySnapshot snapshot = query(player);
            if (!snapshot.equals(state.lastSent)) {
                NetworkHandler.sendToPlayer(player, snapshot);
                state.lastSent = snapshot;
            }
        }
    }

    /** Marca o jogador para sincronizar já no próximo tick (login, respawn, troca de dimensão). */
    public static void markForImmediateSync(UUID playerId) {
        PLAYER_STATES.computeIfAbsent(playerId, id -> new PlayerState()).forceCheck = true;
    }

    public static void removePlayer(UUID playerId) {
        PLAYER_STATES.remove(playerId);
    }

    public static void reset() {
        PLAYER_STATES.clear();
        serverTicks = 0L;
        failureLogged = false;
    }

    private static DifficultySnapshot query(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        String dimensionId = level.dimension().location().toString();

        try {
            // Mesma consulta de área usada pelo Dungeon Difficulty (sourceId nulo).
            PatternMatching.LocationData locationData =
                    PatternMatching.LocationData.create(level, player.blockPosition());
            PatternMatching.DifficultySearchResult result =
                    PatternMatching.getDifficultyResult(locationData, null, ScalingGoal.ENTITY, level);

            if (result == null || result.difficulty() == null || !result.difficulty().isValid()) {
                return DifficultySnapshot.empty(dimensionId);
            }

            Difficulty difficulty = result.difficulty();
            String typeName = difficulty.type() != null && difficulty.type().name != null
                    ? difficulty.type().name
                    : "";
            String translationKey = difficulty.typeTranslationKey();
            String scope = result.match() != null && result.match().scope() != null
                    ? result.match().scope().name()
                    : "";
            ResourceLocation matchId = result.matchId();
            String zoneId = matchId != null ? matchId.toString() : "";

            return new DifficultySnapshot(
                    true,
                    typeName,
                    translationKey,
                    difficulty.level(),
                    scope,
                    zoneId,
                    dimensionId);
        } catch (LinkageError | RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                DdMinimapHudMod.LOGGER.error(
                        "Falha ao consultar a dificuldade de área no Dungeon Difficulty; enviando estado vazio.", e);
            }
            return DifficultySnapshot.empty(dimensionId);
        }
    }

    private static final class PlayerState {
        private long lastCheckedTick = Long.MIN_VALUE / 2;
        private boolean forceCheck = true;
        private DifficultySnapshot lastSent = null;
    }
}
