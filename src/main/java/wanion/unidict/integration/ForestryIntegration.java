package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.registry.GameData;
import forestry.api.recipes.ICarpenterRecipe;
import forestry.api.recipes.IDescriptiveRecipe;
import forestry.core.items.ItemCrated;
import forestry.core.recipes.ShapedRecipeCustom;
import forestry.factory.recipes.CarpenterRecipe;
import forestry.factory.recipes.CarpenterRecipeManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import wanion.unidict.Config;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.api.helper.ForestryUniHelper;
import wanion.unidict.common.Util;
import wanion.unidict.helper.NEIHelper;
import wanion.unidict.resource.UniResourceContainer;

import javax.annotation.Nonnull;
import java.util.*;

final class ForestryIntegration extends AbstractIntegrationThread
{
    private Set<Integer> thingsToRemove = new HashSet<>(64);
    private Map<UniResourceContainer, ItemCrated> uniDictCrates = new LinkedHashMap<>();
    private Set<ICarpenterRecipe> carpenterRecipes = Util.getField(CarpenterRecipeManager.class, "recipes", null, Set.class);

    ForestryIntegration()
    {
        super("Forestry");
        populateThingsToRemove();
    }

    private void populateThingsToRemove()
    {
        if (resourceHandler.resourceExists("Bronze")) {
            addCrate("Forestry:cratedBronze");
            addCrate("Forestry:cratedBrass");
        }
        if (resourceHandler.resourceExists("Tin"))
            addCrate("Forestry:cratedTin");
        if (resourceHandler.resourceExists("Copper"))
            addCrate("Forestry:cratedCopper");
        if (resourceHandler.resourceExists("Silver"))
            addCrate("Forestry:cratedSilver");
    }

    /**
     * Раньше здесь был {@code MetaItem.get(GameData.getItemRegistry().getRaw(name))} без проверки:
     * если в конкретной сборке Forestry такого предмета нет, в список попадал {@code 0},
     * а {@code new ItemStack(null)} в {@link #bronzeThings()} падал с NPE.
     */
    private void addCrate(@Nonnull final String registryName)
    {
        final Item item = GameData.getItemRegistry().getRaw(registryName);
        if (item == null) {
            UniDict.getLogger().debug(threadName + "item \"" + registryName + "\" not found, skipping.");
            return;
        }
        thingsToRemove.add(MetaItem.get(item));
    }

    @Override
    public String call()
    {
        try {
            removeBadCarpenterOutputs(carpenterRecipes);
            if (resourceHandler.containerExists("ingotBronze"))
                bronzeThings();
            createCratesDefault();
            ForestryUniHelper.registerCratesAndCreateRecipes(uniDictCrates);
        } catch (Exception e) { UniDict.getLogger().error(threadName + e, e); }
        return threadName + "All these bees... they can hurt, you know?";
    }

    private void removeBadCarpenterOutputs(Set<ICarpenterRecipe> carpenterRecipes)
    {
        for (final Iterator<ICarpenterRecipe> carpenterRecipeIterator = carpenterRecipes.iterator(); carpenterRecipeIterator.hasNext(); )
        {
            try {
                final IDescriptiveRecipe carpenterRecipe = carpenterRecipeIterator.next().getCraftingGridRecipe();
                // У сторонних рецептов сетка/выход могут быть null: раньше это был NPE,
                // обрывавший обработку ВСЕХ оставшихся рецептов карпентера.
                if (carpenterRecipe == null)
                    continue;
                final ItemStack output = carpenterRecipe.getRecipeOutput();
                if (output == null)
                    continue;
                final int id = MetaItem.get(output);
                final boolean existsInResource = resourceHandler.exists(id);
                final boolean existsInThingsToRemove = thingsToRemove.contains(id);
                if (Config.autoHideInNEI && existsInThingsToRemove)
                    NEIHelper.hide(output);
                if (existsInResource || existsInThingsToRemove)
                    carpenterRecipeIterator.remove();
            } catch (Exception e) {
                UniDict.getLogger().warn(threadName + "couldn't process a carpenter recipe, keeping it: " + e);
            }
        }
    }

    private void bronzeThings()
    {
        final UniResourceContainer ingotBronze = resourceHandler.getContainer("ingotBronze");
        if (ingotBronze == null)
            return;
        addBronzeRepairRecipe(ingotBronze, "Forestry:brokenBronzePickaxe", 2);
        addBronzeRepairRecipe(ingotBronze, "Forestry:brokenBronzeShovel", 1);
    }

    private void addBronzeRepairRecipe(@Nonnull final UniResourceContainer ingotBronze, @Nonnull final String brokenItemName, final int ingots)
    {
        final Item brokenItem = GameData.getItemRegistry().getRaw(brokenItemName);
        if (brokenItem == null) {
            UniDict.getLogger().debug(threadName + "item \"" + brokenItemName + "\" not found, skipping bronze repair recipe.");
            return;
        }
        carpenterRecipes.add(new CarpenterRecipe(5, null, null, new ShapedRecipeCustom(ingotBronze.getMainEntry(ingots), "X  ", "   ", "   ", 'X', new ItemStack(brokenItem))));
    }

    private void createCratesDefault()
    {
        final UniResourceContainer ingotCopper = resourceHandler.getContainer("ingotCopper");
        final UniResourceContainer ingotTin = resourceHandler.getContainer("ingotTin");
        final UniResourceContainer ingotSilver = resourceHandler.getContainer("ingotSilver");
        final UniResourceContainer ingotBronze = resourceHandler.getContainer("ingotBronze");
        if (ingotCopper != null)
            uniDictCrates.put(ingotCopper, new ItemCrated(ingotCopper.getMainEntry(), true));
        if (ingotTin != null)
            uniDictCrates.put(ingotTin, new ItemCrated(ingotTin.getMainEntry(), true));
        if (ingotSilver != null)
            uniDictCrates.put(ingotSilver, new ItemCrated(ingotSilver.getMainEntry(), true));
        if (ingotBronze != null)
            uniDictCrates.put(ingotBronze, new ItemCrated(ingotBronze.getMainEntry(), true));
    }
}