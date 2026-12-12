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
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;
import wanion.unidict.UniDict;
import wanion.unidict.api.UniDictAPI;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.ResourceHandler;
import wanion.unidict.resource.UniResourceContainer;

import javax.annotation.Nonnull;
import java.lang.reflect.Method;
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
 * Шаблоны рецептов по kind (входы задаются именами kind'ов):
 * <pre>
 * mods.unidict.newShapedRecipeTemplate("block", 1, [["ingot","ingot","ingot"],["ingot","ingot","ingot"],["ingot","ingot","ingot"]]);
 * mods.unidict.newShapelessRecipeTemplate("nugget", 9, ["ingot"]);
 * // конкретный предмет тоже можно: он будет заменён на «главный» из ресурса
 * mods.unidict.newShapelessRecipeTemplate("gear", 1, ["ingot", <item:minecraft:diamond>]);
 * </pre>
 * Ячейки: имя kind'а ("ingot"), OreDict-имя ("oreIron"), или предмет CT
 * (`<item:...>` / `<oredict:...>`). Рецепт создаётся для каждого ресурса, у которого
 * есть все использованные kind'и; конкретные предметы заменяются на «главные».
 */
@ZenClass("mods.unidict")
public final class UniDictCraftTweakerPlugin
{
    private static final Object MISSING = new Object();
    private static ResourceHandler cachedHandler;
    private static UniDictAPI cachedAPI;
    private static final List<KindRemoval> CRAFTING_REMOVALS = new ArrayList<>();
    private static final List<KindRemoval> FURNACE_REMOVALS = new ArrayList<>();
    private static final List<ShapedTemplate> SHAPED_TEMPLATES = new ArrayList<>();
    private static final List<ShapelessTemplate> SHAPELESS_TEMPLATES = new ArrayList<>();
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
        // Кэшируем до того, как UniDict обнулит зависимости в loadComplete():
        // скрипты, применённые позже (перезагрузка скриптов), должны работать.
        if (cachedHandler == null)
            cachedHandler = UniDict.getResourceHandler();
        if (cachedAPI == null)
            cachedAPI = UniDict.getAPI();
        canApply = true;
        CRAFTING_REMOVALS.forEach(UniDictCraftTweakerPlugin::applyCrafting);
        FURNACE_REMOVALS.forEach(UniDictCraftTweakerPlugin::applyFurnace);
        SHAPED_TEMPLATES.forEach(UniDictCraftTweakerPlugin::applyShapedTemplate);
        SHAPELESS_TEMPLATES.forEach(UniDictCraftTweakerPlugin::applyShapelessTemplate);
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

    @ZenMethod
    public static void newShapedRecipeTemplate(@Nonnull final String outputKind, final int outputSize, @Nonnull final Object[][] inputs)
    {
        MineTweakerAPI.apply(new ShapedTemplate(outputKind, outputSize, inputs));
    }

    @ZenMethod
    public static void newShapelessRecipeTemplate(@Nonnull final String outputKind, final int outputSize, @Nonnull final Object[] inputs)
    {
        MineTweakerAPI.apply(new ShapelessTemplate(outputKind, outputSize, inputs));
    }

    private static int clampSize(final int size, @Nonnull final ItemStack itemStack)
    {
        final int max = itemStack.getMaxStackSize();
        return Math.max(1, Math.min(size, max));
    }

    /**
     * Ссылка на {@code ResourceHandler} кэшируется: после {@code loadComplete} UniDict
     * освобождает зависимости, а скрипты CraftTweaker могут применяться позже.
     */
    private static ResourceHandler getHandler()
    {
        if (cachedHandler == null)
            cachedHandler = UniDict.getResourceHandler();
        return cachedHandler;
    }

    /** API UniDict: кэшируется, пока зависимости ещё доступны. */
    private static UniDictAPI getAPI()
    {
        if (cachedAPI == null)
            cachedAPI = UniDict.getAPI();
        return cachedAPI;
    }

    /** {@code MCItemStack#getInternal()} — предмет внутри ZenScript-значения. */
    private static Object internalOf(@Nonnull final Object cell)
    {
        try {
            return cell.getClass().getMethod("getInternal").invoke(cell);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** {@code MCOreDictEntry#getName()} — имя OreDict-записи. */
    private static String oreNameOf(@Nonnull final Object cell)
    {
        try {
            final Object name = cell.getClass().getMethod("getName").invoke(cell);
            return name instanceof String && !((String) name).isEmpty() ? (String) name : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Превращает ячейку шаблона в вход конкретного ресурса:
     * kind-имя → имя записи ресурса, строка-не-kind → OreDict-имя,
     * {@code <item:...>} → «главный» предмет ресурса.
     *
     * @return {@link #MISSING}, если у ресурса нет нужного kind'а — рецепт для него не создаётся.
     */
    @Nonnull
    private static Object resolveCell(final Object cell, @Nonnull final Resource resource, final ResourceHandler handler)
    {
        if (cell == null)
            return null;
        if (cell instanceof String) {
            final String value = (String) cell;
            if (value.isEmpty())
                return null;
            final int kind = Resource.getKindFromName(value);
            if (kind == 0)
                return value;
            final UniResourceContainer container = resource.getChild(kind);
            return container != null ? container.name : MISSING;
        }
        final Object internal = internalOf(cell);
        if (internal instanceof ItemStack) {
            final ItemStack itemStack = (ItemStack) internal;
            return handler != null ? handler.getMainItemStack(itemStack) : itemStack;
        }
        final String oreName = oreNameOf(cell);
        return oreName != null ? oreName : MISSING;
    }

    private static void applyShapedTemplate(@Nonnull final ShapedTemplate template)
    {
        if (template.applied)
            return;
        final UniDictAPI api = getAPI();
        if (api == null) {
            MineTweakerAPI.logError("[UniDict] Resources are not available yet, shaped template for kind \"" + template.outputKind + "\" skipped.");
            return;
        }
        final int outputKindId = Resource.getKindFromName(template.outputKind);
        if (outputKindId == 0) {
            MineTweakerAPI.logError("[UniDict] Unknown output kind in recipe template: \"" + template.outputKind + "\"");
            return;
        }
        final ResourceHandler handler = getHandler();
        int created = 0;
        int emptyGrids = 0;
        for (final Resource resource : api.resources) {
            // Своё try/catch на ресурс: раньше исключение на одном ресурсе обрывало шаблон
            // целиком, часть рецептов уже была добавлена, а template.applied оставался
            // false — после перезагрузки скриптов те же рецепты добавлялись ПОВТОРНО.
            try {
                final UniResourceContainer outputContainer = resource.getChild(outputKindId);
                if (outputContainer == null)
                    continue;
                final Object[] concrete = new Object[9];
                boolean skip = false;
                for (int y = 0; y < 3 && !skip; y++) {
                    for (int x = 0; x < 3; x++) {
                        final Object cell = template.inputs != null && y < template.inputs.length && template.inputs[y] != null && x < template.inputs[y].length ? template.inputs[y][x] : null;
                        final Object resolved = resolveCell(cell, resource, handler);
                        if (resolved == MISSING) {
                            skip = true;
                            break;
                        }
                        concrete[y * 3 + x] = resolved;
                    }
                }
                if (skip)
                    continue;
                // Сетка без единого входа дала бы рецепт «из ничего» (то же, что в п. 87).
                if (!hasAnyCell(concrete)) {
                    emptyGrids++;
                    continue;
                }
                final ItemStack output = outputContainer.getMainEntry(clampSize(template.outputSize, outputContainer.getMainEntry()));
                RecipeHelper.recipes.add(new ShapedOreRecipe(output, RecipeHelper.rawShapeToShape(concrete)));
                created++;
            } catch (Exception e) {
                MineTweakerAPI.logError("[UniDict] Failed to create a shaped recipe for kind \"" + template.outputKind + "\" and resource \"" + resource.name + "\": " + e);
            }
        }
        if (emptyGrids > 0)
            MineTweakerAPI.logWarning("[UniDict] " + emptyGrids + " shaped template(s) for kind \"" + template.outputKind + "\" had no ingredients and were skipped.");
        template.applied = true;
        MineTweakerAPI.logInfo("[UniDict] Created " + created + " shaped recipes from template for kind \"" + template.outputKind + "\".");
    }

    private static void applyShapelessTemplate(@Nonnull final ShapelessTemplate template)
    {
        if (template.applied)
            return;
        final UniDictAPI api = getAPI();
        if (api == null) {
            MineTweakerAPI.logError("[UniDict] Resources are not available yet, shapeless template for kind \"" + template.outputKind + "\" skipped.");
            return;
        }
        final int outputKindId = Resource.getKindFromName(template.outputKind);
        if (outputKindId == 0) {
            MineTweakerAPI.logError("[UniDict] Unknown output kind in recipe template: \"" + template.outputKind + "\"");
            return;
        }
        final ResourceHandler handler = getHandler();
        int created = 0;
        for (final Resource resource : api.resources) {
            // По той же причине, что и в shaped-шаблоне: сбой на одном ресурсе не должен
            // обрывать шаблон, иначе при перезагрузке скриптов рецепты дублируются.
            try {
                final UniResourceContainer outputContainer = resource.getChild(outputKindId);
                if (outputContainer == null)
                    continue;
                final List<Object> concrete = new ArrayList<>();
                boolean skip = false;
                if (template.inputs != null) {
                    for (final Object cell : template.inputs) {
                        final Object resolved = resolveCell(cell, resource, handler);
                        if (resolved == MISSING) {
                            skip = true;
                            break;
                        }
                        if (resolved != null)
                            concrete.add(resolved);
                    }
                }
                if (skip || concrete.isEmpty())
                    continue;
                final ItemStack output = outputContainer.getMainEntry(clampSize(template.outputSize, outputContainer.getMainEntry()));
                RecipeHelper.recipes.add(new ShapelessOreRecipe(output, concrete.toArray()));
                created++;
            } catch (Exception e) {
                MineTweakerAPI.logError("[UniDict] Failed to create a shapeless recipe for kind \"" + template.outputKind + "\" and resource \"" + resource.name + "\": " + e);
            }
        }
        template.applied = true;
        MineTweakerAPI.logInfo("[UniDict] Created " + created + " shapeless recipes from template for kind \"" + template.outputKind + "\".");
    }

    /** Есть ли в сетке хотя бы один непустой вход: иначе рецепт получился бы «из ничего». */
    private static boolean hasAnyCell(@Nonnull final Object[] cells)
    {
        for (final Object cell : cells)
            if (cell != null)
                return true;
        return false;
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
        final ResourceHandler resourceHandler = getHandler();
        if (resourceHandler == null) {
            MineTweakerAPI.logError("[UniDict] Resources are not available, cannot remove crafting recipes for kind \"" + removal.kind + "\".");
            return;
        }
        int removed = 0;
        try {
            for (final Iterator<IRecipe> iterator = RecipeHelper.recipes.iterator(); iterator.hasNext(); ) {
                final IRecipe recipe = iterator.next();
                if (recipe != null && matches(resourceHandler, recipe.getRecipeOutput(), removal)) {
                    iterator.remove();
                    removed++;
                }
            }
        } catch (Exception e) {
            // Раньше флаг ставился ДО обхода: исключение посередине оставляло удаление
            // частичным, а повторный вызов (перезагрузка скриптов) уже не выполнялся.
            MineTweakerAPI.logError("[UniDict] Failed to remove crafting recipes for kind \"" + removal.kind + "\": " + e);
            return;
        }
        removal.applied = true;
        MineTweakerAPI.logInfo("[UniDict] Removed " + removed + " crafting recipes for kind \"" + removal.kind + "\".");
    }

    private static void applyFurnace(@Nonnull final KindRemoval removal)
    {
        if (removal.applied)
            return;
        final ResourceHandler resourceHandler = getHandler();
        if (resourceHandler == null) {
            MineTweakerAPI.logError("[UniDict] Resources are not available, cannot remove furnace recipes for kind \"" + removal.kind + "\".");
            return;
        }
        int removed = 0;
        try {
            final Map smeltingList = FurnaceRecipes.smelting().getSmeltingList();
            final Iterator iterator = smeltingList.entrySet().iterator();
            while (iterator.hasNext()) {
                final Map.Entry entry = (Map.Entry) iterator.next();
                if (entry.getValue() instanceof ItemStack && matches(resourceHandler, (ItemStack) entry.getValue(), removal)) {
                    iterator.remove();
                    removed++;
                }
            }
        } catch (Exception e) {
            MineTweakerAPI.logError("[UniDict] Failed to remove furnace recipes for kind \"" + removal.kind + "\": " + e);
            return;
        }
        removal.applied = true;
        MineTweakerAPI.logInfo("[UniDict] Removed " + removed + " furnace recipes for kind \"" + removal.kind + "\".");
    }

    private static final class ShapedTemplate implements IUndoableAction
    {
        private final String outputKind;
        private final int outputSize;
        private final Object[][] inputs;
        private boolean applied = false;

        private ShapedTemplate(@Nonnull final String outputKind, final int outputSize, final Object[][] inputs)
        {
            this.outputKind = outputKind;
            this.outputSize = outputSize;
            this.inputs = inputs;
        }

        @Override
        public void apply()
        {
            SHAPED_TEMPLATES.add(this);
            if (canApply)
                applyShapedTemplate(this);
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
            return "[UniDict] Adding shaped recipe template for kind: " + outputKind;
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

    private static final class ShapelessTemplate implements IUndoableAction
    {
        private final String outputKind;
        private final int outputSize;
        private final Object[] inputs;
        private boolean applied = false;

        private ShapelessTemplate(@Nonnull final String outputKind, final int outputSize, final Object[] inputs)
        {
            this.outputKind = outputKind;
            this.outputSize = outputSize;
            this.inputs = inputs;
        }

        @Override
        public void apply()
        {
            SHAPELESS_TEMPLATES.add(this);
            if (canApply)
                applyShapelessTemplate(this);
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
            return "[UniDict] Adding shapeless recipe template for kind: " + outputKind;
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
                for (final String whiteListedKind : resourceKindsWhiteList) {
                    if (whiteListedKind == null || whiteListedKind.isEmpty())
                        continue;
                    final int whiteListedKindId = Resource.getKindFromName(whiteListedKind);
                    if (whiteListedKindId == 0)
                        MineTweakerAPI.logWarning("[UniDict] Unknown kind in whitelist: \"" + whiteListedKind + "\" — такие ресурсы не будут считаться подходящими.");
                    else
                        whiteList.add(whiteListedKindId);
                }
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
