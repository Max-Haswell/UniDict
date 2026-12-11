package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import ic2.api.recipe.IRecipeInput;
import ic2.api.recipe.RecipeOutput;
import ic2.api.recipe.Recipes;
import wanion.unidict.UniDict;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class IC2Integration extends AbstractIntegrationThread
{
    IC2Integration()
    {
        super("Industrial Craft 2");
    }

    @Override
    public String call()
    {
        logApiFlavour();
        try {
            fixMachinesOutputs(Recipes.centrifuge.getRecipes());
            fixMachinesOutputs(Recipes.metalformerRolling.getRecipes());
            fixMachinesOutputs(Recipes.blastfurance.getRecipes());
            fixMachinesOutputs(Recipes.compressor.getRecipes());
            fixMachinesOutputs(Recipes.macerator.getRecipes());
        } catch (NoSuchMethodError | NoSuchFieldError | NoClassDefFoundError e) {
            UniDict.getLogger().warn(threadName + "This IC2 build uses the 1.12.2 recipe API, machine recipes were not unified: " + e);
        } catch (Exception e) { UniDict.getLogger().error(threadName + e, e); }
        return threadName + "The world appears to be entirely industrialized.";
    }

    /**
     * Форк IC2 (Max-Haswell/Industrial-Craft-2) объявляет маркер раскладки API:
     * {@code Info.API_FLAVOUR} / {@code RecipeApiVersion.API_FLAVOUR}. Читаем его
     * рефлексией, чтобы не зависеть от версии dev-jar'а при компиляции.
     */
    private void logApiFlavour()
    {
        for (final String className : new String[]{"ic2.api.info.Info", "ic2.api.recipe.RecipeApiVersion"}) {
            try {
                final Object flavour = Class.forName(className).getField("API_FLAVOUR").get(null);
                if (flavour != null) {
                    UniDict.getLogger().info(threadName + "IC2 recipe API flavour: " + flavour);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Заменяем выходы через {@code put}, а не {@code Map.Entry#setValue}: в форке IC2
     * {@code getRecipes()} отдаёт обёртку над внутренней картой, где setValue может быть
     * не поддержан, а put поддержан всегда.
     */
    private void fixMachinesOutputs(Map<IRecipeInput, RecipeOutput> recipes)
    {
        final Map<IRecipeInput, RecipeOutput> replacements = new HashMap<>();
        final List<IRecipeInput> keys = new ArrayList<>(recipes.size());
        for (final Map.Entry<IRecipeInput, RecipeOutput> recipe : recipes.entrySet()) {
            final RecipeOutput output = recipe.getValue();
            if (output == null)
                continue;
            replacements.put(recipe.getKey(), new RecipeOutput(output.metadata, resourceHandler.getMainItemStackList(output.items)));
            keys.add(recipe.getKey());
        }
        for (final IRecipeInput key : keys)
            recipes.put(key, replacements.get(key));
    }
}