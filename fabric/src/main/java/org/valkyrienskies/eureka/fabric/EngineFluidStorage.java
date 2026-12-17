package org.valkyrienskies.eureka.fabric;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.NotNull;
import org.valkyrienskies.eureka.blockentity.EngineBlockEntity;
import org.valkyrienskies.eureka.fluid.EngineTank;

/**
 * Lets pipes fill the tanks of Eureka engines (and engines of addons extending {@link EngineBlockEntity}).
 */
public final class EngineFluidStorage {
    private static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;

    private EngineFluidStorage() {
    }

    public static void register() {
        FluidStorage.SIDED.registerFallback((level, pos, state, blockEntity, side) -> {
            if (!(blockEntity instanceof EngineBlockEntity engine)) {
                return null;
            }
            // Liquid fuel is burned straight away, the engine's own tanks (like water) come after
            final List<Storage<FluidVariant>> parts = new ArrayList<>();
            parts.add(new FuelIntake(engine));
            for (final EngineTank tank : engine.getTanks()) {
                parts.add(new Tank(tank));
            }
            return new CombinedStorage<>(parts);
        });
    }

    /**
     * Insert only, transactional storage that turns liquid fuel into the engine's burn time (1 mB = 81 droplets).
     */
    private static final class FuelIntake extends SnapshotParticipant<EngineBlockEntity.FuelSnapshot>
            implements InsertionOnlyStorage<FluidVariant> {
        private final EngineBlockEntity engine;

        private FuelIntake(final EngineBlockEntity engine) {
            this.engine = engine;
        }

        @Override
        public long insert(final FluidVariant resource, final long maxAmount, final TransactionContext transaction) {
            if (resource.isBlank() || resource.hasNbt()) {
                return 0;
            }
            final int mb = (int) Math.min(maxAmount / DROPLETS_PER_MB, Integer.MAX_VALUE);
            final int canTake = engine.insertFluidFuel(resource.getFluid(), mb, true);
            if (canTake <= 0) {
                return 0;
            }
            updateSnapshots(transaction);
            engine.insertFluidFuel(resource.getFluid(), canTake, false);
            return canTake * DROPLETS_PER_MB;
        }

        @Override
        public @NotNull Iterator<StorageView<FluidVariant>> iterator() {
            return Collections.emptyIterator();
        }

        @Override
        protected EngineBlockEntity.FuelSnapshot createSnapshot() {
            return engine.fuelSnapshot();
        }

        @Override
        protected void readSnapshot(final EngineBlockEntity.FuelSnapshot snapshot) {
            engine.restoreFuelSnapshot(snapshot);
        }
    }

    /**
     * Insert only, transactional storage over one tank (1 mB = 81 droplets).
     */
    private static final class Tank extends SnapshotParticipant<Tank.State>
            implements InsertionOnlyStorage<FluidVariant> {
        private record State(Fluid fluid, int amount) {
        }

        private final EngineTank tank;

        private Tank(final EngineTank tank) {
            this.tank = tank;
        }

        @Override
        public long insert(final FluidVariant resource, final long maxAmount, final TransactionContext transaction) {
            if (resource.isBlank() || resource.hasNbt()) {
                return 0;
            }
            final int mb = (int) Math.min(maxAmount / DROPLETS_PER_MB, Integer.MAX_VALUE);
            final int canFill = tank.fill(resource.getFluid(), mb, true);
            if (canFill <= 0) {
                return 0;
            }
            updateSnapshots(transaction);
            tank.fill(resource.getFluid(), canFill, false);
            return canFill * DROPLETS_PER_MB;
        }

        @Override
        public @NotNull Iterator<StorageView<FluidVariant>> iterator() {
            return Collections.emptyIterator();
        }

        @Override
        protected State createSnapshot() {
            return new State(tank.getFluid(), tank.getAmount());
        }

        @Override
        protected void readSnapshot(final State snapshot) {
            tank.setState(snapshot.fluid(), snapshot.amount());
        }
    }
}
