package wanion.unidict.plugin.crafttweaker;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;
import minetweaker.IUndoableAction;
import minetweaker.MineTweakerAPI;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;
import wanion.unidict.UniDict;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.ResourceHandler;
import wanion.unidict.resource.UniResourceContainer;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * CraftTweaker (MineTweaker3) плагин: удаление рецептов по «kind» (ingot, ore, dust, ...)
 * — аналог {@code mods.unidict.removalByKind} из 3.0.10, адаптированный под 1.7.10.
 *
 * <pre>
 * mods.unidict.removeRecipesByKind("ingot");
 * mods.unidict.removeRecipesByKind("ingot", ["ore"]);
 * mods.unidict.removeFurnaceRecipesByKind("ore");
 * </pre>
 *
 * Шаблоны рецептов по kind ({@code newShapedRecipeTemplate}/{@code newShapelessRecipeTemplate})
 * в 1.7.10 пока не поддерживаются: там нет реестра рецептов с именами.
 */
@ZenClass("mods.unidict")
public final class UniDictCraftTweakerPlugin
{
    private static final List<KindRemoval> CRAFTING_REMOVALS = new ArrayList<>();
    private static final List<KindRemoval> FURNACE_REMOVALS = new ArrayList<>();
    private static boolean canApply = false;

    private UniDictCraftTweakerPlugin() {}

    /**
     * Вызывается из {@code UniDict.preInit()}, если загружен MineTweaker3.
     */
    public static void preInit()
    {
        MineTweakerAPI.registerClass(UniDictCraftTweakerPlugin.class);
    }

    /**
     * Вызывается из {@code UniDict.loadComplete()} — после того как интеграции
     * пересобрали рецепты: удаляем то, что попросили скрипты.
     */
    public static void applyAll()
    {
        canApply = true;
        CRAFTING_REMOVALS.forEach(UniDictCraftTweakerPlugin::applyCrafting);
        FURNACE_REMOVALS.forEach(UniDictCraftTweakerPlugin::applyFurnace);
    }

    @ZenMethod
    public static void removeRecipesByKind(@Nonnull final String kind)
    {
        removeRecipesByKind(kind, new String[0]);
    }

    @ZenMethod
    public static void removeRecipesByKind(@Nonnull final String kind, @Nonnull final String[] resourceKindsWhiteList)
    {
        MineTweakerAPI.apply(new KindRemoval(kind, resourceKindsWhiteList, CRAFTING_REMOVALS, "crafting table"));
    }

    @ZenMethod
    public static void removeFurnaceRecipesByKind(@Nonnull final String kind)
    {
        removeFurnaceRecipesByKind(kind, new String[0]);
    }

    @ZenMethod
    public static void removeFurnaceRecipesByKind(@Nonnull final String kind, @Nonnull final String[] resourceKindsWhiteList)
    {
        MineTweakerAPI.apply(new KindRemoval(kind, resourceKindsWhiteList, FURNACE_REMOVALS, "furnace"));
    }

    private static boolean matches(@Nonnull final ResourceHandler resourceHandler, final ItemStack output, @Nonnull final KindRemoval removal)
    {
        if (output == null || removal.kindId == 0)
            return false;
        final UniResourceContainer container = resourceHandler.getContainer(output);
        if (container == null || container.kind != removal.kindId)
            return false;
        if (removal.whiteList.isEmpty())
            return true;
        final Resource resource = resourceHandler.getResource(output);
        if (resource == null)
            return false;
        for (final int kind : removal.whiteList.toArray())
            if (!resource.hasChild(kind))
                return false;
        return true;
    }

    private static void applyCrafting(@Nonnull final KindRemoval removal)
    {
        if (removal.applied)
            return;
        removal.applied = true;
        final ResourceHandler resourceHandler = UniDict.getResourceHandler();
        if (resourceHandler == null)
            return;
        int removed = 0;
        for (final Iterator<IRecipe> iterator = RecipeHelper.recipes.iterator(); iterator.hasNext(); ) {
            final IRecipe recipe = iterator.next();
            if (recipe != null && matches(resourceHandler, recipe.getRecipeOutput(), removal)) {
                iterator.remove();
                removed++;
            }
        }
        MineTweakerAPI.logInfo("[UniDict] Removed " + removed + " crafting recipes for kind \"" + removal.kind + "\".");
    }

    private static void applyFurnace(@Nonnull final KindRemoval removal)
    {
        if (removal.applied)
            return;
        removal.applied = true;
        final ResourceHandler resourceHandler = UniDict.getResourceHandler();
        if (resourceHandler == null)
            return;
        int removed = 0;
        final Map smeltingList = FurnaceRecipes.instance().getSmeltingList();
        final Iterator iterator = smeltingList.entrySet().iterator();
        while (iterator.hasNext()) {
            final Map.Entry entry = (Map.Entry) iterator.next();
            if (entry.getValue() instanceof ItemStack && matches(resourceHandler, (ItemStack) entry.getValue(), removal)) {
                iterator.remove();
                removed++;
            }
        }
        MineTweakerAPI.logInfo("[UniDict] Removed " + removed + " furnace recipes for kind \"" + removal.kind + "\".");
    }

    private static final class KindRemoval implements IUndoableAction
    {
        private final String kind;
        private final int kindId;
        private final TIntSet whiteList = new TIntHashSet();
        private final List<KindRemoval> target;
        private final String where;
        private boolean applied = false;

        private KindRemoval(@Nonnull final String kind, final String[] resourceKindsWhiteList, @Nonnull final List<KindRemoval> target, @Nonnull final String where)
        {
            this.kind = kind;
            this.kindId = Resource.getKindFromName(kind);
            this.target = target;
            this.where = where;
            if (resourceKindsWhiteList != null)
                for (final String whiteListedKind : resourceKindsWhiteList)
                    if (whiteListedKind != null && !whiteListedKind.isEmpty())
                        whiteList.add(Resource.getKindFromName(whiteListedKind));
        }

        @Override
        public void apply()
        {
            target.add(this);
            if (!canApply)
                return;
            if (target == CRAFTING_REMOVALS)
                applyCrafting(this);
            else
                applyFurnace(this);
        }

        @Override
        public boolean canUndo()
        {
            return false;
        }

        @Override
        public void undo() {}

        @Override
        public String describe()
        {
            return "[UniDict] Removing " + where + " recipes for kind: " + kind;
        }

        @Override
        public String describeUndo()
        {
            return "";
        }

        @Override
        public Object getOverrideKey()
        {
            return null;
        }
    }
}
