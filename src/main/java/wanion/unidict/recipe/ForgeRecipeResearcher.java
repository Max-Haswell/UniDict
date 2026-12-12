package wanion.unidict.recipe;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.Loader;
import gnu.trove.iterator.TIntIterator;
import gnu.trove.list.TIntList;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.common.Util;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ForgeRecipeResearcher implements IRecipeResearcher<ShapedOreRecipe, ShapelessOreRecipe>
{
    @Override
    public int getShapedRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = MetaItem.getList(((ShapedOreRecipe) recipe).getInput(), resourceHandler);
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @Override
    public int getShapelessRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = MetaItem.getList(((ShapelessOreRecipe) recipe).getInput().toArray(), resourceHandler);
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nonnull
    public List<Class<? extends ShapedOreRecipe>> getShapedRecipeClasses()
    {
        Class<? extends ShapedOreRecipe> shapedCustomRecipe = null;
        try {
            if (Loader.isModLoaded("Forestry"))
                shapedCustomRecipe = (Class<? extends ShapedOreRecipe>) Class.forName("forestry.core.recipes.ShapedRecipeCustom");
        } catch (ClassNotFoundException e) { UniDict.getLogger().error(e); }
        return shapedCustomRecipe == null ? Collections.singletonList(ShapedOreRecipe.class) : Arrays.asList(ShapedOreRecipe.class, shapedCustomRecipe);
    }

    @Override
    @Nonnull
    public List<Class<? extends ShapelessOreRecipe>> getShapelessRecipeClasses()
    {
        return Collections.singletonList(ShapelessOreRecipe.class);
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final ShapedOreRecipe shapedRecipe = (ShapedOreRecipe) recipe;
        final Object[] recipeInputs = shapedRecipe.getInput();
        final Object[] newRecipeInputs = new Object[9];
        // input у ShapedOreRecipe лежит построчно (row * width + col). Раньше массив
        // копировался линейно (i -> i), поэтому неквадратные рецепты транспонировались:
        // вертикальный рецепт 1x2 превращался в горизонтальный 2x1. Ширину и высоту
        // берём из приватных полей, они есть в Forge 1.7.10.
        final Integer width = Util.hasField(ShapedOreRecipe.class, "width") ? Util.getField(ShapedOreRecipe.class, "width", shapedRecipe, Integer.class) : null;
        final Integer height = Util.hasField(ShapedOreRecipe.class, "height") ? Util.getField(ShapedOreRecipe.class, "height", shapedRecipe, Integer.class) : null;
        if (width != null && height != null && width * height == recipeInputs.length) {
            int i = 0;
            for (int row = 0; row < height; row++)
                for (int col = 0; col < width && i < recipeInputs.length; col++)
                    newRecipeInputs[row * 3 + col] = unifyInput(recipeInputs[i++], resourceHandler, uniOreDictionary);
        } else {
            for (int i = 0; i < 9; i++)
                newRecipeInputs[i] = i < recipeInputs.length ? unifyInput(recipeInputs[i], resourceHandler, uniOreDictionary) : null;
        }
        if (!hasAnyInput(newRecipeInputs))
            return null;
        final ShapedOreRecipe newRecipe = new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(RecipeHelper.itemStacksOnly(newRecipeInputs, resourceHandler)));
        // mirrored = false встречается у рецептов, которые нельзя зеркалить; раньше флаг терялся.
        if (Util.hasField(ShapedOreRecipe.class, "mirrored")) {
            final Boolean mirrored = Util.getField(ShapedOreRecipe.class, "mirrored", shapedRecipe, Boolean.class);
            if (mirrored != null)
                newRecipe.setMirrored(mirrored);
        }
        return newRecipe;
    }

    /**
     * Один вход рецепта: OreDict-список заменяется именем записи, предмет — именем
     * контейнера, всё остальное (в том числе список, который не удалось сопоставить
     * с OreDict) остаётся как есть. Раньше такие списки выкидывались, и рецепт терял
     * ингредиент.
     */
    private static Object unifyInput(final Object input, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        if (input == null)
            return null;
        if (input instanceof List) {
            final String oreName = uniOreDictionary.getName(input);
            return oreName != null ? oreName : input;
        }
        if (input instanceof ItemStack) {
            final String containerName = resourceHandler.getContainerName((ItemStack) input);
            return containerName != null ? containerName : input;
        }
        return input;
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedFromShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] recipeInputs = ((ShapelessOreRecipe) recipe).getInput().toArray();
        final Object[] newRecipeInputs = new Object[recipeInputs.length];
        for (int i = 0; i < recipeInputs.length; i++) {
            final Object input = i < recipeInputs.length ? recipeInputs[i] : null;
            final String bufferOreName = input != null ? input instanceof List ? uniOreDictionary.getName(input) : input instanceof ItemStack ? resourceHandler.getContainerName((ItemStack) input) : null : null;
            newRecipeInputs[i] = input != null ? bufferOreName != null ? bufferOreName : input : null;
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
    public ShapelessOreRecipe getNewShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        for (final Object object : ((ShapelessOreRecipe) recipe).getInput()) {
            if (object == null)
                continue;
            // Раньше вход, который не удавалось сопоставить с OreDict и который не был
            // ItemStack (например, собственный List вариантов от мода), просто выкидывался —
            // рецепт оставался без ингредиента и становился крафтящимся из меньшего набора.
            inputs.add(unifyInput(object, resourceHandler, uniOreDictionary));
        }
        // Если после унификации не осталось ни одного входа, ShapelessOreRecipe
        // получался без ингредиентов — предмет крафтился из ничего. Такой рецепт
        // не создаём: CraftingIntegration вернёт исходный рецепт.
        if (inputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.itemStacksOnly(inputs.toArray(), resourceHandler));
    }

    @SuppressWarnings("unchecked")
    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessFromShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        for (final Object object : ((ShapedOreRecipe) recipe).getInput()) {
            if (object != null)
                inputs.add(unifyInput(object, resourceHandler, uniOreDictionary));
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