package org.valkyrienskies.eureka

import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.eureka.compat.ponder.EurekaPonder
import org.valkyrienskies.eureka.services.EurekaPlatformHelper
import org.valkyrienskies.eureka.ship.EurekaShipControl
import org.valkyrienskies.mod.common.ValkyrienSkiesMod

object EurekaMod {
    const val MOD_ID = "vs_eureka"

    @OptIn(VsBeta::class)
    @JvmStatic
    fun init() {
        EurekaBlocks.register()
        EurekaBlockEntities.register()
        EurekaItems.register()
        EurekaScreens.register()
        EurekaEntities.register()
        EurekaWeights.register()
        ValkyrienSkiesMod.vsCore.registerAttachment(EurekaShipControl::class.java)
    }

    @JvmStatic
    fun initClient() {
        EurekaClientScreens.register()
        // Ponder comes with Create; the scenes class is only loaded when it is installed
        if (EurekaPlatformHelper.INSTANCE.isModLoaded("ponder")) {
            EurekaPonder.register()
        }
    }
}
