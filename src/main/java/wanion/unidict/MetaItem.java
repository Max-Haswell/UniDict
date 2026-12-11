package wanion.unidict;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.registry.FMLControlledNamespacedRegistry;
import cpw.mods.fml.common.registry.GameData;
import gnu.trove.iterator.TIntIterator;
import gnu.trove.list.TIntList;
import gnu.trove.list.array.TIntArrayList;
import gnu.trove.map.TIntLongMap;
import gnu.trove.map.TIntObjectMap;
import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.List;

@SuppressWarnings("unused")
public final class MetaItem
{
    private static final FMLControlledNamespacedRegistry<Item> itemRegistry = GameData.getItemRegistry();

    private MetaItem() {}

    public static int get(final ItemStack itemStack)
    {
        Item item;
        if (itemStack == null || (item = itemStack.getItem()) == null)
            return 0;
        final int id = itemRegistry.getId(item);
        return id > 0 ? item.getDamage(itemStack) == OreDictionary.WILDCARD_VALUE ? id : id | item.getDamage(itemStack) + 1 << 16 : 0;
    }

    public static int get(final Item item)
    {
        if (item == null)
            return 0;
        final int id = itemRegistry.getIDForObject(item);
        return id > 0 ? id | 65536 : 0;
    }

    /**
     * Обратное преобразование ключа в {@link ItemStack}.
     *
     * <p>Ключ кодируется как {@code id | ((damage + 1) << 16)}; для
     * {@code WILDCARD_VALUE} старшие биты нулевые. Раньше здесь было
     * {@code key ^ (key & 65536)} (снимался только бит 16) и {@code key >> 16}
     * без вычитания единицы: для любого предмета с meta &gt; 0 получался чужой id
     * (часто {@code null} в реестре) и сдвинутая meta, а размер стека был 0.</p>
     */
    public static ItemStack toItemStack(final int metaItemKey)
    {
        if (metaItemKey <= 0)
            return null;
        final Item item = itemRegistry.getRaw(metaItemKey & 0xFFFF);
        if (item == null)
            return null;
        final int encodedDamage = metaItemKey >>> 16;
        return new ItemStack(item, 1, encodedDamage == 0 ? OreDictionary.WILDCARD_VALUE : encodedDamage - 1);
    }

    public static int getCumulative(final Object[] objects, final ResourceHandler resourceHandler)
    {
        int cumulativeKey = 0;
        for (final Object object : objects)
            if (object instanceof ItemStack)
                cumulativeKey += get(resourceHandler.getMainItemStack((ItemStack) object));
            else if (object instanceof List && !((List) object).isEmpty()) {
                // В списке входа не всегда ItemStack: бывают имена OreDict, null и
                // смешанные списки. Раньше это был ClassCastException/NPE.
                final Object first = ((List) object).get(0);
                if (first instanceof ItemStack)
                    cumulativeKey += get((ItemStack) first);
            }
        return cumulativeKey;
    }

    public static int getCumulative(final ItemStack... itemStacks)
    {
        int cumulativeKey = 0;
        for (final ItemStack itemStack : itemStacks)
            cumulativeKey += get(itemStack);
        return cumulativeKey;
    }

    /**
     * Ключ набора ингредиентов для группировки рецептов.
     *
     * <p>Раньше каждый исследователь рецептов считал {@code key += 31 * value}: сумма
     * не чувствительна к порядку и легко даёт одинаковый ключ для разных наборов
     * (например, [1, 2] и [2, 1] — это ожидаемо, а [1, 30] и [30, 1] совпадут с [10, 21]).
     * Полиномиальный хеш по отсортированному списку таких совпадений практически не даёт.</p>
     *
     * @param sortedKeys ключи ингредиентов, отсортированные по возрастанию
     */
    public static int getRecipeKey(@Nonnull final TIntList sortedKeys)
    {
        int key = 0;
        for (final TIntIterator keysIterator = sortedKeys.iterator(); keysIterator.hasNext(); )
            key = key * 31 + keysIterator.next();
        return key;
    }

    public static int[] getArray(final Collection<ItemStack> itemStackCollection)
    {
        return getList(itemStackCollection).toArray();
    }

    public static TIntList getList(final Collection<ItemStack> itemStackCollection)
    {
        final TIntList keys = new TIntArrayList();
        int hash;
        for (final ItemStack itemStack : itemStackCollection)
            if ((hash = get(itemStack)) != 0)
                keys.add(hash);
        return keys;
    }

    public static TIntList getList(@Nonnull final Object[] objects, @Nonnull final ResourceHandler resourceHandler)
    {
        final TIntList keys = new TIntArrayList();
        int bufKey;
        for (final Object object : objects)
            if (object instanceof ItemStack) {
                if ((bufKey = get(resourceHandler.getMainItemStack((ItemStack) object))) > 0)
                    keys.add(bufKey);
            } else if (object instanceof List && !((List) object).isEmpty()) {
                final Object first = ((List) object).get(0);
                if (first instanceof ItemStack && (bufKey = get((ItemStack) first)) > 0)
                    keys.add(bufKey);
            }
        return keys;
    }

    public static TIntSet getSet(final Collection<Resource> resourceCollection, final int kind)
    {
        final TIntSet keys = new TIntHashSet();
        resourceCollection.stream().filter(resource -> resource.hasChild(kind)).forEach(resource -> keys.addAll(getList(resource.getChild(kind).getEntries())));
        return keys;
    }

    public static TIntSet getSet(final Collection<ItemStack> itemStackCollection)
    {
        return new TIntHashSet(getList(itemStackCollection));
    }

    public static <E> void populateMap(final Collection<ItemStack> itemStackCollection, final TIntObjectMap<E> map, final E defaultValue)
    {
        for (final int id : getArray(itemStackCollection))
            map.put(id, defaultValue);
    }

    public static void populateMap(final Collection<ItemStack> itemStackCollection, final TIntLongMap map, long defaultValue)
    {
        for (final int id : getArray(itemStackCollection))
            map.put(id, defaultValue);
    }
}