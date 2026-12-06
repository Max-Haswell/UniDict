package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/**
 * Draconic Evolution 1.7.10: таблица «удвоения руды» лежит в
 * {@code com.brandon3055.draconicevolution.common.lib.OreDoublingRegistry}
 * ({@code oreResults} — приватная карта, {@code resultOverrides} — публичная).
 * Обе обходим рефлексией: в 1.12.2 это другой пакет, и dev-jar'а под 1.7.10 у нас нет.
 */
final class DraconicEvolutionIntegration extends AbstractIntegrationThread
{
    private static final String ORE_DOUBLING = "com.brandon3055.draconicevolution.common.lib.OreDoublingRegistry";

    DraconicEvolutionIntegration()
    {
        super("Draconic Evolution");
    }

    @Override
    public String call()
    {
        int changed = 0;
        changed += ReflectionUnifier.unifyRegistry(ORE_DOUBLING, "oreResults", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(ORE_DOUBLING, "resultOverrides", resourceHandler);
        return threadName + "Unified " + changed + " Draconic Evolution ore doubling results.";
    }
}
