package com.ddminimaphud.client;

import com.ddminimaphud.DdMinimapHudMod;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import xaero.common.HudMod;
import xaero.hud.minimap.Minimap;
import xaero.hud.minimap.info.InfoDisplay;
import xaero.hud.minimap.info.InfoDisplayManager;
import xaero.hud.minimap.info.render.compile.InfoDisplayOnCompile;
import xaero.hud.minimap.info.widget.InfoDisplayCommonWidgetFactories;
import xaero.lib.common.config.option.value.io.serialization.BuiltInConfigValueIOCodecs;

/**
 * Integração com o sistema interno de Info Displays do Xaero's Minimap 26.6.0 (Forge 1.20.1).
 *
 * <p>Estas classes NÃO fazem parte de uma API pública estável do Xaero; a integração está presa
 * à versão 26.6.0 e é desativada com segurança se o Xaero não estiver presente, se a versão for
 * diferente ou se qualquer erro de linkagem/registro ocorrer.</p>
 */
public final class XaeroInfoDisplayIntegration {
    public static final String DISPLAY_ID = "ddminimaphud_difficulty";
    private static final String XAEROMINIMAP_MODID = "xaerominimap";
    private static final String TARGET_XAERO_VERSION = "26.6.0";

    private enum State {
        NOT_TRIED,
        REGISTERED,
        DISABLED
    }

    private static State state = State.NOT_TRIED;

    private XaeroInfoDisplayIntegration() {
    }

    /**
     * Idempotente: tenta registrar o InfoDisplay até conseguir ou até decidir desativá-lo.
     * Deve ser chamado apenas no lado cliente.
     */
    public static void tryRegister() {
        if (state != State.NOT_TRIED) {
            return;
        }

        if (!ModList.get().isLoaded(XAEROMINIMAP_MODID)) {
            state = State.DISABLED;
            DdMinimapHudMod.LOGGER.info(
                    "Xaero's Minimap não detectado; a linha de dificuldade junto ao minimapa foi desativada.");
            return;
        }

        String version = ModList.get().getModContainerById(XAEROMINIMAP_MODID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("");
        if (!TARGET_XAERO_VERSION.equals(version)) {
            state = State.DISABLED;
            DdMinimapHudMod.LOGGER.warn(
                    "Xaero's Minimap {} detectado, mas esta integração foi feita para a versão {}; "
                            + "a linha de dificuldade junto ao minimapa foi desativada.",
                    version, TARGET_XAERO_VERSION);
            return;
        }

        try {
            HudMod hudMod = HudMod.INSTANCE;
            if (hudMod == null) {
                return; // Xaero ainda não terminou de carregar; tenta novamente no próximo tick
            }
            Minimap minimap = hudMod.getMinimap();
            if (minimap == null) {
                return; // idem
            }

            InfoDisplayManager manager = minimap.getInfoDisplays().getManager();
            if (manager.get(DISPLAY_ID) != null) {
                state = State.REGISTERED;
                return;
            }

            InfoDisplay<Boolean> display = InfoDisplay.Builder.<Boolean>begin()
                    .setId(DISPLAY_ID)
                    .setName(Component.translatable("gui.ddminimaphud.info_display_name"))
                    .setDefaultState(Boolean.TRUE)
                    .setCodec(BuiltInConfigValueIOCodecs.BOOLEAN)
                    .setWidgetFactory(InfoDisplayCommonWidgetFactories.OFF_ON)
                    .setCompiler(compiler())
                    .build();

            manager.add(display);
            // Se o Xaero já aplicou o config local antes do nosso add, a ordem exibida só inclui
            // o novo id depois de reaplicar. Também cria a entrada padrão se ainda não existir.
            manager.applyLocalConfig();
            state = State.REGISTERED;
            DdMinimapHudMod.LOGGER.info("InfoDisplay '{}' registrado no Xaero's Minimap.", DISPLAY_ID);
        } catch (Throwable t) {
            state = State.DISABLED;
            DdMinimapHudMod.LOGGER.warn(
                    "Não foi possível registrar o InfoDisplay no Xaero's Minimap; a linha de dificuldade "
                            + "junto ao minimapa foi desativada.", t);
        }
    }

    private static InfoDisplayOnCompile<Boolean> compiler() {
        return (display, compiler, session, availableWidth, playerPos) -> {
            if (!Boolean.TRUE.equals(display.getEffectiveState())) {
                return;
            }
            Component line = ClientDifficultyState.getLine();
            if (line != null) {
                compiler.addLine(line);
            }
        };
    }
}
