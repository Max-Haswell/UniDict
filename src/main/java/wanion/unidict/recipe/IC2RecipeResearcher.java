package wanion.unidict.recipe;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.iterator.TIntIterator;
import gnu.trove.list.TIntList;
import gnu.trove.list.array.TIntArrayList;
import ic2.api.recipe.IRecipeInput;
import ic2.core.AdvRecipe;
import ic2.core.AdvShapelessRecipe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import wanion.unidict.MetaItem;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class IC2RecipeResearcher implements IRecipeResearcher<AdvRecipe, AdvShapelessRecipe>
{
    @Override
    public int getShapedRecipeKey(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = new TIntArrayList();
        for (final Object input : ((AdvRecipe) recipe).input) {
            if (input instanceof ItemStack)
                recipeKeys.add(MetaItem.get(resourceHandler.getMainItemStack((ItemStack) input)));
            else if (input instanceof List) {
                if (((List) input).isEmpty())
                    continue;
                final Object obj = ((List) input).get(0);
                if (obj instanceof ItemStack)
                    recipeKeys.add(MetaItem.get(resourceHandler.getMainItemStack((ItemStack) obj)));
                else if (obj instanceof IRecipeInput)
                    recipeKeys.add(MetaItem.get(firstInput((IRecipeInput) obj)));
            } else if (input instanceof IRecipeInput)
                recipeKeys.add(MetaItem.get(firstInput((IRecipeInput) input)));
        }
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @Override
    public int getShapelessRecipeKey(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = new TIntArrayList();
        for (final Object input : ((AdvShapelessRecipe) recipe).input) {
            if (input instanceof ItemStack)
                recipeKeys.add(MetaItem.get(resourceHandler.getMainItemStack((ItemStack) input)));
            else if (input instanceof List) {
                if (((List) input).isEmpty())
                    continue;
                final Object obj = ((List) input).get(0);
                if (obj instanceof ItemStack)
                    recipeKeys.add(MetaItem.get(resourceHandler.getMainItemStack((ItemStack) obj)));
                else if (obj instanceof IRecipeInput)
                    recipeKeys.add(MetaItem.get(firstInput((IRecipeInput) obj)));
            }
            else if (input instanceof IRecipeInput)
                recipeKeys.add(MetaItem.get(firstInput((IRecipeInput) input)));
        }
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @Override
    @Nonnull
    public List<Class<? extends AdvRecipe>> getShapedRecipeClasses()
    {
        return Collections.singletonList(AdvRecipe.class);
    }

    @Override
    @Nonnull
    public List<Class<? extends AdvShapelessRecipe>> getShapelessRecipeClasses()
    {
        return Collections.singletonList(AdvShapelessRecipe.class);
    }

    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedRecipe(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] newRecipeInputs = new Object[9];
        final Object[] recipeInputs = ((AdvRecipe) recipe).input;
        for (int i = 0; i < 9 && i < recipeInputs.length; i++) {
            if (recipeInputs[i] instanceof IRecipeInput) {
                final List<ItemStack> inputs = ((IRecipeInput) recipeInputs[i]).getInputs();
                if (inputs.isEmpty())
                    continue;
                String bufferOreName = uniOreDictionary.getName(inputs);
                newRecipeInputs[i] = bufferOreName != null ? bufferOreName : (bufferOreName = uniOreDictionary.getName(inputs.get(0))) != null ? bufferOreName : inputs.get(0);
            } else {
                String bufferOreName = uniOreDictionary.getName(recipeInputs[i]);
                if (bufferOreName != null)
                    newRecipeInputs[i] = bufferOreName;
                else if (recipeInputs[i] instanceof ItemStack)
                    newRecipeInputs[i] = resourceHandler.getMainItemStack((ItemStack) recipeInputs[i]);
                else if (recipeInputs[i] instanceof List) {
                    final Object obj = ((List) recipeInputs[i]).get(0);
                    if (obj instanceof ItemStack)
                        newRecipeInputs[i] = resourceHandler.getMainItemStack((ItemStack) obj);
                }
            }
        }
        // Пустая сетка (все входы потерялись при унификации) даёт рецепт
        // без ингредиентов — предмет крафтился из ничего.
        if (!hasAnyInput(newRecipeInputs))
            return null;
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(RecipeHelper.itemStacksOnly(newRecipeInputs, resourceHandler)));
    }

    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedFromShapelessRecipe(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> newInputs = new ArrayList<>();
        for (final Object recipeInput : ((AdvShapelessRecipe) recipe).input) {
            if (recipeInput instanceof List) {
                // Пустой List в входе рецепта давал IndexOutOfBoundsException,
                // хотя в остальных методах этого класса проверка есть.
                if (((List) recipeInput).isEmpty())
                    continue;
                final Object input = ((List) recipeInput).get(0);
                if (input instanceof IRecipeInput) {
                    final List<ItemStack> inputs = ((IRecipeInput) input).getInputs();
                    final Object inputOrName = oreNameOrFirstInput(inputs, uniOreDictionary);
                    if (inputOrName != null)
                        newInputs.add(inputOrName);
                } else if (input instanceof ItemStack) {
                    String bufferOreName = uniOreDictionary.getName(input);
                    newInputs.add(bufferOreName != null ? bufferOreName : input);
                }
            } else if (recipeInput instanceof IRecipeInput) {
                final List<ItemStack> inputs = ((IRecipeInput) recipeInput).getInputs();
                final Object inputOrName = oreNameOrFirstInput(inputs, uniOreDictionary);
                if (inputOrName != null)
                    newInputs.add(inputOrName);
            } else {
                String bufferOreName = uniOreDictionary.getName(recipeInput);
                if (bufferOreName != null)
                    newInputs.add(bufferOreName);
                else if (recipeInput instanceof ItemStack)
                    newInputs.add(resourceHandler.getMainItemStack((ItemStack) recipeInput));
            }

        }
        if (newInputs.isEmpty())
            return null;
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(RecipeHelper.itemStacksOnly(newInputs.toArray(), resourceHandler)));
    }

    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessRecipe(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> newInputs = new ArrayList<>();
        for (final Object recipeInput : ((AdvShapelessRecipe) recipe).input) {
            if (recipeInput instanceof List) {
                // Пустой List в входе рецепта давал IndexOutOfBoundsException,
                // хотя в остальных методах этого класса проверка есть.
                if (((List) recipeInput).isEmpty())
                    continue;
                final Object input = ((List) recipeInput).get(0);
                if (input instanceof IRecipeInput) {
                    final List<ItemStack> inputs = ((IRecipeInput) input).getInputs();
                    final Object inputOrName = oreNameOrFirstInput(inputs, uniOreDictionary);
                    if (inputOrName != null)
                        newInputs.add(inputOrName);
                } else if (input instanceof ItemStack) {
                    String bufferOreName = uniOreDictionary.getName(input);
                    newInputs.add(bufferOreName != null ? bufferOreName : input);
                }
            } else if (recipeInput instanceof IRecipeInput) {
                final List<ItemStack> inputs = ((IRecipeInput) recipeInput).getInputs();
                final Object inputOrName = oreNameOrFirstInput(inputs, uniOreDictionary);
                if (inputOrName != null)
                    newInputs.add(inputOrName);
            } else {
                String bufferOreName = uniOreDictionary.getName(recipeInput);
                if (bufferOreName != null)
                    newInputs.add(bufferOreName);
                else if (recipeInput instanceof ItemStack)
                    newInputs.add(resourceHandler.getMainItemStack((ItemStack) recipeInput));
            }
        }
        // Если после унификации не осталось ни одного входа, ShapelessOreRecipe
        // получался без ингредиентов — предмет крафтился из ничего. Такой рецепт
        // не создаём: CraftingIntegration вернёт исходный рецепт.
        if (newInputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.itemStacksOnly(newInputs.toArray(), resourceHandler));
    }

    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessFromShapedRecipe(@Nonnull IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> newInputs = new ArrayList<>();
        for (final Object recipeInput : ((AdvRecipe) recipe).input) {
            if (recipeInput instanceof IRecipeInput) {
                final List<ItemStack> inputs = ((IRecipeInput) recipeInput).getInputs();
                final Object inputOrName = oreNameOrFirstInput(inputs, uniOreDictionary);
                if (inputOrName != null)
                    newInputs.add(inputOrName);
            } else {
                String bufferOreName = uniOreDictionary.getName(recipeInput);
                if (bufferOreName != null)
                    newInputs.add(bufferOreName);
                else if (recipeInput instanceof ItemStack)
                    newInputs.add(resourceHandler.getMainItemStack((ItemStack) recipeInput));
                else if (recipeInput instanceof List && !((List) recipeInput).isEmpty()) {
                    final Object obj = ((List) recipeInput).get(0);
                    if (obj instanceof ItemStack)
                        newInputs.add(resourceHandler.getMainItemStack((ItemStack) obj));
                }
            }
        }
        // Если после унификации не осталось ни одного входа, ShapelessOreRecipe
        // получался без ингредиентов — предмет крафтился из ничего. Такой рецепт
        // не создаём: CraftingIntegration вернёт исходный рецепт.
        if (newInputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.itemStacksOnly(newInputs.toArray(), resourceHandler));
    }

    /**
     * Первый вход IC2-рецепта: у {@link IRecipeInput#getInputs()} список может быть пустым,
     * из-за чего раньше был {@code IndexOutOfBoundsException}.
     */
    private static ItemStack firstInput(@Nonnull final IRecipeInput recipeInput)
    {
        final List<ItemStack> inputs = recipeInput.getInputs();
        return (inputs == null || inputs.isEmpty()) ? null : inputs.get(0);
    }

    /**
     * OreDict-имя для списка входов, иначе первый вход (по имени, если он в OreDict).
     * Пустой список -> {@code null} (такой вход просто пропускается).
     */
    private static Object oreNameOrFirstInput(@Nonnull final List<ItemStack> inputs, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        if (inputs == null || inputs.isEmpty())
            return null;
        final String oreName = uniOreDictionary.getName(inputs);
        if (oreName != null)
            return oreName;
        final String firstName = uniOreDictionary.getName(inputs.get(0));
        return firstName != null ? firstName : inputs.get(0);
    }

    /**
     * Есть ли в сетке хотя бы один непустой вход. Если нет — рецепт получился бы
     * без ингредиентов (крафт «из ничего»), поэтому такой рецепт не создаётся.
     */
    private static boolean hasAnyInput(@Nonnull final Object[] inputs)
    {
        for (final Object input : inputs)
            if (input != null)
                return true;
        return false;
    }

}