package wanion.unidict.modconfig;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import cpw.mods.fml.common.Loader;
import net.minecraftforge.common.config.Configuration;
import wanion.unidict.common.Reference;
import wanion.unidict.module.AbstractModule;

import java.io.File;

import static wanion.unidict.common.Reference.SLASH;

/**
 * Модуль правки конфигов других модов ({@code config/UniDict/ModConfigModule.cfg}).
 * Аналог {@code ModConfigModule} из 3.0.10, адаптированный под 1.7.10:
 * NuclearCraft и TConstruct (у них другой набор полей, чем в 1.12.2).
 */
public final class ModConfigModule extends AbstractModule
{
    private static final String modConfigs = "ModConfigs";

    public ModConfigModule()
    {
        super("Mod Config", Class::newInstance);
    }

    @Override
    protected void init()
    {
        final Configuration config = new Configuration(new File("." + SLASH + "config" + SLASH + Reference.MOD_NAME + SLASH + "ModConfigModule.cfg"));

        if (Loader.isModLoaded("NuclearCraft") && config.getBoolean("nuclearcraft", modConfigs, true, "Fix NuclearCraft OreDict priority."))
            manager.add(NuclearCraftModConfig.class);
        if (Loader.isModLoaded("TConstruct") && config.getBoolean("tconstruct", modConfigs, true, "Fix TConstruct OreDict priority."))
            manager.add(TConstructModConfig.class);

        if (config.hasChanged())
            config.save();
    }
}
