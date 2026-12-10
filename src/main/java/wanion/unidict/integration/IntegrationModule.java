package wanion.unidict.integration;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.Loader;
import net.minecraftforge.common.config.Configuration;
import wanion.unidict.UniDict;
import wanion.unidict.common.Reference;
import wanion.unidict.module.AbstractModule;

import javax.annotation.Nonnull;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static wanion.unidict.Config.*;
import static wanion.unidict.common.Reference.SLASH;

/**
 * Модуль интеграций. Каждую интеграцию можно выключить двумя способами:
 * флагом в основном конфиге и флагом в {@code config/UniDict/IntegrationModule.cfg}
 * (аналог {@code IntegrationModule.cfg} из 3.0.10).
 *
 * <p>Сторонние моды могут зарегистрировать свою интеграцию аннотацией
 * {@code @UniDict.Integration} на классе-наследнике {@link AbstractIntegrationThread}
 * или вызовом {@link #registerIntegration(Class)} в preInit.</p>
 */
public final class IntegrationModule extends AbstractModule
{
    private static final List<Class<? extends AbstractIntegrationThread>> MOD_INTEGRATIONS = new ArrayList<>();
    private static boolean initialized = false;
    private static final String integrations = "Integrations";

    public IntegrationModule()
    {
        super("Integration", Class::newInstance);
    }

    /**
     * Регистрирует интеграцию из другого мода. Вызывать нужно до инициализации модуля
     * (preInit); также работает аннотация {@code @UniDict.Integration}.
     */
    public static void registerIntegration(@Nonnull final Class<? extends AbstractIntegrationThread> integrationClass)
    {
        if (MOD_INTEGRATIONS.contains(integrationClass))
            return;
        MOD_INTEGRATIONS.add(integrationClass);
        // Модуль собирает список интеграций один раз, поэтому регистрация после init()
        // уже не попадёт в работу — об этом лучше сказать вслух.
        if (initialized && UniDict.getLogger() != null)
            UniDict.getLogger().warn("Integration " + integrationClass.getName() + " registered after the integration module started; it will not run this session.");
    }

    /**
     * Унифицировать реестр рецептов другого мода через рефлексию: достаточно указать
     * класс и статическое поле с коллекцией/картой рецептов. Вызывать в preInit.
     */
    public static void registerReflectiveRecipeRegistry(@Nonnull final String className, @Nonnull final String fieldName)
    {
        ReflectionUnifier.addRegistry(className, fieldName);
    }

    @Override
    protected void init()
    {
        final Configuration config = new Configuration(new File("." + SLASH + "config" + SLASH + Reference.MOD_NAME + SLASH + "IntegrationModule.cfg"));

        if (isEnabled(config, "crafting", craftingIntegration))
            manager.add(CraftingIntegration.class);
        if (isEnabled(config, "chest", chestIntegration))
            manager.add(ChestIntegration.class);
        if (isEnabled(config, "furnace", furnaceIntegration))
            manager.add(FurnaceIntegration.class);
        if (isEnabled(config, "abyssalCraft", abyssalCraft))
            manager.add(AbyssalCraftIntegration.class);
        if (isEnabled(config, "appliedEnergistics2", ae2Integration))
            manager.add(AE2Integration.class);
        if (isEnabled(config, "electricalAge", electricalAgeIntegration))
            manager.add(ElectricalAgeIntegration.class);
        if (isEnabled(config, "enderIO", enderIOIntegration))
            manager.add(EnderIOIntegration.class);
        if (isEnabled(config, "forestry", forestryIntegration))
            manager.add(ForestryIntegration.class);
        if (isEnabled(config, "foundry", foundryIntegration))
            manager.add(FoundryIntegration.class);
        if (isEnabled(config, "flaxbeardsSteamPower", fspIntegration))
            manager.add(FSPIntegration.class);
        if (isEnabled(config, "hydrauliCraft", hydrauliCraftIntegration))
            manager.add(HydraulicraftIntegration.class);
        if (isEnabled(config, "industrialCraft2", ic2Integration))
            manager.add(IC2Integration.class);
        if (isEnabled(config, "immersiveEngineering", ieIntegration))
            manager.add(IEIntegration.class);
        if (isEnabled(config, "magnetiCraft", magnetiCraftIntegration))
            manager.add(MagneticraftIntegration.class);
        if (isEnabled(config, "mekanism", mekanismIntegration))
            manager.add(MekanismIntegration.class);
        if (isEnabled(config, "nuclearCraft", nuclearCraftIntegration))
            manager.add(NuclearCraftIntegration.class);
        if (isEnabled(config, "railcraft", railCraftIntegration))
            manager.add(RailcraftIntegration.class);
        if (isEnabled(config, "thermalExpansion", teIntegration))
            manager.add(TEIntegration.class);
        // Интеграции №15 из 3.0.10: модов нет в libs, поэтому только рефлексия и только
        // если мод реально загружен.
        if (Loader.isModLoaded("ActuallyAdditions") && isEnabled(config, "actuallyAdditions", actuallyAdditionsIntegration))
            manager.add(ActuallyAdditionsIntegration.class);
        if (Loader.isModLoaded("TechReborn") && isEnabled(config, "techReborn", techRebornIntegration))
            manager.add(TechRebornIntegration.class);
        if (Loader.isModLoaded("AWWayofTime") && isEnabled(config, "bloodMagic", bloodMagicIntegration))
            manager.add(BloodMagicIntegration.class);
        if (Loader.isModLoaded("DraconicEvolution") && isEnabled(config, "draconicEvolution", draconicEvolutionIntegration))
            manager.add(DraconicEvolutionIntegration.class);
        if (Loader.isModLoaded("advancedRocketry") && isEnabled(config, "advancedRocketry", advancedRocketryIntegration))
            manager.add(AdvancedRocketryIntegration.class);

        manager.add(ReflectiveIntegration.class);

        MOD_INTEGRATIONS.forEach(manager::add);
        initialized = true;

        if (config.hasChanged())
            config.save();
    }

    private static boolean isEnabled(@Nonnull final Configuration config, @Nonnull final String name, final boolean enabledInMainConfig)
    {
        return enabledInMainConfig && config.getBoolean(name, integrations, true, "Enable the " + name + " integration.");
    }
}
