package com.gcroyalatomics.ntmgt.arc;

import com.hbm.items.machine.upgrade.UpgradeManager;

/** What ArcFurnaceMixin adds to NTM's large arc furnace block entity. */
public interface ArcFurnaceAccess {
    /** The chosen alloy template's recipe name, "" for none. */
    String ntmgt$alloy();

    void ntmgt$setAlloy(String name);

    UpgradeManager ntmgt$upgrades();

    void ntmgt$setPour(int color, float length);
}
