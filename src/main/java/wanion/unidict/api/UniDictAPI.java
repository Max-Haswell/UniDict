package wanion.unidict.api;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import gnu.trove.map.hash.THashMap;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.integration.CraftingIntegration;
import wanion.unidict.integration.IntegrationModule;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@SuppressWarnings("unused")
public class UniDictAPI implements UniDict.IDependence
{
    public final Collection<Resource> resources;
    private final Map<String, Resource> resourceMap;

    public UniDictAPI(@Nonnull final Map<String, Resource> resourceMap)
    {
        resources = (this.resourceMap = resourceMap).values();
    }

    @Nonnull
    public static Map<String, Resource> toResourceMap(@Nonnull final List<Resource> resources)
    {
        final Map<String, Resource> resourceMap = new THashMap<>();
        resources.forEach(resource -> resourceMap.put(resource.name, resource));
        return resourceMap;
    }

    public Resource getResource(@Nonnull final String resourceName)
    {
        return resourceMap.get(resourceName);
    }

    /**
     * Ресурсы, у которых есть все перечисленные kind'ы. Без аргументов возвращаются
     * все ресурсы: раньше {@code getResources()} отдавал пустой список, потому что
     * пустой набор kind'ов трактовался как «ничего не найдено».
     */
    public List<Resource> getResources(@Nonnull final String... kinds)
    {
        if (kinds.length == 0)
            return new java.util.ArrayList<>(resources);
        return Resource.getResources(resources, kinds);
    }

    public List<Resource> getResources(final int kind)
    {
        return Resource.getResources(resources, kind);
    }

    public List<Resource> getResources(@Nonnull final int... kinds)
    {
        if (kinds.length == 0)
            return new java.util.ArrayList<>(resources);
        return Resource.getResources(resources, kinds);
    }

    /**
     * Числовой id kind'а по имени; {@code 0} — такого kind'а нет.
     */
    public static int getKind(@Nonnull final String kindName)
    {
        return Resource.getKindOfName(kindName);
    }

    /**
     * Обработчик ресурсов. {@code null} после завершения загрузки мира:
     * на этом этапе UniDict освобождает зависимости, и API перестаёт отдавать данные.
     */
    public ResourceHandler getResourceHandler()
    {
        return UniDict.getResourceHandler();
    }

    /**
     * Исключает рецепты мода из Crafting Integration (аналог метода из 3.0.10).
     * В 1.7.10 «владелец» рецепта определяется по пакету его класса.
     */
    public static void addModIdToCraftingIntegrationBlackList(@Nonnull final String modId)
    {
        CraftingIntegration.addModIdToBlackList(modId);
    }

    /**
     * То же, но modId берётся у мода, который сейчас выполняется.
     */
    public static void addCurrentModToCraftingIntegrationBlackList()
    {
        final ModContainer modContainer = Loader.instance().activeModContainer();
        if (modContainer != null)
            addModIdToCraftingIntegrationBlackList(modContainer.getModId());
    }

    /**
     * Просит UniDict унифицировать реестр рецептов другого мода, который лежит в
     * статическом поле {@code fieldName} класса {@code className}. Мод при этом
     * не обязан быть в compile-зависимостях UniDict.
     */
    public static void registerReflectiveRecipeRegistry(@Nonnull final String className, @Nonnull final String fieldName)
    {
        IntegrationModule.registerReflectiveRecipeRegistry(className, fieldName);
    }

    /**
     * Все унифицированные записи OreDict-имени (то, что после слияния реально лежит
     * в {@code OreDictionary}); пустой список — записи нет.
     */
    @Nonnull
    public static List<ItemStack> getOreEntries(@Nonnull final String oreName)
    {
        final List<ItemStack> entries = UniOreDictionary.getUn(oreName);
        // Раньше возвращался живой список OreDictionary: случайная правка результата
        // меняла сам Ore Dictionary. Теперь это копия.
        return entries != null ? new java.util.ArrayList<>(entries) : java.util.Collections.emptyList();
    }

    /**
     * «Главный» ItemStack OreDict-имени (тот, что UniDict оставляет первым в NEI),
     * либо {@code null}, если записи нет.
     */
    public static ItemStack getOreMainEntry(@Nonnull final String oreName)
    {
        return UniOreDictionary.getFirstEntry(oreName);
    }

    /**
     * Добавляет ItemStack в список игнорируемых: он не попадает в
     * {@code ResourceHandler} (не участвует в унификации и не отдаётся API).
     * Аналог {@code UniDictAPI.addItemStackToBlackList} из 3.0.10.
     */
    public static void addItemStackToBlackList(@Nonnull final ItemStack itemStack)
    {
        if (itemStack == null)
            return;
        Config.itemStacksToIgnore.add(itemStack);
        // Раньше запись только дописывалась в конфиг, а набор игнорируемых
        // строился один раз при инициализации — поздний вызов (скрипт, другой мод)
        // не работал. contains() важен: getResourceHandler() создал бы обработчик
        // досрочно (до сбора ресурсов), и он закэшировался бы пустым.
        if (UniDict.getDependencies().contains(ResourceHandler.class)) {
            final ResourceHandler resourceHandler = UniDict.getResourceHandler();
            if (resourceHandler != null)
                resourceHandler.addItemStackToIgnore(itemStack);
        }
    }
}