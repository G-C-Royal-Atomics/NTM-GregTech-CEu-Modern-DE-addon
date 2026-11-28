package com.gcroyalatomics.ntmgt.arc;

import com.gcroyalatomics.ntmgt.NtmGtConfig;
import com.hbm.api.energymk2.ItemEnergyTransfer;
import com.hbm.blockentity.machine.BlockEntityMachineArcFurnace;
import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.recipes.ArcFurnaceRecipe;
import com.hbm.inventory.recipes.ArcFurnaceRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemArcElectrode;
import com.hbm.items.machine.upgrade.UpgradeType;
import com.hbm.util.CrucibleUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The large arc furnace's liquid mode with ntmgt's changes:
 * <ul>
 * <li>it melts the next batch while metal is still in the bath (NTM: only into an empty bath); a batch that does not
 * fit keeps the progress bar full and waits for room, as NTM's crucible does;</li>
 * <li>the bath is poured out continuously, not only while the lid is up;</li>
 * <li>with an alloy template ({@link ArcAlloyRecipe}) the bath is shared between the inputs in the recipe's
 * proportions (items of a full input are refused, so a hopper cannot fill it with one metal), the inputs become the
 * alloy once the electrodes' heat is enough, and only the alloy is poured; the rest stays until the template is
 * taken out.</li>
 * </ul>
 * NTM's own liquid-mode tick is replaced only while this applies (melting.arcFurnace.alwaysMelt or a template);
 * the solid mode is NTM's.
 */
public final class ArcAlloys {
    private static final int SLOT_ELECTRODE_LAST = 2, SLOT_BATTERY = 3, SLOT_UPGRADE = 4;
    private static final int GRID_START = BlockEntityMachineArcFurnace.SLOT_GRID_START;
    private static final int GRID_END = BlockEntityMachineArcFurnace.SLOT_GRID_END;
    private static final int QUEUE_START = 25, QUEUE_END = 29;
    private static final int MAX = BlockEntityMachineArcFurnace.MAX_LIQUID;

    private ArcAlloys() {}

    // ---------------------------------------------------------------- state

    public static @Nullable ArcAlloyRecipe template(BlockEntityMachineArcFurnace be) {
        if (!NtmGtConfig.on(NtmGtConfig.ARC_ALLOYS)) return null;
        String name = ((ArcFurnaceAccess) be).ntmgt$alloy();
        return name.isEmpty() ? null : ArcAlloyRecipes.INSTANCE.getRecipe(name);
    }

    /** Whether ntmgt runs this furnace's tick instead of NTM. */
    public static boolean takesOver(BlockEntityMachineArcFurnace be) {
        return be.liquidMode && (NtmGtConfig.on(NtmGtConfig.ARC_ALWAYS_MELT) || template(be) != null);
    }

    /** The electrodes' heat in kelvin: each fresh or used electrode adds its type's heat (settings). */
    public static int heat(BlockEntityMachineArcFurnace be) {
        int sum = 0;
        for (int i = 0; i <= SLOT_ELECTRODE_LAST; i++)
            if (be.getItem(i).getItem() instanceof ItemArcElectrode e) sum += heatOf(e.type);
        return sum;
    }

    public static int heatOf(ItemArcElectrode.EnumElectrodeType type) {
        return switch (type) {
            case GRAPHITE -> NtmGtConfig.get(NtmGtConfig.HEAT_GRAPHITE);
            case LANTHANIUM -> NtmGtConfig.get(NtmGtConfig.HEAT_LANTHANIUM);
            case DESH -> NtmGtConfig.get(NtmGtConfig.HEAT_DESH);
            case SATURNITE -> NtmGtConfig.get(NtmGtConfig.HEAT_SATURNITE);
        };
    }

    /** The part of the bath an input of the template may fill. */
    public static int share(ArcAlloyRecipe r, NTMMaterial mat) {
        int sum = r.inputSum();
        return sum <= 0 ? 0 : (int) ((long) MAX * r.inputOf(mat) / sum);
    }

    static int inBath(BlockEntityMachineArcFurnace be, NTMMaterial mat) {
        int sum = 0;
        for (MaterialStack m : be.liquids) if (m.material == mat) sum += m.amount;
        return sum;
    }

    static MaterialStack @Nullable [] melt(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ArcFurnaceRecipe r = ArcFurnaceRecipes.INSTANCE.getOutput(stack, true);
        MaterialStack[] out = r == null ? null : r.fluidOutput();
        return out == null || out.length == 0 ? null : out;
    }

    /** All the item melts into is an input of the template. */
    static boolean ofTemplate(MaterialStack[] melt, ArcAlloyRecipe r) {
        for (MaterialStack m : melt) if (r.inputOf(m.material) <= 0) return false;
        return true;
    }

    // ---------------------------------------------------------------- input limits

    /**
     * How many of this item the furnace still takes in (grid and queue) under a template: 0 if it melts into
     * something else or one of its metals already has its share in the bath, grid and queue.
     */
    public static long admits(BlockEntityMachineArcFurnace be, ItemStack stack, long amount) {
        ArcAlloyRecipe r = template(be);
        if (r == null || !be.liquidMode || stack.getItem() instanceof ItemArcElectrode) return amount;
        MaterialStack[] melt = melt(stack);
        if (melt == null) return amount; // NTM refuses it anyway
        if (!ofTemplate(melt, r)) return 0;
        Map<NTMMaterial, Long> pending = pending(be);
        long max = amount;
        for (MaterialStack m : melt) {
            long room = share(r, m.material) - pending.getOrDefault(m.material, 0L);
            if (room <= 0) return 0;
            max = Math.min(max, (room + m.amount - 1) / m.amount);
        }
        return max;
    }

    /** Metal in the bath plus what the grid and queue will melt into. */
    private static Map<NTMMaterial, Long> pending(BlockEntityMachineArcFurnace be) {
        Map<NTMMaterial, Long> sum = new IdentityHashMap<>();
        for (MaterialStack m : be.liquids) sum.merge(m.material, (long) m.amount, Long::sum);
        for (int i = GRID_START; i <= QUEUE_END; i++) {
            ItemStack stack = be.getItem(i);
            MaterialStack[] melt = melt(stack);
            if (melt == null) continue;
            for (MaterialStack m : melt) sum.merge(m.material, (long) m.amount * stack.getCount(), Long::sum);
        }
        return sum;
    }

    // ---------------------------------------------------------------- tick

    /** NTM's tickServer for the liquid mode, see the class comment for what differs. */
    public static void tick(BlockEntityMachineArcFurnace be) {
        ArcFurnaceAccess access = (ArcFurnaceAccess) be;
        Level level = be.getLevel();
        if (level == null) return;
        be.prevLid = be.lid;
        access.ntmgt$setPour(-1, 0F);

        access.ntmgt$upgrades().scan(be, SLOT_UPGRADE, SLOT_UPGRADE);
        be.upgrade = access.ntmgt$upgrades().getLevel(UpgradeType.SPEED);

        long priorPower = be.power;
        float priorProgress = be.progress, priorLid = be.lid;
        int priorDelay = be.delay;
        be.power += ItemEnergyTransfer.extract(be, SLOT_BATTERY, BlockEntityMachineArcFurnace.MAX_POWER - be.power, false);
        be.isProgressing = false;

        ArcAlloyRecipe r = template(be);
        if (be.lid > 0) loadIngredients(be, r);

        if (be.power > 0) {
            boolean ingredients = hasIngredients(be, r);
            long consumption = (long) (1_000 * Math.pow(5, be.upgrade));
            float lidStep = 1F / (60F / (be.upgrade * 0.5F + 1));

            if (ingredients && be.hasElectrodes() && be.delay <= 0) {
                if (be.lid > 0) {
                    be.lid = Math.max(0F, be.lid - lidStep);
                    be.progress = 0;
                } else if (be.progress >= 1F) {
                    if (fitsAny(be, r)) finish(be, level, r); // full bar, waiting for room
                } else if (be.power >= consumption) {
                    int duration = BlockEntityMachineArcFurnace.BASE_DURATION / (be.upgrade * 2 + 1);
                    be.progress = Math.min(1F, be.progress + 1F / duration);
                    be.isProgressing = true;
                    be.power -= consumption;
                    if (be.progress >= 1F && fitsAny(be, r)) finish(be, level, r);
                }
            } else {
                if (be.delay > 0) be.delay--;
                be.progress = 0;
                if (be.lid < 1) be.lid = Math.min(1F, be.lid + lidStep);
            }
            be.hasMaterial = ingredients;
        }

        be.decideElectrodeState();
        if (!be.hasMaterial) be.hasMaterial = hasIngredients(be, r);

        if (r != null) alloy(be, r);
        pour(be, level, r, access);

        be.liquids.removeIf(o -> o.amount <= 0);
        if (be.power != priorPower || be.progress != priorProgress || be.lid != priorLid || be.delay != priorDelay)
            be.markChanged();
        be.networkPackNT(150);
    }

    private static void finish(BlockEntityMachineArcFurnace be, Level level, @Nullable ArcAlloyRecipe r) {
        process(be, r);
        be.progress = 0;
        be.setChanged();
        be.delay = (int) (120 / (be.upgrade * 0.5F + 1));
        PollutionHandler.incrementPollution(level, be.getBlockPos(), PollutionType.SOOT, 10F);
    }

    private static boolean meltsHere(MaterialStack @Nullable [] melt, @Nullable ArcAlloyRecipe r) {
        return melt != null && (r == null || ofTemplate(melt, r));
    }

    private static boolean hasIngredients(BlockEntityMachineArcFurnace be, @Nullable ArcAlloyRecipe r) {
        for (int i = GRID_START; i <= GRID_END; i++) if (meltsHere(melt(be.getItem(i)), r)) return true;
        return false;
    }

    /** One more item of this melt fits the bath (and, under a template, each metal's share). */
    static boolean fits(BlockEntityMachineArcFurnace be, MaterialStack[] melt, @Nullable ArcAlloyRecipe r) {
        int add = 0;
        for (MaterialStack m : melt) add += m.amount;
        if (BlockEntityMachineArcFurnace.getStackAmount(be.liquids) + add > MAX) return false;
        if (r != null)
            for (MaterialStack m : melt)
                if (inBath(be, m.material) + m.amount > share(r, m.material)) return false;
        return true;
    }

    private static boolean fitsAny(BlockEntityMachineArcFurnace be, @Nullable ArcAlloyRecipe r) {
        for (int i = GRID_START; i <= GRID_END; i++) {
            MaterialStack[] melt = melt(be.getItem(i));
            if (meltsHere(melt, r) && fits(be, melt, r)) return true;
        }
        return false;
    }

    /** NTM's process() for the liquid mode: melts what fits, then wears the electrodes. */
    private static void process(BlockEntityMachineArcFurnace be, @Nullable ArcAlloyRecipe r) {
        for (int i = GRID_START; i <= GRID_END; i++) {
            MaterialStack[] melt = melt(be.getItem(i));
            if (!meltsHere(melt, r)) continue;
            while (!be.getItem(i).isEmpty() && fits(be, melt, r)) {
                be.removeItem(i, 1);
                for (MaterialStack m : melt) be.addToStack(m);
            }
        }
        for (int i = 0; i <= SLOT_ELECTRODE_LAST; i++) {
            ItemStack electrode = be.getItem(i);
            if (electrode.getItem() instanceof ItemArcElectrode arc && ItemArcElectrode.damage(electrode))
                be.setItem(i, ModItems.ARC_ELECTRODE_BURNT.stack(arc.type));
        }
    }

    /** NTM's loadIngredients (queue to grid while the lid is up), skipping what the template does not take. */
    private static void loadIngredients(BlockEntityMachineArcFurnace be, @Nullable ArcAlloyRecipe r) {
        if (r == null) {
            be.loadIngredients();
            return;
        }
        boolean changed = false;
        int max = be.getMaxInputSize();
        for (int q = QUEUE_START; q <= QUEUE_END; q++) {
            if (!meltsHere(melt(be.getItem(q)), r)) continue;
            for (int i = GRID_START; i <= GRID_END; i++) {
                ItemStack queued = be.getItem(q);
                if (queued.isEmpty()) break;
                ItemStack grid = be.getItem(i);
                if (grid.isEmpty() || !ItemStack.isSameItemSameComponents(queued, grid)) continue;
                int move = Math.min(Math.min(grid.getMaxStackSize() - grid.getCount(), queued.getCount()),
                        max - grid.getCount());
                if (move <= 0) continue;
                grid.grow(move);
                queued.shrink(move);
                changed = true;
            }
            for (int i = GRID_START; i <= GRID_END; i++) {
                ItemStack queued = be.getItem(q);
                if (queued.isEmpty()) break;
                if (!be.getItem(i).isEmpty()) continue;
                int move = Math.min(max, queued.getCount());
                be.setItem(i, queued.copyWithCount(move));
                queued.shrink(move);
                changed = true;
            }
        }
        if (changed) be.setChanged();
    }

    /** Inputs in the template's proportions become the alloy while the electrodes give enough heat. */
    static void alloy(BlockEntityMachineArcFurnace be, ArcAlloyRecipe r) {
        if (heat(be) < r.heat()) return;
        int batches = Integer.MAX_VALUE;
        for (MaterialStack in : r.input) batches = Math.min(batches, inBath(be, in.material) / in.amount);
        if (batches <= 0 || batches == Integer.MAX_VALUE) return;
        for (MaterialStack in : r.input) {
            int take = in.amount * batches;
            for (MaterialStack m : be.liquids) {
                if (m.material != in.material) continue;
                int t = Math.min(take, m.amount);
                m.amount -= t;
                take -= t;
            }
        }
        for (MaterialStack out : r.output) be.addToStack(new MaterialStack(out.material, out.amount * batches));
        be.liquids.removeIf(o -> o.amount <= 0);
        be.setChanged();
    }

    /** What may be poured: everything, or under a template only its alloy. */
    public static List<MaterialStack> pourable(List<MaterialStack> liquids, @Nullable ArcAlloyRecipe r) {
        if (r == null) return liquids;
        List<MaterialStack> out = new ArrayList<>();
        for (MaterialStack m : liquids) if (r.isOutput(m.material)) out.add(m);
        return out;
    }

    private static void pour(BlockEntityMachineArcFurnace be, Level level, @Nullable ArcAlloyRecipe r,
                             ArcFurnaceAccess access) {
        List<MaterialStack> pourable = pourable(be.liquids, r);
        if (pourable.isEmpty()) return;
        Direction dir = be.coreFacing();
        BlockPos pos = be.getBlockPos();
        CrucibleUtil.ImpactPos impact = new CrucibleUtil.ImpactPos();
        MaterialStack poured = CrucibleUtil.pourFullStack(level,
                pos.getX() + 0.5D + dir.getStepX() * 2.875D, pos.getY() + 1.25D,
                pos.getZ() + 0.5D + dir.getStepZ() * 2.875D,
                6, true, pourable, MaterialShapes.INGOT.q(1), impact);
        if (poured != null) {
            access.ntmgt$setPour(poured.material.moltenColor,
                    Math.max(1F, pos.getY() + 1 - (float) (Math.ceil(impact.y) - 0.875)));
            be.markSyncEvent();
            be.markChanged();
        }
    }
}
