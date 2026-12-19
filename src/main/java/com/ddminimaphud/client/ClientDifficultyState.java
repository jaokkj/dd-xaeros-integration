package com.ddminimaphud.client;

import com.ddminimaphud.network.DifficultySnapshot;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Estado de dificuldade no cliente. A linha já formatada fica em cache para que o callback de
 * renderização do Xaero apenas a leia (sem consultar o servidor nem recalcular por frame).
 *
 * <p>Formato da única linha do Info Display ({@code ddminimaphud_difficulty}):</p>
 * <ul>
 *   <li>escopo {@code BIOME}: {@code <nome localizado do bioma> — <Nível/Level> <nível>}
 *       (ex.: {@code Planície — Nível 4});</li>
 *   <li>escopo {@code STRUCTURE}: {@code <tipo de dificuldade do DD> — <Nível/Level> <nível>}
 *       (ex.: {@code Dungeon — Nível 4});</li>
 *   <li>dimensão/outros: mantém o rótulo do tipo de dificuldade do DD.</li>
 * </ul>
 */
public final class ClientDifficultyState {
    private static volatile DifficultySnapshot snapshot = null;
    private static volatile Component line = null;

    private ClientDifficultyState() {
    }

    public static void update(DifficultySnapshot newSnapshot) {
        snapshot = newSnapshot;
        line = (newSnapshot != null && newSnapshot.active()) ? buildLine(newSnapshot) : null;
    }

    public static void clear() {
        snapshot = null;
        line = null;
    }

    public static Component getLine() {
        return line;
    }

    public static DifficultySnapshot getSnapshot() {
        return snapshot;
    }

    private static Component buildLine(DifficultySnapshot s) {
        Component primary;
        if ("BIOME".equals(s.scope()) && !s.biomeId().isEmpty()) {
            primary = resolveBiomeLabel(s.biomeId());
        } else {
            primary = resolveTypeLabel(s.translationKey(), s.typeName());
        }
        return Component.translatable("gui.ddminimaphud.difficulty", primary, Integer.toString(s.level()));
    }

    /**
     * Usa a tradução do tipo do Dungeon Difficulty (via chave fornecida por
     * {@code Difficulty.typeTranslationKey()}) quando ela existe no idioma do cliente; caso
     * contrário, gera um nome legível a partir de {@code difficulty.type().name}.
     */
    private static Component resolveTypeLabel(String translationKey, String typeName) {
        if (translationKey != null && !translationKey.isEmpty() && I18n.exists(translationKey)) {
            return Component.translatable(translationKey);
        }
        return Component.literal(humanize(typeName));
    }

    /**
     * Traduz o bioma com os dados de idioma do Minecraft: chave
     * {@code biome.<namespace>.<path>} (ex.: {@code biome.minecraft.plains} → "Planície"/"Plains").
     * Se a chave não existir (ex.: bioma de mod sem tradução), usa um nome legível derivado apenas
     * do path do identificador, nunca o identificador cru {@code namespace:path}.
     */
    private static Component resolveBiomeLabel(String biomeId) {
        String translationKey = "biome." + biomeId.replace(':', '.');
        if (I18n.exists(translationKey)) {
            return Component.translatable(translationKey);
        }
        return Component.literal(humanizeBiomePath(biomeId));
    }

    static String humanize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "?";
        }
        String[] words = raw.replace('_', ' ').replace('-', ' ').trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                result.append(word.substring(1));
            }
        }
        return result.toString();
    }

    static String humanizeBiomePath(String biomeId) {
        if (biomeId == null || biomeId.isBlank()) {
            return "?";
        }
        String path = biomeId;
        int colon = path.indexOf(':');
        if (colon >= 0 && colon + 1 < path.length()) {
            path = path.substring(colon + 1);
        }
        String[] words = path.replace('_', ' ').replace('-', ' ').replace('/', ' ').trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                result.append(word.substring(1));
            }
        }
        return result.length() == 0 ? "?" : result.toString();
    }
}
