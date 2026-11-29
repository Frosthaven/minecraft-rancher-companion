package dev.frosthaven.ranchercompanion.compat.minecolonies.couriers;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.IDeliverymanRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A warehouse's drekki couriers as one of the colony's courier services (spec, MineColonies jobs: Couriers). MineColonies
 * hands Delivery and Pickup requests to the service with the best fit; its own couriers and ours share the work. A request
 * we take waits in our queue (saved with the colony by our factory) until a drekki courier of this warehouse finishes it
 * (RESOLVED), cannot (FAILED) or the colony cancels it. With no drekki courier at the warehouse it takes nothing, and
 * its queue goes back to the colony (CourierWork.release).
 */
public abstract class DrekkiCourierResolver<R extends IRequestable> implements IRequestResolver<R> {
    final ILocation location;
    final IToken<?> id;
    /** the requests waiting for or with a drekki courier, oldest first */
    public final List<IToken<?>> queue = new ArrayList<>();

    DrekkiCourierResolver(ILocation location, IToken<?> id) { this.location = location; this.id = id; }

    public BlockPos warehouse() { return location.getInDimensionLocation(); }

    @Override public IToken<?> getId() { return id; }
    @Override public ILocation getLocation() { return location; }
    @Override public int getPriority() { return 100; }  /* as MineColonies' own couriers: the fit decides */
    @Override public boolean isValid() { return true; }

    @Override
    public boolean canResolveRequest(IRequestManager manager, IRequest<? extends R> request) {
        IBuilding here = manager.getColony().getServerBuildingManager().getBuilding(warehouse());
        if (here == null || !CourierWork.takes(manager.getColony(), warehouse(), here)) return false;
        /* never one warehouse's request to another (MineColonies' own rule) */
        BlockPos from = request.getRequester().getLocation().getInDimensionLocation();
        IBuilding b = manager.getColony().getServerBuildingManager().getBuilding(from);
        return b == null || b.getBuildingType() != ModBuildings.wareHouse.get();
    }

    @Override
    public List<IToken<?>> attemptResolveRequest(IRequestManager manager, IRequest<? extends R> request) { return new ArrayList<>(); }

    @Override
    public void resolveRequest(IRequestManager manager, IRequest<? extends R> request) {
        if (!queue.contains(request.getId())) queue.add(request.getId());
    }

    @Override public void onAssignedRequestBeingCancelled(IRequestManager manager, IRequest<? extends R> request) {}

    @Override
    public void onAssignedRequestCancelled(IRequestManager manager, IRequest<? extends R> request) {
        queue.remove(request.getId());
        CourierWork.cancelled(request.getId());
    }

    /** an idle drekki courier takes the next request first (0, below MineColonies' couriers' lowest, 1); each request in
     *  its queue weighs 3, so a busy one leaves the next to the citizens and the work is shared. The same score as the
     *  citizens' (distance and queue) tied with theirs, and a tie went to theirs, registered first: Finn stood idle at
     *  Terra Novus' warehouse (2026-11-28) */
    @Override
    public int getSuitabilityMetric(IRequestManager manager, IRequest<? extends R> request) { return queue.size() * 3; }

    @Override public void onRequestedRequestComplete(IRequestManager manager, IRequest<?> request) {}
    @Override public void onRequestedRequestCancelled(IRequestManager manager, IRequest<?> request) {}

    @Override
    public MutableComponent getRequesterDisplayName(IRequestManager manager, IRequest<?> request) {
        return Component.translatable("screen.rancher_companion.colony.courier_service");
    }

    public static final class Deliveries extends DrekkiCourierResolver<Delivery> {
        public Deliveries(ILocation location, IToken<?> id) { super(location, id); }
        @Override public TypeToken<? extends Delivery> getRequestType() { return TypeToken.of(Delivery.class); }
    }

    public static final class Pickups extends DrekkiCourierResolver<Pickup> {
        public Pickups(ILocation location, IToken<?> id) { super(location, id); }
        @Override public TypeToken<? extends Pickup> getRequestType() { return TypeToken.of(Pickup.class); }
    }

    /** the priority MineColonies gave a request (higher first) */
    static int priority(IRequest<?> r) { return r.getRequest() instanceof IDeliverymanRequestable d ? d.getPriority() : 0; }
}
