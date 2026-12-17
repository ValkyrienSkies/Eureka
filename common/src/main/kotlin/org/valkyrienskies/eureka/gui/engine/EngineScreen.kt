package org.valkyrienskies.eureka.gui.engine

import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.FluidTags
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.material.Fluid
import net.minecraft.world.level.material.Fluids
import org.valkyrienskies.eureka.EurekaMod
import org.valkyrienskies.eureka.services.EurekaPlatformHelper
import kotlin.math.max

class EngineScreen(handler: EngineScreenMenu, playerInventory: Inventory, text: Component) :
    AbstractContainerScreen<EngineScreenMenu>(handler, playerInventory, text) {

    // The texture is 512 so every coord is 2 pixels big
    override fun renderBg(guiGraphics: GuiGraphics, partialTicks: Float, mouseX: Int, mouseY: Int) {
        RenderSystem.setShader { GameRenderer.getPositionTexShader() }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f)
        RenderSystem.setShaderTexture(0, TEXTURE)
        val xP = (width - imageWidth) / 2
        val yP = (height - imageHeight) / 2

        menu as EngineScreenMenu

        guiGraphics.pose().pushPose()
        // This matrix magic is bcs the texture is 512x512 and is 256x256 mc classic (mojank)
        guiGraphics.pose().translate(xP.toDouble(), yP.toDouble(), 0.0)
        guiGraphics.pose().scale(2f, 2f, 2F)

        // Draw the container background
        val (containerX, containerY) = if (menu.heatLevel > 1)
            Pair(HEATED_CONTAINER_X, HEATED_CONTAINER_Y)
        else
            Pair(CONTAINER_X, CONTAINER_Y)

        guiGraphics.blit(TEXTURE, FIRE_HOLE_X, FIRE_HOLE_Y, containerX, containerY, FIRE_HOLE_WIDTH, FIRE_HOLE_HEIGHT)

        // region COALS
        // Draw the coal
        if (menu.fuelLeft > 0) {
            val fill = (menu.fuelLeft.toFloat() / max(menu.fuelTotal, menu.fuelLeft).toFloat()).coerceIn(0f, 1f)
            val t = COAL_MULTI_MAX - fill * COAL_MULTI_MAX
            fun coal(xC: Int, yC: Int, heightC: Int, mult: Float) {
                val drop = (t * mult).toInt()
                val calcY = FIRE_HOLE_HEIGHT - heightC + drop
                guiGraphics.blit(TEXTURE, FIRE_HOLE_X, FIRE_HOLE_Y + calcY, xC, yC, COAL_WIDTH, heightC)
            }

            coal(COAL_4_X, COAL_4_Y, COAL_4_HEIGHT, COAL_4_MULT)
            coal(COAL_3_X, COAL_3_Y, COAL_3_HEIGHT, COAL_3_MULT)
            coal(COAL_2_X, COAL_2_Y, COAL_2_HEIGHT, COAL_2_MULT)
            coal(COAL_1_X, COAL_1_Y, COAL_1_HEIGHT, COAL_1_MULT)
        }
        // endregion

        // Draw the glass background
        val (glassX, glassY) = if (menu.heatLevel > 3)
            Pair(HEATED_GLASS_X, HEATED_GLASS_Y)
        else
            Pair(GLASS_X, GLASS_Y)

        guiGraphics.blit(TEXTURE, FIRE_HOLE_X, FIRE_HOLE_Y, glassX, glassY, FIRE_HOLE_WIDTH, FIRE_HOLE_HEIGHT)

        // Draw the inventory
        guiGraphics.blit(TEXTURE, 0, 0, 0, 0, imageWidth / 2, imageHeight / 2)
        guiGraphics.pose().popPose()

        // Gauges for the tanks of addon engines (like a steam engine's water)
        gauges().forEach { gauge -> drawGauge(guiGraphics, xP + gauge.x, yP + GAUGE_Y, gauge) }
    }

    private class Gauge(val x: Int, val fluid: Fluid, val amount: Int, val capacity: Int)

    private fun gauges(): List<Gauge> = buildList {
        if (menu.leftTankCapacity > 0) add(
            Gauge(LEFT_GAUGE_X, BuiltInRegistries.FLUID.byId(menu.leftTankFluid), menu.leftTankAmount, menu.leftTankCapacity)
        )
        if (menu.rightTankCapacity > 0) add(
            Gauge(RIGHT_GAUGE_X, BuiltInRegistries.FLUID.byId(menu.rightTankFluid), menu.rightTankAmount, menu.rightTankCapacity)
        )
    }

    private fun drawGauge(guiGraphics: GuiGraphics, x: Int, y: Int, gauge: Gauge) {
        // Frame and background
        guiGraphics.fill(x - 1, y - 1, x + GAUGE_WIDTH + 1, y + GAUGE_HEIGHT + 1, 0xFF8B8B8B.toInt())
        guiGraphics.fill(x, y, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, 0xFF1E1E1E.toInt())

        val level = if (gauge.capacity > 0 && gauge.fluid != Fluids.EMPTY)
            (gauge.amount.toLong() * GAUGE_HEIGHT / gauge.capacity).toInt().coerceIn(0, GAUGE_HEIGHT) else 0
        if (level > 0) {
            val top = y + GAUGE_HEIGHT - level
            val state = gauge.fluid.defaultFluidState().createLegacyBlock()
            if (state.isAir) {
                guiGraphics.fill(x, top, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, 0xFF3F76E4.toInt())
            } else {
                val sprite = minecraft!!.blockRenderer.blockModelShaper.getParticleIcon(state)
                val tint = fluidTint(gauge.fluid)
                guiGraphics.enableScissor(x, top, x + GAUGE_WIDTH, y + GAUGE_HEIGHT)
                var tileY = y + GAUGE_HEIGHT - 16
                while (tileY + 16 > top) {
                    guiGraphics.blit(
                        x, tileY, 0, 16, 16, sprite,
                        (tint shr 16 and 0xFF) / 255f, (tint shr 8 and 0xFF) / 255f, (tint and 0xFF) / 255f, 1f
                    )
                    tileY -= 16
                }
                guiGraphics.disableScissor()
            }
        }

        // Marks every quarter
        for (i in 1..3) {
            val markY = y + GAUGE_HEIGHT * i / 4
            guiGraphics.fill(x, markY, x + GAUGE_WIDTH / 2, markY + 1, 0xAA000000.toInt())
        }
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)

        val xP = (width - imageWidth) / 2
        val yP = (height - imageHeight) / 2
        val hovered = gauges().firstOrNull { gauge ->
            mouseX >= xP + gauge.x - 1 && mouseX < xP + gauge.x + GAUGE_WIDTH + 1 &&
                mouseY >= yP + GAUGE_Y - 1 && mouseY < yP + GAUGE_Y + GAUGE_HEIGHT + 1
        } ?: return

        // Gauges only show for addon engines with tanks: the addons define the gui.vs_eureka.tank_* lang keys
        val lines = mutableListOf<Component>()
        if (hovered.fluid == Fluids.EMPTY || hovered.amount <= 0) {
            lines.add(Component.translatable("gui.vs_eureka.tank_empty"))
        } else {
            lines.add(fluidName(hovered.fluid))
        }
        lines.add(Component.translatable("gui.vs_eureka.tank_amount", hovered.amount, hovered.capacity))
        guiGraphics.renderComponentTooltip(font, lines, mouseX, mouseY)
    }

    /**
     * The fluid's own tint (water is gray in the texture). Without a world some loaders give water no tint,
     * so it falls back to the default water colour.
     */
    private fun fluidTint(fluid: Fluid): Int {
        val tint = EurekaPlatformHelper.INSTANCE.fluidTint(fluid)
        return if (tint == 0xFFFFFF && fluid.`is`(FluidTags.WATER)) DEFAULT_WATER_TINT else tint
    }

    private fun fluidName(fluid: Fluid): Component {
        val block = fluid.defaultFluidState().createLegacyBlock().block
        if (block != Blocks.AIR) return block.name
        val id = BuiltInRegistries.FLUID.getKey(fluid)
        return Component.translatable("fluid.${id.namespace}.${id.path}")
    }

    override fun renderLabels(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int) {
        // super.renderLabels(poseStack, mouseX, mouseY)
    }

    companion object { // TEXTURE DATA
        internal val TEXTURE = ResourceLocation(EurekaMod.MOD_ID, "textures/gui/engine.png")

        private const val DEFAULT_WATER_TINT = 0x3F76E4

        // Tank gauges, in GUI pixels (not texture coords), inside the fire hole
        private const val GAUGE_WIDTH = 10
        private const val GAUGE_HEIGHT = 56
        private const val GAUGE_Y = 14
        private const val LEFT_GAUGE_X = 16
        private const val RIGHT_GAUGE_X = 176 - 16 - GAUGE_WIDTH

        private const val FIRE_HOLE_X = 10 / 2
        private const val FIRE_HOLE_Y = 8 / 2

        private const val FIRE_HOLE_WIDTH = 156 / 2
        private const val FIRE_HOLE_HEIGHT = 68 / 2

        private const val HEATED_GLASS_X = 10 / 2
        private const val HEATED_GLASS_Y = 172 / 2
        private const val GLASS_X = 10 / 2
        private const val GLASS_Y = 244 / 2

        private const val HEATED_CONTAINER_X = 10 / 2
        private const val HEATED_CONTAINER_Y = 390 / 2
        private const val CONTAINER_X = 10 / 2
        private const val CONTAINER_Y = 318 / 2

        // TODO fill in actual pixel coords
        private const val COAL_4_X = 184 / 2
        private const val COAL_4_Y = 18 / 2
        private const val COAL_3_X = 184 / 2
        private const val COAL_3_Y = 80 / 2
        private const val COAL_2_X = 184 / 2
        private const val COAL_2_Y = 128 / 2
        private const val COAL_1_X = 184 / 2
        private const val COAL_1_Y = 166 / 2
        private const val COAL_WIDTH = 158 / 2
        private const val COAL_4_HEIGHT = 60 / 2
        private const val COAL_3_HEIGHT = 44 / 2
        private const val COAL_2_HEIGHT = 34 / 2
        private const val COAL_1_HEIGHT = 26 / 2

        private const val COAL_MULTI_MAX = COAL_1_HEIGHT.toFloat()
        private const val COAL_4_MULT = COAL_4_HEIGHT.toFloat() / COAL_MULTI_MAX
        private const val COAL_3_MULT = COAL_3_HEIGHT.toFloat() / COAL_MULTI_MAX
        private const val COAL_2_MULT = COAL_2_HEIGHT.toFloat() / COAL_MULTI_MAX
        private const val COAL_1_MULT = 1f
    }
}
