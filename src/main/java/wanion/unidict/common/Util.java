package wanion.unidict.common;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.registry.GameData;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import wanion.unidict.Config;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static wanion.unidict.Config.enableSpecificKindSort;
import static wanion.unidict.Config.ownerOfEveryThing;

public final class Util
{
    private Util() {}

    public static final Comparator<ItemStack> itemStackComparatorByModName = (!enableSpecificKindSort) ? new Comparator<ItemStack>()
    {
        @Override
        public int compare(ItemStack itemStack1, ItemStack itemStack2) {
            String stack1ModName = getModName(itemStack1);
            if (Config.keepOneEntry && Config.keepOneEntryModBlackSet.contains(stack1ModName))
                ResourceHandler.addToKeepOneEntryModBlackSet(itemStack1);
            return getIndex(stack1ModName) < getIndex(itemStack2) ? -1 : 0;
        }

        private long getIndex(ItemStack itemStack) {
            return ownerOfEveryThing.get(getModName(itemStack));
        }

        private long getIndex(String modName) {
            return ownerOfEveryThing.get(modName);
        }
    } : null;

    @SuppressWarnings("unchecked")
    public static <T, E extends T> E getField(Class clas, String name, Object instance, Class<T> expectedClass) {
        try {
            final Field field = clas.getDeclaredField(name);
            field.setAccessible(true);
            return (E) expectedClass.cast(field.get(instance));
        } catch (Exception e) { e.printStackTrace(); }
        return null;
    }

    public static boolean classExists(@Nonnull final String className) {
        try {
            Class.forName(className, false, Util.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasField(Class<?> clas, String name) {
        try {
            clas.getDeclaredField(name);
            return true;
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    public static <E> void setField(Class clas, String name, Object instance, E newInstance) {
        try {
            final Field field = clas.getDeclaredField(name);
            field.setAccessible(true);
            field.set(instance, newInstance);
        } catch (Exception e) { e.printStackTrace(); }
    }

    /**
     * Разбирает список строк вида {@code modid:item#meta} в ItemStack'и.
     * Используется конфигом ({@code itemStacksNamesToIgnore}) и интеграциями.
     * Некорректные имена и метаданные молча пропускаются.
     */
    @Nonnull
    public static List<ItemStack> stringListToItemStackList(@Nonnull final List<String> stringList) {
        final List<ItemStack> itemStackList = new ArrayList<>();
        for (final String itemName : stringList) {
            if (itemName == null || itemName.isEmpty())
                continue;
            final int separatorChar = itemName.indexOf('#');
            final Item item = (Item) GameData.getItemRegistry().getObject(new ResourceLocation(separatorChar == -1 ? itemName : itemName.substring(0, separatorChar)));
            if (item == null)
                continue;
            int metadata = 0;
            if (separatorChar != -1) {
                try {
                    metadata = Integer.parseInt(itemName.substring(separatorChar + 1));
                } catch (NumberFormatException ignored) {
                    continue;
                }
            }
            itemStackList.add(new ItemStack(item, 1, metadata));
        }
        return itemStackList;
    }

    public static String getModName(final ItemStack itemStack) {
        String name = GameData.getItemRegistry().getNameForObject(itemStack.getItem());
        return name.substring(0, name.indexOf(58));
    }
}