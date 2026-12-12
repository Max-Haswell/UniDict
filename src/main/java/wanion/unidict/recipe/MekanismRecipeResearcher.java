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
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Mekanism 1.7.10: {@code ShapedMekanismRecipe}/{@code ShapelessMekanismRecipe} тоже лежат
 * в {@code CraftingManager}, но не являются {@code ShapedOreRecipe}, поэтому обычные
 * ресёрчеры их не видели. Здесь входы читаются через рефлексию (поле {@code input}) и
 * пересобираются в стандартные Forge-рецепты.
 */
public final class MekanismRecipeResearcher implements IRecipeResearcher<IRecipe, IRecipe>
{
    @Override
    public int getShapedRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        return keyOf(shapedIngredients(recipe), resourceHandler);
    }

    @Override
    public int getShapelessRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler)
    {
        return keyOf(shapelessIngredients(recipe), resourceHandler);
    }

    @Override
    @Nonnull
    @SuppressWarnings("unchecked")
    public List<Class<? extends IRecipe>> getShapedRecipeClasses()
    {
        final Class<?> shapedClass = classOrNull("mekanism.common.recipe.ShapedMekanismRecipe");
        return shapedClass == null ? Collections.emptyList() : Collections.singletonList((Class<? extends IRecipe>) shapedClass);
    }

    @Override
    @Nonnull
    @SuppressWarnings("unchecked")
    public List<Class<? extends IRecipe>> getShapelessRecipeClasses()
    {
        final Class<?> shapelessClass = classOrNull("mekanism.common.recipe.ShapelessMekanismRecipe");
        return shapelessClass == null ? Collections.emptyList() : Collections.singletonList((Class<? extends IRecipe>) shapelessClass);
    }

    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] raw = shapedInput(recipe);
        final Object[] replaced = new Object[raw.length];
        final int firstChar = firstCharacterIndex(raw);
        // Нет ни одной ячейки-ингредиента — из такой сетки получился бы рецепт «из ничего».
        if (firstChar >= raw.length)
            return null;
        for (int i = 0; i < firstChar; i++)
            replaced[i] = raw[i];
        for (int i = firstChar; i + 1 < raw.length; i += 2) {
            replaced[i] = raw[i];
            replaced[i + 1] = unify(raw[i + 1], resourceHandler, uniOreDictionary);
        }
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), replaced);
    }

    @Override
    @Nullable
    public ShapedOreRecipe getNewShapedFromShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final Object[] newRecipeInputs = new Object[9];
        final List<Object> ingredients = shapelessIngredients(recipe);
        for (int i = 0; i < ingredients.size() && i < 9; i++)
            newRecipeInputs[i] = unify(ingredients.get(i), resourceHandler, uniOreDictionary);
        if (!hasAnyInput(newRecipeInputs))
            return null;
        return new ShapedOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), RecipeHelper.rawShapeToShape(newRecipeInputs));
    }

    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        for (final Object ingredient : shapelessIngredients(recipe)) {
            final Object unified = unify(ingredient, resourceHandler, uniOreDictionary);
            if (unified instanceof ItemStack ? ((ItemStack) unified).getItem() != null : unified != null)
                inputs.add(unified);
        }
        if (inputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), inputs.toArray());
    }

    @Override
    @Nullable
    public ShapelessOreRecipe getNewShapelessFromShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        final List<Object> inputs = new ArrayList<>();
        for (final Object ingredient : shapedIngredients(recipe)) {
            final Object unified = unify(ingredient, resourceHandler, uniOreDictionary);
            if (unified instanceof ItemStack ? ((ItemStack) unified).getItem() != null : unified != null)
                inputs.add(unified);
        }
        if (inputs.isEmpty())
            return null;
        return new ShapelessOreRecipe(resourceHandler.getMainItemStack(recipe.getRecipeOutput()), inputs.toArray());
    }

    private static int keyOf(@Nonnull final List<Object> ingredients, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList recipeKeys = MetaItem.getList(ingredients.toArray(), resourceHandler);
        recipeKeys.sort();
        return MetaItem.getRecipeKey(recipeKeys);
    }

    /**
     * Заменяет ингредиент на имя «главной» OreDict-записи (или на сам ItemStack,
     * если включён {@code registerNewCraftingIngredientsAsItemStacks}). Уже строковые
     * имена и списки неразобранных вариантов остаются как есть.
     */
    private static Object unify(final Object ingredient, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary)
    {
        if (ingredient instanceof ItemStack) {
            final String containerName = resourceHandler.getContainerName((ItemStack) ingredient);
            return RecipeHelper.itemStacksOnly(containerName != null ? containerName : ingredient, resourceHandler);
        }
        if (ingredient instanceof List && !((List<?>) ingredient).isEmpty()) {
            final String oreName = uniOreDictionary.getName(ingredient);
            return RecipeHelper.itemStacksOnly(oreName != null ? oreName : ingredient, resourceHandler);
        }
        return ingredient;
    }

    private static int firstCharacterIndex(@Nonnull final Object[] raw)
    {
        for (int i = 0; i < raw.length; i++)
            if (raw[i] instanceof Character)
                return i;
        return raw.length;
    }

    @Nonnull
    private static List<Object> shapedIngredients(@Nonnull final IRecipe recipe)
    {
        final Object[] raw = shapedInput(recipe);
        final List<Object> ingredients = new ArrayList<>();
        for (int i = firstCharacterIndex(raw); i + 1 < raw.length; i += 2)
            ingredients.add(raw[i + 1]);
        return ingredients;
    }

    @Nonnull
    @SuppressWarnings("unchecked")
    private static List<Object> shapelessIngredients(@Nonnull final IRecipe recipe)
    {
        final Object input = readInput(recipe);
        if (input instanceof List)
            return (List<Object>) input;
        if (input instanceof Object[])
            return new ArrayList<>(java.util.Arrays.asList((Object[]) input));
        return Collections.emptyList();
    }

    @Nonnull
    private static Object[] shapedInput(@Nonnull final IRecipe recipe)
    {
        final Object input = readInput(recipe);
        return input instanceof Object[] ? (Object[]) input : new Object[0];
    }

    /**
     * Читает поле {@code input} рецепта Mekanism.
     *
     * <p>Раньше использовался {@code getClass().getDeclaredField("input")} — только
     * собственное поле класса. У наследников (в том числе сторонних рецептов на базе
     * Mekanism) поле лежит в суперклассе, и рецепт молча не обрабатывался. Плюс ошибка
     * писалась в лог на КАЖДЫЙ рецепт — при сотнях рецептов это спам.</p>
     */
    private static Object readInput(@Nonnull final IRecipe recipe)
    {
        final Class<?> recipeClass = recipe.getClass();
        try {
            for (Class<?> clazz = recipeClass; clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
                try {
                    final Field inputField = clazz.getDeclaredField("input");
                    inputField.setAccessible(true);
                    return inputField.get(recipe);
                } catch (NoSuchFieldException ignored) {
                }
            }
        } catch (Exception e) {
            logOnce(recipeClass, e);
            return null;
        }
        logOnce(recipeClass, null);
        return null;
    }

    private static final java.util.Set<String> LOGGED_CLASSES = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private static void logOnce(@Nonnull final Class<?> recipeClass, final Throwable throwable)
    {
        if (!LOGGED_CLASSES.add(recipeClass.getName()))
            return;
        if (UniDict.getLogger() == null)
            return;
        if (throwable != null)
            UniDict.getLogger().error("MekanismRecipeResearcher: couldn't read the \"input\" field of " + recipeClass.getName(), throwable);
        else
            UniDict.getLogger().debug("MekanismRecipeResearcher: " + recipeClass.getName() + " has no \"input\" field, skipping.");
    }

    private static Class<?> classOrNull(@Nonnull final String className)
    {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            return null;
        }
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
