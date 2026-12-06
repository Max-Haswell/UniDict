package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/**
 * TechReborn 1.7.10: все машинные рецепты лежат в
 * {@code techreborn.api.recipe.RecipeHandler.recipeList}. У рецепта есть публичный
 * {@code inputs} и приватный {@code outputs} — рефлексия обходит оба.
 */
final class TechRebornIntegration extends AbstractIntegrationThread
{
    private static final String RECIPE_HANDLER = "techreborn.api.recipe.RecipeHandler";

    TechRebornIntegration()
    {
        super("TechReborn");
    }

    @Override
    public String call()
    {
        final int changed = ReflectionUnifier.unifyRegistry(RECIPE_HANDLER, "recipeList", resourceHandler);
        return threadName + "Unified " + changed + " TechReborn recipe items.";
    }
}
