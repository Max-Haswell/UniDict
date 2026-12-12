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
import wanion.unidict.UniDict;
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

    /**
     * Сортировка по приоритету мода из {@code S:ownerOfEveryThing}.
     *
     * <p>Компаратор обязан соблюдать контракт: раньше он возвращал только -1 или 0, из-за чего
     * для «перевёрнутой» пары получалось 0 вместо 1 (TimSort на больших списках OreDict мог
     * бросить {@code IllegalArgumentException: Comparison method violates its general contract!}),
     * а равные приоритеты не имели детерминированного порядка.</p>
     */
    public static final Comparator<ItemStack> itemStackComparatorByModName = (!enableSpecificKindSort) ? new Comparator<ItemStack>()
    {
        @Override
        public int compare(ItemStack itemStack1, ItemStack itemStack2) {
            final String modName1 = getModName(itemStack1), modName2 = getModName(itemStack2);
            if (Config.keepOneEntry && Config.keepOneEntryModBlackSet.contains(modName1))
                ResourceHandler.addToKeepOneEntryModBlackSet(itemStack1);
            final int index1 = ownerOfEveryThing.get(modName1), index2 = ownerOfEveryThing.get(modName2);
            if (index1 != index2)
                return index1 < index2 ? -1 : 1;
            final int modNameComparison = modName1.compareTo(modName2);
            if (modNameComparison != 0)
                return modNameComparison;
            if (itemStack1.getItem() != itemStack2.getItem())
                return Integer.compare(Item.getIdFromItem(itemStack1.getItem()), Item.getIdFromItem(itemStack2.getItem()));
            return Integer.compare(itemStack1.getItemDamage(), itemStack2.getItemDamage());
        }
    } : null;

    @SuppressWarnings("unchecked")
    /**
     * Читает поле через рефлексию. Ошибка (нет поля, другой тип, {@code null} у статического
     * поля вместо инстанса) раньше гасилась {@code printStackTrace()} — интеграция молча
     * пропускала свой патч, и в {@code latest.log} не было ни строчки. Теперь причина
     * пишется в лог мода.
     */
    public static <T, E extends T> E getField(Class clas, String name, Object instance, Class<T> expectedClass) {
        try {
            final Field field = clas.getDeclaredField(name);
            field.setAccessible(true);
            return (E) expectedClass.cast(field.get(instance));
        } catch (Exception e) {
            final String message = "UniDict couldn't read the field " + clas.getName() + '.' + name
                    + " as " + expectedClass.getName();
            if (UniDict.getLogger() != null)
                UniDict.getLogger().warn(message, e);
            else
                e.printStackTrace();
        }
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

    /**
     * Выставляет поле через рефлексию.
     *
     * <p>Раньше любая ошибка (поле стало {@code final}, несовпадение типа значения —
     * например, мод переименовал {@code String[]} в {@code boolean}) уходила в
     * {@code printStackTrace()}, то есть в stderr мимо лога: правка конфига «не
     * применялась» без единого следа в {@code latest.log}. Теперь причина пишется
     * в лог мода, а результат возвращается вызывающему.</p>
     *
     * @return {@code true}, если значение удалось записать
     */
    public static <E> boolean setField(Class clas, String name, Object instance, E newInstance) {
        try {
            final Field field = clas.getDeclaredField(name);
            field.setAccessible(true);
            field.set(instance, newInstance);
            return true;
        } catch (Exception e) {
            final String message = "UniDict couldn't set the field " + clas.getName() + '.' + name
                    + " (value type: " + (newInstance != null ? newInstance.getClass().getName() : "null") + ")";
            if (UniDict.getLogger() != null)
                UniDict.getLogger().warn(message, e);
            else
                e.printStackTrace();
            return false;
        }
    }

    /**
     * Разбирает список строк вида {@code modid:item#meta} в ItemStack'и.
     * Используется конфигом ({@code itemStacksNamesToIgnore}) и интеграциями.
     * Некорректные имена и метаданные молча пропускаются.
     */
    @Nonnull
    public static List<ItemStack> stringListToItemStackList(@Nonnull final List<String> stringList) {
        final List<ItemStack> itemStackList = new ArrayList<>();
        for (final String rawItemName : stringList) {
            if (rawItemName == null)
                continue;
            // Пробелы вокруг записи (типично после ручной правки cfg) делали имя
            // невалидным, и строка молча выпадала из списка.
            final String itemName = rawItemName.trim();
            if (itemName.isEmpty())
                continue;
            final int separatorChar = itemName.indexOf('#');
            final Item item;
            try {
                item = (Item) GameData.getItemRegistry().getObject(new ResourceLocation(separatorChar == -1 ? itemName : itemName.substring(0, separatorChar).trim()));
            } catch (RuntimeException ignored) {
                // Кривое имя не должно ломать инициализацию мода.
                continue;
            }
            if (item == null)
                continue;
            int metadata = 0;
            if (separatorChar != -1) {
                try {
                    metadata = Integer.parseInt(itemName.substring(separatorChar + 1).trim());
                } catch (NumberFormatException ignored) {
                    continue;
                }
            }
            itemStackList.add(new ItemStack(item, 1, metadata));
        }
        return itemStackList;
    }

    @Nonnull
    public static String getModName(final ItemStack itemStack) {
        if (itemStack == null || itemStack.getItem() == null)
            return "unknown";
        final String name = GameData.getItemRegistry().getNameForObject(itemStack.getItem());
        if (name == null)
            return "unknown";
        final int colon = name.indexOf(58);
        return colon == -1 ? name : name.substring(0, colon);
    }
}