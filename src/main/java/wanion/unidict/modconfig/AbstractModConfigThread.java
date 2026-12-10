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
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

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

    /**
     * Список модов в порядке приоритета. Раньше массив строился по индексам карты:
     * при дублях в {@code S:ownerOfEveryThing} (карта хранит только последний индекс)
     * в массиве появлялись дыры и {@code null}-элементы, которые уходили прямо
     * в конфиг NuclearCraft.
     */
    @Nonnull
    protected String[] getPreferredMods()
    {
        final List<Map.Entry<String, Integer>> mods = new ArrayList<>();
        Config.ownerOfEveryThing.forEachEntry((modId, index) -> {
            mods.add(new AbstractMap.SimpleImmutableEntry<>(modId, index));
            return true;
        });
        mods.sort(Comparator.comparingInt(Map.Entry::getValue));
        final String[] preferredMods = new String[mods.size()];
        for (int i = 0; i < mods.size(); i++)
            preferredMods[i] = mods.get(i).getKey();
        return preferredMods;
    }

}
