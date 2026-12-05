package dev.frosthaven.ranchercompanion.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * True while a shader pack's shadow pass draws (Iris, reached by class name: its API's isRenderingShadowPass). A shadow
 * map holds depth only, so the unlit layers (glowing eyes, sheen, enchantment glint) and the mood icon add nothing
 * there; they are left out (2026-12-05: a third of a drekki's draw time was its shadow copy). False without Iris.
 */
final class ShadowPass {
    private ShadowPass() {}

    private static final MethodHandle INSTANCE, SHADOWS;

    static {
        MethodHandle instance = null, shadows = null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            instance = MethodHandles.publicLookup().findStatic(api, "getInstance", MethodType.methodType(api));
            shadows = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class));
        } catch (ReflectiveOperationException | LinkageError e) { instance = null; shadows = null; }  /* no Iris: never a shadow pass */
        INSTANCE = instance; SHADOWS = shadows;
    }

    static boolean now() {
        if (SHADOWS == null) return false;
        try { return (boolean) SHADOWS.invoke(INSTANCE.invoke()); } catch (Throwable t) { return false; }
    }
}
