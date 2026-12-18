package com.ddminimaphud;

import com.ddminimaphud.client.ClientSetup;
import com.ddminimaphud.network.NetworkHandler;
import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Ponto de entrada do mod.
 *
 * <p>O canal de rede é registrado em ambos os lados. As classes de cliente (que referenciam
 * Xaero e APIs de renderização) só são carregadas quando o lado físico é o cliente.</p>
 */
@Mod(DdMinimapHudMod.MODID)
public final class DdMinimapHudMod {
    public static final String MODID = "ddminimaphud";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DdMinimapHudMod() {
        NetworkHandler.register();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientSetup.register();
        }
    }
}
