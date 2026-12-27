package wanion.unidict;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.common.collect.Sets;
import gnu.trove.impl.unmodifiable.TUnmodifiableObjectIntMap;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.apache.commons.lang3.text.WordUtils;
import wanion.unidict.common.Reference;
import wanion.unidict.resource.Resource;

import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

import static cpw.mods.fml.common.Loader.isModLoaded;
import static wanion.unidict.common.Reference.SLASH;

public final class Config
{
    // Версия формата конфига. НЕ привязана к версии мода: иначе каждое обновление
    // удаляло бы пользовательский конфиг (см. init()).
    private static final String CONFIG_VERSION = "2.9.2";

    // config
    private static final Configuration config = new Configuration(new File("." + SLASH + "config" + SLASH + Reference.MOD_NAME + ".cfg"), CONFIG_VERSION);

    // ensure mod loaded
    public static boolean forestry;
    public static boolean foundry;
    public static boolean ic2;
    public static boolean tinkersConstruct;

    // general configs
    private static final String general = Configuration.CATEGORY_GENERAL;
    public static final boolean keepOneEntry = config.getBoolean("keepOneEntry", general, false, "keep only one entry per ore dict entry?");
    public static final boolean libraryMode = config.getBoolean("libraryMode", general, false, "Enable this if you have mods that depend on UniDict but you don't like the unification.");
    // Проверка обновлений на GitHub Releases: клиент пишет в чат, сервер — в консоль
    // после полного запуска. При выключенной опции запросов в сеть нет.
    public static final boolean checkForUpdates = config.getBoolean("checkForUpdates", general, true, "check GitHub Releases for a newer UniDict version? (client: chat message, server: console log after startup; no requests if disabled)");
    public static final List<String> itemStacksNamesToIgnore = Arrays.asList(config.getStringList("itemStacksNamesToIgnore", general, new String[]{}, "ItemStacks that you want to be ignored/not unified.\nExample Format: minecraft:iron_ingot#0"));
    public static final List<String> userOreDictEntries = Arrays.asList(config.getStringList("userOreDictEntries", general, new String[]{}, "This allows the user to add/remove entries before the unification happens.\n\nFormat to add entries to the OreDictionary:\nweirdStone+minecraft:stone#1\nFormat to remove entries from the OreDictionary:\nweirdStone-minecraft:stone#1"));
    // наполняется через API в рантайме (см. UniDictAPI#addItemStackToBlackList)
    public static final List<ItemStack> itemStacksToIgnore = new ArrayList<>();
    public static final boolean inputReplacement = config.getBoolean("inputReplacement", general, false, "DEPRECATED: use the \"inputReplacement\" category (furnace / mekanism).\nEnabling this will remove all non-standard items as input.");
    private static final String inputReplacementCategory = "inputReplacement";
    public static final boolean inputReplacementFurnace = config.getBoolean("furnace", inputReplacementCategory, inputReplacement, "Enabling this will remove all non-standard items from the inputs of the Furnace.");
    public static final boolean inputReplacementMekanism = config.getBoolean("mekanism", inputReplacementCategory, inputReplacement, "Enabling this will remove all non-standard items from the inputs of Mekanism Machine Recipes.");
    public static final Set<String> keepOneEntryModBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("keepOneEntryModBlackList", Configuration.CATEGORY_GENERAL, new String[]{}, "mods listed here will be blacklisted in keepOneEntry.\nmust be the exact modID.")));
    public static final Set<String> keepOneEntryKindBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("keepOneEntryKindBlackList", general, new String[]{}, "kinds listed here will be blacklisted in keepOneEntry.\nmust be the exact kind name.")));
    public static final Set<String> keepOneEntryEntryBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("keepOneEntryEntryBlackList", general, new String[]{}, "entries listed here will be blacklisted in keepOneEntry.\nmust be the exact entry name.")));
    public static final boolean keepOneEntryBlackListsAsWhiteLists = config.getBoolean("keepOneEntryBlackListsAsWhiteLists", general, false, "enable this if you want the keepOneEntry blacklists to became whitelists.\nnote: this doesn't apply for \"S:keepOneEntryModBlackList\"");
    public static final boolean keepOneEntryDisableHideFromNEI = config.getBoolean("keepOneEntryDisableHideFromNEI", general, false, "entries blacklisted from keepOneEntry will not be hidden in NEI if enabled.");
    public static boolean autoHideInNEI;
    public static final Set<String> hideInNEIBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("autoHideInNEIBlackList", general, new String[]{"ore"}, "put here things that you don't want to hide in NEI.\nonly works if keepOneEntry is false.")));
    public static final Set<String> hideInNEIEntryBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("autoHideInNEIEntryBlackList", general, new String[]{}, "entries listed here won't be hidden in NEI.")));
    public static final Set<String> hideInNEIResourceBlackSet = Collections.unmodifiableSet(trimmedSet(config.getStringList("autoHideInNEIResourceBlackList", general, new String[]{}, "resources listed here won't be hidden in NEI.")));
    public static final List<String> hideInNEIItemBlackList = Arrays.asList(config.getStringList("autoHideInNEIItemBlackList", general, new String[]{}, "ItemStacks listed here won't be hidden in NEI.\nExample Format: minecraft:iron_ingot#0"));
    public static final boolean kindDebugMode = config.getBoolean("kindDebugMode", general, false, "Enable this to keep track of all the kinds.\nthe output will be in logs folder.");
    private static final String dump = "dump";
    public static final boolean kindsDump = config.getBoolean("kindsDump", dump, false, "Enable this to keep track of all the kinds.\nThe output file will be saved in \"config/UniDict/dump\" folder.\nOnce the file is generated, you must delete it to re-generate it.") || kindDebugMode;
    public static final boolean entriesDump = config.getBoolean("entriesDump", dump, false, "Enable this to keep track of all the entries.\nThe output file will be saved in \"config/UniDict/dump\" folder.\nOnce the file is generated, you must delete it to re-generate it.");
    public static final boolean unifiedEntriesDump = config.getBoolean("unifiedEntriesDump", dump, false, "Enable this to keep track of all the unified entries.\nThe output file will be saved in \"config/UniDict/dump\" folder.\nOnce the file is generated, you must delete it to re-generate it.");
    // resource related stuff
    private static final String resources = "resources";

    /**
     * Порядок приоритета модов: чьи записи OreDict становятся «главными» при сортировке.
     * Тот же список — значение по умолчанию для {@code S:ownerOfEveryThing} и
     * {@code S:ownerOfEvery<Kind>}. Подобран под серверные сборки 1.7.10 с IC2/Industrial
     * Upgrade, Immersive Engineering, NuclearCraft, TE/TF, Tinkers' Construct и Mekanism:
     * ванильные записи идут первыми, дальше — основные металлургические моды.
     */
    private static final String[] DEFAULT_OWNER_OF_EVERY_THING = {
            "minecraft", "IC2", "industrialupgrade", "ImmersiveEngineering",
            "NuclearCraft", "ThermalFoundation", "TConstruct", "Mekanism"
    };

    /**
     * Прежний список по умолчанию. Если в конфиге пользователя он так и остался
     * нетронутым — подменяем на актуальный; изменённые вручную списки не трогаем.
     */
    private static final String[] LEGACY_OWNER_OF_EVERY_THING = {
            "ThermalFoundation", "minecraft", "IC2", "TConstruct", "Mekanism", "Magneticraft"
    };
    public static final boolean enableSpecificKindSort = config.getBoolean("enableSpecificKindSort", resources, false, "enabling this allow you to specify the \"owner\" of each kind.\nalso will make \"S:ownerOfEveryThing\" be ignored.");
    public static final boolean enableSpecificEntrySort = config.getBoolean("enableSpecificEntrySort", resources, false, "enabling this allows you to specify the \"owner\" of each entry (see config/UniDict/specificEntrySorting.json).\nit will make \"S:ownerOfEveryThing\" be ignored for such entries.");
    public static final TObjectIntMap<String> ownerOfEveryThing = new TUnmodifiableObjectIntMap<>((!enableSpecificKindSort) ? getOwnerOfEveryThingMap() : new TObjectIntHashMap<>());
    public static final Set<String> metalsToUnify = Collections.unmodifiableSet(trimmedSet(config.getStringList("metalsToUnify", resources, new String[]{"Iron", "Gold", "Copper", "Tin", "Silver", "Lead", "Nickel", "Platinum", "Aluminum", "Aluminium", "Ardite", "Cobalt", "Osmium", "Mithril", "Zinc", "Invar", "Steel", "Bronze", "Electrum", "Brass"}, "list of things to do unifying things.\n")));
    public static final Set<String> childrenOfMetals = Collections.unmodifiableSet(trimmedSet(config.getStringList("childrenOfMetals", resources, new String[]{"ore", "dustTiny", "chunk", "dust", "nugget", "ingot", "block", "plate", "gear"}, "what kind of child do you want to make a standard?\n")));
    public static final List<String> resourceBlackList = Arrays.asList(config.getStringList("resourceBlackList", resources, new String[]{"Aluminium"}, "resources to be black-listed.\nthis exists to avoid duplicates.\nthis affect the API."));
    /**
     * Виды, для которых добавляются «конвертационные» рецепты 1:1: любой не-главный
     * вариант (например, слиток Thermal Foundation) можно переплавить/перекрафтить в
     * главный (слиток IC2/Industrial Upgrade). Нужно тем, у кого в мире и в сундуках
     * остались предметы от прежнего главного мода.
     */
    public static final List<String> legacyConversionKinds = Arrays.asList(config.getStringList("legacyConversionKinds", resources, new String[]{"ingot", "dust", "nugget", "gem", "plate"}, "Kinds for which 1:1 conversion recipes to the unified entry are added.\nEmpty list disables them."));
    public static final List<String> recipeToIgnoreList = Arrays.asList(config.getStringList("recipeToIgnoreList", resources, new String[]{}, "Outputs of recipes that Crafting Integration should not touch.\nFormat: modid:item#meta"));
    public static final List<String> furnaceInputsToIgnore = Arrays.asList(config.getStringList("furnaceInputsToIgnore", resources, new String[]{}, "Inputs (modid:item#meta) that Furnace Integration must not touch."));
    public static final List<String> furnaceOutputsToIgnore = Arrays.asList(config.getStringList("furnaceOutputsToIgnore", resources, new String[]{}, "Outputs (modid:item#meta) that Furnace Integration must not touch."));

    public static final String[] reflectiveRecipeRegistries = config.getStringList("reflectiveRecipeRegistries", resources, new String[]{}, "Static recipe registries to unify with reflection (no dev-jar needed).\nFormat: fully.qualified.ClassName#fieldName");

    public static final boolean registerNewCraftingIngredientsAsItemStacks = config.getBoolean("registerNewCraftingIngredientsAsItemStacks", general, false, "If enabled, ingredients of all new recipes created by Crafting Integration will be registered as ItemStacks.\nEnable this if you don't like cycling through possibilities in NEI.");
    public static final List<String> recipeToRemoveList = Arrays.asList(config.getStringList("recipeToRemoveList", resources, new String[]{}, "Recipes that should be removed before the unification.\nFormat: modid:item#meta (или regex по имени предмета, см. treatRecipeToRemoveAsRegex)"));
    public static final boolean treatRecipeToRemoveAsRegex = config.getBoolean("treatRecipeToRemoveAsRegex", resources, false, "Treat recipeToRemoveList entries as regular expressions matched against the output item registry name.");
    public static final Set<String> ignoreModIdRecipes = Collections.unmodifiableSet(trimmedSet(config.getStringList("ignoreModIdRecipes", resources, new String[]{"oreshrubs"}, "Crafting Integration will ignore recipes whose class package contains these mod ids.")));
    public static final Map<String, Set<String>> customUnifiedResources = Collections.unmodifiableMap(getCustomUnifiedResourcesMap());

    // modules
    private static final String modules = "modules";
    private static final String reflectionIntegrations = "reflectionIntegrations";
    private static final String integrations = "integrations";

    public static final boolean actuallyAdditionsIntegration = config.getBoolean("actuallyAdditions", reflectionIntegrations, true, "Actually Additions integration (reflection-based, no jar needed).");
    public static final boolean techRebornIntegration = config.getBoolean("techReborn", reflectionIntegrations, true, "TechReborn integration (reflection-based, no jar needed).");
    public static final boolean bloodMagicIntegration = config.getBoolean("bloodMagic", reflectionIntegrations, true, "Blood Magic integration (reflection-based, no jar needed).");
    public static final boolean draconicEvolutionIntegration = config.getBoolean("draconicEvolution", reflectionIntegrations, true, "Draconic Evolution integration (reflection-based, no jar needed).");
    public static final boolean advancedRocketryIntegration = config.getBoolean("advancedRocketry", reflectionIntegrations, true, "Advanced Rocketry integration (reflection-based, works through LibVulpes, no jar needed).");


    public static final boolean ieIntegrationDuplicateRemoval = config.getBoolean("ieIntegrationDuplicateRemoval", integrations, true, "Remove duplicate recipes in Immersive Engineering Integration?");

    static final boolean integrationModule = config.getBoolean("integration", modules, true, "Integration Module enabled?\nif false all the Integrations will be disabled.\nthis will affect non-standalone tweak.\n");
    static final boolean modConfigModule = config.getBoolean("modConfig", modules, true, "Mod Config Module enabled?\nif false UniDict will not modify other mods' configs to achieve unification.\n");

    // integration
    public static boolean abyssalCraft;
    public static boolean ae2Integration;
    public static boolean electricalAgeIntegration;
    public static boolean enderIOIntegration;
    public static boolean forestryIntegration;
    public static boolean foundryIntegration;
    public static boolean fspIntegration;
    public static boolean hydrauliCraftIntegration;
    public static boolean ic2Integration;
    public static boolean ieIntegration;
    public static boolean magnetiCraftIntegration;
    public static boolean mekanismIntegration;
    public static boolean nuclearCraftIntegration;
    public static boolean railCraftIntegration;
    public static boolean teIntegration;

    // vanilla integrations
    private static final String vanillaIntegrations = "vanillaIntegrations";
    public static final boolean villagerIntegration = config.getBoolean("villagerIntegration", vanillaIntegrations, true, "Villager Integration? (villager trades will be unified)");

    public static final boolean chestIntegration = config.getBoolean("chestIntegration", vanillaIntegrations, true, "Chest Integration? (\"dungeon chest, nether fortress chests, etc...\").");
    public static final boolean craftingIntegration = config.getBoolean("craftingIntegration", vanillaIntegrations, true, "Crafting Integration");
    /**
     * 1:1 рецепты из не-главных вариантов записи в главный (см. {@link #legacyConversionKinds}).
     * Полезно после смены {@code S:ownerOfEveryThing}: предметы, оставшиеся от прежнего
     * главного мода, продолжают быть пригодными для крафтов и переработки.
     */
    public static final boolean legacyConversionRecipes = config.getBoolean("legacyConversionRecipes", vanillaIntegrations, true, "Add 1:1 crafting recipes from non-main entries to the unified entry (keeps items from a previous main mod usable after changing the mod priority).");
    public static final boolean furnaceIntegration = config.getBoolean("furnaceIntegration", vanillaIntegrations, true, "Furnace Integration");

    static void init()
    {
        try {
            // Конфиг больше не удаляется при смене версии: все изменения формата
            // аддитивные, а прежнее поведение стирало пользовательские настройки
            // при каждом обновлении мода.

            // ensure mod loaded
            forestry = isModLoaded("Forestry");
            foundry = isModLoaded("foundry");
            ic2 = isModLoaded("IC2");
            tinkersConstruct = isModLoaded("TConstruct");

            // general
            autoHideInNEI = config.getBoolean("autoHideInNEI", general, true, "auto hide items in NEI?") && isModLoaded("NotEnoughItems");

            // integrations
            final String integrations = "integrations";
            abyssalCraft = config.getBoolean("abyssalCraft", integrations, true, "AbyssalCraft Integration.") && isModLoaded("abyssalcraft");
            ae2Integration = config.getBoolean("appliedEnergistics2", integrations, true, "Applied Energistics 2 Integration.") && isModLoaded("appliedenergistics2");
            electricalAgeIntegration = config.getBoolean("electricalAge", integrations, true, "Electrical Age Integration.") && isModLoaded("Eln");
            enderIOIntegration = config.getBoolean("enderIO", integrations, true, "Ender IO Integration.") && isModLoaded("EnderIO");
            forestryIntegration = config.getBoolean("forestry", integrations, true, "Forestry Integration.") && forestry;
            foundryIntegration = config.getBoolean("foundry", integrations, true, "Foundry Integration.") && isModLoaded("foundry");
            fspIntegration = config.getBoolean("flaxbeardsSteamPower", integrations, true, "Flaxbeard's Steam Power Integration.") && isModLoaded("Steamcraft");
            hydrauliCraftIntegration = config.getBoolean("hydrauliCraft", integrations, true, "Hydraulicraft Integration.") && isModLoaded("HydCraft");
            ic2Integration = config.getBoolean("industrialCraft2", integrations, true, "Industrial Craft 2 Integration.") && ic2;
            ieIntegration = config.getBoolean("immersiveEngineering", integrations, true, "Immersive Engineering Integration.") && isModLoaded("ImmersiveEngineering");
            magnetiCraftIntegration = config.getBoolean("magnetiCraft", integrations, true, "Magneticraft Integration.") && isModLoaded("Magneticraft");
            mekanismIntegration = config.getBoolean("mekanism", integrations, true, "Mekanism Integration.") && isModLoaded("Mekanism");
            nuclearCraftIntegration = config.getBoolean("nuclearCraft", integrations, true, "NuclearCraft Integration") && isModLoaded("NuclearCraft");
            railCraftIntegration = config.getBoolean("railcraft", integrations, true, "Railcraft Integration.") && isModLoaded("Railcraft");
            teIntegration = config.getBoolean("thermalExpansion", integrations, true, "Thermal Expansion Integration.") && isModLoaded("ThermalExpansion");
        } catch (Exception e) {
            UniDict.getLogger().info("Something went wrong on " + config.getConfigFile() + "loading. " + e);
        }
        if (config.hasChanged())
            config.save();
    }

    public static void saveIfHasChanged()
    {
        if (config.hasChanged())
            config.save();
    }

    /**
     * Читает список приоритетов из конфига. Если там всё ещё прежний набор по умолчанию,
     * он заменяется на {@link #DEFAULT_OWNER_OF_EVERY_THING} (в файл попадёт при
     * следующем сохранении). Пользовательские списки остаются как есть.
     */
    private static String[] ownerPriorityList(final String key, final String comment)
    {
        final String[] values = config.getStringList(key, resources, DEFAULT_OWNER_OF_EVERY_THING, comment);
        final ConfigCategory category = config.hasCategory(resources) ? config.getCategory(resources) : null;
        final Property property = category != null ? category.get(key) : null;
        if (property != null && property.isList() && Arrays.equals(property.getStringList(), LEGACY_OWNER_OF_EVERY_THING)) {
            property.setValues(DEFAULT_OWNER_OF_EVERY_THING);
            if (UniDict.getLogger() != null)
                UniDict.getLogger().info("UniDict: updated the default mod priority list \"" + key + "\" in " + config.getConfigFile().getName() + ".");
            return Arrays.copyOf(DEFAULT_OWNER_OF_EVERY_THING, DEFAULT_OWNER_OF_EVERY_THING.length);
        }
        return values;
    }

    public static TObjectIntMap<String> getOwnerOfEveryKindMap(int kind)
    {
        final String rawKindName = Resource.getNameOfKind(kind);
        if (rawKindName == null) {
            // kind 0 или неизвестный: раньше WordUtils.capitalize(null) падал с NPE.
            if (UniDict.getLogger() != null)
                UniDict.getLogger().warn("Requested the owner list for unknown kind " + kind + ", falling back to S:ownerOfEveryThing.");
            return ownerOfEveryThing;
        }
        final String kindName = WordUtils.capitalize(rawKindName);
        final String[] ownerOfEveryKind = ownerPriorityList("ownerOfEvery" + kindName, "entries of kind \"" + kindName + "\" will be sorted according to the modID list below\nmust be the exact modID.\n");
        final TObjectIntMap<String> ownerOfEveryThingMap = new TObjectIntHashMap<>(10, 1, Integer.MAX_VALUE);
        // Пробелы вокруг modId (обычное дело после ручной правки cfg) раньше ломали
        // приоритет молча: " IC2" не равен "IC2". Пустые строки пропускаются.
        for (int i = 0; i < ownerOfEveryKind.length; i++) {
            final String modId = ownerOfEveryKind[i] == null ? "" : ownerOfEveryKind[i].trim();
            if (!modId.isEmpty())
                ownerOfEveryThingMap.put(modId, i);
        }
        return ownerOfEveryThingMap;
    }

    private static TObjectIntMap<String> getOwnerOfEveryThingMap()
    {
        final String[] ownerOfEveryThing = ownerPriorityList("ownerOfEveryThing", "all the entries will be sorted according to the modID list below\nmust be the exact modID.\n");
        final TObjectIntMap<String> ownerOfEveryThingMap = new TObjectIntHashMap<>(10, 1, Integer.MAX_VALUE);
        for (int i = 0; i < ownerOfEveryThing.length; i++) {
            final String modId = ownerOfEveryThing[i] == null ? "" : ownerOfEveryThing[i].trim();
            if (!modId.isEmpty())
                ownerOfEveryThingMap.put(modId, i);
        }
        return ownerOfEveryThingMap;
    }

    /**
     * Убирает пробелы вокруг элементов и пустые элементы. Раньше строка
     * {@code "Obsidian: dustTiny | dust"} (люди так пишут) давала kind'ы с пробелами,
     * и кастомная унификация молча не срабатывала: {@code dustTiny Obsidian} не находится.
     */
    private static Set<String> trimmedSet(final String[] values)
    {
        return trimSet(values);
    }

    private static Set<String> trimSet(final String[] values)
    {
        final Set<String> result = Sets.newLinkedHashSet();
        for (final String value : values) {
            if (value == null)
                continue;
            final String trimmed = value.trim();
            if (!trimmed.isEmpty())
                result.add(trimmed);
        }
        return result;
    }

    private static Map<String, Set<String>> getCustomUnifiedResourcesMap()
    {
        Map<String, Set<String>> customUnifiedResources = new THashMap<>();
        Pattern splitPattern = Pattern.compile("\\|");
        for (String customUnifiedResource : config.getStringList("customUnifiedResources", resources, new String[]{"Obsidian:dustTiny|dust", "Stone:dust"}, "Here you can put a list to custom unify them.\nmay break some recipes.\nmust be in this format \"ResourceName:kind1|kind2|...\".\nif you put gems here, be aware that it will include the \"block\" of that gem too.")) {
            int baseSeparatorIndex;
            Set<String> kindSet;
            if ((baseSeparatorIndex = customUnifiedResource.indexOf(':')) != -1
                    && !(kindSet = trimSet(splitPattern.split(customUnifiedResource.substring(baseSeparatorIndex + 1, customUnifiedResource.length())))).isEmpty())
                customUnifiedResources.put(customUnifiedResource.substring(0, baseSeparatorIndex).trim(), kindSet);
        }
        return customUnifiedResources;
    }
}