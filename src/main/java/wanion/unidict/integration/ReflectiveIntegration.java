package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import wanion.unidict.Config;
import wanion.unidict.UniDict;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Унификация реестров рецептов, перечисленных пользователем:
 * {@code S:reflectiveRecipeRegistries} (формат {@code полное.имя.Класса#поле}) и
 * регистраций через {@code UniDictAPI.registerReflectiveRecipeRegistry(...)}.
 *
 * <p>Так можно подключить любой мод без dev-jar: достаточно знать, в каком статическом
 * поле лежит коллекция рецептов.</p>
 */
final class ReflectiveIntegration extends AbstractIntegrationThread
{
    ReflectiveIntegration()
    {
        super("Reflective");
    }

    @Override
    public String call()
    {
        final List<String[]> registries = new ArrayList<>();
        // Дедупликация по «класс#геттер#поле»: один и тот же реестр мог быть указан
        // и в конфиге, и через UniDictAPI. Повторная унификация ничего не ломала,
        // но заново пересобирала списки (getMainItemStack возвращает новый стек)
        // и раздувала счётчик «заменено предметов».
        final Set<String> seen = new LinkedHashSet<>();
        for (final String[] registry : ReflectionUnifier.extraRegistries())
            if (seen.add(registry.length == 2 ? registry[0] + "#" + registry[1] : registry[0] + "#" + registry[1] + "#" + registry[2]))
                registries.add(registry);
        int changed = 0;
        for (final String entry : Config.reflectiveRecipeRegistries) {
            if (entry == null)
                continue;
            // Поддерживаются два формата: className#fieldName (статическое поле)
            // и className#getterName#fieldName (поле синглтона).
            final String[] parts = entry.split("#");
            if (parts.length == 2 && !parts[0].trim().isEmpty() && !parts[1].trim().isEmpty()) {
                final String className = parts[0].trim(), fieldName = parts[1].trim();
                if (seen.add(className + "#" + fieldName))
                    registries.add(new String[]{className, fieldName});
            } else if (parts.length == 3 && !parts[0].trim().isEmpty() && !parts[1].trim().isEmpty() && !parts[2].trim().isEmpty()) {
                final String className = parts[0].trim(), getterName = parts[1].trim(), fieldName = parts[2].trim();
                if (seen.add(className + "#" + getterName + "#" + fieldName))
                    registries.add(new String[]{className, getterName, fieldName});
            } else
                UniDict.getLogger().warn(threadName + "Bad entry in reflectiveRecipeRegistries: \"" + entry + "\" (expected className#fieldName or className#getterName#fieldName).");
        }
        for (final String[] registry : registries)
            changed += registry.length == 2
                    ? ReflectionUnifier.unifyRegistry(registry[0], registry[1], resourceHandler)
                    : ReflectionUnifier.unifyInstanceRegistry(registry[0], registry[1], registry[2], resourceHandler);
        return threadName + "Unified " + changed + " items in user-defined recipe registries.";
    }
}
