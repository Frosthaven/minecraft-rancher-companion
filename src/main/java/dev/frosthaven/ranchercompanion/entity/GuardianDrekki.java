package dev.frosthaven.ranchercompanion.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;

/**
 * A hazardous graveyard's guardian (ranch/Guardians): a drekki in every way (its model, its attacks by diet) but a hostile
 * mob, so everything that reads hostility treats it as one: red health bars, iron golems, an owner's drekki in Aggressive,
 * "monsters nearby" when sleeping. Its own entity type, so the marker holds on the class (Shane, 2026-11-28).
 */
public class GuardianDrekki extends DrekkiEntity implements Enemy {
    public GuardianDrekki(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }
}
