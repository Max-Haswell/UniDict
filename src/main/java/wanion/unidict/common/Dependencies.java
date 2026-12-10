package wanion.unidict.common;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import wanion.unidict.UniDict;

import javax.annotation.Nonnull;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.util.IdentityHashMap;
import java.util.Map;

@SuppressWarnings("unchecked")
public class Dependencies<D>
{
    private final Map<Class, D> dependencies = new IdentityHashMap<>();
    private final Map<Class, DependenceWatcher<? extends D>> dependenciesWatchers = new IdentityHashMap<>();
    // После loadComplete карта освобождается: add()/get() больше ничего не создают,
    // иначе обращение к API после загрузки заново инстанцировало бы зависимости.
    private boolean released;

    public final <I extends D> void add(final Class<? extends I> typeClass)
    {
        if (released || dependencies.containsKey(typeClass))
            return;
        final DependenceWatcher<? extends D> dependenceWatcher = dependenciesWatchers.get(typeClass);
        if (dependenceWatcher != null) {
            final D instance;
            try {
                instance = dependenceWatcher.instantiate();
            } catch (Exception e) {
                // Раньше исключение из instantiate() вылетало наружу из get() и роняло вызывающий код.
                logError("Cannot instantiate dependency " + typeClass.getName(), e);
                return;
            }
            add(instance);
            return;
        }
        try {
            final Constructor constructor = typeClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            add((I) constructor.newInstance());
        } catch (InstantiationException | IllegalAccessException | NoSuchMethodException | InvocationTargetException e) {
            logError("Cannot instantiate dependency " + typeClass.getName(), e);
        }
    }

    private static void logError(final String message, final Throwable throwable)
    {
        if (UniDict.getLogger() != null)
            UniDict.getLogger().error(message, throwable);
        else
            throwable.printStackTrace();
    }

    public final <I extends D> void add(final I instance)
    {
        if (released || instance == null)
            return;
        final Class typeClass = instance.getClass();
        if (dependencies.containsKey(typeClass))
            return;
        dependencies.put(typeClass, instance);
    }

    public final <I extends D> I get(final Class<I> typeClass)
    {
        if (released)
            return null;
        final I instance = (I) dependencies.get(typeClass);
        if (instance != null)
            return instance;
        add(typeClass);
        return (I) dependencies.get(typeClass);
    }

    public final boolean contains(final Class<? extends D> typeClass)
    {
        return !released && dependencies.containsKey(typeClass);
    }

    /**
     * Освобождает карту после {@code loadComplete}: объекты отпускаются, а любые поздние
     * {@link #get(Class)} возвращают {@code null} вместо создания новых экземпляров.
     */
    public final void release()
    {
        released = true;
        dependencies.clear();
        dependenciesWatchers.clear();
    }

    public final void subscribe(final DependenceWatcher<? extends D> dependenceWatcher)
    {
        if (released)
            return;
        if (!dependenciesWatchers.containsKey(dependenceWatcher.dependenceClass))
            dependenciesWatchers.put(dependenceWatcher.dependenceClass, dependenceWatcher);
    }

    public abstract class DependenceWatcher<W extends D>
    {
        private final Class<W> dependenceClass;

        protected DependenceWatcher()
        {
            this.dependenceClass = (Class<W>) ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[0];
        }

        @Nonnull
        public abstract W instantiate();
    }
}