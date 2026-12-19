package com.ddminimaphud.network;

/**
 * Estado de dificuldade de área de um jogador, calculado no servidor lógico.
 *
 * <p>Quando {@code active} é {@code false}, representa o "estado vazio" (jogador fora de
 * qualquer zona/dimensão com dificuldade válida) e a linha deve ser limpa no cliente.</p>
 *
 * <p>O {@code equals} gerado pelo record compara todos os campos: tipo, nível, escopo,
 * identificador da zona, dimensão, chave de tradução, bioma e o flag {@code active}. O servidor só
 * envia um novo pacote quando este registro muda.</p>
 */
public record DifficultySnapshot(
        boolean active,
        String typeName,
        String translationKey,
        int level,
        String scope,
        String zoneId,
        String dimensionId,
        String biomeId
) {
    public static final int MAX_TYPE_NAME = 128;
    public static final int MAX_TRANSLATION_KEY = 160;
    public static final int MAX_SCOPE = 32;
    public static final int MAX_ZONE_ID = 256;
    public static final int MAX_DIMENSION_ID = 256;
    public static final int MAX_BIOME_ID = 256;

    public DifficultySnapshot {
        typeName = safe(typeName);
        translationKey = safe(translationKey);
        scope = safe(scope);
        zoneId = safe(zoneId);
        dimensionId = safe(dimensionId);
        biomeId = safe(biomeId);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public static DifficultySnapshot empty(String dimensionId) {
        return new DifficultySnapshot(false, "", "", 0, "", "", dimensionId, "");
    }
}
