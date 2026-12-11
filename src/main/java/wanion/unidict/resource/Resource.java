package wanion.unidict.resource;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import gnu.trove.TIntCollection;
import gnu.trove.impl.unmodifiable.TUnmodifiableIntObjectMap;
import gnu.trove.iterator.TIntIterator;
import gnu.trove.map.TIntObjectMap;
import gnu.trove.map.TObjectIntMap;
import gnu.trove.map.hash.TIntObjectHashMap;
import gnu.trove.map.hash.TObjectIntHashMap;
import gnu.trove.set.TIntSet;
import gnu.trove.set.hash.TIntHashSet;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Ресурс (металл/материал) и его «дети» — контейнеры конкретных kind'ов.
 *
 * <p>Начиная с 2.9.18 kinds — последовательные {@code int} (1, 2, 3, …), а не битовая
 * маска {@code long}. Это снимает прежний лимит в 64 kind'а и делает API читаемым
 * (см. UniDict 1.12.2-3.0.10). {@code 0} остаётся «нет такого kind'а».</p>
 */
@SuppressWarnings("unused")
public class Resource
{
    private static final TObjectIntMap<String> nameToKind = new TObjectIntHashMap<>();
    private static final TIntObjectMap<String> kindToName = new TIntObjectHashMap<>();
    private static int totalKindsRegistered = 0;
    public final String name;
    private final TIntObjectMap<UniResourceContainer> childrenMap = new TIntObjectHashMap<>();
    private final List<Resource> copies = new ArrayList<>();
    private boolean updated;
    private boolean sorted = false;

    public Resource(@Nonnull final String name)
    {
        this.name = name;
    }

    public Resource(@Nonnull final String name, @Nonnull final TIntObjectMap<UniResourceContainer> containerMap)
    {
        this.name = name;
        containerMap.forEachValue(container -> childrenMap.put(container.kind, container) == null);
    }

    /**
     * @return набор kind'ов, которые есть у этого ресурса (копия, менять можно свободно)
     */
    @Nonnull
    public TIntSet getChildren()
    {
        return new TIntHashSet(childrenMap.keySet());
    }

    public boolean hasChild(final int kind)
    {
        return childrenMap.containsKey(kind);
    }

    public UniResourceContainer getChild(@Nonnull final String childName)
    {
        return childrenMap.get(nameToKind.get(childName));
    }

    public UniResourceContainer getChild(final int kind)
    {
        return childrenMap.get(kind);
    }

    /**
     * Клон ресурса только с указанными kind'ами. Используется для унифицированных
     * ресурсов ({@code metalsToUnify} / {@code childrenOfMetals}).
     */
    public Resource filteredClone(@Nonnull final TIntCollection kinds)
    {
        final TIntObjectMap<UniResourceContainer> newChildrenMap = new TIntObjectHashMap<>();
        childrenMap.forEachEntry((child, container) -> {
            if (kinds.contains(child))
                newChildrenMap.put(child, container);
            return true;
        });
        final Resource copiedResource = new Resource(name, newChildrenMap);
        copies.add(copiedResource);
        return copiedResource;
    }

    public Resource filteredClone(final int... kinds)
    {
        final TIntSet kindSet = new TIntHashSet();
        for (final int kind : kinds)
            if (kind != 0)
                kindSet.add(kind);
        return filteredClone(kindSet);
    }

    public boolean addChild(@Nonnull final UniResourceContainer child)
    {
        if (childrenMap.containsKey(child.kind) || !child.name.endsWith(name))
            return false;
        childrenMap.put(child.kind, child);
        return true;
    }

    public void updateEntries()
    {
        if (updated)
            return;
        // Флаг ставится в конце: раньше ресурс помечался обновлённым до обхода детей,
        // и исключение на середине (например, в NEI-скрытии) оставляло оставшихся
        // детей необработанными навсегда — повторный вызов уже ничего не делал.
        for (final TIntIterator childrenIterator = childrenMap.keySet().iterator(); childrenIterator.hasNext(); ) {
            final int kindId = childrenIterator.next();
            if (childrenMap.get(kindId).updateEntries())
                continue;
            childrenIterator.remove();
        }
        copies.forEach(Resource::updateEntries);
        updated = true;
    }

    public Collection<UniResourceContainer> getChildrenCollection()
    {
        return childrenMap.valueCollection();
    }

    @Override
    public String toString()
    {
        if (childrenMap.isEmpty())
            return name + " = {}";
        final StringBuilder output = new StringBuilder(name + " = {");
        for (final TIntIterator childrenIterator = childrenMap.keySet().iterator(); childrenIterator.hasNext(); )
            output.append(kindToName.get(childrenIterator.next())).append((childrenIterator.hasNext()) ? ", " : "}");
        return output.toString();
    }

    TIntObjectMap<UniResourceContainer> getChildrenMap()
    {
        return new TUnmodifiableIntObjectMap<>(childrenMap);
    }

    Resource setSortOfChildren(final boolean sort)
    {
        childrenMap.forEachValue(child -> {
            child.setSort(sort);
            return true;
        });
        return this;
    }

    public static List<Resource> getResources(@Nonnull final Collection<Resource> resources, final String... kinds)
    {
        final TIntSet kindSet = new TIntHashSet();
        for (final String kind : kinds) {
            final int kindId;
            if ((kindId = Resource.getKindOfName(kind)) == 0)
                return Collections.emptyList();
            kindSet.add(kindId);
        }
        return getResources(resources, kindSet);
    }

    public static List<Resource> getResources(@Nonnull final Collection<Resource> resources, @Nonnull final TIntCollection kinds)
    {
        if (kinds.isEmpty())
            return Collections.emptyList();
        return resources.stream().filter(resource -> resource.getChildren().containsAll(kinds)).collect(Collectors.toList());
    }

    public static List<Resource> getResources(@Nonnull final Collection<Resource> resources, final int... kinds)
    {
        final TIntSet trueKinds = new TIntHashSet();
        for (final int kind : kinds) {
            if (kind == 0)
                return Collections.emptyList();
            trueKinds.add(kind);
        }
        return getResources(resources, trueKinds);
    }

    public static List<String> getKinds()
    {
        return Collections.unmodifiableList(new ArrayList<>(nameToKind.keySet()));
    }

    public static int getKindOfName(@Nonnull final String name)
    {
        return nameToKind.get(name);
    }

    /**
     * Алиас с именованием из 1.12.2 (UniDictAPI#getKind использует его).
     */
    public static int getKindFromName(@Nonnull final String name)
    {
        return getKindOfName(name);
    }

    public static String getNameOfKind(final int kind)
    {
        return kindToName.get(kind);
    }

    public static boolean kindExists(@Nonnull final String name)
    {
        return nameToKind.containsKey(name);
    }

    public static boolean kindExists(@Nonnull final String... names)
    {
        for (final String name : names)
            if (!nameToKind.containsKey(name))
                return false;
        return true;
    }

    static void register(@Nonnull final String kindName)
    {
        if (nameToKind.containsKey(kindName))
            return;
        final int kind = ++totalKindsRegistered;
        nameToKind.put(kindName, kind);
        kindToName.put(kind, kindName);
    }

    static int registerAndGet(@Nonnull final String kindName)
    {
        if (nameToKind.containsKey(kindName))
            return nameToKind.get(kindName);
        final int kind = ++totalKindsRegistered;
        nameToKind.put(kindName, kind);
        kindToName.put(kind, kindName);
        return kind;
    }
}
