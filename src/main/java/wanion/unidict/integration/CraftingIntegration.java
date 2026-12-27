package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.common.collect.Lists;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameData;
import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;
import gnu.trove.map.TIntObjectMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TIntObjectHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapelessOreRecipe;
import wanion.unidict.Config;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.common.Util;
import wanion.unidict.helper.RecipeHelper;
import wanion.unidict.recipe.ForgeRecipeResearcher;
import wanion.unidict.recipe.IC2RecipeResearcher;
import wanion.unidict.recipe.IRecipeResearcher;
import wanion.unidict.recipe.VanillaRecipeResearcher;
import wanion.unidict.resource.Resource;
import wanion.unidict.resource.UniResourceContainer;

import javax.annotation.Nonnull;
import java.util.*;
import java.util.regex.Pattern;

public final class CraftingIntegration extends AbstractIntegrationThread
{
	// CopyOnWriteArraySet: список пополняется из API (другой мод, любой поток),
	// а читается в потоке интеграции. HashSet в такой ситуации даёт
	// ConcurrentModificationException прямо во время обхода рецептов.
	private static final Set<String> API_IGNORED_MOD_IDS = new java.util.concurrent.CopyOnWriteArraySet<>();

	/**
	 * Добавляет modId в чёрный список Crafting Integration (используется
	 * {@code UniDictAPI#addModIdToCraftingIntegrationBlackList}).
	 */
	public static void addModIdToBlackList(@Nonnull final String modId)
	{
		if (modId != null && !modId.isEmpty())
			API_IGNORED_MOD_IDS.add(modId.toLowerCase(Locale.ROOT));
	}

	private final UniOreDictionary uniOreDictionary = UniDict.getDependencies().get(UniOreDictionary.class);
	private final List<IRecipe> recipes = RecipeHelper.recipes;
	private final Map<Class<? extends IRecipe>, IRecipeResearcher<? extends IRecipe, ? extends IRecipe>> shapedResearcherMap = new IdentityHashMap<>();
	private final Map<Class<? extends IRecipe>, IRecipeResearcher<? extends IRecipe, ? extends IRecipe>> shapelessResearcherMap = new IdentityHashMap<>();
	private final TIntSet outputsToIgnore = new TIntHashSet();
	private final TIntSet outputsToRemove = new TIntHashSet();
	// «#32767» (OreDictionary.WILDCARD_VALUE) означает «любой урон»: точное сравнение
	// хешей такие записи в конфиге никогда не находило, поэтому для них держим
	// отдельный набор id предметов (младшие 16 бит хеша — это id предмета).
	private final TIntSet ignoredItemIds = new TIntHashSet();
	private final TIntSet removedItemIds = new TIntHashSet();
	private final List<Pattern> recipeToRemovePatterns = new ArrayList<>();

	CraftingIntegration()
	{
		super("Crafting");
		final List<IRecipeResearcher<? extends IRecipe, ? extends IRecipe>> researcherList = new ArrayList<>();
		researcherList.add(new VanillaRecipeResearcher());
		researcherList.add(new ForgeRecipeResearcher());
		// IC2 2.2.x (1.7.10) держит рецепты в ic2.core.AdvRecipe; форки, портирующие 1.12.2,
		// переносят их в ic2.core.recipe.*, поэтому ресёрчер подключаем только при наличии класса.
		if (Config.ic2 && Util.classExists("ic2.core.AdvRecipe"))
			researcherList.add(new IC2RecipeResearcher());
		else if (Config.ic2 && Util.classExists("ic2.core.recipe.AdvRecipe"))
			UniDict.getLogger().warn("IC2 uses the 1.12.2 package layout (ic2.core.recipe.AdvRecipe): IC2 Advanced Recipe Integration is skipped.");
		if (Config.mekanismIntegration && Loader.isModLoaded("Mekanism"))
			addMekanismResearcher(researcherList);
		researcherList.forEach(researcher -> {
			researcher.getShapedRecipeClasses().forEach(shapedRecipeClass -> shapedResearcherMap.put(shapedRecipeClass, researcher));
			researcher.getShapelessRecipeClasses().forEach(shapelessRecipeClass -> shapelessResearcherMap.put(shapelessRecipeClass, researcher));
		});
		Util.stringListToItemStackList(Config.recipeToIgnoreList).forEach(itemStack -> {
			outputsToIgnore.add(MetaItem.get(itemStack));
			if (itemStack.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE)
				ignoredItemIds.add(MetaItem.get(itemStack) & 0xFFFF);
		});
		if (Config.treatRecipeToRemoveAsRegex) {
			for (final String regex : Config.recipeToRemoveList) {
				if (regex == null || regex.isEmpty())
					continue;
				try {
					recipeToRemovePatterns.add(Pattern.compile(regex));
				} catch (Exception e) {
					UniDict.getLogger().error("Invalid regex in recipeToRemoveList: " + regex);
				}
			}
		} else
			Util.stringListToItemStackList(Config.recipeToRemoveList).forEach(itemStack -> {
				outputsToRemove.add(MetaItem.get(itemStack));
				if (itemStack.getItemDamage() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE)
					removedItemIds.add(MetaItem.get(itemStack) & 0xFFFF);
			});
	}

	/**
	 * Mekanism-ресёрчер подключается рефлексией: без Mekanism его класс вообще не загружается.
	 */
	@SuppressWarnings("unchecked")
	private static void addMekanismResearcher(@Nonnull final List<IRecipeResearcher<? extends IRecipe, ? extends IRecipe>> researcherList)
	{
		try {
			researcherList.add((IRecipeResearcher<? extends IRecipe, ? extends IRecipe>) Class.forName("wanion.unidict.recipe.MekanismRecipeResearcher").newInstance());
		} catch (Exception e) {
			UniDict.getLogger().error("Couldn't load the Mekanism Recipe Researcher: " + e);
		}
	}

	@Override
	public String call()
	{
		try {
			removeRecipesToRemove();
			doTheResearch();
			addLegacyConversionRecipes();
		} catch (Exception e) {
			UniDict.getLogger().error(threadName + e, e);
		}
		return threadName + "Why so many recipes? I had to deal with a lot of recipes.";
	}

	/**
	 * Добавляет парные рецепты 1:1: любой не-главный вариант записи (например, слиток
	 * Thermal Foundation) превращается в главный (слиток IC2/Industrial Upgrade).
	 *
	 * <p>Зачем: после смены {@code S:ownerOfEveryThing} главным становится предмет другого
	 * мода, и все рецепты пересобираются под него. Предметы, которые уже лежат в мире и в
	 * сундуках (их не переделать), после этого перестают приниматься в крафтах и часто не
	 * имеют своих рецептов переработки — «перемолоть в пыль» уже невозможно, потому что
	 * рецепт дробилки переписан на новый слиток. Конвертация 1:1 (вход = 1 шт., выход =
	 * 1 шт.) возвращает такие предметы в оборот и не даёт ни прибыли, ни потерь.</p>
	 *
	 * <p>Виды перечислены в {@code S:legacyConversionKinds}; входной стек берётся из
	 * снимка OreDict ({@code idToStackUn}), поэтому работает и при {@code keepOneEntry},
	 * когда «лишние» варианты уже удалены из Ore Dictionary.</p>
	 */
	private void addLegacyConversionRecipes()
	{
		if (!Config.legacyConversionRecipes || Config.legacyConversionKinds.isEmpty())
			return;
		int added = 0;
		for (final String configuredKind : Config.legacyConversionKinds) {
			if (configuredKind == null)
				continue;
			final String kindName = configuredKind.trim();
			if (kindName.isEmpty())
				continue;
			final int kind = Resource.getKindOfName(kindName);
			if (kind == 0) {
				UniDict.getLogger().warn(threadName + "unknown kind \"" + kindName + "\" in legacyConversionKinds, skipping.");
				continue;
			}
			for (final Resource resource : resourceHandler.getResources(kind)) {
				final UniResourceContainer container = resource.getChild(kind);
				if (container == null)
					continue;
				final ItemStack mainEntry = container.getMainEntry();
				if (mainEntry == null || mainEntry.getItem() == null)
					continue;
				final int mainKey = MetaItem.get(mainEntry);
				for (final ItemStack entry : container.getEntries()) {
					if (entry == null || entry.getItem() == null)
						continue;
					final int entryKey = MetaItem.get(entry);
					if (entryKey == 0 || entryKey == mainKey)
						continue;
					final ItemStack input = entry.copy();
					input.stackSize = 1;
					final ItemStack output = mainEntry.copy();
					output.stackSize = 1;
					recipes.add(new ShapelessOreRecipe(output, input));
					added++;
				}
			}
		}
		if (added > 0)
			UniDict.getLogger().info(threadName + "Added " + added + " legacy conversion recipes (1:1 to the unified entry).");
	}

	private void doTheResearch()
	{
		final Map<UniResourceContainer, TIntObjectMap<List<IRecipe>>> smartRecipeMap = new THashMap<>();
		IRecipe bufferRecipe;
		UniResourceContainer bufferContainer;
		for (final Iterator<IRecipe> recipeIterator = recipes.iterator(); recipeIterator.hasNext(); ) {
			boolean isShapeless = false;
			if ((bufferRecipe = recipeIterator.next()) == null || isIgnoredOutput(bufferRecipe) || isIgnoredModRecipe(bufferRecipe) || (bufferContainer = resourceHandler.getContainer(bufferRecipe.getRecipeOutput())) == null || !(shapedResearcherMap.containsKey(bufferRecipe.getClass()) || (isShapeless = shapelessResearcherMap.containsKey(bufferRecipe.getClass()))))
				continue;
			final int recipeKey = !isShapeless ? shapedResearcherMap.get(bufferRecipe.getClass()).getShapedRecipeKey(bufferRecipe, resourceHandler) : shapelessResearcherMap.get(bufferRecipe.getClass()).getShapelessRecipeKey(bufferRecipe, resourceHandler);
			if (recipeKey != 0 && bufferRecipe.getRecipeSize() > 0) {
				final TIntObjectMap<List<IRecipe>> evenSmarterRecipeMap;
				if (!smartRecipeMap.containsKey(bufferContainer))
					smartRecipeMap.put(bufferContainer, evenSmarterRecipeMap = new TIntObjectHashMap<>());
				else evenSmarterRecipeMap = smartRecipeMap.get(bufferContainer);
				if (!evenSmarterRecipeMap.containsKey(recipeKey))
					evenSmarterRecipeMap.put(recipeKey, Lists.newArrayList(bufferRecipe));
				else evenSmarterRecipeMap.get(recipeKey).add(bufferRecipe);
				// Удаляем рецепт только когда ниже будет создана его унифицированная замена.
				// Раньше рецепты с key == 0 или пустые удалялись без замены и просто терялись.
				recipeIterator.remove();
			}
		}
		final TIntObjectMap<RecipeComparator> kindSpecificRecipeComparatorMap = Config.enableSpecificKindSort ? new TIntObjectHashMap<>() : null;
		final RecipeComparator normalRecipeComparator = !Config.enableSpecificKindSort ? new RecipeComparator(Util.itemStackComparatorByModName) : null;
		smartRecipeMap.forEach((container, evenSmartRecipeMap) -> evenSmartRecipeMap.forEachValue(recipeList -> {
					try {
					final RecipeComparator recipeComparator;
					if (kindSpecificRecipeComparatorMap != null) {
						if (kindSpecificRecipeComparatorMap.containsKey(container.kind))
							recipeComparator = kindSpecificRecipeComparatorMap.get(container.kind);
						else
							kindSpecificRecipeComparatorMap.put(container.kind, (recipeComparator = new RecipeComparator(container.getComparator())));
					} else
						recipeComparator = normalRecipeComparator;
					recipeList.sort(recipeComparator);
					final IRecipe recipe = recipeList.get(0);
					final boolean isShapeless = shapelessResearcherMap.containsKey(recipe.getClass());
					final IRecipeResearcher<? extends IRecipe, ? extends IRecipe> recipeResearcher = !isShapeless ? shapedResearcherMap.get(recipe.getClass()) : shapelessResearcherMap.get(recipe.getClass());
					final IRecipe newRecipe;
					if (recipe.getRecipeSize() == 9)
						newRecipe = isShapeless ? recipeResearcher.getNewShapedFromShapelessRecipe(recipe, resourceHandler, uniOreDictionary) : recipeResearcher.getNewShapedRecipe(recipe, resourceHandler, uniOreDictionary);
					else if (recipe.getRecipeSize() == 1)
						newRecipe = isShapeless ? recipeResearcher.getNewShapelessRecipe(recipe, resourceHandler, uniOreDictionary) : recipeResearcher.getNewShapelessFromShapedRecipe(recipe, resourceHandler, uniOreDictionary);
					else
						newRecipe = isShapeless ? recipeResearcher.getNewShapelessRecipe(recipe, resourceHandler, uniOreDictionary) : recipeResearcher.getNewShapedRecipe(recipe, resourceHandler, uniOreDictionary);
					// null — исследователь не смог построить замену (например, все входы
					// потерялись). Раньше в список рецептов попадал null (NPE у всех, кто
					// обходит CraftingManager), теперь остаётся исходный рецепт.
					if (newRecipe != null)
						recipes.add(newRecipe);
					else {
						recipes.add(recipe);
						UniDict.getLogger().warn(threadName + "couldn't rebuild a recipe group, the original recipe is kept.");
					}
					} catch (Exception e) {
						// Группа уже удалена из живого списка рецептов, а замена не создана.
						// Возвращаем исходный рецепт, иначе вся группа пропадает из игры.
						recipes.add(recipeList.get(0));
						UniDict.getLogger().error(threadName + "couldn't rebuild a recipe group, the original recipe is kept: " + e, e);
					}
					return true;
				})
		);
	}

	/**
	 * Удаляет рецепты, перечисленные в {@code recipeToRemoveList}: по выходному ItemStack
	 * (modid:item#meta) либо, при {@code treatRecipeToRemoveAsRegex}, по regex имени предмета.
	 * Имён рецептов в 1.7.10 нет, поэтому фильтр идёт по результату рецепта.
	 */
	private void removeRecipesToRemove()
	{
		if (outputsToRemove.isEmpty() && recipeToRemovePatterns.isEmpty())
			return;
		int removed = 0;
		for (final Iterator<IRecipe> recipeIterator = recipes.iterator(); recipeIterator.hasNext(); ) {
			final IRecipe recipe = recipeIterator.next();
			if (recipe != null && isToBeRemoved(recipe.getRecipeOutput())) {
				recipeIterator.remove();
				removed++;
			}
		}
		if (removed > 0)
			UniDict.getLogger().info(threadName + "Removed " + removed + " recipes listed in recipeToRemoveList.");
	}

	private boolean isToBeRemoved(final ItemStack output)
	{
		if (output == null)
			return false;
		if (outputsToRemove.contains(MetaItem.get(output)) || removedItemIds.contains(MetaItem.get(output) & 0xFFFF))
			return true;
		return matchesRemovePattern(output);
	}

	private boolean matchesRemovePattern(@Nonnull final ItemStack output)
	{
		if (recipeToRemovePatterns.isEmpty())
			return false;
		final String itemName = GameData.getItemRegistry().getNameForObject(output.getItem());
		// У предмета, зарегистрированного не через GameRegistry (или уже выгруженного),
		// getNameForObject возвращает null — раньше это давало NPE в matcher(null)
		// и обрывало всю Crafting Integration.
		if (itemName == null)
			return false;
		// Проверяем и имя, и «имя#meta»: так regex может отличить, например,
		// minecraft:dye#4 от остальных вариантов того же предмета.
		final String itemNameWithMeta = itemName + "#" + output.getItemDamage();
		for (final Pattern pattern : recipeToRemovePatterns)
			if (pattern.matcher(itemName).find() || pattern.matcher(itemNameWithMeta).find())
				return true;
		return false;
	}

	private boolean isIgnoredOutput(@Nonnull final IRecipe recipe)
	{
		final ItemStack output = recipe.getRecipeOutput();
		return output != null && (outputsToIgnore.contains(MetaItem.get(output)) || ignoredItemIds.contains(MetaItem.get(output) & 0xFFFF));
	}

	/**
	 * {@code ignoreModIdRecipes}: у рецептов 1.7.10 нет владельца, поэтому мод определяется
	 * по пакету класса рецепта (например, {@code cofh.*}, {@code ic2.*}).
	 */
	private boolean isIgnoredModRecipe(@Nonnull final IRecipe recipe)
	{
		if (Config.ignoreModIdRecipes.isEmpty() && API_IGNORED_MOD_IDS.isEmpty())
			return false;
		final Package recipePackage = recipe.getClass().getPackage();
		if (recipePackage == null)
			return false;
		final String packageName = recipePackage.getName().toLowerCase(Locale.ROOT);
		for (final String modId : Config.ignoreModIdRecipes)
			if (modId != null && !modId.isEmpty() && packageName.contains(modId.toLowerCase(Locale.ROOT)))
				return true;
		for (final String modId : API_IGNORED_MOD_IDS)
			if (packageName.contains(modId))
				return true;
		return false;
	}

	private class RecipeComparator implements Comparator<IRecipe>
	{
		private final Comparator<ItemStack> itemStackComparator;

		private RecipeComparator(@Nonnull final Comparator<ItemStack> itemStackComparator)
		{
			this.itemStackComparator = itemStackComparator;
		}

		@Override
		public int compare(IRecipe o1, IRecipe o2)
		{
			return itemStackComparator.compare(o1.getRecipeOutput(), o2.getRecipeOutput());
		}
	}
}