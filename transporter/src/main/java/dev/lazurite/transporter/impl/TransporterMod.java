package dev.lazurite.transporter.impl;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(Transporter.MODID)
public final class TransporterMod {

    public TransporterMod(IEventBus modBus) {
        Transporter.initialize();
    }
}
