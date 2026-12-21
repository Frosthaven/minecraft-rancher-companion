package dev.frosthaven.ranchercompanion.ranch;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Seats a drekki can be sent to with the whistle (spec, Go here). Create's are the only ones so far (compat/create):
 * a seat block, or a seat on a moving contraption such as a train. Without Create there are none.
 */
public interface Seats {
    /** one seat: where it is now (a contraption moves), and sitting a mob on it */
    interface Seat {
        Vec3 at();
        /** a free seat that still exists */
        boolean free();
        /** sits the mob on it; false when it could not */
        boolean sit(Mob mob);
        /** the Create role a mob sat here takes (ROLE_*): a train's conductor, a stock keeper beside a Stock Ticker, or
         *  NO_ROLE. A drekki sat in a role is employed */
        int role();
    }

    /** a drekki's job, kept in the roster (Entry.role) and synced (DrekkiEntity.job): EMPLOYED when the role is not known */
    int NO_ROLE = 0, EMPLOYED = 1, CONDUCTOR = 2, STOCK_KEEPER = 3;

    /** the job's title: "Conductor", "Stock keeper", or "Employed" */
    public static net.minecraft.network.chat.Component title(int role) {
        return net.minecraft.network.chat.Component.translatable(switch (role) {
            case CONDUCTOR -> "role.rancher_companion.conductor";
            case STOCK_KEEPER -> "role.rancher_companion.stock_keeper";
            case ColonyRules.GUARD -> "role.rancher_companion.colony_guard";
            case ColonyRules.COURIER -> "role.rancher_companion.colony_courier";
            case dev.frosthaven.ranchercompanion.mail.MailCourier.ROLE -> "role.rancher_companion.mail_courier";
            case dev.frosthaven.ranchercompanion.adventure.Adventures.ROLE -> "role.rancher_companion.adventuring";
            default -> "screen.rancher_companion.where.employed";
        });
    }

    /** the seat the player looks at within range blocks, before any block closer than blockDist, or null */
    Seat looked(ServerPlayer p, double range, double blockDist);

    /** the seat block at pos, free, or null: a staying drekki put back at its spot sits there again */
    Seat at(ServerLevel level, BlockPos pos);

    /** a vehicle that turns its riders itself (Create's contraptions face them where they go): an employed drekki on it
     *  does not look around, so the two do not fight */
    default boolean steers(net.minecraft.world.entity.Entity vehicle) { return false; }

    /** an employed drekki on its seat: remember the seat (a train's: its train, carriage and seat) for reseat */
    default void seated(Mob mob) {}

    /** the workplace of an employed drekki on its seat (a train's id), kept in the roster for returnTools; null when none */
    default java.util.UUID workplace(Mob mob) { return null; }

    /** a recall from a job (the drekki screen or its hatchery): what its owner handed it goes back to them, into their
     *  inventory or at their feet when it is full (decided 2026-11-23). A train's schedule: unless another conductor still
     *  drives that train. rider: the drekki's entity id, or null */
    default void returnTools(ServerPlayer p, java.util.UUID workplace, java.util.UUID rider) {}

    /** an employed drekki off its seat: back on the seat it had, in whichever level that seat's carriage is now; false
     *  when it cannot (the train taken apart, the seat taken) */
    default boolean reseat(Mob mob) { return false; }

    Seats NONE = new Seats() {
        @Override public Seat looked(ServerPlayer p, double range, double blockDist) { return null; }
        @Override public Seat at(ServerLevel level, BlockPos pos) { return null; }
    };

    /** set by compat/create when Create is loaded */
    final class Holder { public static Seats seats = NONE; private Holder() {} }

    static Seats get() { return Holder.seats; }
}
