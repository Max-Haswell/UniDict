package wanion.unidict.resource;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.MetaItem;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.common.SpecificEntryItemStackComparator;
import wanion.unidict.common.SpecificKindItemStackComparator;
import wanion.unidict.common.Util;
import wanion.unidict.helper.NEIHelper;

import javax.annotation.Nonnull;
import java.util.*;

import static wanion.unidict.Config.*;

public final class UniResourceContainer
{
    public final String name;
    public final int kind;
    private final int id;
    private final List<ItemStack> entries;
    private final int initialSize;
    private boolean sort = false;
    private boolean updated = false;
    private Item mainEntryItem;
    private int mainEntryMeta;
    private int[] hashes;

    public UniResourceContainer(@Nonnull final String name, final int kind)
    {
        this.name = name;
        // getId() отдаёт Integer и null, если записи нет: раньше авто-распаковка в int
        // давала голый NullPointerException вместо понятного сообщения (например, когда
        // customUnifiedResources ссылается на несуществующую запись).
        final Integer oreDictId = UniOreDictionary.getId(name);
        if (oreDictId == null || (entries = UniOreDictionary.get(oreDictId)) == null)
            throw new RuntimeException("UniDict: ore dictionary entry \"" + name + "\" does not exist (something broke the Ore Dictionary).");
        this.id = oreDictId;
        this.kind = kind;
        initialSize = entries.size();
    }

    public UniResourceContainer(@Nonnull final String name, final int kind, final boolean sort)
    {
        this(name, kind);
        setSort(sort);
    }

    public ItemStack getMainEntry()
    {
        return new ItemStack(mainEntryItem, 1, mainEntryMeta);
    }

    public ItemStack getMainEntry(final int size)
    {
        return new ItemStack(mainEntryItem, size, mainEntryMeta);
    }

    public List<ItemStack> getEntries()
    {
        return UniOreDictionary.getUn(id);
    }

    boolean updateEntries()
    {
        if (entries.isEmpty())
            return false;
        if (updated)
            return true;
        if (sort && initialSize != entries.size())
            sort();
        final ItemStack mainEntry = entries.get(0);
        mainEntryMeta = (mainEntryItem = mainEntry.getItem()).getDamage(mainEntry);
        hashes = MetaItem.getArray(entries);
        if (sort) {
            if (autoHideInNEI)
                removeBadEntriesFromNEI();
            if (keepOneEntry && isKeepOneEntryAllowed())
                keepOneEntry();
        }
        return updated = true;
    }

    int[] getHashes()
    {
        return hashes != null ? hashes : new int[0];
    }

    private boolean isKeepOneEntryAllowed()
    {
        final String kindName = Resource.getNameOfKind(kind);
        return keepOneEntryBlackListsAsWhiteLists
                ? keepOneEntryEntryBlackSet.contains(name) || keepOneEntryKindBlackSet.contains(kindName)
                : !keepOneEntryEntryBlackSet.contains(name) && !keepOneEntryKindBlackSet.contains(kindName);
    }

    private void keepOneEntry()
    {
        if (entries.size() == 1)
            return;
        final Set<ItemStack> keepOneEntryBlackSet = ResourceHandler.keepOneEntryBlackSet;
        if (!keepOneEntryBlackSet.isEmpty()) {
            for (Iterator<ItemStack> keepOneEntryIterator = entries.subList(1, entries.size()).iterator(); keepOneEntryIterator.hasNext(); )
                if (!keepOneEntryBlackSet.contains(keepOneEntryIterator.next()))
                    keepOneEntryIterator.remove();
        } else entries.subList(1, entries.size()).clear();
    }

    private void removeBadEntriesFromNEI()
    {
        if (entries.size() <= 1)
            return;
        if (UniResourceHandler.getKindBlackSet().contains(kind))
            return;
        if (Config.hideInNEIEntryBlackSet.contains(name))
            return;
        // Раньше здесь был name.replace(kindName, "") — replace бьёт по ЛЮБОМУ вхождению,
        // поэтому "dustTinyCopper" при kind "dust" превращался в "TinyCopper" и не совпадал
        // с ресурсом "Copper" из конфига. Теперь срезается только префикс kind'а.
        final String kindName = Resource.getNameOfKind(kind);
        final String resourceName = (kindName != null && name.startsWith(kindName)) ? name.substring(kindName.length()) : name;
        if (Config.hideInNEIResourceBlackSet.contains(resourceName))
            return;
        // если entry/kind исключены из keepOneEntry, то по конфигу их можно не прятать
        if (Config.keepOneEntry && Config.keepOneEntryDisableHideFromNEI && !isKeepOneEntryAllowed())
            return;
        final TIntSet neiItemBlackSet = UniResourceHandler.getNEIItemBlackSet();
        // Записи с «любым уроном» (#32767) сравниваются по id предмета.
        final TIntSet neiItemBlackItemSet = UniResourceHandler.getNEIItemBlackItemSet();
        // keepOneEntry() оставляет записи модов из keepOneEntryModBlackList (это и есть
        // смысл опции). Раньше autoHideInNEI прятал их вместе с остальными: предмет
        // оставался в OreDict, но игрок его в NEI не видел — опция «оставить» работала
        // наполовину.
        final TIntSet keepForMods = new TIntHashSet();
        if (Config.keepOneEntry)
            for (final ItemStack keepStack : ResourceHandler.keepOneEntryBlackSet)
                keepForMods.add(MetaItem.get(keepStack));
        entries.subList(1, entries.size()).forEach(itemStack -> {
            final int hash = MetaItem.get(itemStack);
            if (!neiItemBlackSet.contains(hash) && !neiItemBlackItemSet.contains(hash & 0xFFFF) && !keepForMods.contains(hash))
                NEIHelper.hide(itemStack);
        });
    }

    public Comparator<ItemStack> getComparator()
    {
        if (enableSpecificEntrySort && SpecificEntryItemStackComparator.hasComparatorForEntry(name))
            return SpecificEntryItemStackComparator.getComparatorFor(name);
        return enableSpecificKindSort ? SpecificKindItemStackComparator.getComparatorFor(kind) : Util.itemStackComparatorByModName;
    }

    void setSort(final boolean sort)
    {
        if (this.sort = sort)
            sort();
    }

    public void sort()
    {
        final Comparator<ItemStack> itemStackComparator = getComparator();
        if (itemStackComparator != null)
            Collections.sort(entries, itemStackComparator);
    }

    @Override
    public String toString()
    {
        return name;
    }
}