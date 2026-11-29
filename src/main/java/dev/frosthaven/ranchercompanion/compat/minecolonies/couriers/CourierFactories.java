package dev.frosthaven.ranchercompanion.compat.minecolonies.couriers;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.factory.IFactoryController;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolverFactory;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import java.util.function.BiFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * How MineColonies makes and saves our two courier resolvers. Each needs its own serialization id, fixed forever: a
 * colony saved with one cannot load its requests without the factory (keep these ids and classes; to take the mod out,
 * a colony's request system is reset first: /minecolonies colony requestsystem-reset).
 */
public final class CourierFactories {
    private CourierFactories() {}

    /** ours: far above MineColonies' 0 to 60 */
    static final short DELIVERIES_ID = 27710, PICKUPS_ID = 27711;

    public static void register(IFactoryController c) {
        c.registerNewFactory(new Factory<>(DrekkiCourierResolver.Deliveries.class, DELIVERIES_ID, DrekkiCourierResolver.Deliveries::new));
        c.registerNewFactory(new Factory<>(DrekkiCourierResolver.Pickups.class, PICKUPS_ID, DrekkiCourierResolver.Pickups::new));
    }

    static final class Factory<T extends DrekkiCourierResolver<?>> implements IRequestResolverFactory<T> {
        final Class<T> type;
        final short serial;
        final BiFunction<ILocation, IToken<?>, T> make;

        Factory(Class<T> type, short serial, BiFunction<ILocation, IToken<?>, T> make) { this.type = type; this.serial = serial; this.make = make; }

        @Override public TypeToken<? extends T> getFactoryOutputType() { return TypeToken.of(type); }
        @Override public TypeToken<? extends ILocation> getFactoryInputType() { return TypeConstants.ILOCATION; }
        @Override public short getSerializationId() { return serial; }

        @Override
        public T getNewInstance(IFactoryController c, ILocation location, Object... context) {
            return make.apply(location, c.getNewInstance(TypeConstants.ITOKEN));
        }

        @Override
        public CompoundTag serialize(HolderLookup.Provider p, IFactoryController c, T r) {
            CompoundTag tag = new CompoundTag();
            tag.put("Token", c.serializeTag(p, r.getId()));
            tag.put("Location", c.serializeTag(p, r.getLocation()));
            ListTag q = new ListTag();
            for (IToken<?> t : r.queue) q.add(c.serializeTag(p, t));
            tag.put("Queue", q);
            return tag;
        }

        @Override
        public T deserialize(HolderLookup.Provider p, IFactoryController c, CompoundTag tag) {
            IToken<?> id = c.deserializeTag(p, tag.getCompound("Token"));
            ILocation at = c.deserializeTag(p, tag.getCompound("Location"));
            T r = make.apply(at, id);
            for (Tag t : tag.getList("Queue", Tag.TAG_COMPOUND)) r.queue.add(c.deserializeTag(p, (CompoundTag) t));
            return r;
        }

        /* the colony's view for its members' games: the id and the place (the queue stays on the server) */
        @Override
        public void serialize(IFactoryController c, T r, RegistryFriendlyByteBuf buf) { c.serialize(buf, r.getId()); c.serialize(buf, r.getLocation()); }

        @Override
        public T deserialize(IFactoryController c, RegistryFriendlyByteBuf buf) {
            IToken<?> id = c.deserialize(buf);
            ILocation at = c.deserialize(buf);
            return make.apply(at, id);
        }
    }
}
