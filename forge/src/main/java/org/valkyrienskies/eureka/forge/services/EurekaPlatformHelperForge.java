package org.valkyrienskies.eureka.forge.services;

import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.NotNull;
import org.valkyrienskies.eureka.services.EurekaPlatformHelper;

public class EurekaPlatformHelperForge implements EurekaPlatformHelper {

    @Override
    public boolean isModLoaded(@NotNull final String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public int fluidTint(@NotNull final Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getTintColor() & 0xFFFFFF;
    }
}
