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
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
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

public final class VanillaRecipeResearcher implements IRecipeResearcher<ShapedRecipes, ShapelessRecipes>
{
    @Override
    public int getShapedRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = MetaItem.getList(((ShapedRecipes) recipe).recipeItems, resourceHandler);
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @Override
    public int getShapelessRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = MetaItem.getList(((ShapelessRecipes) recipe).recipeItems.toArray(), resourceHandler);
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @Override
    @Nonnull
    public List<Class<? extends ShapedRecipes>> getShapedRecipeClasses()
    {
        return Collections.singletonList(ShapedRecipes.class);
    }

    @Override
    @Nonnull
    public List<Class<? extends ShapelessRecipes>> getShapelessRecipeClasses()
    {
        return Collections.singletonList(ShapelessRecipes.class);
    }

    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] newRecipeInputs = new Object[9];
        final ShapedRecipes shapedRecipe = (ShapedRecipes) recipe;
        final ItemStack[] recipeInputs = shapedRecipe.recipeItems;
        // recipeItems лежит построчно: индекс = row * recipeWidth + col.
        // Раньше индексы читались как col * 3 + row: для 3x3 получалась транспозиция,
        // а вертикальные рецепты (width = 1) превращались в горизонтальные.
        int i = 0;
        for (int row = 0; row < shapedRecipe.recipeHeight; row++) {
            for (int col = 0; col < shapedRecipe.recipeWidth; col++) {
                if (i >= recipeInputs.length)
                    break;
                final ItemStack input = recipeInputs[i++];
                final String bufferOreName = resourceHandler.getContainerName(input);
                newRecipeInputs[row * 3 + col] = bufferOreName != null ? bufferOreName : input;
            }
        }
        // Пустая сетка (все входы потерялись при унификации) даёт рецепт
        // без ингредиентов — предмет крафтился из ничего.
        if (!hasAnyInput(newRecipeInputs))
            return null;
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(RecipeHelper.itemStacksOnly(newRecipeInputs, resourceHandler)));
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedFromShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] newRecipeInputs = new Object[9];
        final List<ItemStack> recipeInputs = ((ShapelessRecipes) recipe).recipeItems;
        String bufferOreName;
        for (int i = 0; i < recipeInputs.size(); i++)
            newRecipeInputs[i] = (bufferOreName = resourceHandler.getContainerName(recipeInputs.get(i))) != null ? bufferOreName : recipeInputs.get(i);
        // Пустая сетка (все входы потерялись при унификации) даёт рецепт
        // без ингредиентов — предмет крафтился из ничего.
        if (!hasAnyInput(newRecipeInputs))
            return null;
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(RecipeHelper.itemStacksOnly(newRecipeInputs, resourceHandler)));
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        ((ShapelessRecipes) recipe).recipeItems.forEach(itemStack -> {
            if (itemStack != null) {
                String bufferOreName;
                inputs.add((bufferOreName = uniOreDictionary.getName(itemStack)) != null ? bufferOreName : itemStack);
            }
        });
        // Если после унификации не осталось ни одного входа, ShapelessOreRecipe
        // получался без ингредиентов — предмет крафтился из ничего. Такой рецепт
        // не создаём: CraftingIntegration вернёт исходный рецепт.
        if (inputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.itemStacksOnly(inputs.toArray(), resourceHandler));
    }

    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessFromShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        for (final ItemStack itemStack : ((ShapedRecipes) recipe).recipeItems) {
            if (itemStack != null) {
                String bufferOreName;
                inputs.add((bufferOreName = uniOreDictionary.getName(itemStack)) != null ? bufferOreName : itemStack);
            }
        }
        // Если после унификации не осталось ни одного входа, ShapelessOreRecipe
        // получался без ингредиентов — предмет крафтился из ничего. Такой рецепт
        // не создаём: CraftingIntegration вернёт исходный рецепт.
        if (inputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.itemStacksOnly(inputs.toArray(), resourceHandler));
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