package wanion.unidict.helper;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 1.1. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/1.1/.
 */

import gnu.trove.map.TIntLongMap;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.TIntLongHashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import net.minecraft.item.ItemStack;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.UniDict.IDependence;
import wanion.unidict.api.UniDictAPI;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.UniResourceContainer;

import java.util.List;

public final class ResourceHelper implements IDependence
{
    private final TObjectIntMap<List> oreKindMap = new TObjectIntHashMap<>();
    private final TIntLongMap stackKindMap = new TIntLongHashMap();

    public long get(final Object thing)
    {
        return (thing instanceof ItemStack) ? stackKindMap.get(MetaItem.get((ItemStack) thing)) : (thing instanceof List) ? oreKindMap.get(thing) : 0;
    }

    public void prepare(int kind)
    {
        if (kind == 0)
            return;
        // API берём в момент вызова: раньше ссылка кэшировалась в конструкторе и могла
        // быть null, если хелпер создавали до регистрации зависимостей.
        final UniDictAPI uniDictAPI = UniDict.getAPI();
        if (uniDictAPI == null) {
            UniDict.getLogger().warn("ResourceHelper.prepare(" + kind + ") called before UniDictAPI is available, skipping.");
            return;
        }
        for (final Resource resource : uniDictAPI.getResources(kind)) {
            final UniResourceContainer child = resource.getChild(kind);
            if (child == null)
                continue;
            final List<ItemStack> entries = child.getEntries();
            if (entries == null)
                continue;
            oreKindMap.put(entries, kind);
            MetaItem.populateMap(entries, stackKindMap, kind);
        }
    }
}