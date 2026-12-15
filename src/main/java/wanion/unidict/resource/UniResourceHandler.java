package wanion.unidict.resource;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.common.collect.Sets;
import gnu.trove.map.TIntObjectMap;
import gnu.trove.map.hash.THashMap;
import gnu.trove.map.hash.TIntObjectHashMap;
import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;
import cpw.mods.fml.common.registry.GameData;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;
import org.apache.commons.lang3.text.WordUtils;
import wanion.unidict.Config;
import wanion.unidict.MetaItem;
import wanion.unidict.UniDict;
import wanion.unidict.UniOreDictionary;
import wanion.unidict.api.UniDictAPI;
import wanion.unidict.common.Dependencies;
import wanion.unidict.common.Reference;
import wanion.unidict.common.Util;

import javax.annotation.Nonnull;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.util.*;
import java.util.regex.Pattern;

public final class UniResourceHandler
{
    private static final TIntSet kindBlackSet = new TIntHashSet();
    private static boolean kindBlackSetInitialized = false;
    private static final TIntSet neiItemBlackSet = new TIntHashSet();
    private static final TIntSet neiItemBlackItemSet = new TIntHashSet();
    private static boolean neiItemBlackSetInitialized = false;
    private static boolean hasInit;
    private final Map<String, Resource> apiResourceMap = new THashMap<>();
    private final Map<String, Resource> resourceMap = new THashMap<>();
    private final Dependencies<UniDict.IDependence> dependencies = UniDict.getDependencies();
    private final TIntSet childrenOfMetals;

    private UniResourceHandler()
    {
        dependencies.subscribe(dependencies.new DependenceWatcher<UniDictAPI>()
        {
            @Override
            @Nonnull
            public UniDictAPI instantiate()
            {
                return new UniDictAPI(Collections.unmodifiableMap(apiResourceMap));
            }
        });
        dependencies.subscribe(dependencies.new DependenceWatcher<ResourceHandler>()
        {
            @Override
            @Nonnull
            public ResourceHandler instantiate()
            {
                return new ResourceHandler(Collections.unmodifiableMap(resourceMap));
            }
        });
        final TIntSet childrenOfMetals = new TIntHashSet();
        for (final String child : Config.childrenOfMetals)
            childrenOfMetals.add(Resource.registerAndGet(child));
        this.childrenOfMetals = childrenOfMetals;
    }

    public static UniResourceHandler create()
    {
        if (hasInit)
            return null;
        else
            hasInit = true;
        return new UniResourceHandler();
    }

    public void preInit()
    {
        if (Config.libraryMode)
            return;
        if (Config.tinkersConstruct) {
            for (String metal : new String[]{"Iron", "Gold", "Copper", "Tin", "Aluminum"})
                UniOreDictionary.removeFromElsewhere("oreberry" + metal);
            try {
                Util.setField(Class.forName("tconstruct.util.config.PHConstruct"), "tconComesFirst", null, false);
            } catch (Exception e) { UniDict.getLogger().info("Tinkers' Construct: couldn't disable tconComesFirst: " + e); }
        }
    }

    public void init()
    {
        if (Config.libraryMode)
            return;
        customEntries();
        createResources();
    }

    /**
     * Применяет {@code userOreDictEntries} до построения ресурсов:
     * {@code oreName+modid:item#meta} добавляет запись, {@code oreName-modid:item#meta} удаляет.
     */
    private void customEntries()
    {
        boolean removed = false;
        for (final String customEntry : Config.userOreDictEntries) {
            if (customEntry == null || customEntry.isEmpty())
                continue;
            final int plusSeparator = customEntry.indexOf('+');
            final int minusSeparator = customEntry.indexOf('-');
            if (plusSeparator > 0) {
                final ItemStack itemStack = parseItemStack(customEntry.substring(plusSeparator + 1));
                if (itemStack != null)
                    OreDictionary.registerOre(customEntry.substring(0, plusSeparator), itemStack);
            } else if (minusSeparator > 0) {
                final String oreName = customEntry.substring(0, minusSeparator);
                final ItemStack itemStack = parseItemStack(customEntry.substring(minusSeparator + 1));
                final List<ItemStack> oreList = itemStack != null ? UniOreDictionary.get(oreName) : null;
                if (oreList == null)
                    continue;
                // isItemEqual() сравнивает урон буквально, поэтому "#32767" (OreDictionary
                // WILDCARD_VALUE, стандартная запись «любой урон») не совпадал ни с чем и
                // удаление молча не происходило.
                final boolean wildcardMeta = itemStack.getItemDamage() == OreDictionary.WILDCARD_VALUE || itemStack.getItemDamage() < 0;
                for (final Iterator<ItemStack> oreListIterator = oreList.iterator(); oreListIterator.hasNext(); ) {
                    final ItemStack entry = oreListIterator.next();
                    if (entry == null)
                        continue;
                    if (entry.getItem() == itemStack.getItem() && (wildcardMeta || entry.getItemDamage() == itemStack.getItemDamage())) {
                        oreListIterator.remove();
                        removed = true;
                        break;
                    }
                }
            }
        }
        // stackToId после удаления остаётся прежним: OreDictionary.getOreIDs(stack)
        // продолжал сообщать, что предмет принадлежит записи, из которой его убрали.
        // rebakeMap() пересобирает stackToId по актуальным idToStack.
        if (removed)
            OreDictionary.rebakeMap();
    }

    private static ItemStack parseItemStack(final String rawItemName)
    {
        if (rawItemName == null)
            return null;
        // Пробелы вокруг записи (обычное дело после ручной правки cfg) раньше делали
        // имя невалидным, и строка молча игнорировалась.
        final String itemName = rawItemName.trim();
        if (itemName.isEmpty())
            return null;
        final int separatorChar = itemName.indexOf('#');
        final Item item;
        try {
            item = (Item) GameData.getItemRegistry().getObject(new ResourceLocation(separatorChar == -1 ? itemName : itemName.substring(0, separatorChar).trim()));
        } catch (RuntimeException e) {
            // Кривое имя предмета не должно ронять init() всего мода.
            UniDict.getLogger().warn("UniDict: invalid item name in userOreDictEntries: \"" + itemName + "\"");
            return null;
        }
        if (item == null)
            return null;
        int metadata = 0;
        if (separatorChar != -1) {
            try {
                metadata = Integer.parseInt(itemName.substring(separatorChar + 1).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return new ItemStack(item, 1, metadata);
    }

    private void createResources()
    {
        final List<String> allTheResourceNames = Collections.synchronizedList(new ArrayList<>());
        final Pattern resourceBlackTagsPattern = Pattern.compile(".*(?i)(Dense|Nether|Dye|Glass|Tiny|Small).*");
        UniOreDictionary.getThoseThatMatches("^ingot").parallelStream().filter(matcher -> !resourceBlackTagsPattern.matcher(matcher.replaceFirst("")).find()).parallel().forEach(matcher -> allTheResourceNames.add(WordUtils.capitalize(matcher.replaceFirst(""))));
        if (allTheResourceNames.isEmpty()) {
            // Без единой записи "^ingot" паттерн получался "()$" — он совпадает с КОНЦОМ
            // любого имени, поэтому каждый OreDict-нейм становился «ресурсом» с kind,
            // равным полному имени: мусорные ресурсы и лишние рецепты.
            UniDict.getLogger().warn("UniDict found no \"ingot\" ore dictionary entries, resource unification is skipped.");
            return;
        }
        // Имена ресурсов идут в regex как есть — метасимволы (+, (, [ и т.п.) в имени
        // записи ломали pattern и роняли init с PatternSyntaxException.
        final Set<String> uniqueResourceNames = new LinkedHashSet<>(allTheResourceNames);
        final StringBuilder patternBuilder = new StringBuilder("(");
        for (final Iterator<String> allTheResourceNamesIterator = uniqueResourceNames.iterator(); allTheResourceNamesIterator.hasNext(); )
            patternBuilder.append(Pattern.quote(allTheResourceNamesIterator.next())).append(allTheResourceNamesIterator.hasNext() ? "|" : ")$");
        final Map<String, Set<String>> basicResourceMap = new HashMap<>();
        final Set<String> allTheKinds = new LinkedHashSet<>();
        final Set<String> allTheKindsBlackSet = Sets.newHashSet("stair", "bars", "fence", "trapdoor", "stairs", "bucketLiquid", "slab", "crystal", "stick", "orePoor", "oreChargedCertus", "slabNether", "bucketDust", "oreCoralium", "gem", "sapling", "pulp", "item", "stone", "wood", "crop", "bottleLiquid", "quartz", "log", "mana", "chest", "crafter", "material", "leaves", "oreCertus", "crystalSHard", "eternalLife", "blockPrismarine", "door", "bells", "arrow", "itemCompressed", "enlightenedFused", "darkFused", "crystalShard", "food", "hardened");
        UniOreDictionary.getThoseThatMatches(Pattern.compile(patternBuilder.toString())).forEach(matcher -> {
            final String kindName = matcher.replaceFirst("");
            if (!allTheKindsBlackSet.contains(kindName)) {
                final String resourceName = matcher.group();
                if (!basicResourceMap.containsKey(resourceName))
                    basicResourceMap.put(resourceName, new LinkedHashSet<>());
                basicResourceMap.get(resourceName).add(kindName);
                allTheKinds.add(kindName);
            }
        });
        allTheKinds.forEach(Resource::register);
        if (Config.kindDebugMode) {
            try (final BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File("." + Reference.SLASH + "logs" + Reference.SLASH + "kindDebugLog.txt")), "UTF-8"))) {
                allTheKinds.forEach(kind -> {
                    try {
                        bw.write(kind);
                        bw.newLine();
                    } catch (IOException e) {
                        UniDict.getLogger().error("UniDict couldn't write the kind debug log.", e);
                    }
                });
            } catch (IOException e) {
                UniDict.getLogger().error("UniDict couldn't write the kind debug log.", e);
            }
        }
        basicResourceMap.forEach((resourceName, kinds) -> {
            final TIntObjectMap<UniResourceContainer> kindMap = new TIntObjectHashMap<>();
            kinds.forEach(kindName -> {
                final int kind = Resource.getKindOfName(kindName);
                // kind == 0 — такого kind'а нет (теоретически возможно, если карту
                // kinds чистили после регистрации); раньше контейнер создавался с 0.
                if (kind == 0)
                    return;
                try {
                    kindMap.put(kind, new UniResourceContainer(kindName + resourceName, kind));
                } catch (RuntimeException e) {
                    // Одна «пропавшая» запись OreDict (другой мод удалил её между
                    // построением паттерна и созданием контейнера) раньше роняла init()
                    // целиком — мод не загружался. Теперь пропускается только она.
                    UniDict.getLogger().warn("UniDict: could not create the resource container \"" + kindName + resourceName + "\", skipping: " + e);
                }
            });
            if (!kindMap.isEmpty())
                apiResourceMap.put(resourceName, new Resource(resourceName, kindMap));
        });
        Config.metalsToUnify.stream().filter(apiResourceMap::containsKey).forEach(resourceName -> resourceMap.put(resourceName, apiResourceMap.get(resourceName).filteredClone(childrenOfMetals).setSortOfChildren(true)));
        if (!Config.customUnifiedResources.isEmpty()) {
            Config.customUnifiedResources.forEach((resourceName, kinds) -> {
                final Resource customResource = resourceMap.containsKey(resourceName) ? resourceMap.get(resourceName) : new Resource(resourceName);
                kinds.forEach(kindName -> {
                    final String oreDictName = kindName + resourceName;
                    if (OreDictionary.doesOreNameExist(oreDictName))
                        customResource.addChild(new UniResourceContainer(oreDictName, Resource.registerAndGet(kindName), true));
                });
                if (!resourceMap.containsKey(resourceName) && !customResource.getChildrenCollection().isEmpty())
                    resourceMap.put(resourceName, customResource);
            });
        }
        Config.saveIfHasChanged();
    }

    public void postInit()
    {
        if (Config.libraryMode)
            return;
        // resourceBlackList убираем до построения карт ResourceHandler: раньше записи
        // blacklisted-ресурсов успевали попасть в individualStackAttributes/containerMap.
        for (final String blackListedResource : Config.resourceBlackList) {
            resourceMap.remove(blackListedResource);
            apiResourceMap.remove(blackListedResource);
        }
        // Последовательно: updateEntries() прячет предметы в NEI (там обычный List),
        // сортирует живые списки OreDict и меняет общие контейнеры. Параллельный обход
        // мог дать ConcurrentModificationException в NEI и нестабильный порядок
        // «главных» предметов.
        apiResourceMap.values().forEach(Resource::updateEntries);
        Resource customResource;
        for (String customEntry : Config.customUnifiedResources.keySet())
            if ((customResource = resourceMap.get(customEntry)) != null)
                customResource.updateEntries();
        if (Config.keepOneEntry)
            OreDictionary.rebakeMap();
        final ResourceHandler resourceHandler = dependencies.get(ResourceHandler.class);
        resourceHandler.populateIndividualStackAttributes();
        createAdditionalFiles();
        createDumps();
    }

    /**
     * Подсказка по формату {@code specificEntrySorting.json} — создаётся один раз,
     * только если включена сортировка по kind/entry.
     */
    private void createAdditionalFiles()
    {
        if (!Config.enableSpecificEntrySort && !Config.enableSpecificKindSort)
            return;
        final File jsonFormatGuideFile = new File("." + Reference.SLASH + "config" + Reference.SLASH + Reference.MOD_NAME + Reference.SLASH + "jsonFormatGuide.txt");
        if (jsonFormatGuideFile.exists())
            return;
        try {
            if (!jsonFormatGuideFile.createNewFile()) {
                UniDict.getLogger().error("UniDict couldn't create the jsonFormatGuide.txt file.");
                return;
            }
            try (final BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(jsonFormatGuideFile), "UTF-8"))) {
                bw.write("In order to use specificEntrySorting.json you must use the following format:");
                bw.newLine();
                bw.newLine();
                bw.write("[");
                bw.newLine();
                bw.write("\t{");
                bw.newLine();
                bw.write("\t\t\"entryName\" : \"oreCopper\",");
                bw.newLine();
                bw.write("\t\t\"modIdPriorityList\" :");
                bw.newLine();
                bw.write("\t\t[");
                bw.newLine();
                bw.write("\t\t\t\"minecraft\",");
                bw.newLine();
                bw.write("\t\t\t\"thermalfoundation\",");
                bw.newLine();
                bw.write("\t\t\t\"ic2\"");
                bw.newLine();
                bw.write("\t\t]");
                bw.newLine();
                bw.write("\t}");
                bw.newLine();
                bw.write("]");
            }
        } catch (IOException e) {
            UniDict.getLogger().error("UniDict couldn't write the jsonFormatGuide.txt file.", e);
        }
    }

    /**
     * Дампы kinds / entries / unified entries в {@code config/UniDict/dump}.
     * Как и в 3.0.10, каталог создаётся один раз: чтобы пересоздать — удалите его.
     */
    private void createDumps()
    {
        if (!Config.kindsDump && !Config.entriesDump && !Config.unifiedEntriesDump)
            return;
        final File dumpDir = new File("." + Reference.SLASH + "config" + Reference.SLASH + Reference.MOD_NAME + Reference.SLASH + "dump");
        // Раньше проверялось существование только каталога: если он остался от прошлого
        // запуска (например, с одним kinds.txt), включённые позже entries/unifiedEntries
        // уже не записывались никогда.
        if (!dumpDir.isDirectory() && !dumpDir.mkdirs()) {
            UniDict.getLogger().error("UniDict couldn't create the dump folder.");
            return;
        }
        try {
            if (Config.kindsDump)
                writeDumpFile(new File(dumpDir, "kinds.txt"), Resource.getKinds());
            if (Config.entriesDump) {
                final List<String> entries = new ArrayList<>();
                apiResourceMap.values().forEach(resource -> resource.getChildrenMap().forEachValue(container -> {
                    entries.add(container.name);
                    return true;
                }));
                writeDumpFile(new File(dumpDir, "entries.txt"), entries);
            }
            if (Config.unifiedEntriesDump) {
                final List<String> unifiedEntries = new ArrayList<>();
                resourceMap.values().forEach(resource -> resource.getChildrenMap().forEachValue(container -> {
                    final ItemStack mainEntry = container.getMainEntry();
                    unifiedEntries.add(container.name + " -> " + (mainEntry != null ? mainEntry.getDisplayName() : "<no main entry>"));
                    return true;
                }));
                writeDumpFile(new File(dumpDir, "unifiedEntries.txt"), unifiedEntries);
            }
        } catch (IOException e) {
            UniDict.getLogger().error("UniDict couldn't write the dump files.", e);
        }
    }

    /**
     * Каждый дамп создаётся один раз: существующий файл не перезаписывается,
     * но и не мешает создать остальные.
     */
    private static void writeDumpFile(final File file, final Collection<String> lines) throws IOException
    {
        if (file.exists())
            return;
        writeLines(file, lines);
    }

    private static void writeLines(final File file, final Collection<String> lines) throws IOException
    {
        // Явный UTF-8: раньше использовалась платформенная кодировка, и на Windows
        // с cp1251 названия предметов в дампах превращались в «кракозябры».
        try (final BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), "UTF-8"))) {
            for (final String line : lines) {
                bw.write(line);
                bw.newLine();
            }
        }
    }

    /**
     * Блэклисты заполняются один раз по флагу. Раньше признаком «уже заполнено» был
     * {@code isEmpty()}: при пустом списке в конфиге разбор повторялся на каждый вызов
     * (а вызывается он для каждого контейнера при скрытии в NEI).
     */
    static TIntSet getNEIItemBlackSet()
    {
        if (!neiItemBlackSetInitialized) {
            neiItemBlackSetInitialized = true;
            Util.stringListToItemStackList(Config.hideInNEIItemBlackList).forEach(itemStack -> {
                neiItemBlackSet.add(MetaItem.get(itemStack));
                // «#32767» = любой урон: раньше такая запись не совпадала ни с одним
                // предметом, то есть предмет всё равно прятался в NEI.
                if (itemStack.getItemDamage() == OreDictionary.WILDCARD_VALUE)
                    neiItemBlackItemSet.add(MetaItem.get(itemStack) & 0xFFFF);
            });
        }
        return neiItemBlackSet;
    }

    /**
     * id предметов из {@code autoHideInNEIItemBlackList}, записанных с «любым уроном»
     * ({@code #32767}). Младшие 16 бит ключа {@link MetaItem} — это id предмета.
     */
    static TIntSet getNEIItemBlackItemSet()
    {
        getNEIItemBlackSet();
        return neiItemBlackItemSet;
    }

    static TIntSet getKindBlackSet()
    {
        if (!kindBlackSetInitialized) {
            kindBlackSetInitialized = true;
            for (final String blackKind : Config.hideInNEIBlackSet) {
                final int kind = Resource.getKindOfName(blackKind);
                // getKindOfName возвращает 0 для несуществующего имени (опечатка, другой
                // регистр) — раньше в набор попадал 0, и запись конфига молча не работала.
                if (kind == 0) {
                    if (UniDict.getLogger() != null)
                        UniDict.getLogger().warn("UniDict: unknown kind \"" + blackKind + "\" in autoHideInNEIBlackList, ignoring it.");
                    continue;
                }
                kindBlackSet.add(kind);
            }
        }
        return kindBlackSet;
    }
}