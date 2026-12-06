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
 * TConstruct 1.7.10: {@code PHConstruct.tconComesFirst} заставляет TCon брать свои
 * предметы вместо «главных» из UniDict, поэтому выключаем его.
 */
public final class TConstructModConfig extends AbstractModConfigThread
{
    public TConstructModConfig()
    {
        super("TConstruct");
    }

    @Override
    public String call()
    {
        try {
            final Class<?> phConstruct = Class.forName("tconstruct.util.config.PHConstruct");
            if (Util.hasField(phConstruct, "tconComesFirst"))
                Util.setField(phConstruct, "tconComesFirst", null, false);
            else
                logger.warn(threadName + "PHConstruct.tconComesFirst not found, skipping.");
        } catch (ClassNotFoundException e) {
            logger.error(threadName + "Couldn't find the class: \"tconstruct.util.config.PHConstruct\".");
        }
        return threadName + "Fixed TConstruct OreDict configuration.";
    }
}
