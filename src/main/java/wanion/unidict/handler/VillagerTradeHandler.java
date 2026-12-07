package wanion.unidict.handler;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.world.WorldServer;
import wanion.unidict.UniDict;
import wanion.unidict.resource.ResourceHandler;

import javax.annotation.Nonnull;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Унификация сделок деревенских жителей (пункт 20 из 3.0.10).
 *
 * <p>В 1.7.10 список сделок создаётся лениво (при первом обращении к жителю), поэтому
 * ловить момент спавна бессмысленно: раз в {@value #INTERVAL} тиков проходим по загруженным
 * жителям и, если список уже есть, заменяем покупаемые/продаваемые предметы на «главные».
 * Операция идемпотентна, повторные проходы ничего не портят.</p>
 */
public final class VillagerTradeHandler
{
    private static final int INTERVAL = 100;
    private static final String[] BUYING_LIST_FIELDS = {"buyingList", "field_70963_i"};
    private static final String[] TRADE_FIELDS = {"itemToBuy", "secondItemToBuy", "itemToSell"};

    private int tick = 0;
    // Ссылка кэшируется: после loadComplete UniDict освобождает зависимости,
    // и повторный UniDict.getResourceHandler() вернёт null.
    private ResourceHandler resourceHandler;

    @SubscribeEvent
    public void onServerTick(@Nonnull final TickEvent.ServerTickEvent event)
    {
        if (event.phase != TickEvent.Phase.END || ++tick < INTERVAL)
            return;
        tick = 0;
        if (resourceHandler == null)
            resourceHandler = UniDict.getResourceHandler();
        final MinecraftServer server = MinecraftServer.getServer();
        if (resourceHandler == null || server == null)
            return;
        for (final WorldServer world : server.worldServers) {
            if (world == null)
                continue;
            for (final Object entity : world.loadedEntityList)
                if (entity instanceof EntityVillager)
                    unifyVillager((EntityVillager) entity, resourceHandler);
        }
    }

    @SuppressWarnings("unchecked")
    private void unifyVillager(@Nonnull final EntityVillager villager, @Nonnull final ResourceHandler resourceHandler)
    {
        final List<MerchantRecipe> recipes = (List<MerchantRecipe>) readField(villager, villager.getClass(), BUYING_LIST_FIELDS);
        if (recipes == null || recipes.isEmpty())
            return;
        for (final MerchantRecipe recipe : recipes) {
            if (recipe == null)
                continue;
            for (final String fieldName : TRADE_FIELDS) {
                final Object value = readField(recipe, MerchantRecipe.class, fieldName);
                if (!(value instanceof ItemStack))
                    continue;
                final ItemStack current = (ItemStack) value;
                final ItemStack unified = resourceHandler.getMainItemStack(current);
                // сравнение по содержимому: иначе одинаковый стек перезаписывался каждые 100 тиков
                if (unified != null && unified != current && !ItemStack.areItemStacksEqual(current, unified))
                    writeField(recipe, MerchantRecipe.class, fieldName, unified);
            }
        }
    }

    private static Object readField(@Nonnull final Object instance, @Nonnull final Class<?> startClass, @Nonnull final String... names)
    {
        for (Class<?> clazz = startClass; clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
            for (final String name : names) {
                try {
                    final Field field = clazz.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(instance);
                } catch (NoSuchFieldException ignored) {
                } catch (Exception e) {
                    return null;
                }
            }
        }
        return null;
    }

    private static void writeField(@Nonnull final Object instance, @Nonnull final Class<?> startClass, @Nonnull final String name, @Nonnull final Object value)
    {
        for (Class<?> clazz = startClass; clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
            try {
                final Field field = clazz.getDeclaredField(name);
                field.setAccessible(true);
                field.set(instance, value);
                return;
            } catch (NoSuchFieldException ignored) {
            } catch (Exception e) {
                return;
            }
        }
    }
}
