package wanion.unidict.handler;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.util.IChatComponent;

/**
 * Показывает сообщение о доступном обновлении, как только игрок окажется в мире.
 * <p>
 * Класс обязан быть {@code public} и {@code top-level}: FML генерирует ASM-адаптер
 * события в пакете {@code cpw.mods.fml.common.eventhandler}, и к приватному
 * (вложенному) слушателю он обратиться не может — это даёт
 * {@code IllegalAccessError} в первом же тике клиента.
 */
@SideOnly(Side.CLIENT)
public final class UpdateNoticeHandler
{
    @SubscribeEvent
    public void onClientTick(final TickEvent.ClientTickEvent event)
    {
        if (event.phase != TickEvent.Phase.END)
            return;
        final IChatComponent message = UpdateChecker.takePendingMessage();
        if (message == null)
            return;
        final Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            // Игрок ещё не в мире — вернём сообщение и покажем в следующем тике.
            UpdateChecker.restorePendingMessage(message);
            return;
        }
        minecraft.thePlayer.addChatMessage(message);
        FMLCommonHandler.instance().bus().unregister(this);
    }
}
