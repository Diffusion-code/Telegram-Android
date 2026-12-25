package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return;
            }
        }

        setIcon(LauncherIcon.DEFAULT);
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    public static void setIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        for (LauncherIcon i : LauncherIcon.values()) {
            pm.setComponentEnabledSetting(i.getComponentName(ctx), i == icon ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        DEFAULT("DefaultIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_xenon, R.string.XenogramIconXenon),
        AQUA("AquaIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_blue, R.string.XenogramIconBlue),
        VINTAGE("VintageIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_violet, R.string.XenogramIconViolet),
        PREMIUM("PremiumIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_magenta, R.string.XenogramIconMagenta),
        TURBO("TurboIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_cyan, R.string.XenogramIconCyan),
        NOX("NoxIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_mint, R.string.XenogramIconMint),
        PRISM("PrismIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_prism, R.string.XenogramIconPrism),
        WINTER("WinterIcon", R.drawable.xenogram_bg_transparent, R.mipmap.xenogram_winter, R.string.XenogramIconWinter);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
