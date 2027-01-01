package com.oliver.erydonthemelios.client.config;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

public final class ThemeliosModMenuIntegration implements IConfigScreenFactory {
    @Override
    public Screen createScreen(ModContainer container, Screen parent) {
        return new ThemeliosConfigScreen(parent);
    }
}
