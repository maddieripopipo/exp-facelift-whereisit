package dev.whereisit.compat;

import dev.whereisit.Finder;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/** Loaded only by JEI, via the jei_mod_plugin entrypoint. */
public final class JeiCompat implements IModPlugin {
    private static IJeiRuntime runtime;
    private static boolean registered;

    @Override
    public Identifier getPluginUid() {
        return new Identifier("whereisit", "jei");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jei) {
        runtime = jei;
        if (!registered) {
            Finder.addSource(JeiCompat::hovered);
            registered = true;
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    private static ItemStack hovered() {
        if (runtime == null) return ItemStack.EMPTY;
        ItemStack s = runtime.getIngredientListOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
        if (s == null) s = runtime.getBookmarkOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
        if (s == null) s = runtime.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK).orElse(null);
        return s == null ? ItemStack.EMPTY : s;
    }
}
