package wanion.unidict.recipe;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Исследователь рецептов конкретного типа: считает ключ группы рецептов и строит
 * унифицированную замену.
 *
 * <p>Методы {@code getNew*Recipe} возвращают {@code null}, если построить рецепт
 * нельзя: например, после унификации не осталось ни одного входа. Вызывающий код
 * ({@code CraftingIntegration}) в этом случае оставляет исходный рецепт — раньше
 * из такого «пустого» набора получался рецепт без ингредиентов (крафт из ничего).</p>
 */
public interface IRecipeResearcher<S extends IRecipe, L extends IRecipe>
{
    int getShapedRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler);

    int getShapelessRecipeKey(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler);

    @Nonnull
    List<Class<? extends S>> getShapedRecipeClasses();

    @Nonnull
    List<Class<? extends L>> getShapelessRecipeClasses();

    @Nullable
    ShapedOreRecipe getNewShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary);

    @Nullable
    ShapedOreRecipe getNewShapedFromShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary);

    @Nullable
    ShapelessOreRecipe getNewShapelessRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary);

    @Nullable
    ShapelessOreRecipe getNewShapelessFromShapedRecipe(@Nonnull final IRecipe recipe, @Nonnull final ResourceHandler resourceHandler, @Nonnull final UniOreDictionary uniOreDictionary);
}