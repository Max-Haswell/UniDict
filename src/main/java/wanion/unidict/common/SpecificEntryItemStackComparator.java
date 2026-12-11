package wanion.unidict.common;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.gson.stream.JsonReader;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.UniDict;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.io.File;
import java.io.FileReader;
import java.util.Comparator;

import static wanion.unidict.common.Reference.MOD_NAME;
import static wanion.unidict.common.Reference.SLASH;
import static wanion.unidict.common.Util.getModName;

/**
 * Сортирует ItemStack'и конкретного ore dictionary entry согласно
 * {@code config/UniDict/specificEntrySorting.json}:
 * <pre>
 * [
 *   { "entryName": "oreCopper", "modIdPriorityList": ["minecraft", "thermalfoundation", "ic2"] }
 * ]
 * </pre>
 * В отличие от версии из 1.12.2 компаратор соблюдает контракт {@link Comparator}:
 * для любых двух неравных элементов возвращается -1 или 1, а не 0.
 */
public final class SpecificEntryItemStackComparator implements Comparator<ItemStack>
{
    public static final THashMap<String, SpecificEntryItemStackComparator> entrySpecificComparators = new THashMap<>();
    private static boolean initialized = false;
    private final TObjectIntMap<String> ownerOfEntry;

    private SpecificEntryItemStackComparator(@Nonnull final TObjectIntMap<String> ownerOfEntry)
    {
        this.ownerOfEntry = ownerOfEntry;
    }

    public static synchronized SpecificEntryItemStackComparator getComparatorFor(@Nonnull final String entryName)
    {
        if (!initialized)
            init();
        return entrySpecificComparators.get(entryName);
    }

    public static synchronized boolean hasComparatorForEntry(@Nonnull final String entryName)
    {
        if (!initialized)
            init();
        return entrySpecificComparators.containsKey(entryName);
    }

    private static void init()
    {
        initialized = true;
        final File jsonFile = new File("." + SLASH + "config" + SLASH + MOD_NAME + SLASH + "specificEntrySorting.json");
        try {
            if (!jsonFile.exists() && !jsonFile.createNewFile()) {
                UniDict.getLogger().error("UniDict couldn't create the specificEntrySorting.json file.");
                return;
            }
            if (jsonFile.length() == 0L)
                return;
            try (final JsonReader jsonReader = new JsonReader(new FileReader(jsonFile))) {
                jsonReader.beginArray();
                while (jsonReader.hasNext()) {
                    // Порядок ключей в объекте не гарантирован: раньше разбор ждал
                    // строго "entryName", затем "modIdPriorityList", и запись молча
                    // пропускалась, если поля шли иначе или было лишнее поле.
                    jsonReader.beginObject();
                    String entryName = null;
                    TObjectIntMap<String> ownerOfEntry = null;
                    while (jsonReader.hasNext()) {
                        final String name = jsonReader.nextName();
                        if ("entryName".equals(name)) {
                            entryName = jsonReader.nextString();
                        } else if ("modIdPriorityList".equals(name)) {
                            jsonReader.beginArray();
                            ownerOfEntry = new TObjectIntHashMap<>(10, 1, Integer.MAX_VALUE);
                            int i = 0;
                            while (jsonReader.hasNext())
                                ownerOfEntry.put(jsonReader.nextString(), i++);
                            jsonReader.endArray();
                        } else {
                            jsonReader.skipValue();
                        }
                    }
                    jsonReader.endObject();
                    if (entryName != null && ownerOfEntry != null)
                        entrySpecificComparators.put(entryName, new SpecificEntryItemStackComparator(ownerOfEntry));
                }
                jsonReader.endArray();
            }
        } catch (Throwable e) {
            // Раньше причина (битый JSON, неверный порядок полей) уходила в stderr:
            // в логе оставалась одна строка без деталей.
            UniDict.getLogger().error("UniDict couldn't read the specificEntrySorting.json file.", e);
        }
    }

    @Override
    public int compare(@Nonnull final ItemStack itemStack1, @Nonnull final ItemStack itemStack2)
    {
        final String stack1ModName = getModName(itemStack1), stack2ModName = getModName(itemStack2);
        if (Config.keepOneEntry && Config.keepOneEntryModBlackSet.contains(stack1ModName))
            ResourceHandler.addToKeepOneEntryModBlackSet(itemStack1);
        final int index1 = ownerOfEntry.get(stack1ModName), index2 = ownerOfEntry.get(stack2ModName);
        if (index1 != index2)
            return index1 < index2 ? -1 : 1;
        final int modNameComparison = stack1ModName.compareTo(stack2ModName);
        if (modNameComparison != 0)
            return modNameComparison;
        if (itemStack1.getItem() != itemStack2.getItem())
            return Integer.compare(Item.getIdFromItem(itemStack1.getItem()), Item.getIdFromItem(itemStack2.getItem()));
        return Integer.compare(itemStack1.getItemDamage(), itemStack2.getItemDamage());
    }
}
