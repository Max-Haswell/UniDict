package wanion.unidict.modconfig;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import wanion.unidict.common.Util;

/**
 * NuclearCraft: включает использование OreDictionary и приоритет модов из
 * {@code S:ownerOfEveryThing}. Поля ищутся через проверку наличия — если в конкретной версии
 * NuclearCraft их нет, пишется предупреждение и ничего не ломается.
 */
public final class NuclearCraftModConfig extends AbstractModConfigThread
{
    public NuclearCraftModConfig()
    {
        super("NuclearCraft");
    }

    @Override
    public String call()
    {
        final Class<?> ncConfig;
        try {
            ncConfig = Class.forName("nc.config.NCConfig");
        } catch (ClassNotFoundException e) {
            // В форке NuclearCraft (Max-Haswell/Nuclear-Craft) класса nc.config.NCConfig
            // пока нет — это не ошибка, просто нечего править.
            logger.info(threadName + "nc.config.NCConfig not found, NuclearCraft config tweaks skipped.");
            return threadName + "NuclearCraft config not found.";
        }
        if (Util.hasField(ncConfig, "ore_dict_priority"))
            Util.setField(ncConfig, "ore_dict_priority", null, getPreferredMods());
        if (Util.hasField(ncConfig, "ore_dict_priority_bool"))
            Util.setField(ncConfig, "ore_dict_priority_bool", null, true);
        if (Util.hasField(ncConfig, "ore_dict_raw_material_recipes"))
            Util.setField(ncConfig, "ore_dict_raw_material_recipes", null, true);
        return threadName + "Fixed NuclearCraft OreDict configuration.";
    }
}
