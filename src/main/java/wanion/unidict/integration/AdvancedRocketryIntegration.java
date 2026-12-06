package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/**
 * Advanced Rocketry 1.7.10: машинные рецепты живут в библиотеке LibVulpes
 * ({@code zmaster587.libVulpes.recipe.RecipesMachine.getInstance().recipeList}),
 * поэтому реестр читается через синглтон, а не через статическое поле.
 */
final class AdvancedRocketryIntegration extends AbstractIntegrationThread
{
    private static final String RECIPES_MACHINE = "zmaster587.libVulpes.recipe.RecipesMachine";

    AdvancedRocketryIntegration()
    {
        super("Advanced Rocketry");
    }

    @Override
    public String call()
    {
        final int changed = ReflectionUnifier.unifyInstanceRegistry(RECIPES_MACHINE, "getInstance", "recipeList", resourceHandler);
        return threadName + "Unified " + changed + " Advanced Rocketry recipe items.";
    }
}
