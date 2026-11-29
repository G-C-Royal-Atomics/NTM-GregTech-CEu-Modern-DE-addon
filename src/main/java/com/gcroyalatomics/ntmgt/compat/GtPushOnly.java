package com.gcroyalatomics.ntmgt.compat;

import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamBoilerMachine;
import com.gregtechceu.gtceu.common.machine.electric.PumpMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.CokeOvenHatch;
import com.gregtechceu.gtceu.common.machine.multiblock.part.DualHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.TankValvePartMachine;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * GT's rule for fluids: a machine, tank or pipe gives its fluid away only by pushing it (auto-output side, pipes),
 * nothing pulls from it. NTM's duct network pulls from every foreign tank it touches, so a GT super tank without
 * an output side emptied into an NTM duct. NTM ducts have no fluid handler of their own for GT to push into, so a
 * duct takes from a GT block only where GT would push: a GT pipe, a machine/tank/drum on its enabled fluid output
 * side facing the duct, or a machine that pushes without that setting (steam boilers: every side but front and
 * bottom; output hatches: front; pumps: output side; multiblock tank valves facing down). Filling GT blocks from
 * ducts is not changed.
 */
public final class GtPushOnly {
    private GtPushOnly() {}

    public static boolean isGt(@Nullable BlockEntity be) {
        return be != null && be.getClass().getName().startsWith("com.gregtechceu.gtceu.");
    }

    /** May an NTM duct on {@code side} of this block take fluid from it? */
    public static boolean ductMayTake(@Nullable BlockEntity be, @Nullable Direction side) {
        if (!isGt(be)) return true;
        if (!com.gcroyalatomics.ntmgt.NtmGtConfig.on(com.gcroyalatomics.ntmgt.NtmGtConfig.DUCTS_OUTPUT_SIDE_ONLY)) return true;
        if (be instanceof com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity<?, ?>) return true;
        var machine = com.gregtechceu.gtceu.api.machine.MetaMachine.getMachine(be.getLevel(), be.getBlockPos());
        if (machine == null || side == null) return false;
        if (machine instanceof SteamBoilerMachine) return side != machine.getFrontFacing() && side != Direction.DOWN;
        // an input hatch's tank gives nothing out anyway
        if (machine instanceof FluidHatchPartMachine || machine instanceof DualHatchPartMachine)
            return ((TieredIOPartMachine) machine).isWorkingEnabled() && side == machine.getFrontFacing();
        if (machine instanceof CokeOvenHatch) return side == machine.getFrontFacing();
        if (machine instanceof TankValvePartMachine)
            return side == Direction.DOWN && machine.getFrontFacing() == Direction.DOWN;
        var out = machine.getTrait(com.gregtechceu.gtceu.common.machine.trait.AutoOutputTrait.class);
        return out != null && (out.isAutoOutputFluids() || machine instanceof PumpMachine)
                && out.getFluidOutputDirection() == side;
    }

    /** Added to NTM's duct-network face cache (FluidNetwork$FaceCache) by a mixin. */
    public interface Face {
        boolean ntmgt$noPull();
    }
}
