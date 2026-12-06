package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/**
 * Blood Magic 1.7.10: реестры алтаря, алхимии и привязки хранят рецепты со ссылками
 * на ItemStack. Классический API (в 1.12.2 он переехал), поэтому только рефлексия.
 */
final class BloodMagicIntegration extends AbstractIntegrationThread
{
    private static final String ALTAR = "WayofTime.alchemicalWizardry.api.altarRecipeRegistry.AltarRecipeRegistry";
    private static final String ALCHEMY = "WayofTime.alchemicalWizardry.api.alchemy.AlchemyRecipeRegistry";
    private static final String BINDING = "WayofTime.alchemicalWizardry.api.bindingRegistry.BindingRegistry";

    BloodMagicIntegration()
    {
        super("Blood Magic");
    }

    @Override
    public String call()
    {
        int changed = 0;
        changed += ReflectionUnifier.unifyRegistry(ALTAR, "altarRecipes", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(ALTAR, "orbMap", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(ALCHEMY, "recipes", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(BINDING, "bindingRecipes", resourceHandler);
        return threadName + "Unified " + changed + " Blood Magic recipe items.";
    }
}
