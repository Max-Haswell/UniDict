package wanion.unidict.modconfig;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import org.apache.logging.log4j.Logger;
import wanion.unidict.Config;
import wanion.unidict.LoadStage;
import wanion.unidict.UniDict;
import wanion.unidict.module.AbstractModuleThread;
import wanion.unidict.module.SpecifiedLoadStage;

import javax.annotation.Nonnull;

/**
 * Общая база для «правки чужих конфигов»: после того как мод загрузил свои настройки,
 * UniDict выставляет в них порядок приоритета OreDict из {@code S:ownerOfEveryThing}.
 * Аналог {@code AbstractModConfigThread} из 3.0.10.
 */
@SpecifiedLoadStage(stage = LoadStage.INIT)
public abstract class AbstractModConfigThread extends AbstractModuleThread
{
    protected final Logger logger = UniDict.getLogger();

    public AbstractModConfigThread(final String threadName)
    {
        super(threadName, "Mod Config");
    }

    @Nonnull
    protected String[] getPreferredMods()
    {
        final String[] preferredMods = new String[Config.ownerOfEveryThing.size()];
        Config.ownerOfEveryThing.forEachEntry((modId, index) -> {
            if (index >= 0 && index < preferredMods.length)
                preferredMods[index] = modId;
            return true;
        });
        return preferredMods;
    }
}
