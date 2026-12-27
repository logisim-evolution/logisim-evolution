/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.prefs;

import static com.cburch.logisim.gui.Strings.S;

import com.cburch.logisim.Main;
import com.cburch.logisim.circuit.RadixOption;
import com.cburch.logisim.data.AttributeOption;
import com.cburch.logisim.data.Value;
import com.cburch.logisim.data.Direction;
import com.cburch.logisim.fpga.hdlgenerator.HdlGeneratorFactory;
import com.cburch.logisim.gui.menu.Menu;
import com.cburch.logisim.gui.menu.MenuItemImpl;
import com.cburch.logisim.gui.start.Startup;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.util.LocaleListener;
import com.cburch.logisim.util.LocaleManager;
import com.cburch.logisim.util.PropertyChangeWeakSupport;
import com.formdev.flatlaf.FlatIntelliJLaf;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.prefs.BackingStoreException;
import java.util.prefs.PreferenceChangeEvent;
import java.util.prefs.PreferenceChangeListener;
import java.util.prefs.Preferences;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;

public class AppPreferences {
  // Export and print jobs may run off the EDT, so keep their palette override thread-local.
  private static final ThreadLocal<Boolean> PRINT_VIEW_COLORS = new ThreadLocal<>();

  private static class PrintViewColorPreference extends PrefMonitorInt {
    private final int printValue;

    private PrintViewColorPreference(String name, int printValue) {
      super(name, printValue);
      this.printValue = printValue;
    }

    @Override
    public Integer get() {
      return Boolean.TRUE.equals(PRINT_VIEW_COLORS.get()) ? printValue : super.get();
    }
  }

  /**
   * Stores theme colors independently in Java Preferences. The current value is saved under the
   * active LookAndFeel, while that theme's built-in value is kept separately for reset operations.
   * Switching themes reloads only the selected theme's values from the preference XML.
   */
  private static final class ThemeColorPreference extends PrintViewColorPreference {
    private static final String THEME_COLOR_PREFIX = "themeColors.";
    private static final String DEFAULT_COLOR_SEGMENT = ".defaults.";

    private final int lightDefault;
    private final int darkDefault;
    private final PropertyChangeListener themeListener;

    private ThemeColorPreference(String name, int lightDefault, int darkDefault) {
      super(name, lightDefault);
      this.lightDefault = lightDefault;
      this.darkDefault = darkDefault;
      migrateLegacyPreference();
      reload();
      themeListener = event -> {
        if (LookAndFeel.isSource(event)) {
          reload();
        }
      };
      LookAndFeel.addPropertyChangeListener(themeListener);
    }

    private static String themeName() {
      final var lookAndFeel = LookAndFeel.get();
      final var separator = lookAndFeel.lastIndexOf('.');
      return separator < 0 ? lookAndFeel : lookAndFeel.substring(separator + 1);
    }

    // Preferences keys are limited to Preferences.MAX_KEY_LENGTH (80) characters. A long
    // LookAndFeel name such as SolarizedLightThemeDarklafLookAndFeel would push the
    // ".defaults." key of a long color identifier past that limit and crash startup with
    // "Key too long", so long theme names are stored under a compact, deterministic
    // segment (a readable prefix plus a hash of the full name) instead. Short theme
    // names keep their existing keys unchanged.
    private static final int MAX_THEME_SEGMENT_LENGTH = 20;

    private static String themeSegment() {
      final var name = themeName();
      if (name.length() <= MAX_THEME_SEGMENT_LENGTH) {
        return name;
      }
      return name.substring(0, 12) + "-" + String.format("%08x", name.hashCode());
    }

    private static String themePrefix() {
      return THEME_COLOR_PREFIX + themeSegment() + ".";
    }

    // Copies a value stored under the pre-compaction (full theme name) key, if that key
    // was short enough to have been written, so custom colors survive the rename.
    private void migrateLongThemeKey(String oldKey, String newKey) {
      if (oldKey.equals(newKey) || oldKey.length() > Preferences.MAX_KEY_LENGTH) {
        return;
      }
      final var prefs = getPrefs();
      final var oldValue = prefs.get(oldKey, null);
      if (oldValue != null) {
        if (prefs.get(newKey, null) == null) {
          prefs.put(newKey, oldValue);
        }
        prefs.remove(oldKey);
      }
    }

    private void migrateLongThemeKeys() {
      final var oldPrefix = THEME_COLOR_PREFIX + themeName() + ".";
      migrateLongThemeKey(oldPrefix + getIdentifier(), getPreferenceKey());
      migrateLongThemeKey(
          oldPrefix + DEFAULT_COLOR_SEGMENT.substring(1) + getIdentifier(),
          getDefaultPreferenceKey());
    }

    private String getDefaultPreferenceKey() {
      return themePrefix() + DEFAULT_COLOR_SEGMENT.substring(1) + getIdentifier();
    }

    private int getBuiltInDefault() {
      return isDarkTheme(LookAndFeel.get()) ? darkDefault : lightDefault;
    }

    private void ensureThemeDefault() {
      final var prefs = getPrefs();
      final var key = getDefaultPreferenceKey();
      if (prefs.get(key, null) == null) {
        prefs.putInt(key, getBuiltInDefault());
      }
    }

    private boolean isThemeDefault(String value) {
      try {
        final var color = Integer.parseInt(value);
        return color == lightDefault || color == darkDefault;
      } catch (NumberFormatException ignored) {
        return false;
      }
    }

    private void migrateLegacyPreference() {
      migrateLongThemeKeys();
      final var prefs = getPrefs();
      final var themeKey = getPreferenceKey();
      final var legacyValue = prefs.get(getIdentifier(), null);
      if (prefs.get(themeKey, null) == null
          && legacyValue != null
          && !isThemeDefault(legacyValue)) {
        prefs.put(themeKey, legacyValue);
      }
      if (legacyValue != null) {
        prefs.remove(getIdentifier());
      }
      ensureThemeDefault();
    }

    private void resetToDefault() {
      set(getDefaultValue());
    }

    @Override
    protected void reload() {
      migrateLongThemeKeys();
      ensureThemeDefault();
      super.reload();
    }

    @Override
    protected String getPreferenceKey() {
      return themePrefix() + getIdentifier();
    }

    @Override
    protected int getDefaultValue() {
      return getPrefs().getInt(getDefaultPreferenceKey(), getBuiltInDefault());
    }
  }

  //
  // LocalePreference
  //
  private static class LocalePreference extends PrefMonitorString {
    /**
     * Finds the Locale corresponding to the given language string.
     *
     * @param lang Language string to search for.
     * @return The corresponding Locale or null if not found.
     */
    private static Locale findLocale(String lang) {
      Locale[] check;
      for (int set = 0; set < 2; set++) {
        check = (set == 0)
            ? new Locale[] {Locale.getDefault(), Locale.ENGLISH}
            : Locale.getAvailableLocales();
        for (Locale loc : check) {
          if (loc != null && loc.getLanguage().equals(lang)) {
            return loc;
          }
        }
      }
      return null;
    }

    public LocalePreference() {
      super("locale", "");

      final var localeStr = this.get();
      if (!("".equals(localeStr))) {
        LocaleManager.setLocale(Locale.forLanguageTag(localeStr));
      }
      LocaleManager.addLocaleListener(myListener);
      myListener.localeChanged();
    }

    @Override
    public void set(String value) {
      if (findLocale(value) != null) {
        super.set(value);
      }
    }
  }

  //
  // methods for accessing preferences
  //
  private static class MyListener implements PreferenceChangeListener, LocaleListener {
    @Override
    public void localeChanged() {
      final var loc = LocaleManager.getLocale();
      final var lang = loc.getLanguage();
      if (LOCALE != null) {
        LOCALE.set(lang);
      }
    }

    @Override
    public void preferenceChange(PreferenceChangeEvent event) {
      final var prefs = event.getNode();
      final var prop = event.getKey();
      if (prop.equals(TEMPLATE_TYPE)) {
        int oldValue = templateType;
        int value = prefs.getInt(TEMPLATE_TYPE, TEMPLATE_UNKNOWN);
        if (value != oldValue) {
          templateType = value;
          propertySupport.firePropertyChange(TEMPLATE, oldValue, value);
          propertySupport.firePropertyChange(TEMPLATE_TYPE, oldValue, value);
        }
      } else if (prop.equals(TEMPLATE_FILE)) {
        final var oldValue = templateFile;
        final var value = convertFile(prefs.get(TEMPLATE_FILE, null));
        if (!Objects.equals(value, oldValue)) {
          templateFile = value;
          if (templateType == TEMPLATE_CUSTOM) {
            customTemplate = null;
            propertySupport.firePropertyChange(TEMPLATE, oldValue, value);
          }
          propertySupport.firePropertyChange(TEMPLATE_FILE, oldValue, value);
        }
      }
    }
  }

  //
  // PropertyChangeSource methods
  //
  public static void addPropertyChangeListener(PropertyChangeListener listener) {
    propertySupport.addPropertyChangeListener(listener);
  }

  public static void addPropertyChangeListener(
      String propertyName, PropertyChangeListener listener) {
    propertySupport.addPropertyChangeListener(propertyName, listener);
  }

  public static void clear() {
    try {
      getPrefs(true).clear();
    } catch (BackingStoreException ignored) {
    }
  }

  private static File convertFile(String fileName) {
    if (fileName == null || fileName.isEmpty()) {
      return null;
    } else {
      final var file = new File(fileName);
      return file.canRead() ? file : null;
    }
  }

  private static <E> PrefMonitor<E> create(PrefMonitor<E> monitor) {
    return monitor;
  }

  public static void runWithPrintViewColors(Runnable action) {
    final var previous = PRINT_VIEW_COLORS.get();
    PRINT_VIEW_COLORS.set(true);
    try {
      action.run();
    } finally {
      if (previous == null) {
        PRINT_VIEW_COLORS.remove();
      } else {
        PRINT_VIEW_COLORS.set(previous);
      }
    }
  }

  static void firePropertyChange(String property, boolean oldVal, boolean newVal) {
    propertySupport.firePropertyChange(property, oldVal, newVal);
  }

  static void firePropertyChange(String property, Object oldVal, Object newVal) {
    propertySupport.firePropertyChange(property, oldVal, newVal);
  }

  private static Template getCustomTemplate() {
    final var toRead = templateFile;
    if (customTemplateFile == null || !(customTemplateFile.equals(toRead))) {
      if (toRead == null) {
        customTemplate = null;
        customTemplateFile = null;
      } else {
        try (final var reader = new FileInputStream(toRead)) {
          customTemplate = Template.create(reader);
          customTemplateFile = templateFile;
        } catch (Exception t) {
          setTemplateFile(null);
          customTemplate = null;
          customTemplateFile = null;
        }
      }
    }
    return customTemplate == null ? getPlainTemplate() : customTemplate;
  }

  public static Template getEmptyTemplate() {
    if (emptyTemplate == null) {
      emptyTemplate = Template.createEmpty();
    }
    return emptyTemplate;
  }

  private static Template getPlainTemplate() {
    if (plainTemplate == null) {
      final var ld = Startup.class.getClassLoader();
      final var in = ld.getResourceAsStream("resources/logisim/default.templ");
      if (in == null) {
        plainTemplate = getEmptyTemplate();
      } else {
        try {
          try (in) {
            plainTemplate = Template.create(in);
          }
        } catch (Exception e) {
          plainTemplate = getEmptyTemplate();
        }
      }
    }
    return plainTemplate;
  }

  public static Preferences getPrefs() {
    return getPrefs(false);
  }

  private static Preferences getPrefs(boolean shouldClear) {
    if (prefs == null) {
      synchronized (AppPreferences.class) {
        if (prefs == null) {
          final var p = Preferences.userNodeForPackage(Main.class);
          if (shouldClear) {
            try {
              p.clear();
            } catch (BackingStoreException ignored) {
            }
          }
          myListener = new MyListener();
          p.addPreferenceChangeListener(myListener);
          prefs = p;

          setTemplateFile(convertFile(p.get(TEMPLATE_FILE, null)));
          setTemplateType(p.getInt(TEMPLATE_TYPE, TEMPLATE_PLAIN));
        }
      }
    }
    return prefs;
  }

  //
  // recent projects
  //
  public static List<File> getRecentFiles() {
    return recentProjects.getRecentFiles();
  }

  //
  // template methods
  //
  public static Template getTemplate() {
    getPrefs();
    return switch (templateType) {
      case TEMPLATE_EMPTY -> getEmptyTemplate();
      case TEMPLATE_CUSTOM -> getCustomTemplate();
      default -> getPlainTemplate();
    };
  }

  public static File getTemplateFile() {
    getPrefs();
    return templateFile;
  }

  //
  // accessor methods
  //
  public static int getTemplateType() {
    getPrefs();
    int ret = templateType;
    if (ret == TEMPLATE_CUSTOM && templateFile == null) {
      ret = TEMPLATE_UNKNOWN;
    }
    return ret;
  }

  public static void handleGraphicsAcceleration() {
    final var accel = GRAPHICS_ACCELERATION.get();
    try {
      System.setProperty("sun.java2d.opengl", Boolean.toString(accel.equals(ACCEL_OPENGL)));
      System.setProperty("sun.java2d.d3d", Boolean.toString(accel.equals(ACCEL_D3D)));
      System.setProperty("sun.java2d.metal", Boolean.toString(accel.equals(ACCEL_METAL)));
    } catch (Exception ignored) {
      System.err.println("Note: Could not enable " + accel + " graphics acceleration.");
    }
  }

  public static void removePropertyChangeListener(PropertyChangeListener listener) {
    propertySupport.removePropertyChangeListener(listener);
  }

  public static void removePropertyChangeListener(
      String propertyName, PropertyChangeListener listener) {
    propertySupport.removePropertyChangeListener(propertyName, listener);
  }

  public static void setTemplateFile(File value) {
    getPrefs();
    setTemplateFile(value, null);
  }

  public static void setTemplateFile(File value, Template template) {
    getPrefs();
    if (value != null && !value.canRead()) {
      value = null;
    }
    if (!Objects.equals(value, templateFile)) {
      try {
        customTemplateFile = template == null ? null : value;
        customTemplate = template;
        getPrefs().put(TEMPLATE_FILE, value == null ? "" : value.getCanonicalPath());
      } catch (IOException ignored) {
      }
    }
  }

  public static void setTemplateType(int value) {
    getPrefs();
    if (value != TEMPLATE_PLAIN && value != TEMPLATE_EMPTY && value != TEMPLATE_CUSTOM) {
      value = TEMPLATE_UNKNOWN;
    }
    if (value != TEMPLATE_UNKNOWN && templateType != value) {
      getPrefs().putInt(TEMPLATE_TYPE, value);
    }
  }

  public static void setScaledFonts(Component[] comp) {
    for (final var component : comp) {
      if (component instanceof Container) {
        setScaledFonts(((Container) component).getComponents());
      }
      try {
        component.setFont(getScaledFont(component.getFont()));
        component.revalidate();
        component.repaint();
      } catch (Exception ignored) {
      }
    }
  }

  public static int getDownScaled(int value, float extScale) {
    getPrefs();
    return (int) Math.round(value / (SCALE_FACTOR.get() * extScale));
  }

  public static int getDownScaled(int value) {
    getPrefs();
    return (int) Math.round(value / SCALE_FACTOR.get());
  }

  public static double getDownScaled(double value) {
    getPrefs();
    return value / SCALE_FACTOR.get();
  }

  public static int getScaled(int value, float extScale) {
    getPrefs();
    return (int) Math.round(value * (SCALE_FACTOR.get() * extScale));
  }

  public static int getScaled(int value) {
    getPrefs();
    return (int) Math.round(value * SCALE_FACTOR.get());
  }

  public static float getScaled(float value) {
    getPrefs();
    return value * SCALE_FACTOR.get().floatValue();
  }

  public static float getScaled(float value, float extscale) {
    getPrefs();
    return value * SCALE_FACTOR.get().floatValue() * extscale;
  }

  public static double getScaled(double value) {
    getPrefs();
    return value * SCALE_FACTOR.get();
  }

  public static Font getScaledFont(Font myfont) {
    if (myfont != null) {
      return myfont.deriveFont(getScaled((float) FONT_SIZE));
    } else {
      return null;
    }
  }

  public static Font getScaledFont(Font myfont, float scale) {
    if (myfont != null) {
      return myfont.deriveFont(getScaled((float) FONT_SIZE, scale));
    } else {
      return null;
    }
  }

  public static ImageIcon getScaledImageIcon(ImageIcon icon) {
    final var iconImage = icon.getImage();
    return new ImageIcon(
        iconImage.getScaledInstance(getScaled(IconSize), getScaled(IconSize), Image.SCALE_SMOOTH));
  }

  public static ImageIcon getScaledImageIcon(ImageIcon icon, float scale) {
    final var iconImage = icon.getImage();
    return new ImageIcon(
        iconImage.getScaledInstance(
            getScaled(IconSize, scale), getScaled(IconSize, scale), Image.SCALE_SMOOTH));
  }

  /**
   * Determines the appropriate font style (PLAIN or BOLD) for the given font.
   *
   * This is a heuristic to prevent "faux bold" rendering artifacts. Fonts with explicit
   * weights (e.g. Medium, Light) are typically standalone faces. Applying the BOLD style
   * to them forces synthetic bolding, which degrades rendering quality ("smearing").
   *
   * This method returns Font.PLAIN for such weighted fonts to ensure crisp rendering,
   * while preserving Font.BOLD for standard fonts to maintain typical emphasis.
   *
   * @param fontName The name of the font family.
   * @return Font.PLAIN if the font name suggests a specific weight, otherwise Font.BOLD.
   */
  public static int getPreferredFontStyle(String fontName) {
    String font = fontName.toLowerCase(Locale.ROOT);
    if (font.contains("medium") || font.contains("light")
        || font.contains("thin") || font.contains("regular")
        || font.contains("semibold") || font.contains("extrabold")) {
      return Font.PLAIN;
    }
    return Font.BOLD;
  }


  public static void updateRecentFile(File file) {
    recentProjects.updateRecent(file);
  }

  public static void removeRecentFile(File file) {
    recentProjects.removeRecent(file);
  }

  // class variables for maintaining consistency between properties,
  // internal variables, and other classes
  private static Preferences prefs = null;

  private static MyListener myListener = null;
  private static final PropertyChangeWeakSupport propertySupport =
      new PropertyChangeWeakSupport(AppPreferences.class);

  // Autosave preferences
  public static final String AUTOSAVE_ENABLE = "autosaveEnabled";
  public static final String AUTOSAVE_PERIOD = "autosaveInterval";

  public static final PrefMonitor<Boolean> AUTOSAVE_ENABLED = create(new PrefMonitorBoolean(AUTOSAVE_ENABLE, true));
  public static final PrefMonitor<Integer> AUTOSAVE_INTERVAL = create(new PrefMonitorInt(AUTOSAVE_PERIOD, 30));

  // Template preferences
  public static final int IconSize = 16;
  public static final int FONT_SIZE = 14;
  public static final int ICON_BORDER = 2;
  public static final int BOX_SIZE = IconSize + 2 * ICON_BORDER;
  public static final int TEMPLATE_UNKNOWN = -1;
  public static final int TEMPLATE_EMPTY = 0;
  public static final int TEMPLATE_PLAIN = 1;
  public static final int TEMPLATE_CUSTOM = 2;
  public static final String TEMPLATE = "template";
  public static final String TEMPLATE_TYPE = "templateType";
  public static final String TEMPLATE_FILE = "templateFile";
  private static int templateType = TEMPLATE_PLAIN;

  private static File templateFile = null;

  private static Template plainTemplate = null;
  private static Template emptyTemplate = null;
  private static Template customTemplate = null;
  private static File customTemplateFile = null;

  public static int getIconSize() {
    return getScaled(IconSize);
  }

  public static int getIconBorder() {
    return getScaled(ICON_BORDER);
  }

  // International preferences
  public static final String SHAPE_SHAPED = "shaped"; // ANSI

  public static final String SHAPE_RECTANGULAR = "rectangular"; // IEC
  // public static final String SHAPE_DIN40700 = "din40700";

  private static String getDefaultGateShape() {
    return "ru".equalsIgnoreCase(Locale.getDefault().getLanguage())
        ? SHAPE_RECTANGULAR
        : SHAPE_SHAPED;
  }

  public static final PrefMonitor<String> GATE_SHAPE =
      create(
          new PrefMonitorStringOpts(
              "gateShape", new String[] {SHAPE_SHAPED, SHAPE_RECTANGULAR}, getDefaultGateShape()));
  public static final PrefMonitor<String> LOCALE = create(new LocalePreference());

  // FPGA Commander Preferences
  public static final PrefMonitor<String> FPGA_Workspace =
      create(
          new PrefMonitorString(
              "FPGAWorkspace", System.getProperty("user.home") + File.separator + "logisim_evolution_workspace"));
  public static final PrefMonitor<String> HdlType =
      create(
          new PrefMonitorStringOpts(
              "hdlType",
              new String[] {
                HdlGeneratorFactory.VHDL, HdlGeneratorFactory.VERILOG, HdlGeneratorFactory.NONE
              },
              HdlGeneratorFactory.VHDL));
  public static final PrefMonitor<String> SelectedBoard =
      create(new PrefMonitorString("SelectedBoard", null));

  public static final FpgaBoards Boards = new FpgaBoards();

  public static final PrefMonitor<Boolean> SuppressGatedClockWarnings =
      create(new PrefMonitorBoolean("NoGatedClockWarnings", false));
  public static final PrefMonitor<Boolean> SuppressOpenPinWarnings =
      create(new PrefMonitorBoolean("NoOpenPinWarnings", false));
  public static final PrefMonitor<Boolean> VhdlKeywordsUpperCase =
      create(new PrefMonitorBoolean("VhdlKeywordsUpperCase", true));
  // file preferences
  public static final PrefMonitor<Boolean> REMOVE_UNUSED_LIBRARIES =
      create(new PrefMonitorBoolean("removeUnusedLibs", false));
  // Window preferences
  public static final String TOOLBAR_HIDDEN = "hidden";
  public static final PrefMonitor<Boolean> SHOW_TICK_RATE =
      create(new PrefMonitorBoolean("showTickRate", false));
  public static final PrefMonitor<Boolean> RECENTER_ON_DOUBLE_MIDDLE_MOUSE =
      create(new PrefMonitorBoolean("recenterOnDoubleMiddleMouse", true));
  public static final PrefMonitor<String> TOOLBAR_PLACEMENT =
      create(
          new PrefMonitorStringOpts(
              "toolbarPlacement",
              new String[] {
                  Direction.NORTH.toString(),
                  Direction.SOUTH.toString(),
                  Direction.EAST.toString(),
                  Direction.WEST.toString(),
                  TOOLBAR_HIDDEN
              },
              Direction.NORTH.toString()));

  public static final PrefMonitor<String> CANVAS_PLACEMENT =
      create(
          new PrefMonitorStringOpts(
              "canvasPlacement",
              new String[] {
                  Direction.EAST.toString(),
                  Direction.WEST.toString()},
              Direction.EAST.toString()));

  public static final String ZOOM_OPEN_FIT = "fit";
  public static final String ZOOM_OPEN_LAST_USED = "lastUsed";
  public static final PrefMonitor<String> OPEN_CIRCUIT_ZOOM =
      create(
          new PrefMonitorStringOpts(
              "openCircuitZoom",
              new String[] {ZOOM_OPEN_FIT, ZOOM_OPEN_LAST_USED},
              ZOOM_OPEN_FIT));

  public static final PrefMonitor<Boolean> USE_HEADER_BAR =
      create(new PrefMonitorBoolean("useHeaderBar", true));

  public static final PrefMonitor<String> LookAndFeel =
      create(new PrefMonitorString("LookAndFeel", FlatIntelliJLaf.class.getName()));

  // Main writes this key for new installs before this class is loaded, so it must be a constant.
  public static final String FOLLOW_SYSTEM_THEME_KEY = "FollowSystemTheme";
  public static final PrefMonitor<Boolean> FollowSystemTheme =
      create(new PrefMonitorBoolean(FOLLOW_SYSTEM_THEME_KEY, false));

  // The user's own theme for each mode, used when following the system theme.
  public static final String LIGHT_LOOK_AND_FEEL_KEY = "LightLookAndFeel";
  public static final String DARK_LOOK_AND_FEEL_KEY = "DarkLookAndFeel";

  public static final String EDITOR_THEME_DEFAULT = "default";
  public static final String EDITOR_THEME_DARK = "dark";
  public static final String[] EDITOR_THEMES = {
    EDITOR_THEME_DEFAULT, EDITOR_THEME_DARK, "monokai", "eclipse", "idea", "vs", "druid"
  };
  public static final PrefMonitor<String> LIGHT_EDITOR_THEME =
      create(
          new PrefMonitorStringOpts(
              "lightEditorTheme", EDITOR_THEMES, EDITOR_THEME_DEFAULT));
  public static final PrefMonitor<String> DARK_EDITOR_THEME =
      create(
          new PrefMonitorStringOpts("darkEditorTheme", EDITOR_THEMES, EDITOR_THEME_DARK));

  public static final PrefMonitor<String> APP_FONT =
      create(new PrefMonitorString("AppFont", ""));

  // default grid colors
  public static final int DEFAULT_CANVAS_BG_COLOR = 0xFFFFFFFF;
  public static final int DEFAULT_GRID_BG_COLOR = 0xFFFFFFFF;
  public static final int DEFAULT_GRID_DOT_COLOR = 0xFF777777;
  public static final int DEFAULT_ZOOMED_DOT_COLOR = 0xFFCCCCCC;
  // dark mode default grid colors
  public static final int DARK_CANVAS_BG_COLOR = 0xFF2B2B2B;
  public static final int DARK_GRID_BG_COLOR = 0xFF2B2B2B;
  public static final int DARK_GRID_DOT_COLOR = 0xFFAAAAAA;
  public static final int DARK_ZOOMED_DOT_COLOR = 0xFF666666;
  public static final int DEFAULT_COMPONENT_COLOR = 0x00000000;
  public static final int DEFAULT_COMPONENT_SECONDARY_COLOR = 0x99999999;
  public static final int DEFAULT_COMPONENT_GHOST_COLOR = 0x99999999;
  public static final int DEFAULT_COMPONENT_ICON_COLOR = 0x00000000;
  public static final int DEFAULT_TEXT_TOOL_COLOR = 0x00000000;
  // default width-error colors
  public static final int DEFAULT_WIDTH_ERROR_COLOR = 0xFF7B00;
  public static final int DEFAULT_WIDTH_ERROR_CAPTION_COLOR = 0x550000;
  public static final int DEFAULT_WIDTH_ERROR_HIGHLIGHT_COLOR = 0xFFFF00;
  public static final int DEFAULT_WIDTH_ERROR_BACKGROUND_COLOR = 0xFFE6D2;
  // default clock frequency color
  public static final int DEFAULT_CLOCK_FREQUENCY_COLOR = 0xFF00B4;
  // dark mode default component colors
  public static final int DARK_COMPONENT_COLOR = 0xFFFFFFFF;
  public static final int DARK_COMPONENT_SECONDARY_COLOR = 0xFFAAAAAA;
  public static final int DARK_COMPONENT_GHOST_COLOR = 0xFF777777;
  public static final int DARK_COMPONENT_ICON_COLOR = 0xFFFFFFFF;
  // expression overline colors
  public static final int DEFAULT_EXPRESSION_OVERLINE_COLOR = 0xFF000000;
  public static final int DARK_EXPRESSION_OVERLINE_COLOR = 0xFFFFFFFF;
  // default kmap cell text colors
  public static final int DEFAULT_KMAP_CELL_TEXT_COLOR = 0xFF0000FF;
  public static final int DARK_KMAP_CELL_TEXT_COLOR = 0xFFFFFFFF;
  // default table caret colors
  public static final int DEFAULT_TABLE_CURSOR_COLOR = 0xFFFFFFFF;
  public static final int DARK_TABLE_CURSOR_COLOR = 0xFF666666;
  public static final int DEFAULT_TABLE_HIGHLIGHT_COLOR = 0xFFFFFFC0;
  public static final int DARK_TABLE_HIGHLIGHT_COLOR = 0xFF7A6A00;
  public static final int DEFAULT_TABLE_SELECTION_COLOR = 0xFFC0C0FF;
  public static final int DARK_TABLE_SELECTION_COLOR = 0xFF323C78;
  // default fpga board colors
  public static final int DEFAULT_FPGA_BOARD_OUTLINE_COLOR = 0xFF000000;
  public static final int DEFAULT_FPGA_BOARD_TEXT_COLOR = 0xFF0000FF;
  // dark mode fpga board colors
  public static final int DARK_FPGA_BOARD_OUTLINE_COLOR = 0xFFC0C0C0;
  public static final int DARK_FPGA_BOARD_TEXT_COLOR = 0xFF6CB6FF;
  // default FPGA colors
  public static final int DEFAULT_FPGA_DEFINE_COLOR = 0xFF0000;
  public static final int DEFAULT_FPGA_DEFINE_HIGHLIGHT_COLOR = 0x00FF00;
  public static final int DEFAULT_FPGA_DEFINE_RESIZE_COLOR = 0x00FFFF;
  public static final int DEFAULT_FPGA_DEFINE_MOVE_COLOR = 0xFF00FF;
  public static final int DEFAULT_FPGA_MAPPED_COLOR = 0x005000;
  public static final int DEFAULT_FPGA_SELECTED_MAPPED_COLOR = 0xFF0000;
  public static final int DEFAULT_FPGA_SELECTABLE_MAPPED_COLOR = 0x00A000;
  public static final int DEFAULT_FPGA_SELECT_COLOR = 0x0000FF;
  // dark mode default signal colors
  public static final int DARK_TRUE_COLOR = 0xFF00FF00;
  public static final int DARK_FALSE_COLOR = 0xFF339933;
  public static final int DARK_UNKNOWN_COLOR = 0xFF3399FF;
  public static final int DARK_ERROR_COLOR = 0xFFFF4444;
  public static final int DARK_NIL_COLOR = 0xFFBBBBBB;
  public static final int DARK_BUS_COLOR = 0xFFFFFFFF;
  public static final int DARK_STROKE_COLOR = 0xFFFF88FF;
  // default light signal colors
  public static final int DEFAULT_TRUE_COLOR = 0x0000D200;
  public static final int DEFAULT_FALSE_COLOR = 0x00006400;
  public static final int DEFAULT_UNKNOWN_COLOR = 0x002828FF;
  public static final int DEFAULT_ERROR_COLOR = 0x00C00000;
  public static final int DEFAULT_NIL_COLOR = 0x00808080;
  public static final int DEFAULT_BUS_COLOR = 0x00000000;
  public static final int DEFAULT_STROKE_COLOR = 0x00FF00FF;

  // returns true if the given LookAndFeel class name indicates a dark theme
  public static boolean isDarkTheme(String lafClassName) {
    return lafClassName != null && (
        lafClassName.contains("Dark") || lafClassName.contains("Darcula"));
  }

  // Refreshes derived signal colors after the current theme's preferences have been loaded.
  public static void applyThemeColors() {
    Value.trueColor = new Color(TRUE_COLOR.get());
    Value.falseColor = new Color(FALSE_COLOR.get());
    Value.unknownColor = new Color(UNKNOWN_COLOR.get());
    Value.errorColor = new Color(ERROR_COLOR.get());
    Value.nilColor = new Color(NIL_COLOR.get());
    Value.multiColor = new Color(BUS_COLOR.get());
    Value.strokeColor = new Color(STROKE_COLOR.get());
    Value.widthErrorColor = new Color(WIDTH_ERROR_COLOR.get());
    Value.widthErrorCaptionColor = new Color(WIDTH_ERROR_CAPTION_COLOR.get());
    Value.widthErrorHighlightColor = new Color(WIDTH_ERROR_HIGHLIGHT_COLOR.get());
    Value.widthErrorCaptionBgcolor = new Color(WIDTH_ERROR_BACKGROUND_COLOR.get());
    Value.clockFrequencyColor = new Color(CLOCK_FREQUENCY_COLOR.get());
  }

  // Restores only the current theme's grid, component, and simulation colors.
  public static void setDefaultGridColors() {
    resetThemeColor(CANVAS_BG_COLOR);
    resetThemeColor(GRID_BG_COLOR);
    resetThemeColor(GRID_DOT_COLOR);
    resetThemeColor(GRID_ZOOMED_DOT_COLOR);
    resetThemeColor(COMPONENT_COLOR);
    resetThemeColor(COMPONENT_SECONDARY_COLOR);
    resetThemeColor(COMPONENT_GHOST_COLOR);
    resetThemeColor(COMPONENT_ICON_COLOR);
    resetThemeColor(KMAP_CELL_TEXT_COLOR);
    resetThemeColor(TABLE_CURSOR_COLOR);
    resetThemeColor(TABLE_HIGHLIGHT_COLOR);
    resetThemeColor(TABLE_SELECTION_COLOR);
    resetSimulationColors();
  }

  // Restores only the current theme's simulation colors.
  public static void resetSimulationColors() {
    resetThemeColor(TRUE_COLOR);
    resetThemeColor(FALSE_COLOR);
    resetThemeColor(UNKNOWN_COLOR);
    resetThemeColor(ERROR_COLOR);
    resetThemeColor(NIL_COLOR);
    resetThemeColor(BUS_COLOR);
    resetThemeColor(STROKE_COLOR);
    resetThemeColor(WIDTH_ERROR_COLOR);
    resetThemeColor(WIDTH_ERROR_CAPTION_COLOR);
    resetThemeColor(WIDTH_ERROR_HIGHLIGHT_COLOR);
    resetThemeColor(WIDTH_ERROR_BACKGROUND_COLOR);
    resetThemeColor(CLOCK_FREQUENCY_COLOR);
    applyThemeColors();
  }

  private static void resetThemeColor(PrefMonitor<Integer> color) {
    if (color instanceof ThemeColorPreference themeColor) {
      themeColor.resetToDefault();
    }
  }

  public static final PrefMonitor<Integer> CANVAS_BG_COLOR =
      create(new ThemeColorPreference("canvasBgColor", DEFAULT_CANVAS_BG_COLOR,
          DARK_CANVAS_BG_COLOR));
  public static final PrefMonitor<Integer> GRID_BG_COLOR =
      create(new ThemeColorPreference("gridBgColor", DEFAULT_GRID_BG_COLOR, DARK_GRID_BG_COLOR));
  public static final PrefMonitor<Integer> GRID_DOT_COLOR =
      create(new ThemeColorPreference("gridDotColor", DEFAULT_GRID_DOT_COLOR,
          DARK_GRID_DOT_COLOR));
  public static final PrefMonitor<Integer> GRID_ZOOMED_DOT_COLOR =
      create(new ThemeColorPreference("gridZoomedDotColor", DEFAULT_ZOOMED_DOT_COLOR,
          DARK_ZOOMED_DOT_COLOR));
  public static final PrefMonitor<Integer> COMPONENT_COLOR =
      create(new ThemeColorPreference("componentColor", DEFAULT_COMPONENT_COLOR,
          DARK_COMPONENT_COLOR));
  public static final PrefMonitor<Integer> COMPONENT_SECONDARY_COLOR =
      create(
          new ThemeColorPreference(
              "componentSecondaryColor", DEFAULT_COMPONENT_SECONDARY_COLOR,
              DARK_COMPONENT_SECONDARY_COLOR));
  public static final PrefMonitor<Integer> COMPONENT_GHOST_COLOR =
      create(new ThemeColorPreference("componentGhostColor", DEFAULT_COMPONENT_GHOST_COLOR,
          DARK_COMPONENT_GHOST_COLOR));
  public static final PrefMonitor<Integer> COMPONENT_ICON_COLOR =
      create(new ThemeColorPreference("componentIconColor", DEFAULT_COMPONENT_ICON_COLOR,
          DARK_COMPONENT_ICON_COLOR));
  public static final PrefMonitor<Integer> TEXT_TOOL_COLOR =
      create(new PrefMonitorInt("textToolColor", DEFAULT_TEXT_TOOL_COLOR));


  // Layout preferences
  public static final String ADD_AFTER_UNCHANGED = "unchanged";
  public static final String ADD_AFTER_EDIT = "edit";
  public static final PrefMonitor<Boolean> ATTRIBUTE_HALO =
      create(new PrefMonitorBoolean("attributeHalo", true));
  public static final PrefMonitor<Boolean> COMPONENT_TIPS =
      create(new PrefMonitorBoolean("componentTips", true));
  public static final PrefMonitor<Boolean> MOVE_KEEP_CONNECT =
      create(new PrefMonitorBoolean("keepConnected", true));
  public static final PrefMonitor<Boolean> ADD_SHOW_GHOSTS =
      create(new PrefMonitorBoolean("showGhosts", true));
  public static final PrefMonitor<Boolean> NAMED_CIRCUIT_BOXES_FIXED_SIZE =
      create(new PrefMonitorBoolean("namedBoxesFixed", true));
  public static final PrefMonitor<Boolean> KMAP_LINED_STYLE =
      create(new PrefMonitorBoolean("KmapLinedStyle", false));
  public static final PrefMonitor<String> DefaultAppearance =
      create(
          new PrefMonitorStringOpts(
              "defaultAppearance",
              new String[] {
                  StdAttr.APPEAR_CLASSIC.toString(),
                  StdAttr.APPEAR_FPGA.toString(),
                  StdAttr.APPEAR_EVOLUTION.toString()
              },
              StdAttr.APPEAR_EVOLUTION.toString()));

  public static AttributeOption getDefaultAppearance() {
    if (DefaultAppearance.get().equals(StdAttr.APPEAR_EVOLUTION.toString())) {
      return StdAttr.APPEAR_EVOLUTION;
    } else {
      return StdAttr.APPEAR_CLASSIC;
    }
  }

  public static AttributeOption getDefaultCircuitAppearance() {
    if (DefaultAppearance.get().equals(StdAttr.APPEAR_EVOLUTION.toString())) {
      return StdAttr.APPEAR_EVOLUTION;
    } else if (DefaultAppearance.get().equals(StdAttr.APPEAR_FPGA.toString())) {
      return StdAttr.APPEAR_FPGA;
    } else {
      return StdAttr.APPEAR_CLASSIC;
    }
  }

  public static final PrefMonitor<Boolean> NEW_INPUT_OUTPUT_SHAPES =
      create(new PrefMonitorBooleanConvert("oldIO", true));

  public static final String MINIMAP_MODE_AUTO = "auto";
  public static final String MINIMAP_MODE_FOLLOW = "follow";
  public static final String MINIMAP_MODE_FREE = "free";
  public static final String MINIMAP_STYLE_BOX = "box";
  public static final String MINIMAP_STYLE_ORIGINAL = "original";

  public static final PrefMonitor<Boolean> MINIMAP_ENABLED =
      create(new PrefMonitorBoolean("minimapEnabled", true));
  public static final PrefMonitor<Boolean> MINIMAP_AUTO_HIDE_FIT =
      create(new PrefMonitorBoolean("minimapAutoHideFit", true));
  public static final PrefMonitor<Boolean> MINIMAP_AUTO_HIDE_INACTIVE =
      create(new PrefMonitorBoolean("minimapAutoHideInactive", false));
  public static final PrefMonitor<Boolean> MINIMAP_SHOW_WIRES =
      create(new PrefMonitorBoolean("minimapShowWires", true));
  public static final PrefMonitor<Boolean> MINIMAP_SPOTLIGHT =
      create(new PrefMonitorBoolean("minimapSpotlight", true));
  public static final PrefMonitor<Integer> MINIMAP_BOX_COLOR =
      create(new PrefMonitorInt("minimapBoxColor", 0x0078D7));
  public static final PrefMonitor<String> MINIMAP_MODE =
      create(
          new PrefMonitorStringOpts(
              "minimapMode",
              new String[] {MINIMAP_MODE_AUTO, MINIMAP_MODE_FOLLOW, MINIMAP_MODE_FREE},
              MINIMAP_MODE_AUTO));
  public static final PrefMonitor<String> MINIMAP_COMPONENT_STYLE =
      create(
          new PrefMonitorStringOpts(
              "minimapComponentStyle",
              new String[] {MINIMAP_STYLE_BOX, MINIMAP_STYLE_ORIGINAL},
              MINIMAP_STYLE_BOX));

  public static double getAutoScaleFactor() {
    if (System.getenv("GDK_SCALE") != null
        || System.getenv("GDK_DPI_SCALE") != null
        || System.getenv("QT_SCALE_FACTOR") != null) {
      return 1.0;
    }
    return (((!GraphicsEnvironment.isHeadless())
        ? Toolkit.getDefaultToolkit().getScreenSize().getHeight()
        : 0)
        / 1000);
  }

  public static final PrefMonitor<Double> SCALE_FACTOR =
      create(
          new PrefMonitorDouble(
              "Scale",
              Math.max(
                  getAutoScaleFactor(),
                  1.0)));
  public static final PrefMonitor<String> ADD_AFTER =
      create(
          new PrefMonitorStringOpts(
              "afterAdd", new String[] {ADD_AFTER_EDIT, ADD_AFTER_UNCHANGED}, ADD_AFTER_EDIT));

  public static final String PIN_APPEAR_DOT_SMALL = "dot-small";
  public static final String PIN_APPEAR_DOT_MEDIUM = "dot-medium";
  public static final String PIN_APPEAR_DOT_BIG = "dot-big";
  public static final String PIN_APPEAR_DOT_BIGGER = "dot-bigger";
  public static final PrefMonitor<String> PinAppearance =
      create(
          new PrefMonitorStringOpts(
              "pinAppearance",
              new String[] {
                  PIN_APPEAR_DOT_SMALL,
                  PIN_APPEAR_DOT_MEDIUM,
                  PIN_APPEAR_DOT_BIG,
                  PIN_APPEAR_DOT_BIGGER
              },
              PIN_APPEAR_DOT_SMALL));

  public static final PrefMonitor<String> POKE_WIRE_RADIX1;
  public static final PrefMonitor<String> POKE_WIRE_RADIX2;

  static {
    final var radixOptions = RadixOption.OPTIONS;
    final var radixStrings = new String[radixOptions.length];
    for (var i = 0; i < radixOptions.length; i++) {
      radixStrings[i] = radixOptions[i].getSaveString();
    }
    POKE_WIRE_RADIX1 =
        create(
            new PrefMonitorStringOpts(
                "pokeRadix1", radixStrings, RadixOption.RADIX_2.getSaveString()));
    POKE_WIRE_RADIX2 =
        create(
            new PrefMonitorStringOpts(
                "pokeRadix2", radixStrings, RadixOption.RADIX_10_SIGNED.getSaveString()));
  }

  public static final PrefMonitor<Boolean> Memory_Startup_Unknown =
      create(new PrefMonitorBoolean("MemStartUnknown", false));

  // Simulation preferences
  public static final PrefMonitor<Integer> TRUE_COLOR =
      create(new ThemeColorPreference("SimTrueColor", DEFAULT_TRUE_COLOR, DARK_TRUE_COLOR));
  public static final PrefMonitor<String> TRUE_CHAR =
      create(new PrefMonitorString("SimTrueChar", "1 "));
  public static final PrefMonitor<Integer> FALSE_COLOR =
      create(new ThemeColorPreference("SimFalseColor", DEFAULT_FALSE_COLOR, DARK_FALSE_COLOR));
  public static final PrefMonitor<String> FALSE_CHAR =
      create(new PrefMonitorString("SimFalseChar", "0 "));
  public static final PrefMonitor<Integer> UNKNOWN_COLOR =
      create(new ThemeColorPreference("SimUnknownColor", DEFAULT_UNKNOWN_COLOR,
          DARK_UNKNOWN_COLOR));
  public static final PrefMonitor<String> UNKNOWN_CHAR =
      create(new PrefMonitorString("SimUnknownChar", "U "));
  public static final PrefMonitor<Integer> ERROR_COLOR =
      create(new ThemeColorPreference("SimErrorColor", DEFAULT_ERROR_COLOR, DARK_ERROR_COLOR));
  public static final PrefMonitor<String> ERROR_CHAR =
      create(new PrefMonitorString("SimErrorChar", "E "));
  public static final PrefMonitor<Integer> NIL_COLOR =
      create(new ThemeColorPreference("SimNilColor", DEFAULT_NIL_COLOR, DARK_NIL_COLOR));
  public static final PrefMonitor<String> DONTCARE_CHAR =
      create(new PrefMonitorString("SimDontCareChar", "- "));
  public static final PrefMonitor<Integer> BUS_COLOR =
      create(new ThemeColorPreference("SimBusColor", DEFAULT_BUS_COLOR, DARK_BUS_COLOR));
  public static final PrefMonitor<Integer> STROKE_COLOR =
      create(new ThemeColorPreference("SimStrokeColor", DEFAULT_STROKE_COLOR, DARK_STROKE_COLOR));
  // These annotations retain the existing defaults in both light and dark themes,
  // while user-selected colors and reset values are stored independently for each theme.
  public static final PrefMonitor<Integer> WIDTH_ERROR_COLOR =
      create(new ThemeColorPreference("SimWidthErrorColor", DEFAULT_WIDTH_ERROR_COLOR,
          DEFAULT_WIDTH_ERROR_COLOR));
  public static final PrefMonitor<Integer> WIDTH_ERROR_CAPTION_COLOR =
      create(new ThemeColorPreference("SimWidthErrorCaptionColor", DEFAULT_WIDTH_ERROR_CAPTION_COLOR,
          DEFAULT_WIDTH_ERROR_CAPTION_COLOR));
  public static final PrefMonitor<Integer> WIDTH_ERROR_HIGHLIGHT_COLOR =
      create(new ThemeColorPreference("SimWidthErrorHighlightColor",
          DEFAULT_WIDTH_ERROR_HIGHLIGHT_COLOR, DEFAULT_WIDTH_ERROR_HIGHLIGHT_COLOR));
  public static final PrefMonitor<Integer> WIDTH_ERROR_BACKGROUND_COLOR =
      create(new ThemeColorPreference("SimWidthErrorBackgroundColor",
          DEFAULT_WIDTH_ERROR_BACKGROUND_COLOR, DEFAULT_WIDTH_ERROR_BACKGROUND_COLOR));
  public static final PrefMonitor<Integer> CLOCK_FREQUENCY_COLOR =
      create(new ThemeColorPreference("SimClockFrequencyColor", DEFAULT_CLOCK_FREQUENCY_COLOR,
          DEFAULT_CLOCK_FREQUENCY_COLOR));
  public static final PrefMonitor<Integer> KMAP_CELL_TEXT_COLOR =
      create(new ThemeColorPreference("KmapCellTextColor", DEFAULT_KMAP_CELL_TEXT_COLOR,
          DARK_KMAP_CELL_TEXT_COLOR));
  public static final PrefMonitor<Integer> TABLE_CURSOR_COLOR =
      create(new ThemeColorPreference("TableCursorColor", DEFAULT_TABLE_CURSOR_COLOR,
          DARK_TABLE_CURSOR_COLOR));
  public static final PrefMonitor<Integer> TABLE_HIGHLIGHT_COLOR =
      create(new ThemeColorPreference("TableHighlightColor", DEFAULT_TABLE_HIGHLIGHT_COLOR,
          DARK_TABLE_HIGHLIGHT_COLOR));
  public static final PrefMonitor<Integer> TABLE_SELECTION_COLOR =
      create(new ThemeColorPreference("TableSelectionColor", DEFAULT_TABLE_SELECTION_COLOR,
          DARK_TABLE_SELECTION_COLOR));
  public static final PrefMonitor<Integer> KMAP1_COLOR =
      create(new PrefMonitorInt("KMAPColor1", 0x800000));
  public static final PrefMonitor<Integer> KMAP2_COLOR =
      create(new PrefMonitorInt("KMAPColor2", 0xE6194B));
  public static final PrefMonitor<Integer> KMAP3_COLOR =
      create(new PrefMonitorInt("KMAPColor3", 0xFABEBE));
  public static final PrefMonitor<Integer> KMAP4_COLOR =
      create(new PrefMonitorInt("KMAPColor4", 0xAA6E28));
  public static final PrefMonitor<Integer> KMAP5_COLOR =
      create(new PrefMonitorInt("KMAPColor5", 0xF58230));
  public static final PrefMonitor<Integer> KMAP6_COLOR =
      create(new PrefMonitorInt("KMAPColor6", 0xFFD7B4));
  public static final PrefMonitor<Integer> KMAP7_COLOR =
      create(new PrefMonitorInt("KMAPColor7", 0x808000));
  public static final PrefMonitor<Integer> KMAP8_COLOR =
      create(new PrefMonitorInt("KMAPColor8", 0xFFFF19));
  public static final PrefMonitor<Integer> KMAP9_COLOR =
      create(new PrefMonitorInt("KMAPColor9", 0xD2F53C));
  public static final PrefMonitor<Integer> KMAP10_COLOR =
      create(new PrefMonitorInt("KMAPColor10", 0x000080));
  public static final PrefMonitor<Integer> KMAP11_COLOR =
      create(new PrefMonitorInt("KMAPColor11", 0x911EB4));
  public static final PrefMonitor<Integer> KMAP12_COLOR =
      create(new PrefMonitorInt("KMAPColor12", 0x3CB4AF));
  public static final PrefMonitor<Integer> KMAP13_COLOR =
      create(new PrefMonitorInt("KMAPColor13", 0x0082CB));
  public static final PrefMonitor<Integer> KMAP14_COLOR =
      create(new PrefMonitorInt("KMAPColor14", 0xE6BEFF));
  public static final PrefMonitor<Integer> KMAP15_COLOR =
      create(new PrefMonitorInt("KMAPColor15", 0xAAFFC3));
  public static final PrefMonitor<Integer> KMAP16_COLOR =
      create(new PrefMonitorInt("KMAPColor16", 0xF032E6));

  // FPGA Commander colors
  public static final PrefMonitor<Integer> FPGA_DEFINE_COLOR =
      create(new PrefMonitorInt("FPGADefineColor", DEFAULT_FPGA_DEFINE_COLOR));
  public static final PrefMonitor<Integer> FPGA_DEFINE_HIGHLIGHT_COLOR =
      create(new PrefMonitorInt("FPGADefineHighlightColor", DEFAULT_FPGA_DEFINE_HIGHLIGHT_COLOR));
  public static final PrefMonitor<Integer> FPGA_DEFINE_RESIZE_COLOR =
      create(new PrefMonitorInt("FPGADefineResizeColor", DEFAULT_FPGA_DEFINE_RESIZE_COLOR));
  public static final PrefMonitor<Integer> FPGA_DEFINE_MOVE_COLOR =
      create(new PrefMonitorInt("FPGADefineMoveColor", DEFAULT_FPGA_DEFINE_MOVE_COLOR));
  public static final PrefMonitor<Integer> FPGA_MAPPED_COLOR =
      create(new PrefMonitorInt("FPGAMappedColor", DEFAULT_FPGA_MAPPED_COLOR));
  public static final PrefMonitor<Integer> FPGA_SELECTED_MAPPED_COLOR =
      create(new PrefMonitorInt("FPGASelectedMappedColor", DEFAULT_FPGA_SELECTED_MAPPED_COLOR));
  public static final PrefMonitor<Integer> FPGA_SELECTABLE_MAPPED_COLOR =
      create(new PrefMonitorInt("FPGASelectableMappedColor", DEFAULT_FPGA_SELECTABLE_MAPPED_COLOR));
  public static final PrefMonitor<Integer> FPGA_SELECT_COLOR =
      create(new PrefMonitorInt("FPGASelectColor", DEFAULT_FPGA_SELECT_COLOR));

  // Experimental preferences
  public static final String ACCEL_DEFAULT = "default";

  public static final String ACCEL_NONE = "none";

  public static final String ACCEL_OPENGL = "opengl";

  public static final String ACCEL_D3D = "d3d";

  public static final String ACCEL_METAL = "metal";

  public static final PrefMonitor<String> GRAPHICS_ACCELERATION =
      create(
          new PrefMonitorStringOpts(
              "graphicsAcceleration",
              new String[] {ACCEL_DEFAULT, ACCEL_NONE, ACCEL_OPENGL, ACCEL_D3D, ACCEL_METAL},
              ACCEL_DEFAULT));

  public static final String SIM_QUEUE_DEFAULT = "default";
  public static final String SIM_QUEUE_PRIORITY = "priority";
  public static final String SIM_QUEUE_SPLAY = "splay";
  public static final String SIM_QUEUE_LINKED = "linked";
  public static final String SIM_QUEUE_LIST_OF_QUEUES = "listOfQueues";
  public static final String SIM_QUEUE_TREE_OF_QUEUES = "treeOfQueues";
  public static final PrefMonitor<String> SIMULATION_QUEUE =
      create(
          new PrefMonitorStringOpts("simQueue",
              new String[] {SIM_QUEUE_DEFAULT, SIM_QUEUE_PRIORITY, SIM_QUEUE_SPLAY,
                            SIM_QUEUE_LINKED, SIM_QUEUE_LIST_OF_QUEUES, SIM_QUEUE_TREE_OF_QUEUES},
              SIM_QUEUE_DEFAULT)
      );
  public static final PrefMonitor<Boolean> AntiAliassing =
      create(new PrefMonitorBoolean("AntiAliassing", true));
  public static final PrefMonitor<Boolean> UI_ANTIALIASING =
      create(new PrefMonitorBoolean("uiAntiAliasing", true));

  // Third party softwares preferences
  public static final PrefMonitor<String> QUESTA_PATH =
      create(new PrefMonitorString("questaPath", ""));

  public static final PrefMonitor<Boolean> QUESTA_VALIDATION =
      create(new PrefMonitorBoolean("questaValidation", false));
  public static final String VHDL_STANDARD_1993 = "1993";
  public static final String VHDL_STANDARD_2002 = "2002";
  public static final String VHDL_STANDARD_2008 = "2008";
  public static final PrefMonitor<String> VHDL_STANDARD =
      create(
          new PrefMonitorStringOpts(
              "vhdlStandard",
              new String[] {VHDL_STANDARD_1993, VHDL_STANDARD_2002, VHDL_STANDARD_2008},
              VHDL_STANDARD_2002));
  public static final PrefMonitor<String> QuartusToolPath =
      create(new PrefMonitorString("QuartusToolPath", ""));
  public static final PrefMonitor<String> ISEToolPath =
      create(new PrefMonitorString("ISEToolPath", ""));
  public static final PrefMonitor<String> VivadoToolPath =
      create(new PrefMonitorString("VivadoToolPath", ""));
  public static final PrefMonitor<String> OpenFpgaToolPath =
      create(new PrefMonitorString("OpenFpgaToolPath", ""));

  // hidden window preferences - not part of the preferences dialog, changes
  // to preference does not affect current windows, and the values are not
  // saved until the application is closed
  public static final String RECENT_PROJECTS = "recentProjects";

  private static final RecentProjects recentProjects = new RecentProjects();

  public static final PrefMonitor<Double> TICK_FREQUENCY =
      create(new PrefMonitorDouble("tickFrequency", 1.0));

  public static final PrefMonitor<Boolean> LAYOUT_SHOW_GRID =
      create(new PrefMonitorBoolean("layoutGrid", true));

  public static final PrefMonitor<Double> LAYOUT_ZOOM =
      create(new PrefMonitorDouble("layoutZoom", 1.0));

  public static final PrefMonitor<Boolean> APPEARANCE_SHOW_GRID =
      create(new PrefMonitorBoolean("appearanceGrid", true));

  public static final PrefMonitor<Double> APPEARANCE_ZOOM =
      create(new PrefMonitorDouble("appearanceZoom", 1.0));

  public static final PrefMonitor<Integer> WINDOW_STATE =
      create(new PrefMonitorInt("windowState", JFrame.NORMAL));

  public static final PrefMonitor<Integer> WINDOW_WIDTH =
      create(
          new PrefMonitorInt(
              "windowWidth",
              ((!GraphicsEnvironment.isHeadless())
                  ? Toolkit.getDefaultToolkit().getScreenSize().width
                  : 0)
                  / 2));

  public static final PrefMonitor<Integer> WINDOW_HEIGHT =
      create(
          new PrefMonitorInt(
              "windowHeight",
              ((!GraphicsEnvironment.isHeadless())
                  ? Toolkit.getDefaultToolkit().getScreenSize().height
                  : 0)));

  public static void resetWindow() {
    CANVAS_PLACEMENT.set(Direction.EAST.toString());
    WINDOW_EXPLORER_VISIBLE.set(true);
    WINDOW_MAIN_SPLIT.set(0.251);
    WINDOW_LEFT_SPLIT.set(0.51);
    WINDOW_RIGHT_SPLIT.set(0.751);
  }

  public static final PrefMonitor<String> WINDOW_LOCATION =
      create(new PrefMonitorString("windowLocation", "0,0"));

  public static final PrefMonitor<Double> WINDOW_MAIN_SPLIT =
      create(new PrefMonitorDouble("windowMainSplit", 0.25));

  public static final PrefMonitor<Boolean> WINDOW_EXPLORER_VISIBLE =
      create(new PrefMonitorBoolean("windowExplorerVisible", true));

  public static final PrefMonitor<Double> WINDOW_LEFT_SPLIT =
      create(new PrefMonitorDouble("windowLeftSplit", 0.5));

  public static final PrefMonitor<Double> WINDOW_RIGHT_SPLIT =
      create(new PrefMonitorDouble("windowRightSplit", 0.75));

  public static final PrefMonitor<String> DIALOG_DIRECTORY =
      create(new PrefMonitorString("dialogDirectory", ""));

  public static final PrefMonitor<String> IMAGE_EXPORT_DIRECTORY =
      create(new PrefMonitorString("imageExportDirectory", ""));

  public static final PrefMonitor<String> SOC_DIRECTORY =
      create(new PrefMonitorString("socDirectory", ""));

  /* Opens the action search when Shift is tapped twice in quick succession. Kept switchable
   * because Shift is a working modifier on the canvas, so the gesture can misfire. */
  public static final PrefMonitor<Boolean> SEARCH_DOUBLE_SHIFT =
      create(new PrefMonitorBoolean("searchDoubleShift", true));

  /* Hotkeys Settings */
  /* Watch whether in headless mode */
  public static final int hotkeyMenuMask =
      GraphicsEnvironment.isHeadless()
          ? InputEvent.ALT_DOWN_MASK : new JMenu().getToolkit().getMenuShortcutKeyMaskEx();
  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_AUTO_PROPAGATE =
      create(new PrefMonitorKeyStroke("hotkeySimAutoPropagate", KeyEvent.VK_E, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_RESET =
      create(new PrefMonitorKeyStroke("hotkeySimReset", KeyEvent.VK_R, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_STEP =
      create(new PrefMonitorKeyStroke("hotkeySimStep", KeyEvent.VK_I, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_TICK_HALF =
      create(new PrefMonitorKeyStroke("hotkeySimTickHalf", KeyEvent.VK_T, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_TICK_FULL =
      create(new PrefMonitorKeyStroke("hotkeySimTickFull", KeyEvent.VK_F9, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SIM_TICK_ENABLED =
      create(new PrefMonitorKeyStroke("hotkeySimTickEnabled", KeyEvent.VK_K, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_EDIT_UNDO =
      create(new PrefMonitorKeyStroke("hotkeyEditUndo", KeyEvent.VK_Z, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_EDIT_REDO =
      create(new PrefMonitorKeyStroke("hotkeyEditRedo",
          KeyEvent.VK_Z, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_WINDOW_CLOSE =
      create(new PrefMonitorKeyStroke("hotkeyWindowClose",
          KeyEvent.VK_W, hotkeyMenuMask | InputEvent.SHIFT_DOWN_MASK,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_WINDOW_MINIMIZE =
      create(new PrefMonitorKeyStroke("hotkeyWindowMinimize",
          KeyEvent.VK_M, hotkeyMenuMask | InputEvent.SHIFT_DOWN_MASK,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_FILE_EXPORT =
      create(new PrefMonitorKeyStroke("hotkeyFileExport",
          KeyEvent.VK_E, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_FILE_PRINT =
      create(new PrefMonitorKeyStroke("hotkeyFilePrint", KeyEvent.VK_P, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_SEARCH =
      create(new PrefMonitorKeyStroke("hotkeySearch",
          KeyEvent.VK_A, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_1 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect1", KeyEvent.VK_1, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_2 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect2", KeyEvent.VK_2, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_3 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect3", KeyEvent.VK_3, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_4 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect4", KeyEvent.VK_4, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_5 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect5", KeyEvent.VK_5, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_6 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect6", KeyEvent.VK_6, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_7 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect7", KeyEvent.VK_7, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_8 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect8", KeyEvent.VK_8, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_9 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect9", KeyEvent.VK_9, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_10 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect10", KeyEvent.VK_0, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_11 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect11", null, true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_12 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect12", null, true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_13 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect13", null, true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_TOOL_SELECT_14 =
      create(new PrefMonitorKeyStroke("hotkeyToolSelect14", null, true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_DIR_NORTH =
      create(new PrefMonitorKeyStroke("hotkeyDirNorth", KeyEvent.VK_UP, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_DIR_SOUTH =
      create(new PrefMonitorKeyStroke("hotkeyDirSouth", KeyEvent.VK_DOWN, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_DIR_EAST =
      create(new PrefMonitorKeyStroke("hotkeyDirEast", KeyEvent.VK_RIGHT, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_DIR_WEST =
      create(new PrefMonitorKeyStroke("hotkeyDirWest", KeyEvent.VK_LEFT, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_EDIT_MENU_DUPLICATE =
      create(new PrefMonitorKeyStroke("hotkeyEditMenuDuplicate", KeyEvent.VK_D, hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_EDIT_TOOL_DUPLICATE =
      create(new PrefMonitorKeyStroke("hotkeyEditToolDuplicate", KeyEvent.VK_INSERT, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_PROJ_MOVE_UP =
      create(new PrefMonitorKeyStroke("hotkeyProjMoveUp",
          KeyEvent.VK_U, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_PROJ_MOVE_DOWN =
      create(new PrefMonitorKeyStroke("hotkeyProjMoveDown",
          KeyEvent.VK_D, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask,
          true, true));

  public static final PrefMonitor<KeyStroke> HOTKEY_AUTO_LABEL_OPEN =
      create(new PrefMonitorKeyStroke("hotkeyAutoLabelOpen", KeyEvent.VK_L, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_AUTO_LABEL_TOGGLE =
      create(new PrefMonitorKeyStroke("hotkeyAutoLabelToggle", KeyEvent.VK_T, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_AUTO_LABEL_VIEW =
      create(new PrefMonitorKeyStroke("hotkeyAutoLabelView", KeyEvent.VK_V, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_AUTO_LABEL_HIDE =
      create(new PrefMonitorKeyStroke("hotkeyAutoLabelHide", KeyEvent.VK_H, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_AUTO_LABEL_SELF_NUMBERED_STOP =
      create(new PrefMonitorKeyStroke("hotkeyAutoLabelSelfNumberedStop", KeyEvent.VK_A, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_ADD_TOOL_ROTATE =
      create(new PrefMonitorKeyStroke("hotkeyAddToolRotate", KeyEvent.VK_R, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_GATE_MODIFIER_SIZE_SMALL =
      create(new PrefMonitorKeyStroke("hotkeyGateModifierSizeSmall", new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_S, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_N, 0),
      }));

  public static final PrefMonitor<KeyStroke> HOTKEY_GATE_MODIFIER_SIZE_MEDIUM =
      create(new PrefMonitorKeyStroke("hotkeyGateModifierSizeMedium", KeyEvent.VK_M, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_GATE_MODIFIER_SIZE_WIDE =
      create(new PrefMonitorKeyStroke("hotkeyGateModifierSizeWide", KeyEvent.VK_W, 0));

  public static final PrefMonitor<KeyStroke> HOTKEY_GATE_MODIFIER_INPUT_ADD =
      create(new PrefMonitorKeyStroke("hotkeyGateModifierInputAdd", new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_ADD, 0),
      }));

  public static final PrefMonitor<KeyStroke> HOTKEY_GATE_MODIFIER_INPUT_SUB =
      create(new PrefMonitorKeyStroke("hotkeyGateModifierInputSub", new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, 0),
      }));

  public static void resetHotkeys() {
    try {
      int menuMask = hotkeyMenuMask;
      HOTKEY_SIM_AUTO_PROPAGATE.set(KeyStroke.getKeyStroke(KeyEvent.VK_E, menuMask));
      HOTKEY_SIM_RESET.set(KeyStroke.getKeyStroke(KeyEvent.VK_R, menuMask));
      HOTKEY_SIM_STEP.set(KeyStroke.getKeyStroke(KeyEvent.VK_I, menuMask));
      HOTKEY_SIM_TICK_HALF.set(KeyStroke.getKeyStroke(KeyEvent.VK_T, menuMask));
      HOTKEY_SIM_TICK_FULL.set(KeyStroke.getKeyStroke(KeyEvent.VK_F9, menuMask));
      HOTKEY_SIM_TICK_ENABLED.set(KeyStroke.getKeyStroke(KeyEvent.VK_K, menuMask));
      HOTKEY_EDIT_UNDO.set(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menuMask));
      HOTKEY_EDIT_REDO.set(KeyStroke.getKeyStroke(KeyEvent.VK_Z,
          InputEvent.SHIFT_DOWN_MASK | menuMask));
      HOTKEY_WINDOW_CLOSE.set(KeyStroke.getKeyStroke(KeyEvent.VK_W, menuMask));
      HOTKEY_WINDOW_MINIMIZE.set(KeyStroke.getKeyStroke(KeyEvent.VK_M, menuMask));
      HOTKEY_FILE_EXPORT.set(KeyStroke.getKeyStroke(KeyEvent.VK_E,
          InputEvent.SHIFT_DOWN_MASK | menuMask));
      HOTKEY_FILE_PRINT.set(KeyStroke.getKeyStroke(KeyEvent.VK_P, menuMask));
      HOTKEY_SEARCH.set(KeyStroke.getKeyStroke(KeyEvent.VK_A,
          InputEvent.SHIFT_DOWN_MASK | menuMask));
      HOTKEY_TOOL_SELECT_1.set(KeyStroke.getKeyStroke(KeyEvent.VK_1, menuMask));
      HOTKEY_TOOL_SELECT_2.set(KeyStroke.getKeyStroke(KeyEvent.VK_2, menuMask));
      HOTKEY_TOOL_SELECT_3.set(KeyStroke.getKeyStroke(KeyEvent.VK_3, menuMask));
      HOTKEY_TOOL_SELECT_4.set(KeyStroke.getKeyStroke(KeyEvent.VK_4, menuMask));
      HOTKEY_TOOL_SELECT_5.set(KeyStroke.getKeyStroke(KeyEvent.VK_5, menuMask));
      HOTKEY_TOOL_SELECT_6.set(KeyStroke.getKeyStroke(KeyEvent.VK_6, menuMask));
      HOTKEY_TOOL_SELECT_7.set(KeyStroke.getKeyStroke(KeyEvent.VK_7, menuMask));
      HOTKEY_TOOL_SELECT_8.set(KeyStroke.getKeyStroke(KeyEvent.VK_8, menuMask));
      HOTKEY_TOOL_SELECT_9.set(KeyStroke.getKeyStroke(KeyEvent.VK_9, menuMask));
      HOTKEY_TOOL_SELECT_10.set(KeyStroke.getKeyStroke(KeyEvent.VK_0, menuMask));
      HOTKEY_TOOL_SELECT_11.set(null);
      HOTKEY_TOOL_SELECT_12.set(null);
      HOTKEY_TOOL_SELECT_13.set(null);
      HOTKEY_TOOL_SELECT_14.set(null);
      HOTKEY_PROJ_MOVE_UP.set(KeyStroke.getKeyStroke(
          KeyEvent.VK_U, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask));
      HOTKEY_PROJ_MOVE_DOWN.set(KeyStroke.getKeyStroke(
          KeyEvent.VK_D, InputEvent.SHIFT_DOWN_MASK | hotkeyMenuMask));
      HOTKEY_DIR_NORTH.set(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0));
      HOTKEY_DIR_SOUTH.set(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0));
      HOTKEY_DIR_EAST.set(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0));
      HOTKEY_DIR_WEST.set(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0));
      HOTKEY_EDIT_MENU_DUPLICATE.set(KeyStroke.getKeyStroke(KeyEvent.VK_D, hotkeyMenuMask));
      HOTKEY_EDIT_TOOL_DUPLICATE.set(KeyStroke.getKeyStroke(KeyEvent.VK_INSERT, 0));
      HOTKEY_AUTO_LABEL_OPEN.set(KeyStroke.getKeyStroke(KeyEvent.VK_L, 0));
      HOTKEY_AUTO_LABEL_TOGGLE.set(KeyStroke.getKeyStroke(KeyEvent.VK_T, 0));
      HOTKEY_AUTO_LABEL_VIEW.set(KeyStroke.getKeyStroke(KeyEvent.VK_V, 0));
      HOTKEY_AUTO_LABEL_HIDE.set(KeyStroke.getKeyStroke(KeyEvent.VK_H, 0));
      HOTKEY_ADD_TOOL_ROTATE.set(KeyStroke.getKeyStroke(KeyEvent.VK_R, 0));
      ((PrefMonitorKeyStroke) HOTKEY_GATE_MODIFIER_SIZE_SMALL).set(new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_S, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_N, 0),
      });
      HOTKEY_GATE_MODIFIER_SIZE_MEDIUM.set(KeyStroke.getKeyStroke(KeyEvent.VK_M, 0));
      HOTKEY_GATE_MODIFIER_SIZE_WIDE.set(KeyStroke.getKeyStroke(KeyEvent.VK_W, 0));
      ((PrefMonitorKeyStroke) HOTKEY_GATE_MODIFIER_INPUT_ADD).set(new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_ADD, 0),
      });
      ((PrefMonitorKeyStroke) HOTKEY_GATE_MODIFIER_INPUT_SUB).set(new KeyStroke[] {
          KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, 0),
          KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, 0),
      });
      HOTKEY_AUTO_LABEL_SELF_NUMBERED_STOP.set(KeyStroke.getKeyStroke(KeyEvent.VK_A, 0));
      AppPreferences.getPrefs().flush();
    } catch (BackingStoreException e) {
      throw new RuntimeException(e);
    }
  }

  public static final List<Menu> gui_sync_objects = new ArrayList<>();

  private static final KeyStroke SWING_SHOW_TOOL_TIP_SHORTCUT =
      KeyStroke.getKeyStroke(KeyEvent.VK_F1, InputEvent.CTRL_DOWN_MASK);

  public static void hotkeySync() {
    try {
      AppPreferences.getPrefs().flush();
      for (Menu m : gui_sync_objects) {
        m.hotkeyUpdate();
      }
    } catch (BackingStoreException e) {
      throw new RuntimeException(e);
    }
  }

  public static void hotkeyReflectError(Exception e) {
    e.printStackTrace();
  }

  public static String hotkeyCheckConflict(String keyName, int keyCode, int modifier) {
    if (SWING_SHOW_TOOL_TIP_SHORTCUT.equals(KeyStroke.getKeyStroke(keyCode, modifier))) {
      return S.get("hotkeyErrConflict", S.get("hotkeyReservedShowToolTip"));
    }
    try {
      /* Check the supported hotkey bindings */
      Field[] fields = AppPreferences.class.getDeclaredFields();

      for (var f : fields) {
        String name = f.getName();
        if (name.contains("HOTKEY_")) {
          @SuppressWarnings("unchecked")
          PrefMonitor<KeyStroke> keyStroke = (PrefMonitor<KeyStroke>) f.get(AppPreferences.class);
          if (((PrefMonitorKeyStroke) keyStroke).compare(keyCode, modifier)) {
            if (((PrefMonitorKeyStroke) keyStroke).getName().equals(keyName)) {
              return "";
            }
            return S.get("hotkeyErrConflict",
                S.get(((PrefMonitorKeyStroke) keyStroke).getName()));
          }
        }
      }

      /* Check all the menu items */
      for (var m : gui_sync_objects) {
        Field[] menuFields = m.getClass().getDeclaredFields();
        for (var f : menuFields) {
          f.setAccessible(true);
          KeyStroke itemStroke = null;
          String text = "";
          if (f.getType().toString().contains("com.cburch.logisim.gui.menu.MenuItemImpl")) {
            MenuItemImpl item = (MenuItemImpl) f.get(m);
            itemStroke = item.getAccelerator();
            text = item.getText();
          } else if (f.getType().toString().contains("javax.swing.JMenuItem")) {
            JMenuItem item = (JMenuItem) f.get(m);
            itemStroke = item.getAccelerator();
            text = item.getText();
          }
          if (itemStroke == null) {
            continue;
          }
          String compareString = InputEvent.getModifiersExText(itemStroke.getModifiers()) + "+"
              + KeyEvent.getKeyText(itemStroke.getKeyCode());
          String expectedKey = InputEvent.getModifiersExText(modifier) + "+"
              + KeyEvent.getKeyText(keyCode);
          if (expectedKey.equals(compareString)) {
            return S.get("hotkeyErrConflict", text);
          }
        }
      }
    } catch (Exception e) {
      hotkeyReflectError(e);
    }
    return "";
  }
}
