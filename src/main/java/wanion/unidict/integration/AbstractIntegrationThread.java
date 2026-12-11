package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import wanion.unidict.UniDict;
import wanion.unidict.module.AbstractModuleThread;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;

public abstract class AbstractIntegrationThread extends AbstractModuleThread
{
    protected final ResourceHandler resourceHandler = UniDict.getResourceHandler();

    public AbstractIntegrationThread(String integrationName)
    {
        super(integrationName, "Integration");
    }

    /**
     * Выполняет один шаг интеграции, изолируя его сбой.
     *
     * <p>Раньше все шаги вызова лежали в одном {@code try}: исключение на первом
     * менеджере (например, изменился API у «печи») отменяло патч остальных рецептов
     * мода, хотя они были в порядке. Теперь сбойный шаг логируется, а остальные
     * выполняются.</p>
     */
    protected void runSafely(@Nonnull final String stepName, @Nonnull final Runnable step)
    {
        try {
            step.run();
        } catch (Exception e) {
            UniDict.getLogger().error(threadName + stepName + " step failed: " + e, e);
        }
    }
}