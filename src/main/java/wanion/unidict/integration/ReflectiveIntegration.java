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

import java.util.List;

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
        final List<String[]> registries = ReflectionUnifier.extraRegistries();
        int changed = 0;
        for (final String entry : Config.reflectiveRecipeRegistries) {
            if (entry == null)
                continue;
            final int separator = entry.indexOf('#');
            if (separator <= 0 || separator == entry.length() - 1) {
                UniDict.getLogger().warn(threadName + "Bad entry in reflectiveRecipeRegistries: \"" + entry + "\" (expected className#fieldName).");
                continue;
            }
            registries.add(new String[]{entry.substring(0, separator).trim(), entry.substring(separator + 1).trim()});
        }
        for (final String[] registry : registries)
            changed += ReflectionUnifier.unifyRegistry(registry[0], registry[1], resourceHandler);
        return threadName + "Unified " + changed + " items in user-defined recipe registries.";
    }
}
