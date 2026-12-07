package dev.frosthaven.ranchercompanion.compat.minecolonies.stable;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.core.colony.jobs.AbstractJob;

/** The rancher, the Drekki Stable's worker (spec, Part 2): chores only (RancherAI) */
public class RancherJob extends AbstractJob<RancherAI, RancherJob> {
    public RancherJob(ICitizenData citizen) { super(citizen); }

    @Override
    public RancherAI generateAI() { return new RancherAI(this); }
}
