package com.oliver.erydonthemelios;

import com.oliver.erydonthemelios.options.Options;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Keep static block and matching item registration on the ordered registry thread. */
@Mod(ErydonThemelios.MOD_ID)
public final class ThemeliosNeoForge {
    public ThemeliosNeoForge(IEventBus bus, ModContainer container) {
        bus.addListener((RegisterEvent event) -> {
            if (!Registries.BLOCK.equals(event.getRegistryKey())) return;
            new Options().onInitialize();
            new ErydonThemelios().onInitialize();
            if (FMLEnvironment.dist == Dist.CLIENT) Client.initialize(container);
        });
    }

    // The dedicated server never resolves screens or renderer classes.
    private static final class Client {
        static void initialize(ModContainer container) {
            container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                    new com.oliver.erydonthemelios.client.config.ThemeliosModMenuIntegration());
            new com.oliver.erydonthemelios.options.OptionsClient().onInitializeClient();
            new ErydonThemeliosClient().onInitializeClient();
        }
    }
}
