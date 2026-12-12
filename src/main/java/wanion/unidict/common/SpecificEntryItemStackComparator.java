package wanion.unidict.common;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.UniDict;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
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

    /**
     * Разбор {@code specificEntrySorting.json}.
     *
     * <p>Файл пишет пользователь, поэтому к нему нельзя относиться как к эталонному JSON:
     * раньше потоковый {@code JsonReader} падал на первой же «неправильной» записи
     * (например, {@code "entryName": 123} или {@code "modIdPriorityList": "ic2"}),
     * и из-за одной опечатки терялся **весь** файл. Теперь дерево разбирается целиком,
     * а некорректная запись пропускается с отдельным сообщением — остальные работают.
     */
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
            final StringBuilder text = new StringBuilder();
            try (final BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(jsonFile), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null)
                    text.append(line).append('\n');
            }
            final JsonElement root = new JsonParser().parse(text.toString());
            if (root == null || !root.isJsonArray()) {
                UniDict.getLogger().error("UniDict: specificEntrySorting.json must contain a JSON array of objects, e.g. [ { \"entryName\": \"oreCopper\", \"modIdPriorityList\": [ \"minecraft\", \"ic2\" ] } ].");
                return;
            }
            final JsonArray array = root.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                final JsonElement element = array.get(i);
                if (element == null || !element.isJsonObject()) {
                    UniDict.getLogger().warn("UniDict: specificEntrySorting.json, запись #" + i + " — ожидался объект, пропущено.");
                    continue;
                }
                final JsonObject object = element.getAsJsonObject();
                final JsonElement nameElement = object.get("entryName");
                final JsonElement priorityElement = object.get("modIdPriorityList");
                if (nameElement == null || !nameElement.isJsonPrimitive() || !nameElement.getAsJsonPrimitive().isString()) {
                    UniDict.getLogger().warn("UniDict: specificEntrySorting.json, запись #" + i + " — \"entryName\" должен быть строкой, пропущено.");
                    continue;
                }
                if (priorityElement == null || !priorityElement.isJsonArray()) {
                    UniDict.getLogger().warn("UniDict: specificEntrySorting.json, запись #" + i + " — \"modIdPriorityList\" должен быть массивом строк, пропущено.");
                    continue;
                }
                final TObjectIntMap<String> ownerOfEntry = new TObjectIntHashMap<>(10, 1, Integer.MAX_VALUE);
                final JsonArray priority = priorityElement.getAsJsonArray();
                int index = 0;
                for (int j = 0; j < priority.size(); j++) {
                    final JsonElement modId = priority.get(j);
                    if (modId == null || !modId.isJsonPrimitive() || !modId.getAsJsonPrimitive().isString())
                        continue;
                    final String value = modId.getAsString().trim();
                    if (!value.isEmpty())
                        ownerOfEntry.put(value, index++);
                }
                final String entryName = nameElement.getAsString().trim();
                if (entryName.isEmpty() || ownerOfEntry.isEmpty()) {
                    UniDict.getLogger().warn("UniDict: specificEntrySorting.json, запись #" + i + " — пустое имя записи или пустой список модов, пропущено.");
                    continue;
                }
                entrySpecificComparators.put(entryName, new SpecificEntryItemStackComparator(ownerOfEntry));
            }
        } catch (Throwable e) {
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
