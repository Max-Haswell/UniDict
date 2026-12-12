package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 1.1. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/1.1/.
 */

import k4unl.minecraft.Hydraulicraft.api.recipes.FluidShapelessOreRecipe;
import k4unl.minecraft.Hydraulicraft.api.recipes.IFluidRecipe;
import k4unl.minecraft.Hydraulicraft.lib.recipes.HydraulicRecipes;
import net.minecraft.item.ItemStack;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.common.FixedSizeList;
import wanion.unidict.helper.ResourceHelper;
import wanion.unidict.resource.Resource;

import javax.annotation.Nonnull;
import java.util.Iterator;
import java.util.List;

final class HydraulicraftIntegration extends AbstractIntegrationThread
{
    private final ResourceHelper resourceHelper = UniDict.getDependencies().get(ResourceHelper.class);
    private final UniOreDictionary uniOreDictionary = UniDict.getDependencies().get(UniOreDictionary.class);
    private final int ore = Resource.getKindOfName("ore");
    private final int chunk = Resource.getKindOfName("chunk");
    private final int dust = Resource.getKindOfName("dust");

    HydraulicraftIntegration()
    {
        super("Hydraulicraft");
        try {
            if (ore > 0)
                resourceHelper.prepare(ore);
            if (chunk > 0)
                resourceHelper.prepare(chunk);
            if (dust > 0)
                resourceHelper.prepare(dust);
        } catch (Exception e) {
            UniDict.getLogger().error(threadName + "couldn't prepare the ore/chunk/dust resources: " + e, e);
        }
    }

    @Override
    public String call()
    {
        try {
            fixHydrulicraftRecipes(HydraulicRecipes.getCrusherRecipes(), false);
            fixHydrulicraftRecipes(HydraulicRecipes.getWasherRecipes(), true);
        } catch (Exception e) { UniDict.getLogger().error(threadName + e, e); }
        return threadName + "All this pressure...";
    }

    private void fixHydrulicraftRecipes(@Nonnull final List<IFluidRecipe> hydrauliCraftRecipeList, boolean onlyOutputItemStack)
    {
        final List<IFluidRecipe> newRecipes = new FixedSizeList<>(hydrauliCraftRecipeList.size());
        for (final Iterator<IFluidRecipe> fluidRecipeIterator = hydrauliCraftRecipeList.iterator(); fluidRecipeIterator.hasNext(); )
        {
            final IFluidRecipe fluidRecipe = fluidRecipeIterator.next();
            if (!(fluidRecipe instanceof FluidShapelessOreRecipe))
                continue;
            ItemStack correctOutput = resourceHandler.getMainItemStack(fluidRecipe.getRecipeOutput());
            // У рецепта может не быть выхода: FluidShapelessOreRecipe с null-выходом
            // затем роняет NEI и обработчики крафта.
            if (correctOutput == null)
                continue;
            final Object[] inputArray = fluidRecipe.getInputItems();
            // inputArray может быть пустым, а элемент — не ItemStack: раньше это давало
            // ArrayIndexOutOfBounds / ClassCastException и роняло всю интеграцию.
            if (inputArray == null || inputArray.length == 0)
                continue;
            final Object input = inputArray[0];
            if (input == null)
                continue;
            final long inputKind = resourceHelper.get(input);
            final long outputKind = resourceHelper.get(correctOutput);
            // getMainItemStack() возвращает ИСХОДНЫЙ стек, если предмет не ресурсный:
            // менять ему stackSize нельзя — этот объект может быть общим для других рецептов.
            // И у рецепта может не быть выхода вовсе — тогда раньше был NPE и патч пропускался.
            if (inputKind == ore && outputKind == chunk)
                correctOutput = copyWithSize(correctOutput, 1);
            else if (inputKind == chunk && outputKind == dust)
                correctOutput = copyWithSize(correctOutput, 2);
            final Object newInput = onlyOutputItemStack ? mainStackOfInput(input) : oreNameOrDefaultInput(input);
            if (newInput == null)
                continue;
            try {
                newRecipes.add(new FluidShapelessOreRecipe(correctOutput, newInput).setPressure(fluidRecipe.getPressure()).setCraftingTime(fluidRecipe.getCraftingTime()));
            } catch (Exception e) {
                // Раньше исключение на одном рецепте обрывало обработку всего списка:
                // остальные рецепты оставались неунифицированными, а лог говорил лишь
                // «интеграция упала». Теперь проблемный рецепт остаётся как есть.
                UniDict.getLogger().warn(threadName + "couldn't rebuild a Hydraulicraft recipe, the original one is kept: " + e);
                continue;
            }
            fluidRecipeIterator.remove();
        }
        hydrauliCraftRecipeList.addAll(newRecipes);
    }

    /**
     * Копия стека с нужным размером; исходный объект рецепта не изменяется.
     */
    private static ItemStack copyWithSize(final ItemStack itemStack, final int size)
    {
        if (itemStack == null)
            return null;
        final ItemStack copy = itemStack.copy();
        copy.stackSize = size;
        return copy;
    }

    /**
     * «Главный» предмет входа: список -> первый ItemStack, предмет -> его главный вариант,
     * прочее возвращается как есть.
     */
    private Object mainStackOfInput(final Object input)
    {
        if (input instanceof List) {
            final List<?> list = (List<?>) input;
            if (list.isEmpty())
                return null;
            final Object first = list.get(0);
            return first instanceof ItemStack ? resourceHandler.getMainItemStack((ItemStack) first) : first;
        }
        return input instanceof ItemStack ? resourceHandler.getMainItemStack((ItemStack) input) : input;
    }

    /**
     * Вход для обычных рецептов: OreDict-имя списка, имя записи для предмета ресурса,
     * иначе главный предмет/исходное значение.
     */
    private Object oreNameOrDefaultInput(final Object input)
    {
        if (input instanceof List && !((List<?>) input).isEmpty()) {
            final String oreName = uniOreDictionary.getName(input);
            if (oreName != null)
                return oreName;
            return mainStackOfInput(input);
        }
        if (input instanceof ItemStack) {
            final ItemStack itemStack = (ItemStack) input;
            if (resourceHandler.exists(itemStack)) {
                final String containerName = resourceHandler.getContainerName(itemStack);
                if (containerName != null)
                    return containerName;
            }
            return resourceHandler.getMainItemStack(itemStack);
        }
        return input;
    }
}