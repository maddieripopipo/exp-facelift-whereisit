package dev.whereisit.compat;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.item.ItemStack;

import java.util.List;

/** Only referenced after an isModLoaded("emi") check. */
public final class EmiCompat {
    public static ItemStack hovered() {
        List<EmiStack> stacks = EmiApi.getHoveredStack(true).getStack().getEmiStacks();
        return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(0).getItemStack();
    }
}
