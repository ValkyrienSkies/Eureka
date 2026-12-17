package org.valkyrienskies.eureka.fabric.services;

import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.NotNull;
import org.valkyrienskies.eureka.services.EurekaPlatformHelper;

public class EurekaPlatformHelperFabric implements EurekaPlatformHelper {

    @Override
    public boolean isModLoaded(@NotNull final String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public int fluidTint(@NotNull final Fluid fluid) {
        return FluidVariantRendering.getColor(FluidVariant.of(fluid)) & 0xFFFFFF;
    }
}
