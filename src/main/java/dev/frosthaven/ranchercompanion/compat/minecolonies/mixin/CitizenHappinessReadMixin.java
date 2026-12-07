package dev.frosthaven.ranchercompanion.compat.minecolonies.mixin;

import com.minecolonies.api.entity.citizen.citizenhandlers.ICitizenHappinessHandler;
import com.minecolonies.api.entity.citizen.happiness.HappinessRegistry;
import com.minecolonies.api.entity.citizen.happiness.IHappinessModifier;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * MineColonies' citizen happiness read keeps only its own modifier ids, so ours ("drekki", the colony's drekki at work;
 * "drekki_pet", a citizen who pet a drekki) were lost at a restart and never reached the citizen window (the client
 * reads the same list). After its read, ours are loaded from the same list through MineColonies' own registry. Only
 * with MineColonies: a pseudo mixin in an optional config (rancher_companion.minecolonies.mixins.json).
 */
@Pseudo
@Mixin(targets = "com.minecolonies.core.entity.citizen.citizenhandlers.CitizenHappinessHandler", remap = false)
public abstract class CitizenHappinessReadMixin {
    private static final Set<String> RANCHER_IDS = Set.of("drekki", "drekki_pet");

    /** logged once: a MineColonies whose happiness API changed (the bonus is then lost at a restart, as before the mixin) */
    private static volatile boolean rancher$failed;

    @Inject(method = "read", at = @At("TAIL"), remap = false, require = 0)
    private void rancher$readOurs(HolderLookup.Provider provider, CompoundTag compound, boolean persist, CallbackInfo ci) {
        /* require = 0 covers only a missing injection point; a changed signature of HappinessRegistry or IHappinessModifier
           would throw here, inside MineColonies' citizen read, and fail the colony's load (Phase 3 review, finding 7) */
        try {
            if (!compound.contains("newhappinesshandler")) return;
            ICitizenHappinessHandler self = (ICitizenHappinessHandler) (Object) this;
            var list = compound.getList("newhappinesshandler", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                String id = t.getString("id");
                if (!RANCHER_IDS.contains(id)) continue;
                IHappinessModifier m = self.getModifier(id);
                if (m != null) { m.read(provider, t, persist); continue; }
                m = HappinessRegistry.loadFrom(provider, t, persist);
                if (m != null) self.addModifier(m);
            }
        } catch (LinkageError | RuntimeException ex) {
            if (!rancher$failed) {
                rancher$failed = true;
                org.slf4j.LoggerFactory.getLogger("rancher_companion").warn("[colony jobs] the drekki happiness lines could not be read back (MineColonies' happiness API changed?); they reset at a restart", ex);
            }
        }
    }
}
