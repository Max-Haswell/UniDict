package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import net.minecraft.item.ItemStack;
import wanion.unidict.UniDict;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Рефлексионная унификация чужих рецептов.
 *
 * <p>Моды, для которых нет dev-jar и которые нельзя скомпилировать напрямую
 * (Actually Additions, TechReborn и т.п.), хранят рецепты в статических списках.
 * Здесь мы находим такой список по имени класса и поля, обходим рецепты и заменяем
 * {@link ItemStack} на «главный» предмет ресурса. Если класс или поле не найдены —
 * интеграция просто ничего не делает (никаких падений: мод мог поменять API).</p>
 */
final class ReflectionUnifier
{
    private static final int MAX_DEPTH = 2;
    private static final java.util.List<String[]> EXTRA_REGISTRIES = new java.util.ArrayList<>();

    private ReflectionUnifier() {}

    /**
     * Добавляет реестр рецептов, который нужно унифицировать: используется конфигом
     * {@code S:reflectiveRecipeRegistries} и {@code UniDictAPI.registerReflectiveRecipeRegistry}.
     */
    static synchronized void addRegistry(@Nonnull final String className, @Nonnull final String fieldName)
    {
        if (className.isEmpty() || fieldName.isEmpty())
            return;
        for (final String[] registry : EXTRA_REGISTRIES)
            if (registry[0].equals(className) && registry[1].equals(fieldName))
                return;
        EXTRA_REGISTRIES.add(new String[]{className, fieldName});
    }

    @Nonnull
    static synchronized java.util.List<String[]> extraRegistries()
    {
        return new java.util.ArrayList<>(EXTRA_REGISTRIES);
    }

    /**
     * @return сколько ItemStack'ов удалось заменить.
     */
    static int unifyRegistry(@Nonnull final String className, @Nonnull final String fieldName, @Nonnull final ResourceHandler resourceHandler)
    {
        final Class<?> registryClass = classOrNull(className);
        if (registryClass == null)
            return 0;
        try {
            final Field field = registryClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            if (Modifier.isStatic(field.getModifiers()))
                return unifyValue(field.get(null), resourceHandler, new int[1], MAX_DEPTH);
            // Нестатическое поле: без экземпляра прочитать нельзя. Раньше это
            // возвращало 0 молча — пользователь не понимал, почему реестр не унифицирован.
            UniDict.getLogger().warn("[UniDict] " + className + '.' + fieldName + " is not static; use className#getterName#fieldName form instead.");
            return 0;
        } catch (NoSuchFieldException e) {
            UniDict.getLogger().debug("[UniDict] " + className + " has no field \"" + fieldName + "\", skipping.");
            return 0;
        } catch (Throwable e) {
            // Throwable, а не Exception: чтение статического поля запускает инициализацию
            // класса чужого мода, а она может упасть с NoClassDefFoundError/
            // ExceptionInInitializerError (нет зависимости). Это не должно ронять
            // поток интеграции целиком.
            UniDict.getLogger().error("[UniDict] Couldn't unify " + className + "." + fieldName + ": " + e);
            return 0;
        }
    }

    /**
     * То же, но реестр лежит в поле <b>синглтона</b>: {@code className.getter()#field}
     * (например, {@code zmaster587.libVulpes.recipe.RecipesMachine#getInstance#recipeList}).
     */
    static int unifyInstanceRegistry(@Nonnull final String className, @Nonnull final String getterName, @Nonnull final String fieldName, @Nonnull final ResourceHandler resourceHandler)
    {
        final Class<?> registryClass = classOrNull(className);
        if (registryClass == null)
            return 0;
        try {
            Object instance = null;
            for (final Method method : registryClass.getDeclaredMethods()) {
                if (method.getName().equals(getterName) && Modifier.isStatic(method.getModifiers()) && method.getParameterTypes().length == 0) {
                    method.setAccessible(true);
                    instance = method.invoke(null);
                    break;
                }
            }
            if (instance == null) {
                UniDict.getLogger().debug("[UniDict] " + className + " has no static " + getterName + "().");
                return 0;
            }
            for (Class<?> clazz = registryClass; clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
                try {
                    final Field field = clazz.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    return unifyValue(field.get(instance), resourceHandler, new int[1], MAX_DEPTH);
                } catch (NoSuchFieldException ignored) {
                }
            }
            UniDict.getLogger().debug("[UniDict] " + className + " has no field \"" + fieldName + "\".");
        } catch (Throwable e) {
            UniDict.getLogger().error("[UniDict] Couldn't unify " + className + "." + getterName + "()." + fieldName + ": " + e);
        }
        return 0;
    }

    /**
     * Заменяет ItemStack внутри значения (коллекция, карта, массив, объект рецепта).
     */
    static int unifyValue(final Object value, @Nonnull final ResourceHandler resourceHandler, @Nonnull final int[] counter, final int depth)
    {
        if (value == null)
            return counter[0];
        if (value instanceof ItemStack) {
            // ItemStack-значение заменяется на уровне контейнера, здесь только счётчик.
            return counter[0];
        }
        if (value instanceof List) {
            final List list = (List) value;
            // Раньше list.set(...) без защиты: неизменяемый список (unmodifiableList,
            // ImmutableList из Guava) бросал UnsupportedOperationException, и это
            // обрывало унификацию ВСЕГО реестра, а не одной записи.
            for (int i = 0; i < list.size(); i++) {
                final Object current = list.get(i);
                final Object unified = unifyItemStackOrValue(current, resourceHandler, counter, depth);
                if (unified != current)
                    replaceInPlace(list, i, unified, counter);
            }
            return counter[0];
        }
        if (value instanceof Collection) {
            final Collection collection = (Collection) value;
            final java.util.List<Object> copy = new java.util.ArrayList<>(collection.size());
            boolean changed = false;
            for (final Object element : collection) {
                final Object unified = unifyItemStackOrValue(element, resourceHandler, counter, depth);
                changed |= unified != element;
                copy.add(unified);
            }
            if (changed) {
                final int before = counter[0];
                try {
                    collection.clear();
                    collection.addAll(copy);
                } catch (UnsupportedOperationException ignored) {
                    // неизменяемая коллекция: обход выполнен, но переписать нельзя
                    counter[0] = before;
                }
            }
            return counter[0];
        }
        if (value instanceof Map) {
            final Map map = (Map) value;
            // Ключи карт тоже унифицируются: рецепты часто лежат в Map<ItemStack, ...>,
            // и раньше ключ оставался «чужим», хотя значение уже заменено.
            final java.util.LinkedHashMap<Object, Object> rebuilt = new java.util.LinkedHashMap<>(map.size());
            final java.util.LinkedHashMap<Object, Object> original = new java.util.LinkedHashMap<>(map.size());
            boolean keysChanged = false;
            boolean valuesChanged = false;
            for (final Object entryObject : map.entrySet()) {
                final Map.Entry entry = (Map.Entry) entryObject;
                final Object currentKey = entry.getKey();
                final Object currentValue = entry.getValue();
                original.put(currentKey, currentValue);
                final Object unifiedKey = unifyItemStackOrValue(currentKey, resourceHandler, counter, depth);
                final Object unifiedValue = unifyItemStackOrValue(currentValue, resourceHandler, counter, depth);
                keysChanged |= unifiedKey != currentKey;
                valuesChanged |= unifiedValue != currentValue;
                rebuilt.put(unifiedKey, unifiedValue);
            }
            if (!keysChanged) {
                // Обычный случай: ключи не менялись — правим только значения,
                // структурных изменений нет, неизменяемая карта просто пропускается.
                if (valuesChanged) {
                    final java.util.Iterator<Map.Entry> iterator = map.entrySet().iterator();
                    while (iterator.hasNext()) {
                        final Map.Entry entry = iterator.next();
                        final Object unifiedValue = rebuilt.get(entry.getKey());
                        if (unifiedValue != entry.getValue())
                            replaceInPlace(entry, unifiedValue, counter);
                    }
                }
                return counter[0];
            }
            // Ключи изменились: карту нужно пересобрать. Если она неизменяемая,
            // откатываем счётчик и правим хотя бы значения построчно.
            final int before = counter[0];
            try {
                map.clear();
                map.putAll(rebuilt);
            } catch (RuntimeException ignored) {
                // Не только UnsupportedOperationException: TreeMap с ключом, у которого
                // сменился тип/сравнимость, бросает ClassCastException, а карта, не
                // принимающая null, — IllegalArgumentException. Раньше в этом случае
                // map.clear() уже был выполнен, putAll падал, и реестр оставался ПУСТЫМ:
                // все рецепты мода пропадали. Теперь содержимое восстанавливается.
                counter[0] = before;
                try {
                    map.putAll(original);
                } catch (UnsupportedOperationException ignoredRestore) {
                    // карта неизменяемая — восстанавливать нечего, она и не менялась
                }
                for (final Object entryObject : map.entrySet()) {
                    final Map.Entry entry = (Map.Entry) entryObject;
                    final Object currentValue = entry.getValue();
                    final Object unifiedValue = unifyItemStackOrValue(currentValue, resourceHandler, counter, depth);
                    if (unifiedValue != currentValue)
                        replaceInPlace(entry, unifiedValue, counter);
                }
            }
            return counter[0];
        }
        if (value instanceof Object[]) {
            final Object[] array = (Object[]) value;
            for (int i = 0; i < array.length; i++)
                array[i] = unifyItemStackOrValue(array[i], resourceHandler, counter, depth);
            return counter[0];
        }
        if (depth > 0 && isRecipeObject(value))
            return unifyFields(value, resourceHandler, counter, depth - 1);
        return counter[0];
    }

    /**
     * Безопасная замена элемента списка: если список неизменяемый, счётчик
     * откатывается (предмет фактически не заменён).
     */
    private static void replaceInPlace(final List list, final int index, final Object unified, @Nonnull final int[] counter)
    {
        final int before = counter[0];
        try {
            list.set(index, unified);
        } catch (UnsupportedOperationException ignored) {
            counter[0] = before;
        }
    }

    /**
     * Безопасная замена значения записи карты (для неизменяемых карт).
     */
    private static void replaceInPlace(final Map.Entry entry, final Object unified, @Nonnull final int[] counter)
    {
        final int before = counter[0];
        try {
            entry.setValue(unified);
        } catch (UnsupportedOperationException ignored) {
            counter[0] = before;
        }
    }

    private static Object unifyItemStackOrValue(final Object value, @Nonnull final ResourceHandler resourceHandler, @Nonnull final int[] counter, final int depth)
    {
        if (value instanceof ItemStack) {
            final ItemStack itemStack = (ItemStack) value;
            final ItemStack unified = resourceHandler.getMainItemStack(itemStack);
            if (unified != null && unified != itemStack) {
                counter[0]++;
                return unified;
            }
            return itemStack;
        }
        unifyValue(value, resourceHandler, counter, depth);
        return value;
    }

    private static int unifyFields(@Nonnull final Object recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final int[] counter, final int depth)
    {
        for (Class<?> clazz = recipe.getClass(); clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
            for (final Field field : clazz.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive() || field.getType().isEnum())
                    continue;
                try {
                    field.setAccessible(true);
                    final Object value = field.get(recipe);
                    if (value == null)
                        continue;
                    final Object unified = unifyItemStackOrValue(value, resourceHandler, counter, depth);
                    if (unified != value)
                        field.set(recipe, unified);
                } catch (Exception ignored) {
                    // final-поля и внутренние классы JDK — не наша забота.
                }
            }
        }
        return counter[0];
    }

    /**
     * Стоит ли заходить внутрь объекта: только «наши» рецепты, не JDK и не строки.
     */
    private static boolean isRecipeObject(@Nonnull final Object value)
    {
        if (value instanceof String || value instanceof Number || value instanceof Boolean || value instanceof Character
                || value instanceof Enum || value instanceof Class)
            return false;
        final String className = value.getClass().getName();
        return !className.startsWith("java.") && !className.startsWith("javax.") && !className.startsWith("gnu.trove.")
                && !className.startsWith("com.google.") && !className.startsWith("net.minecraft.")
                && !className.startsWith("cpw.mods.");
    }

    private static Class<?> classOrNull(@Nonnull final String className)
    {
        try {
            return Class.forName(className, false, ReflectionUnifier.class.getClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }
}
