package wanion.unidict.api.helper;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.map.TIntObjectMap;
import gnu.trove.map.hash.TIntObjectHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict.IDependence;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FurnaceUniHelper implements IDependence
{
    @SuppressWarnings("unchecked")
    private final Map<ItemStack, ItemStack> furnaceRecipes = FurnaceRecipes.smelting().getSmeltingList();
    private final TIntObjectMap<List<ItemStack>> smartFurnaceRecipes = new TIntObjectHashMap<>();

    /** Размер карты на момент построения индекса: если он изменился, индекс устарел. */
    private int indexedSize;

    private FurnaceUniHelper()
    {
        reindex();
    }

    public void remove(@Nonnull final ItemStack itemStack)
    {
        if (itemStack == null)
            return;
        remove(MetaItem.get(itemStack));
    }

    public void remove (final int hash)
    {
        // hash == 0 — «предмет не зарегистрирован» (MetaItem отдаёт 0 для null и
        // невалидных стеков). Раньше в индекс такие записи не попадали, но и
        // отдельного запрета не было: remove(0) мог удалить чужие рецепты.
        if (hash == 0)
            return;
        // Рецепты добавляются интеграциями и другими модами уже после создания
        // хелпера — тогда индекс не знает о новых входах и remove() их не находил.
        if (indexedSize != furnaceRecipes.size())
            reindex();
        final List<ItemStack> furnaceInputStacks = smartFurnaceRecipes.get(hash);
        if (furnaceInputStacks == null)
            return;
        for (final ItemStack input : new ArrayList<>(furnaceInputStacks))
            furnaceRecipes.remove(input);
        smartFurnaceRecipes.remove(hash);
        indexedSize = furnaceRecipes.size();
    }

    private void reindex()
    {
        smartFurnaceRecipes.clear();
        for (final ItemStack furnaceInputStack : furnaceRecipes.keySet()) {
            final int hash = MetaItem.get(furnaceInputStack);
            if (hash == 0)
                continue;
            List<ItemStack> furnaceInputStacks = smartFurnaceRecipes.get(hash);
            if (furnaceInputStacks == null) {
                furnaceInputStacks = new ArrayList<>();
                smartFurnaceRecipes.put(hash, furnaceInputStacks);
            }
            furnaceInputStacks.add(furnaceInputStack);
        }
        indexedSize = furnaceRecipes.size();
    }
}