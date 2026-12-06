package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/**
 * Actually Additions 1.7.10. Рецепты крашера хранят OreDict-имена (они унифицируются
 * сами по себе), а вот лут сундуков, шары из шерсти и «реконструктор без линзы» —
 * реальные ItemStack'и, поэтому их проходим рефлексией.
 */
final class ActuallyAdditionsIntegration extends AbstractIntegrationThread
{
    private static final String API = "de.ellpeck.actuallyadditions.api.ActuallyAdditionsAPI";

    ActuallyAdditionsIntegration()
    {
        super("Actually Additions");
    }

    @Override
    public String call()
    {
        int changed = 0;
        changed += ReflectionUnifier.unifyRegistry(API, "crusherRecipes", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(API, "ballOfFurReturnItems", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(API, "treasureChestLoot", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(API, "reconstructorLensNoneRecipes", resourceHandler);
        changed += ReflectionUnifier.unifyRegistry(API, "coffeeMachineIngredients", resourceHandler);
        return threadName + "Unified " + changed + " Actually Additions recipe items.";
    }
}
