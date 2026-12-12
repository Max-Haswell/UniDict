package wanion.unidict;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.discovery.ASMDataTable;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.network.NetworkCheckHandler;
import cpw.mods.fml.relauncher.Side;
import org.apache.logging.log4j.Logger;
import wanion.unidict.api.UniDictAPI;
import wanion.unidict.common.Dependencies;
import wanion.unidict.common.SpecificKindItemStackComparator;
import wanion.unidict.integration.AbstractIntegrationThread;
import wanion.unidict.integration.IntegrationModule;
import wanion.unidict.module.AbstractModule;
import wanion.unidict.module.ModuleHandler;
import wanion.unidict.handler.UpdateChecker;
import wanion.unidict.handler.VillagerTradeHandler;
import wanion.unidict.modconfig.ModConfigModule;
import wanion.unidict.plugin.crafttweaker.UniDictCraftTweakerPlugin;
import wanion.unidict.resource.ResourceHandler;
import wanion.unidict.resource.UniResourceHandler;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Map;
import java.util.Set;

import static wanion.unidict.common.Reference.*;

@SuppressWarnings("unused")
@Mod(modid = MOD_ID, name = MOD_NAME, version = MOD_VERSION, acceptedMinecraftVersions = MC_VERSION, dependencies = "after:*")
public final class UniDict
{
    @Mod.Instance(MOD_ID)
    public static UniDict instance;

    private static Dependencies<IDependence> dependencies = new Dependencies<>();
    private static Logger logger;
    private UniResourceHandler uniResourceHandler = UniResourceHandler.create();
    private ModuleHandler moduleHandler;

    public static Dependencies<IDependence> getDependencies()
    {
        return dependencies;
    }

    public static Logger getLogger()
    {
        return logger;
    }

    public static ResourceHandler getResourceHandler()
    {
        // После loadComplete зависимости освобождаются; обращение к ним из
        // поздних обработчиков (тики, скрипты CraftTweaker) не должно падать.
        return dependencies != null ? dependencies.get(ResourceHandler.class) : null;
    }

    public static UniDictAPI getAPI()
    {
        return dependencies != null ? dependencies.get(UniDictAPI.class) : null;
    }

    @Mod.EventHandler
    public void preInit(final FMLPreInitializationEvent event)
    {
        logger = event.getModLog();
        Config.init();
        moduleHandler = searchForModules(populateModules(new ModuleHandler()), event.getAsmData());
        uniResourceHandler.preInit();
        if (isCraftTweakerLoaded())
            UniDictCraftTweakerPlugin.preInit();
        if (Config.villagerIntegration)
            FMLCommonHandler.instance().bus().register(new VillagerTradeHandler());
    }

    @Mod.EventHandler
    public void init(final FMLInitializationEvent event)
    {
        uniResourceHandler.init();
        // Модули, чьи треды помечены LoadStage.INIT (например, правка чужих конфигов).
        moduleHandler.startModules(event);
    }

    @Mod.EventHandler
    public void postInit(final FMLPostInitializationEvent event)
    {
        uniResourceHandler.postInit();
        moduleHandler.startModules(event);
    }

    @Mod.EventHandler
    public void loadComplete(final FMLLoadCompleteEvent event)
    {
        moduleHandler.startModules(event);
        // Удаление рецептов по kind из скриптов CraftTweaker — после пересборки рецептов интеграциями.
        if (isCraftTweakerLoaded())
            UniDictCraftTweakerPlugin.applyAll();
        // Проверка обновлений: клиент — сразу после загрузки (сообщение покажется в чате),
        // сервер — в serverStarted(), чтобы строка попала в консоль уже после полного запуска.
        if (Config.checkForUpdates && FMLCommonHandler.instance().getSide().isClient())
            UpdateChecker.schedule();
        SpecificKindItemStackComparator.nullify();
        uniResourceHandler = null;
        moduleHandler = null;
        // Карта зависимостей не обнуляется: поздний вызов UniDict.getDependencies()
        // (API, скрипты CraftTweaker) получает пустой результат, а не NPE на null-поле.
        if (dependencies != null)
            dependencies.release();
    }

    @Mod.EventHandler
    public void serverStarted(final FMLServerStartedEvent event)
    {
        if (Config.checkForUpdates && FMLCommonHandler.instance().getSide().isServer())
            UpdateChecker.schedule();
    }

    private static boolean isCraftTweakerLoaded()
    {
        return Loader.isModLoaded("MineTweaker3") || Loader.isModLoaded("MineTweaker") || Loader.isModLoaded("CraftTweaker");
    }

    private ModuleHandler populateModules(final ModuleHandler moduleHandler)
    {
        if (Config.integrationModule)
            moduleHandler.addModule(new IntegrationModule());
        if (Config.modConfigModule)
            moduleHandler.addModule(new ModConfigModule());
        return moduleHandler;
    }

    private ModuleHandler searchForModules(final ModuleHandler moduleHandler, final ASMDataTable asmDataTable)
    {
        final Set<ASMDataTable.ASMData> modules = asmDataTable.getAll("wanion.unidict.UniDict$Module");
        modules.forEach(asmData -> {
            try {
                final Class<?> mayBeAModule = Class.forName(asmData.getClassName());
                if (mayBeAModule != AbstractModule.class && AbstractModule.class.isAssignableFrom(mayBeAModule))
                    moduleHandler.addModule((AbstractModule) mayBeAModule.newInstance());
            } catch (Throwable e) {
                // Не только ClassNotFoundException: статический инициализатор чужого модуля
                // может бросить ExceptionInInitializerError или NoClassDefFoundError (нет
                // необязательной зависимости). Раньше такой Error не ловился и обрывал
                // preInit всего UniDict — мод просто не загружался.
                logger.error("Cannot load module " + asmData.getClassName(), e);
            }
        });
        // Сторонние интеграции: @UniDict.Integration на наследнике AbstractIntegrationThread.
        asmDataTable.getAll("wanion.unidict.UniDict$Integration").forEach(asmData -> {
            try {
                final Class<?> mayBeAnIntegration = Class.forName(asmData.getClassName());
                if (AbstractIntegrationThread.class.isAssignableFrom(mayBeAnIntegration))
                    IntegrationModule.registerIntegration(mayBeAnIntegration.asSubclass(AbstractIntegrationThread.class));
            } catch (Throwable e) {
                logger.error("Cannot load integration " + asmData.getClassName(), e);
            }
        });
        return moduleHandler;
    }

    @NetworkCheckHandler
    public boolean matchModVersions(Map<String, String> remoteVersions, Side side)
    {
        // Клиент обязан иметь UniDict; сервер может работать и без него
        // (мод полностью серверный по эффекту), но если он есть — версии должны совпадать.
        // Важно: side — это сторона УДАЛЁННОГО узла, а не наша. На сервере к нам
        // подключается клиент (side == CLIENT) — без мода его пускать нельзя; на клиенте
        // к нам подключается сервер (side == SERVER) — он может обойтись без мода.
        // Раньше условие было перевёрнуто: клиент без мода впускался на сервер, а мод-клиент
        // отказывался подключаться к серверу без UniDict.
        final String remoteVersion = remoteVersions.get(MOD_ID);
        return remoteVersion != null ? remoteVersion.equals(MOD_VERSION) : side == Side.SERVER;
    }

    public interface IDependence {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface Module {}

    /**
     * Помечает класс-наследник {@code AbstractIntegrationThread} как интеграцию,
     * которую нужно выполнить вместе с интеграциями UniDict.
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface Integration {}
}