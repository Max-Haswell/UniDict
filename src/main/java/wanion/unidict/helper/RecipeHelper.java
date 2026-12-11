package wanion.unidict.helper;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.map.TObjectCharMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TObjectCharHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import wanion.unidict.Config;
import wanion.unidict.MetaItem;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.ResourceHandler;
import wanion.unidict.resource.UniResourceContainer;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class RecipeHelper
{
    @SuppressWarnings("unchecked")
    public static final List<IRecipe> recipes = CraftingManager.getInstance().getRecipeList();
    private static final char[] DEFAULT_RECIPE_CHARS = {'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I'};

    private RecipeHelper() {}

    @Nonnull
    public static Object[] rawShapeToShape(@Nonnull final Object[] objects)
    {
        int f = 0;
        final char[][] almostTheShape = {{' ', ' ', ' '}, {' ', ' ', ' '}, {' ', ' ', ' '}};
        final TObjectCharMap<Object> thingToCharMap = new TObjectCharHashMap<>();
        final Map<Integer, ItemStack> keyStackMap = new THashMap<>();
        boolean done = false;
        for (int x = 0; x < 3 && !done; x++) {
            for (int y = 0; y < 3 && !done; y++) {
                final int value = x * 3 + y;
                if ((done = !(value < objects.length)) || objects[value] == null)
                    continue;
                final Object key = objects[value] instanceof ItemStack ? MetaItem.get((ItemStack) objects[value]) : objects[value];
                if (key instanceof Integer)
                    keyStackMap.put((Integer) key, (ItemStack) objects[value]);
                if (thingToCharMap.containsKey(key))
                    almostTheShape[x][y] = thingToCharMap.get(key);
                else
                    thingToCharMap.put(key, almostTheShape[x][y] = DEFAULT_RECIPE_CHARS[f++]);
            }
        }
        final Object[] shape = Arrays.copyOf(new Object[]{new String(almostTheShape[0]), new String(almostTheShape[1]), new String(almostTheShape[2])}, 3 + thingToCharMap.size() * 2);
        int i = 0;
        for (final Object object : thingToCharMap.keySet()) {
            shape[3 + (2 * i)] = thingToCharMap.get(object);
            shape[4 + (2 * i++)] = (object instanceof Integer) ? keyStackMap.get(object) : object;
        }
        return shape;
    }

    /**
     * {@code registerNewCraftingIngredientsAsItemStacks}: заменяет OreDict-имя (или список
     * вариантов) на конкретный «главный» ItemStack, чтобы в NEI не было карусели вариантов.
     * Если флаг выключен — возвращает вход как есть.
     */
    public static Object itemStacksOnly(final Object input, @Nonnull final ResourceHandler resourceHandler)
    {
        if (!Config.registerNewCraftingIngredientsAsItemStacks || input == null)
            return input;
        if (input instanceof String) {
            final ItemStack firstEntry = UniOreDictionary.getFirstEntry((String) input);
            return firstEntry != null ? resourceHandler.getMainItemStack(firstEntry) : input;
        }
        if (input instanceof List && !((List<?>) input).isEmpty()) {
            final Object first = ((List<?>) input).get(0);
            return first instanceof ItemStack ? resourceHandler.getMainItemStack((ItemStack) first) : input;
        }
        return input;
    }

    @Nonnull
    public static Object[] itemStacksOnly(@Nonnull final Object[] inputs, @Nonnull final ResourceHandler resourceHandler)
    {
        if (!Config.registerNewCraftingIngredientsAsItemStacks)
            return inputs;
        final Object[] result = new Object[inputs.length];
        for (int i = 0; i < inputs.length; i++)
            result[i] = itemStacksOnly(inputs[i], resourceHandler);
        return result;
    }

    public static void singleWayCompressionRecipe(@Nonnull final List<Resource> smallerAndBiggerResources, final int smaller, final int bigger)
    {
        for (final Resource resource : smallerAndBiggerResources) {
            // У ресурса может не быть нужного kind'а (например, только слиток без
            // блока) — раньше это был NPE и обрыв всей регистрации рецептов.
            final UniResourceContainer smallerContainer = resource.getChild(smaller);
            final UniResourceContainer biggerContainer = resource.getChild(bigger);
            if (smallerContainer == null || biggerContainer == null)
                continue;
            recipes.add(new ShapedOreRecipe(biggerContainer.getMainEntry(), "SSS", "SSS", "SSS", 'S', smallerContainer.name));
        }
    }

    public static void resourcesToCompressionRecipes(@Nonnull final Collection<Resource> resources, final int... smallerToBigger)
    {
        UniResourceContainer smaller, bigger;
        for (Resource resource : resources)
            for (int i = 0; i < smallerToBigger.length - 1; i++)
                if ((smaller = resource.getChild(smallerToBigger[i])) != null && (bigger = resource.getChild(smallerToBigger[i + 1])) != null)
                    createCompressionRecipe(smaller, bigger);
    }

    private static void createCompressionRecipe(@Nonnull final UniResourceContainer smaller, final UniResourceContainer bigger)
    {
        recipes.add(new ShapedOreRecipe(bigger.getMainEntry(), "SSS", "SSS", "SSS", 'S', smaller.name));
        recipes.add(new ShapelessOreRecipe(smaller.getMainEntry(9), bigger.name));
    }
}