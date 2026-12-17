package org.valkyrienskies.eureka.ship

import com.fasterxml.jackson.annotation.JsonAutoDetect
import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import org.joml.*
import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.core.api.ships.LoadedServerShip
import org.valkyrienskies.core.api.ships.PhysShip
import org.valkyrienskies.core.api.ships.ServerShip
import org.valkyrienskies.core.api.ships.ServerTickListener
import org.valkyrienskies.core.api.ships.ShipPhysicsListener
import org.valkyrienskies.core.api.attachment.getAttachment
import org.valkyrienskies.core.api.attachment.removeAttachment
import org.valkyrienskies.core.api.util.GameTickOnly
import org.valkyrienskies.core.api.util.PhysTickOnly
import org.valkyrienskies.core.api.world.PhysLevel
import org.valkyrienskies.eureka.EurekaConfig
import org.valkyrienskies.mod.api.SeatedControllingPlayer
import org.valkyrienskies.mod.common.ValkyrienSkiesMod
import org.valkyrienskies.mod.common.util.toJOMLD
import java.util.function.Consumer
import kotlin.math.*

@JsonAutoDetect(
    fieldVisibility = JsonAutoDetect.Visibility.ANY,
    getterVisibility = JsonAutoDetect.Visibility.NONE,
    isGetterVisibility = JsonAutoDetect.Visibility.NONE,
    setterVisibility = JsonAutoDetect.Visibility.NONE
)
@JsonIgnoreProperties(ignoreUnknown = true)
class EurekaShipControl : ShipPhysicsListener, ServerTickListener {

    @OptIn(GameTickOnly::class)
    @JsonIgnore
    internal var ship: LoadedServerShip? = null

    private var extraForceLinear = 0.0
    private var extraForceAngular = 0.0

    var aligning = false
    var disassembling = false // Disassembling also affects position
    private var physConsumption = 0f
    private val anchored get() = anchorsActive > 0

    private var angleUntilAligned = 0.0
    private var positionUntilAligned = Vector3d()
    @OptIn(GameTickOnly::class)
    val canDisassemble
        get() = ship != null &&
            disassembling &&
                (abs(angleUntilAligned) < DISASSEMBLE_THRESHOLD &&
                positionUntilAligned.distanceSquared(this.ship!!.transform.positionInWorld) < 4.0 ||
                disassemblingTime > EurekaConfig.SERVER.disassemblingTimeUntilForced)
    var consumed = 0f
        private set

    private var wasCruisePressed = false
    @JsonProperty("cruise")
    var isCruising = false
    private var controlData: ControlData? = null

    @JsonIgnore
    var seatedPlayer: Player? = null

    @JsonIgnore
    var oldSpeed = 0.0

    @JsonIgnore
    var disassemblingTime = 0

    // External control (EurekaApi), submitted every game tick, swapped in onServerTick
    @JsonIgnore
    @Volatile
    private var pendingExternalControl: ControlData? = null

    @JsonIgnore
    @Volatile
    private var externalControl: ControlData? = null

    // Sum and count of this tick's requests, averaged in onServerTick so the order of the calls doesn't matter
    @JsonIgnore
    private var pendingVerticalVelocitySum = 0.0

    @JsonIgnore
    private var pendingVerticalVelocityCount = 0

    @JsonIgnore
    @Volatile
    private var verticalVelocity: Double? = null

    /**
     * Steer the ship for the current game tick. Use [org.valkyrienskies.eureka.api.EurekaApi.submitControl].
     */
    fun submitExternalControl(facing: Direction, forward: Float, left: Float, up: Float) {
        val prev = pendingExternalControl
        val f = forward.coerceIn(-1f, 1f)
        val l = left.coerceIn(-1f, 1f)
        val u = up.coerceIn(-1f, 1f)
        if (prev == null) {
            pendingExternalControl = ControlData(facing, f, l, u)
            return
        }
        // Combine multiple controllers: impulses are summed here and clamped in onServerTick, so the order of
        // the calls doesn't matter. Controllers facing another way are turned into the first one's direction.
        val (rotatedForward, rotatedLeft) = rotateImpulse(facing, prev.seatInDirection, f, l)
        prev.forwardImpulse += rotatedForward
        prev.leftImpulse += rotatedLeft
        prev.upImpulse += u
    }

    /**
     * Express a forward/left impulse given for a controller facing [from] as one for a controller facing [to].
     * Vertical facings have no forward direction, so their impulse is used as is.
     */
    private fun rotateImpulse(from: Direction, to: Direction, forward: Float, left: Float): Pair<Float, Float> {
        if (from == to || from.axis.isVertical || to.axis.isVertical) return forward to left
        // Movement in world x/z: forward along the facing, left along its counter-clockwise side
        val fromLeft = from.counterClockWise
        val x = forward * from.stepX + left * fromLeft.stepX
        val z = forward * from.stepZ + left * fromLeft.stepZ
        val toLeft = to.counterClockWise
        return (x * to.stepX + z * to.stepZ) to (x * toLeft.stepX + z * toLeft.stepZ)
    }

    /**
     * Request a vertical velocity for the current game tick. Several requests in one tick are averaged.
     * Use [org.valkyrienskies.eureka.api.EurekaApi.submitVerticalVelocity].
     */
    fun submitVerticalVelocity(velocity: Double) {
        if (!velocity.isFinite()) return
        pendingVerticalVelocitySum += velocity
        pendingVerticalVelocityCount++
    }

    private data class ControlData(
        val seatInDirection: Direction,
        var forwardImpulse: Float = 0.0f,
        var leftImpulse: Float = 0.0f,
        var upImpulse: Float = 0.0f,
        var sprintOn: Boolean = false
    ) {
        companion object {
            fun create(player: SeatedControllingPlayer): ControlData {
                return ControlData(
                    player.seatInDirection,
                    player.forwardImpulse,
                    player.leftImpulse,
                    player.upImpulse,
                    player.sprintOn
                )
            }
        }
    }

    @OptIn(PhysTickOnly::class, GameTickOnly::class, VsBeta::class)
    override fun physTick(physShip: PhysShip, physLevel: PhysLevel) {
        if (helms < 1) {
            // Enable fluid drag if all the helms have been destroyed
            physShip.doFluidDrag = true

            if (EurekaConfig.SERVER.allowFloatersAndBalloonsOnNonEurekaShips) {
                val mass = physShip.mass
                val velY = physShip.velocity.y()

                var balloonForce = getBalloonForce()
                // balloon force 100% at y 100, 0% at y 320
                // the "velY * 10" reduces bobbing by sampling the height position in the future
                balloonForce *= 1 - Math.clamp(0.0, 1.0, (physShip.transform.positionInWorld.y() + velY * 10 - EurekaConfig.SERVER.passiveBalloonMinHeight) / (EurekaConfig.SERVER.passiveBalloonMaxHeight - EurekaConfig.SERVER.passiveBalloonMinHeight))
                balloonForce = min(balloonForce, max(getIdealUpwardForce(EurekaConfig.SERVER.balloonElevationMaxSpeed, velY, mass), 0.0))
                physShip.applyWorldForce(Vector3d(0.0, balloonForce, 0.0))

                physShip.buoyantFactor = getFloaterFactor(mass)
            }

            return
        }
        // Disable fluid drag when helms are present, because it makes ships hard to drive
        physShip.doFluidDrag = EurekaConfig.SERVER.doFluidDrag

        val ship = ship ?: return
        val mass = physShip.mass
        val moiTensor = physShip.momentOfInertia
        val omega: Vector3dc = physShip.angularVelocity
        val vel: Vector3dc = physShip.velocity

        physShip.buoyantFactor = getFloaterFactor(mass)

        // region Aligning

        val invRotation = physShip.transform.shipToWorldRotation.invert(Quaterniond())
        val invRotationAxisAngle = AxisAngle4d(invRotation)
        // Floor makes a number 0 to 3, which corresponds to direction
        val alignTarget = floor((invRotationAxisAngle.angle / (PI * 0.5)) + 4.5).toInt() % 4
        angleUntilAligned = (alignTarget.toDouble() * (0.5 * PI)) - invRotationAxisAngle.angle
        if (disassembling) {
            disassemblingTime++
            val pos = ship.transform.positionInWorld
            positionUntilAligned = pos.floor(Vector3d())
            val direction = pos.sub(positionUntilAligned, Vector3d())
            physShip.applyWorldForce(direction)
        } else disassemblingTime = 0
        if ((aligning) && abs(angleUntilAligned) > ALIGN_THRESHOLD) {
            if (angleUntilAligned < 0.3 && angleUntilAligned > 0.0) angleUntilAligned = 0.3
            if (angleUntilAligned > -0.3 && angleUntilAligned < 0.0) angleUntilAligned = -0.3

            val idealOmega = Vector3d(invRotationAxisAngle.x, invRotationAxisAngle.y, invRotationAxisAngle.z)
                .mul(-angleUntilAligned)
                .mul(EurekaConfig.SERVER.stabilizationSpeed)

            val idealTorque = moiTensor.transform(idealOmega)

            physShip.applyWorldTorque(idealTorque)
        }
        // endregion

        val controllingPlayer = ship.getAttachment(SeatedControllingPlayer::class.java)
        val validPlayer = controllingPlayer != null && !anchored


        if (anchored) {
            if (isCruising) {
                isCruising = false
                showCruiseStatus()
            }

            physShip.isStatic = true
            return
        }

        stabilize(
            physShip,
            omega,
            vel,
            physShip,
            !validPlayer && !aligning,
            !validPlayer
        )

        var idealUpwardVel = Vector3d(0.0, 0.0, 0.0)

        // Read once: the game thread swaps it in onServerTick
        val external = externalControl

        if (validPlayer) {
            val player = controllingPlayer

            val currentControlData = getControlData(player)

            if (!isCruising) {
                // only take the latest control data if the player is not cruising
                controlData = currentControlData
            }

            wasCruisePressed = player.cruise
        } else if (external != null && !anchored) {
            // Controlled by a block (for example redstone), stops cruising
            controlData = external
            if (isCruising) {
                isCruising = false
            }
        } else {
            if (!isCruising) {
                // If the player isn't controlling the ship, and not cruising, reset the control data
                controlData = null
                oldSpeed = 0.0
            }
        }

        val balloonForce = getBalloonForce()
        controlData?.let { control ->
            // 0-1, how much of the ship's weight the balloons carry
            val liftFraction = min(1.0, balloonForce / (mass * -GRAVITY))
            applyPlayerControl(control, physShip, liftFraction)
            idealUpwardVel = getPlayerUpwardVel(control, mass)
        }

        // Height controllers, only when nobody asks to go up or down
        val targetVerticalVel = verticalVelocity
        if (targetVerticalVel != null && idealUpwardVel.y == 0.0) {
            idealUpwardVel = Vector3d(0.0, targetVerticalVel.coerceIn(
                -EurekaConfig.SERVER.baseImpulseDescendRate,
                EurekaConfig.SERVER.baseImpulseElevationRate + EurekaConfig.SERVER.balloonElevationMaxSpeed
            ), 0.0)
        }

        physShip.applyWorldForce(Vector3d(0.0,
            min(balloonForce, max(getIdealUpwardForce(idealUpwardVel.y(), vel.y(), mass), 0.0)) +
            // Add drag to the y-component
            vel.y() * -mass,
            0.0)
        )
        // endregion

        physShip.isStatic = anchored
    }

    private fun getBalloonForce(): Double {
        // Disable if maxBalloonsPerEngine <= 0
        if (EurekaConfig.SERVER.maxBalloonsPerEngine > 0) {
            // remove power from unpowered balloons
            return balloons * forcePerBalloon * min(
                1.0,
                // (currentTotalEnginePower * maxBalloonsPerEngine) / (enginePowerAtMaxHeat * balloonsCount)
                ( extraForceLinear * EurekaConfig.SERVER.maxBalloonsPerEngine ) / ( EurekaConfig.SERVER.enginePowerLinear * balloons )
            )
        }
        return balloons * forcePerBalloon
    }

    private fun getFloaterFactor(mass: Double): Double {
        return 1.0 + floaters * min(
            EurekaConfig.SERVER.floaterBuoyantLift / mass,
            EurekaConfig.SERVER.maxFloaterBuoyantFactor
        )
    }

    private fun getIdealUpwardForce(idealUpwardVelY: Double, velY: Double, mass: Double): Double {
        return (idealUpwardVelY - velY - (GRAVITY / EurekaConfig.SERVER.elevationSnappiness)) * mass * EurekaConfig.SERVER.elevationSnappiness
    }

    private fun getControlData(player: SeatedControllingPlayer): ControlData {

        val currentControlData = ControlData.create(player)

        if (!wasCruisePressed && player.cruise) {
            // the player pressed the cruise button
            isCruising = !isCruising
            showCruiseStatus()
        } else if (!player.cruise && isCruising &&
            (player.leftImpulse != 0.0f || player.sprintOn || player.upImpulse != 0.0f || player.forwardImpulse != 0.0f) &&
            currentControlData != controlData
        ) {
            // The player pressed another button
            isCruising = false
            showCruiseStatus()
        }

        return currentControlData
    }

    @OptIn(PhysTickOnly::class, GameTickOnly::class)
    private fun applyPlayerControl(control: ControlData, physShip: PhysShip, liftFraction: Double) {

        val ship = ship ?: return
        val transform = physShip.transform
        val aabb = ship.worldAABB
        val center = transform.positionInWorld

        // region Player controlled rotation
        val moiTensor = physShip.momentOfInertia
        val omega: Vector3dc = physShip.angularVelocity

        val largestDistance = run {
            var dist = center.distance(aabb.minX(), center.y(), aabb.minZ())
            dist = max(dist, center.distance(aabb.minX(), center.y(), aabb.maxZ()))
            dist = max(dist, center.distance(aabb.maxX(), center.y(), aabb.minZ()))
            dist = max(dist, center.distance(aabb.maxX(), center.y(), aabb.maxZ()))

            dist
        }.coerceIn(0.5, EurekaConfig.SERVER.maxSizeForTurnSpeedPenalty)

        val maxLinearAcceleration = EurekaConfig.SERVER.turnAcceleration
        val maxLinearSpeed = EurekaConfig.SERVER.turnSpeed + extraForceAngular

        // acceleration = alpha * r
        // therefore: maxAlpha = maxAcceleration / r
        val maxOmegaY = maxLinearSpeed / largestDistance
        val maxAlphaY = maxLinearAcceleration / largestDistance

        val isBelowMaxTurnSpeed = abs(omega.y()) < maxOmegaY

        val normalizedAlphaYMultiplier =
            if (isBelowMaxTurnSpeed && control.leftImpulse != 0.0f) control.leftImpulse.toDouble()
            else -omega.y().coerceIn(-1.0, 1.0)

        val idealAlphaY = normalizedAlphaYMultiplier * maxAlphaY

        physShip.applyWorldTorque(moiTensor.transform(Vector3d(0.0, idealAlphaY, 0.0)).add(getPlayerControlledBanking(control, physShip, moiTensor, -idealAlphaY)))

        physShip.applyWorldForce(getPlayerForwardVel(control, physShip, liftFraction))
    }

    @OptIn(PhysTickOnly::class)
    private fun getPlayerControlledBanking(control: ControlData, physShip: PhysShip, moiTensor: Matrix3dc, strength: Double): Vector3d {
        val rotationVector = control.seatInDirection.normal.toJOMLD()
        physShip.transform.shipToWorldRotation.transform(rotationVector)
        rotationVector.y = 0.0
        rotationVector.mul(strength * 1.5)

        physShip.transform.shipToWorldRotation.transform(
            moiTensor.transform(
                physShip.transform.shipToWorldRotation.transformInverse(rotationVector)
            )
        )

        return rotationVector
    }

    // Player controlled forward and backward thrust
    @OptIn(PhysTickOnly::class)
    private fun getPlayerForwardVel(control: ControlData, physShip: PhysShip, liftFraction: Double): Vector3d {

        val scaledMass = physShip.mass * EurekaConfig.SERVER.speedMassScale
        val vel: Vector3dc = physShip.velocity

        // region Player controlled forward and backward thrust
        val forwardVector = control.seatInDirection.normal.toJOMLD()
        physShip.transform.shipToWorldRotation.transform(forwardVector)
        forwardVector.normalize()

        val s = 1 / smoothingATanMax(
            EurekaConfig.SERVER.linearMaxMass,
            physShip.mass * EurekaConfig.SERVER.linearMassScaling + EurekaConfig.SERVER.linearBaseMass
        )

        oldSpeed = oldSpeed * (1 - s) + control.forwardImpulse.toDouble() * s // from -1 to 1.
        var speed = oldSpeed * EurekaConfig.SERVER.linearBaseSpeed

        if (extraForceLinear != 0.0) {
            // engine boost base
            var boost = max((extraForceLinear - EurekaConfig.SERVER.enginePowerLinear * EurekaConfig.SERVER.engineBoostOffset) * EurekaConfig.SERVER.engineBoost, 0.0)
            // base engine power + boost
            boost = extraForceLinear + boost + boost * boost * EurekaConfig.SERVER.engineBoostExponentialPower
            // a ship with 50% lift would allow for 50% of power for ship not touching ground.
            val required = EurekaConfig.SERVER.waterContactRequiredForNonFlyingShipEngine
            val waterFactor = if (required <= 0.0) 1.0 else min(1.0, physShip.liquidOverlap / required)
            boost *= liftFraction + (1.0 - liftFraction) * waterFactor
            boost = (boost) / scaledMass

            speed += if (speed < 0) {
                smoothingATanMax(EurekaConfig.SERVER.maxReverseSpeedFromEngines, boost * oldSpeed)
            } else {
                smoothingATanMax(EurekaConfig.SERVER.maxSpeedFromEngines, boost * oldSpeed)
            }
        }

        val playerUpDirection = physShip.transform.shipToWorldRotation.transform(Vector3d(0.0, 1.0, 0.0))
        val velOrthogonalToPlayerUp = vel.sub(playerUpDirection.mul(playerUpDirection.dot(vel)), Vector3d())

        // This is the speed that the ship is always allowed to go out, without engines
        val baseForwardVel = forwardVector.mul(speed)
        val forwardForce = baseForwardVel.sub(velOrthogonalToPlayerUp).mul(scaledMass)

        return forwardForce
    }

    // Player controlled elevation
    private fun getPlayerUpwardVel(control: ControlData, mass: Double): Vector3d {
        if (control.upImpulse != 0.0f) {

            var v =
                if (control.upImpulse < 0.0f)
                    control.upImpulse * EurekaConfig.SERVER.baseImpulseDescendRate
                else
                    control.upImpulse * (
                        EurekaConfig.SERVER.baseImpulseElevationRate +
                        // Smoothing for how the elevation scales as you approaches the balloonElevationMaxSpeed
                        smoothing(2.0, EurekaConfig.SERVER.balloonElevationMaxSpeed, (balloons * forcePerBalloon) / mass)
                    )

            return Vector3d(0.0, v, 0.0)
        }
        return Vector3d(0.0, 0.0, 0.0)
    }

    private fun showCruiseStatus() {
        val cruiseKey = if (isCruising) "hud.vs_eureka.start_cruising" else "hud.vs_eureka.stop_cruising"
        seatedPlayer?.displayClientMessage(Component.translatable(cruiseKey), true)
    }

    var powerLinear = 0.0
    var powerAngular = 0.0
    var anchors = 0 // Amount of anchors
        set(v) {
            field = v; deleteIfEmpty()
        }

    var anchorsActive = 0 // Anchors that are active
    var balloons = 0 // Amount of balloons
        set(v) {
            field = v; deleteIfEmpty()
        }

    var helms = 0 // Amount of helms
        set(v) {
            field = v; deleteIfEmpty()
        }

    var floaters = 0 // Amount of floaters * 15
        set(v) {
            field = v; deleteIfEmpty()
        }

    @OptIn(VsBeta::class, GameTickOnly::class)
    private fun deleteIfEmpty() {
        if (helms <= 0 && floaters <= 0 && anchors <= 0 && balloons <= 0) {
            ship?.removeAttachment<EurekaShipControl>()
        }
    }

    /**
     * f(x) = max - smoothing / (x + (smoothing / max))
     */
    private fun smoothing(smoothing: Double, max: Double, x: Double): Double = max - smoothing / (x + (smoothing / max))

    /**
     * g(x) = (tan^(-1)(x * smoothing)) / smoothing
     */
    private fun smoothingATan(smoothing: Double, x: Double): Double = atan(x * smoothing) / smoothing

    // limit x to max using ATan
    private fun smoothingATanMax(max: Double, x: Double): Double = smoothingATan(1 / (max * 0.638), x)

    companion object {
        @OptIn(GameTickOnly::class)
        fun getOrCreate(ship: LoadedServerShip): EurekaShipControl {
            return ship.getAttachment<EurekaShipControl>()
                ?: EurekaShipControl().also { ship.setAttachment(it) }
        }

        @OptIn(GameTickOnly::class, VsBeta::class)
        fun deferUntilLoaded(ship: ServerShip, consumer: Consumer<EurekaShipControl>){
            if(ship is LoadedServerShip) {
                consumer.accept(getOrCreate(ship))
            } else {
                ValkyrienSkiesMod.vsCore.shipLoadEvent.once(
                    { event -> event.ship.id == ship.id },
                    {event -> consumer.accept(getOrCreate(event.ship))}
                )
            }
        }

        private const val ALIGN_THRESHOLD = 0.01
        private const val DISASSEMBLE_THRESHOLD = 0.02
        private val forcePerBalloon get() = EurekaConfig.SERVER.massPerBalloon * -GRAVITY

        private const val GRAVITY = -10.0
    }

    override fun onServerTick() {
        extraForceLinear = powerLinear
        powerLinear = 0.0

        extraForceAngular = powerAngular
        powerAngular = 0.0

        consumed = physConsumption * /* should be physics ticks based*/ 0.1f
        physConsumption = 0.0f

        externalControl = pendingExternalControl?.also {
            it.forwardImpulse = it.forwardImpulse.coerceIn(-1f, 1f)
            it.leftImpulse = it.leftImpulse.coerceIn(-1f, 1f)
            it.upImpulse = it.upImpulse.coerceIn(-1f, 1f)
        }
        pendingExternalControl = null

        verticalVelocity = if (pendingVerticalVelocityCount > 0) {
            pendingVerticalVelocitySum / pendingVerticalVelocityCount
        } else {
            null
        }
        pendingVerticalVelocitySum = 0.0
        pendingVerticalVelocityCount = 0
    }
}
