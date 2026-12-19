package com.ddminimaphud.server;

import com.ddminimaphud.DdMinimapHudMod;
import com.ddminimaphud.network.DifficultySnapshot;
import com.ddminimaphud.network.NetworkHandler;
import net.dungeon_difficulty.DungeonDifficulty;
import net.dungeon_difficulty.config.Config;
import net.dungeon_difficulty.logic.Difficulty;
import net.dungeon_difficulty.logic.DifficultyTypes;
import net.dungeon_difficulty.logic.PatternMatching;
import net.dungeon_difficulty.logic.ScalingGoal;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Consulta (somente no servidor lógico) a dificuldade de área do Dungeon Difficulty para cada
 * jogador e sincroniza o cliente apenas quando o estado muda.
 *
 * <p><b>Prioridade STRUCTURE sobre BIOME:</b> o {@code getDifficultyResult(...)} do Dungeon
 * Difficulty 3.8.0 percorre as zonas da dimensão e para na primeira que casar; uma zona de bioma
 * antes de uma zona de estrutura (como no End padrão) faria o DD retornar escopo {@code BIOME}
 * mesmo dentro de uma estrutura. Por isso o servidor verifica primeiro, usando a configuração
 * pública do DD ({@code Config.Dimension/Zone}, {@code LocationData.matches(...)},
 * {@code DifficultyTypes.resolved}, {@code Difficulty} e {@code zone_specifiers}), se há uma zona
 * de estrutura válida (escopo {@code STRUCTURE}); só se não houver usa o resultado normal de
 * {@code getDifficultyResult(...)} (bioma, dimensão ou estado vazio).</p>
 *
 * <p>O nível exibido é {@code difficulty.level()} (nível base da zona/dimensão),
 * {@code entityLevel()} não é usado.</p>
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
            PatternMatching.LocationData locationData =
                    PatternMatching.LocationData.create(level, player.blockPosition());

            // 1) Estrutura/dungeon tem prioridade sobre bioma.
            PatternMatching.DifficultySearchResult result = findStructurePriorityResult(level, locationData);
            // 2) Sem estrutura válida: mantém o comportamento normal do DD (bioma/dimensão/fallback).
            if (result == null) {
                result = PatternMatching.getDifficultyResult(locationData, null, ScalingGoal.ENTITY, level);
            }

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

            String biomeId = "";
            if (result.match() != null
                    && result.match().scope() == PatternMatching.LocationData.Scope.BIOME) {
                Holder<Biome> biome = result.match().matchingBiome();
                if (biome != null) {
                    biomeId = biome.unwrapKey().map(key -> key.location().toString()).orElse("");
                }
                if (biomeId.isEmpty() && matchId != null) {
                    biomeId = matchId.toString();
                }
            }

            return new DifficultySnapshot(
                    true,
                    typeName,
                    translationKey,
                    difficulty.level(),
                    scope,
                    zoneId,
                    dimensionId,
                    biomeId);
        } catch (LinkageError | RuntimeException e) {
            if (!failureLogged) {
                failureLogged = true;
                DdMinimapHudMod.LOGGER.error(
                        "Falha ao consultar a dificuldade de área no Dungeon Difficulty; enviando estado vazio.", e);
            }
            return DifficultySnapshot.empty(dimensionId);
        }
    }

    /**
     * Procura, na ordem do config do DD e apenas entre zonas cujo match tem escopo
     * {@code STRUCTURE}, a primeira com dificuldade válida. Aplica os {@code zone_specifiers} da
     * dimensão do mesmo modo que o DD. Retorna {@code null} se não houver estrutura aplicável.
     */
    private static PatternMatching.DifficultySearchResult findStructurePriorityResult(
            ServerLevel level, PatternMatching.LocationData locationData) {
        Config config = getDungeonDifficultyConfig();
        if (config == null || config.dimensions == null) {
            return null;
        }

        for (Config.Dimension dimension : config.dimensions) {
            if (dimension == null) {
                continue;
            }
            if (!locationData.matches(dimension.world_matches)) {
                continue;
            }
            if (dimension.zones == null) {
                continue;
            }

            for (Config.Zone zone : dimension.zones) {
                if (zone == null) {
                    continue;
                }
                PatternMatching.LocationData.Match match = locationData.matches(zone.zone_matches, level);
                if (!match.matches() || match.scope() != PatternMatching.LocationData.Scope.STRUCTURE) {
                    continue;
                }
                Difficulty zoneDifficulty = resolveDifficulty(zone.difficulty);
                if (zoneDifficulty == null || !zoneDifficulty.isValid()) {
                    continue;
                }

                PatternMatching.DifficultySearchResult result =
                        new PatternMatching.DifficultySearchResult(zoneDifficulty, locationData, match);
                if (dimension.zone_specifiers != null) {
                    for (Config.Zone.TypeOverride typeOverride : dimension.zone_specifiers) {
                        if (typeOverride == null) {
                            continue;
                        }
                        PatternMatching.LocationData.Match overrideMatch =
                                locationData.matches(typeOverride.zone_matches, level);
                        if (!overrideMatch.matches()) {
                            continue;
                        }
                        result = result.withType(typeOverride.difficulty_name);
                        break;
                    }
                }
                return result;
            }
        }
        return null;
    }

    /** Mesma resolução de {@code Config.DifficultyReference} usada pelo DD (DifficultyTypes.resolved). */
    private static Difficulty resolveDifficulty(Config.DifficultyReference reference) {
        if (reference == null || reference.name == null || reference.name.isEmpty()) {
            return null;
        }
        if (DifficultyTypes.resolved == null) {
            return null;
        }
        for (Config.DifficultyType entry : DifficultyTypes.resolved) {
            if (entry == null || !reference.name.equals(entry.name)) {
                continue;
            }
            int rewardLevel = reference.reward_level != null ? reference.reward_level : reference.level;
            int entityLevel = reference.entity_level != null ? reference.entity_level : reference.level;
            return new Difficulty(entry, reference.level, entityLevel, rewardLevel);
        }
        return null;
    }

    /**
     * O config do DD é um {@code ConfigManager<Config>} do tiny-config, que vem embutido no JAR
     * do Dungeon Difficulty (não é dependência declarada deste addon). O campo
     * {@code DungeonDifficulty.config} e seu campo público {@code value} são confirmados na versão
     * 3.8.0; o acesso via reflexão evita adicionar uma dependência de compilação só por causa do
     * tipo do gerenciador.
     */
    private static Config getDungeonDifficultyConfig() {
        try {
            Object manager = DungeonDifficulty.class.getField("config").get(null);
            if (manager == null) {
                return null;
            }
            Object value = manager.getClass().getField("value").get(manager);
            return value instanceof Config ? (Config) value : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static final class PlayerState {
        private long lastCheckedTick = Long.MIN_VALUE / 2;
        private boolean forceCheck = true;
        private DifficultySnapshot lastSent = null;
    }
}
