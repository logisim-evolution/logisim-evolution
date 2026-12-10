/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim;

import com.cburch.logisim.generated.BuildInfo;
import com.cburch.logisim.gui.generic.OptionPane;
import com.cburch.logisim.gui.prefs.SystemThemeWatcher;
import com.cburch.logisim.gui.start.Startup;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.util.SystemTheme;
import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.plaf.FontUIResource;

public class Main {
  /**
   * Application entry point.
   *
   * @param args Optional arguments.
   */
  public static void main(String[] args) {
    // This must stay the first statement: AppPreferences writes themeColors keys when it first
    // loads, and after that the node is never empty.
    final var node = Preferences.userNodeForPackage(Main.class);
    if (isNewInstall(node)) {
      node.putBoolean(AppPreferences.FOLLOW_SYSTEM_THEME_KEY, true);
    }

    // To print debug log level information, run with:
    //    java -Dorg.slf4j.simpleLogger.defaultLogLevel=debug
    // or uncomment next line
    // System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "debug");

    System.setProperty("apple.awt.application.name", BuildInfo.name);
    try {
      if (!GraphicsEnvironment.isHeadless()) {
        FlatLightLaf.installLafInfo();
        FlatDarkLaf.installLafInfo();
        FlatIntelliJLaf.installLafInfo();
        FlatDarculaLaf.installLafInfo();
        FlatMacLightLaf.installLafInfo();
        FlatMacDarkLaf.installLafInfo();

        if (AppPreferences.FollowSystemTheme.get()) {
          SystemThemeWatcher.useSystemTheme(SystemTheme.detect());
        }
        UIManager.setLookAndFeel(AppPreferences.LookAndFeel.get());
        AppPreferences.applyThemeColors();
        SystemThemeWatcher.init();

        // Apply global font preference
        final var appFont = AppPreferences.APP_FONT.get();
        if (appFont != null && !appFont.isBlank()) {
          updateGlobalFont(appFont);
        } else {
          final var tooltipFont = UIManager.get("ToolTip.font");
          if (tooltipFont != null) {
            UIManager.put("ToolTip.font",
                ((Font) tooltipFont).deriveFont(Font.BOLD, AppPreferences.getScaled(12))
            );
          }
          final var treeFont = UIManager.get("Tree.font");
          if (treeFont != null) {
            UIManager.put("Tree.font",
                ((Font) treeFont).deriveFont(Font.BOLD, AppPreferences.getScaled(12))
            );
          }
          final var menuItemFont = UIManager.get("MenuItem.acceleratorFont");
          if (menuItemFont != null) {
            UIManager.put("MenuItem.acceleratorFont",
                ((Font) menuItemFont).deriveFont(Font.PLAIN, AppPreferences.getScaled(12))
            );
          }
        }
      }
    } catch (ClassNotFoundException
        | UnsupportedLookAndFeelException
        | IllegalAccessException
        | InstantiationException e) {
      e.printStackTrace();
    }

    final var startup = Startup.parseArgs(args);
    if (startup == null) System.exit(10);
    if (startup.shallQuit()) System.exit(0);

    try {
      startup.run();
    } catch (Throwable e) {
      final var strWriter = new StringWriter();
      final var printWriter = new PrintWriter(strWriter);
      e.printStackTrace(printWriter);
      OptionPane.showMessageDialog(null, strWriter.toString());
      System.exit(100);
    }
  }

  // Treat a failure to read the node as an existing install, so the theme is left alone.
  static boolean isNewInstall(Preferences node) {
    try {
      return node.keys().length == 0;
    } catch (BackingStoreException e) {
      return false;
    }
  }

  public static boolean headless = false;

  // FloppyDisk unicode character: https://charbase.com/1f4be-unicode-floppy-disk
  public static final String DIRTY_MARKER_UNICODE = "💾";
  public static final String DIRTY_MARKER = "*";

  public static boolean hasGui() {
    return !headless;
  }

  /**
   * Updates all UI defaults to use the specified font family.
   * It ensures that the preferred font is applied across
   * all Look and Feels (FlatLaf, Metal, Nimbus, etc.).
   * A blank preference leaves the look-and-feel fonts unchanged.
   */
  static void updateGlobalFont(String appFont) {
    if (appFont == null || appFont.isBlank()) {
      return;
    }

    try {
      com.formdev.flatlaf.FlatLaf.setPreferredFontFamily(appFont);
    } catch (Throwable ignored) {
      // Ignore if FlatLaf is not available or fails
    }

    // This catches standard Swing themes (e.g., Metal, System)
    final var defaults = UIManager.getDefaults();
    final var keysEnumeration = defaults.keys();
    final var keysList = new java.util.ArrayList<Object>();
    while (keysEnumeration.hasMoreElements()) {
      keysList.add(keysEnumeration.nextElement());
    }

    for (final var key : keysList) {
      final var value = defaults.get(key);
      if (value instanceof FontUIResource) {
        final var originalFont = (Font) value;
        // If the user selected a weighted font (e.g., Medium, Light), force PLAIN to avoid faux bolding.
        // Otherwise (standard font), respect the component's original style (Bold vs Plain).
        final var preferredStyle = AppPreferences.getPreferredFontStyle(appFont);
        final var newStyle = (preferredStyle == Font.PLAIN)
            ? Font.PLAIN
            : originalFont.getStyle();

        defaults.put(key, new FontUIResource(appFont, newStyle, originalFont.getSize()));
      }
    }

    UIManager.put("ToolTip.font",
        new FontUIResource(appFont, AppPreferences.getPreferredFontStyle(appFont), AppPreferences.getScaled(12)));
    UIManager.put("Tree.font",
        new FontUIResource(appFont, AppPreferences.getPreferredFontStyle(appFont), AppPreferences.getScaled(12)));
    UIManager.put("MenuItem.acceleratorFont",
        new FontUIResource(appFont, AppPreferences.getPreferredFontStyle(appFont), AppPreferences.getScaled(12)));
  }
}
