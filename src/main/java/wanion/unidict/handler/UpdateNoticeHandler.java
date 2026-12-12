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
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import wanion.unidict.common.Reference;

/**
 * Показывает в чате сообщение о доступном обновлении, как только игрок окажется в мире.
 * <p>
 * Класс обязан быть {@code public} и {@code top-level}: FML генерирует ASM-адаптер
 * события в пакете {@code cpw.mods.fml.common.eventhandler}, и к приватному
 * (вложенному) слушателю он обратиться не может — это даёт
 * {@code IllegalAccessError} в первом же тике клиента.
 */
@SideOnly(Side.CLIENT)
public final class UpdateNoticeHandler
{
    private static volatile String pendingTag;
    private static volatile String pendingPage;

    /**
     * Регистрирует слушатель тиков. Вызывается из {@link UpdateChecker#schedule()}
     * на главном потоке клиента.
     */
    public static void register()
    {
        FMLCommonHandler.instance().bus().register(new UpdateNoticeHandler());
    }

    /**
     * Запоминает найденное обновление; вызвать можно из фонового потока проверки.
     */
    static void queue(final String tag, final String page)
    {
        pendingPage = page;
        pendingTag = tag;
    }

    @SubscribeEvent
    public void onClientTick(final TickEvent.ClientTickEvent event)
    {
        if (event.phase != TickEvent.Phase.END)
            return;
        final String tag = pendingTag;
        if (tag == null)
            return;
        final Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null)
            return; // игрок ещё не в мире — покажем в следующем тике
        // Сначала готовим сообщение, потом сбрасываем флаг: раньше pendingTag
        // обнулялся ДО buildMessage/addChatMessage, и исключение (например, выход
        // из мира в этом же тике) теряло уведомление навсегда.
        final String page = pendingPage;
        final IChatComponent message = buildMessage(tag, page);
        pendingTag = null;
        pendingPage = null;
        minecraft.thePlayer.addChatMessage(message);
        FMLCommonHandler.instance().bus().unregister(this);
    }

    private static IChatComponent buildMessage(final String tag, final String page)
    {
        final IChatComponent link = new ChatComponentText(page);
        link.setChatStyle(new ChatStyle()
                .setColor(EnumChatFormatting.AQUA)
                .setUnderlined(true)
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, page))
                .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText("Открыть страницу релиза " + UpdateChecker.shortVersion(tag)))));

        final IChatComponent prefix = new ChatComponentText("[UniDict] ");
        prefix.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GOLD));

        final IChatComponent text = new ChatComponentText("Доступна новая версия UniDict: " + UpdateChecker.shortVersion(tag)
                + " (у вас " + UpdateChecker.shortVersion(Reference.MOD_VERSION) + ") Скачать: ");

        final IChatComponent message = new ChatComponentText("");
        message.appendSibling(prefix);
        message.appendSibling(text);
        message.appendSibling(link);
        return message;
    }
}
