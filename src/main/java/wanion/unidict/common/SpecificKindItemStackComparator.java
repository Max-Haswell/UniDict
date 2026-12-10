package wanion.unidict.common;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.map.TIntObjectMap;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.TIntObjectHashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.util.Comparator;

import static wanion.unidict.common.Util.getModName;

public final class SpecificKindItemStackComparator implements Comparator<ItemStack>
{
    private static TIntObjectMap<SpecificKindItemStackComparator> kindSpecificComparators = new TIntObjectHashMap<>();
    private final TObjectIntMap<String> ownerOfKind;

    private SpecificKindItemStackComparator(final int kind)
    {
        if ((ownerOfKind = Config.getOwnerOfEveryKindMap(kind)) == null)
            throw new RuntimeException("this exception should be called: ThisShouldNeverHappenException.");
    }

    public static synchronized SpecificKindItemStackComparator getComparatorFor(final int kind)
    {
        if (!kindSpecificComparators.containsKey(kind))
            kindSpecificComparators.put(kind, new SpecificKindItemStackComparator(kind));
        return kindSpecificComparators.get(kind);
    }

    /**
     * Раньше здесь присваивался {@code null}: после {@code loadComplete} любой поздний
     * вызов {@link #getComparatorFor(int)} (сортировка ресурса из API, перезагрузка
     * скриптов CraftTweaker) падал с {@code NullPointerException}. Теперь карта просто
     * очищается и остаётся рабочей.
     */
    public static void nullify()
    {
        kindSpecificComparators.clear();
    }

    @Override
    public int compare(@Nonnull final ItemStack itemStack1, @Nonnull final ItemStack itemStack2)
    {
        final String stack1ModName = getModName(itemStack1), stack2ModName = getModName(itemStack2);
        if (Config.keepOneEntry && Config.keepOneEntryModBlackSet.contains(stack1ModName))
            ResourceHandler.addToKeepOneEntryModBlackSet(itemStack1);
        final int index1 = getIndex(stack1ModName), index2 = ownerOfKind.get(stack2ModName);
        if (index1 != index2)
            return index1 < index2 ? -1 : 1;
        final int modNameComparison = stack1ModName.compareTo(stack2ModName);
        if (modNameComparison != 0)
            return modNameComparison;
        if (itemStack1.getItem() != itemStack2.getItem())
            return Integer.compare(Item.getIdFromItem(itemStack1.getItem()), Item.getIdFromItem(itemStack2.getItem()));
        return Integer.compare(itemStack1.getItemDamage(), itemStack2.getItemDamage());
    }

    private int getIndex(ItemStack itemStack)
    {
        return ownerOfKind.get(getModName(itemStack));
    }

    private int getIndex(String modName)
    {
        return ownerOfKind.get(modName);
    }
}