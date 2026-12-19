package com.ddminimaphud.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Pacote S → C com o snapshot atual de dificuldade do jogador.
 */
public record DifficultySyncPacket(DifficultySnapshot snapshot) {

    public DifficultySyncPacket(FriendlyByteBuf buf) {
        this(new DifficultySnapshot(
                buf.readBoolean(),
                buf.readUtf(DifficultySnapshot.MAX_TYPE_NAME),
                buf.readUtf(DifficultySnapshot.MAX_TRANSLATION_KEY),
                buf.readVarInt(),
                buf.readUtf(DifficultySnapshot.MAX_SCOPE),
                buf.readUtf(DifficultySnapshot.MAX_ZONE_ID),
                buf.readUtf(DifficultySnapshot.MAX_DIMENSION_ID),
                buf.readUtf(DifficultySnapshot.MAX_BIOME_ID)
        ));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(snapshot.active());
        buf.writeUtf(snapshot.typeName(), DifficultySnapshot.MAX_TYPE_NAME);
        buf.writeUtf(snapshot.translationKey(), DifficultySnapshot.MAX_TRANSLATION_KEY);
        buf.writeVarInt(snapshot.level());
        buf.writeUtf(snapshot.scope(), DifficultySnapshot.MAX_SCOPE);
        buf.writeUtf(snapshot.zoneId(), DifficultySnapshot.MAX_ZONE_ID);
        buf.writeUtf(snapshot.dimensionId(), DifficultySnapshot.MAX_DIMENSION_ID);
        buf.writeUtf(snapshot.biomeId(), DifficultySnapshot.MAX_BIOME_ID);
    }
}
