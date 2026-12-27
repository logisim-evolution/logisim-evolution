/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.generic;

import com.cburch.logisim.gui.icons.symbolic.VectorBaseIcon;

import com.cburch.contracts.BaseMouseListenerContract;
import com.cburch.contracts.BaseTreeModelListenerContract;
import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.SubcircuitFactory;
import com.cburch.logisim.comp.ComponentDrawContext;
import com.cburch.logisim.gui.main.Canvas;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.proj.ProjectEvent;
import com.cburch.logisim.proj.ProjectListener;
import com.cburch.logisim.tools.AddTool;
import com.cburch.logisim.tools.Tool;
import com.cburch.logisim.util.ColorUtil;
import com.cburch.logisim.util.LocaleListener;
import com.cburch.logisim.util.LocaleManager;
import com.cburch.logisim.util.StringUtil;
import com.cburch.logisim.vhdl.base.VhdlContent;
import com.cburch.logisim.vhdl.base.VhdlEntity;

import com.cburch.logisim.gui.icons.symbolic.CircuitGlyphIcon;
import com.cburch.logisim.gui.main.ComponentGlyphCache;
import com.formdev.flatlaf.FlatClientProperties;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultTreeSelectionModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * Code taken from Cornell's version of Logisim: http://www.cs.cornell.edu/courses/cs3410/2015sp/
 */
public class ProjectExplorer extends JTree implements LocaleListener {
  public static final Color MAGNIFYING_INTERIOR = ColorUtil.MAGNIFYING_INTERIOR;
  public static final String CURRENT_VIEW_SUFFIX_UNICODE = "●";
  public static final String CURRENT_VIEW_SUFFIX = "·";
  private static final long serialVersionUID = 1L;

  private final Project proj;
  private final MyListener myListener = new MyListener();
  private final MyCellRenderer renderer = new MyCellRenderer();
  private final DeleteAction deleteAction = new DeleteAction();
  private Listener listener = null;
  private Tool haloedTool = null;

  /** Expansion state the tree had before filtering started, to be brought back once it is over. */
  private List<TreePath> unfilteredExpandedPaths = null;

  public ProjectExplorer(Project proj, boolean showMouseTools) {
    this(proj, showMouseTools, true);
  }

  public ProjectExplorer(Project proj, boolean showMouseTools, boolean includeCircuits) {
    super();
    this.proj = proj;

    setModel(new ProjectExplorerModel(proj, this, showMouseTools, includeCircuits));
    getModel().addTreeModelListener(myListener);
    setRootVisible(false);
    setShowsRootHandles(true);
    setOpaque(false);
    addMouseListener(myListener);
    addKeyListener(myListener);
    ToolTipManager.sharedInstance().registerComponent(this);

    MySelectionModel selector = new MySelectionModel();
    selector.setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
    setSelectionModel(selector);
    setCellRenderer(renderer);
    addTreeSelectionListener(myListener);

    InputMap imap = getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    imap.put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), deleteAction);
    imap.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), deleteAction);
    ActionMap amap = getActionMap();
    amap.put(deleteAction, deleteAction);

    // Enter key toggles group expansion or activates tool/circuit
    imap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "toggleOrActivate");
    amap.put("toggleOrActivate", new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        final var path = getSelectionPath();
        if (path == null) return;
        final var node = path.getLastPathComponent();
        if (!getModel().isLeaf(node)) {
          if (isExpanded(path)) {
            collapsePath(path);
          } else {
            expandPath(path);
          }
        } else if (listener != null) {
          listener.doubleClicked(new Event(path));
        }
      }
    });

    // Arrow keys expand and collapse
    imap.put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "expandNode");
    amap.put("expandNode", new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        final var path = getSelectionPath();
        if (path != null && !isExpanded(path)) {
          expandPath(path);
        }
      }
    });
    imap.put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "collapseNode");
    amap.put("collapseNode", new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        final var path = getSelectionPath();
        if (path != null && isExpanded(path)) {
          collapsePath(path);
        }
      }
    });

    proj.addProjectListener(myListener);
    AppPreferences.GATE_SHAPE.addPropertyChangeListener(myListener);
    AppPreferences.COMPONENT_ICON_COLOR.addPropertyChangeListener(myListener);
    AppPreferences.UI_ANTIALIASING.addPropertyChangeListener(myListener);
    LocaleManager.addLocaleListener(this);

    setToggleClickCount(0);
    setRowHeight(AppPreferences.getScaled(24));
    setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
    putClientProperty(
        FlatClientProperties.STYLE,
        "showCellFocusIndicator: false; rowHeight: 24; wideSelection: true; "
            + "selectionArc: 6; selectionInsets: 1,6,1,6;");
  }

  @Override
  protected void paintComponent(Graphics g) {
    super.paintComponent(g);
    final Rectangle clip = g.getClipBounds();
    if (clip == null || getRowCount() == 0) {
      return;
    }
    final int firstRow = Math.max(0, getClosestRowForLocation(0, clip.y));
    final int lastRow = Math.min(getRowCount() - 1, getClosestRowForLocation(0, clip.y + clip.height));
    final int indentOffset = AppPreferences.getScaled(10);
    g.setColor(
        AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get())
            ? new Color(255, 255, 255, 42)
            : new Color(0, 0, 0, 36));
    for (int r = firstRow; r <= lastRow; r++) {
      final TreePath path = getPathForRow(r);
      if (path == null || path.getPathCount() <= 2) {
        continue;
      }
      final Rectangle pb = getPathBounds(path.getParentPath());
      final Rectangle rb = getRowBounds(r);
      if (pb != null && rb != null) {
        final int x = pb.x - indentOffset;
        g.drawLine(x, rb.y, x, rb.y + rb.height);
      }
    }
  }

  @Override
  public void updateUI() {
    super.updateUI();
    if (renderer != null) {
      SwingUtilities.updateComponentTreeUI(renderer);
    }
    repaint();
  }

  public void setFilterText(String text) {
    final var model = (ProjectExplorerModel) getModel();
    if (!model.isFiltering()) unfilteredExpandedPaths = getExpandedPaths();

    model.setFilter(text);

    if (model.isFiltering()) {
      expandAllNodes();
    } else if (unfilteredExpandedPaths != null) {
      for (final var path : unfilteredExpandedPaths) {
        expandPath(path);
      }
      unfilteredExpandedPaths = null;
    }
  }

  public void setFilter(String filter) {
    setFilterText(filter);
  }

  private List<TreePath> getExpandedPaths() {
    final var root = getModel().getRoot();
    if (root == null) return null;

    final var result = new ArrayList<TreePath>();
    final var rootPath = new TreePath(root);
    if (isExpanded(rootPath)) result.add(rootPath);
    final var descendants = getExpandedDescendants(rootPath);
    if (descendants != null) {
      while (descendants.hasMoreElements()) {
        result.add(descendants.nextElement());
      }
    }
    return result;
  }

  public void expandAllNodes() {
    for (int i = 0; i < getRowCount(); i++) {
      expandRow(i);
    }
  }

  /**
   * Marks the parts of given name the current filter matches.
   */
  private String highlightFilterMatches(String name, boolean selected) {
    final var model = (ProjectExplorerModel) getModel();
    final var words = model.getFilterWords();
    if (StringUtil.isNullOrEmpty(name) || words.isEmpty()) return name;

    // Only the names matching on their own get marked.
    if (!model.matchesFilter(name)) return name;

    final var marked = markMatchedCharacters(name, words);
    if (marked == null) return name;
    final var background =
        UIManager.getColor(selected ? "Tree.textBackground" : "Tree.selectionBackground");
    if (background == null) return name;
    final var foreground = ColorUtil.getComplementaryBlackWhite(background);

    final var html = new StringBuilder("<html>");
    var pos = 0;
    while (pos < name.length()) {
      final var runStart = pos;
      final var marks = marked[pos];
      while (pos < name.length() && marked[pos] == marks) {
        pos++;
      }

      final var run = escapeHtml(name.substring(runStart, pos));
      if (marks) {
        html.append("<span style=\"background-color:")
            .append(toHtmlColor(background))
            .append(";color:")
            .append(toHtmlColor(foreground))
            .append("\">")
            .append(run)
            .append("</span>");
      } else {
        html.append(run);
      }
    }
    return html.append("</html>").toString();
  }

  /**
   * Flags every character of given name covered by any of the filter words. Expects a name that
   * matches the filter, so that each of the words is bound to be found in it. Returns {@code null}
   * when the marks cannot be aligned with the name.
   */
  private static boolean[] markMatchedCharacters(String name, List<String> words) {
    final var lowercased = name.toLowerCase();
    // Safety check - lowercasing grows the text in some languages (Turkish, Lithuanian),
    // that would misalign the marks. Low impact for now, still…
    if (lowercased.length() != name.length()) return null;

    final var marked = new boolean[name.length()];
    for (final var word : words) {
      // Stepping by one rather than by the word length, as occurrences may overlap each other.
      for (var at = lowercased.indexOf(word); at >= 0; at = lowercased.indexOf(word, at + 1)) {
        Arrays.fill(marked, at, at + word.length(), true);
      }
    }
    return marked;
  }

  private static String toHtmlColor(Color color) {
    return String.format("#%06X", color.getRGB() & 0xFFFFFF);
  }

  private static String escapeHtml(String text) {
    if (text == null) return "";
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  public Tool getSelectedTool() {
    final var path = getSelectionPath();
    if (path == null) return null;
    final var last = path.getLastPathComponent();

    return (last instanceof ProjectExplorerToolNode)
        ? ((ProjectExplorerToolNode) last).getValue()
        : null;
  }

  public void updateStructure() {
    ProjectExplorerModel model = (ProjectExplorerModel) getModel();
    model.updateStructure();
  }

  @Override
  public void localeChanged() {
    // repaint() would work, except that names that get longer will be
    // abbreviated with an ellipsis, even when they fit into the window.
    final ProjectExplorerModel model = (ProjectExplorerModel) getModel();
    model.fireStructureChanged();
  }

  public void setHaloedTool(Tool t) {
    haloedTool = t;
  }

  public void setListener(Listener value) {
    listener = value;
  }

  private class DeleteAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    @Override
    public void actionPerformed(ActionEvent event) {
      final var path = getSelectionPath();
      if (listener != null && path != null && path.getPathCount() == 2) {
        listener.deleteRequested(new Event(path));
      }
      ProjectExplorer.this.requestFocus();
    }
  }

  private class MyCellRenderer extends JPanel implements javax.swing.tree.TreeCellRenderer {

    private static final long serialVersionUID = 1L;
    private final JLabel label = new JLabel();

    MyCellRenderer() {
      super(new BorderLayout());
      setOpaque(false);
      setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 4, 0, 10));
      label.setIconTextGap(AppPreferences.getScaled(8));
      add(label, BorderLayout.CENTER);
    }

    @Override
    public java.awt.Component getTreeCellRendererComponent(
        JTree tree,
        Object value,
        boolean selected,
        boolean expanded,
        boolean leaf,
        int row,
        boolean hasFocus) {
      final var plainFont = AppPreferences.getScaledFont(tree.getFont()).deriveFont(Font.PLAIN);
      final var boldFont = new Font(plainFont.getFontName(), Font.BOLD, plainFont.getSize());

      final var isDarkRow = AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get());
      Color fgMain = isDarkRow ? new Color(235, 235, 235) : new Color(30, 30, 30); // #EBEBEB in Dark, #1E1E1E in Light
      Color accent = isDarkRow ? new Color(0x4C, 0xAF, 0x50) : new Color(0x2E, 0x7D, 0x32);
      Color selFg = UIManager.getColor("Tree.selectionForeground");
      if (selFg == null) {
        selFg = Color.WHITE;
      }

      label.setFont(plainFont);

      if (value instanceof ProjectExplorerToolNode toolNode) {
        final var tool = toolNode.getValue();
        boolean isCircuit = false;
        boolean viewed = false;

        if (tool instanceof AddTool addTool && proj != null && proj.getFrame() != null) {
          final var fact = addTool.getFactory(false);
          if (fact instanceof SubcircuitFactory sub) {
            isCircuit = true;
            Circuit circ = sub.getSubcircuit();
            viewed = (circ != null && circ == proj.getCurrentCircuit());
          } else if (fact instanceof VhdlEntity vhdlEntity) {
            isCircuit = true;
            VhdlContent vhdl = vhdlEntity.getContent();
            viewed = (vhdl != null && vhdl == proj.getFrame().getHdlEditorView());
          }
        }

        if (isCircuit) {
          final var fact = ((AddTool) tool).getFactory(false);
          final boolean isVhdl = fact instanceof VhdlEntity;
          CircuitGlyphIcon circIcon = new CircuitGlyphIcon(
              viewed, isVhdl, AppPreferences.getScaled(20));
          if (viewed) {
            circIcon.setColor(accent);
            label.setForeground(selected ? selFg : accent);
            label.setFont(boldFont);
          } else {
            circIcon.setColor(selected ? selFg : fgMain);
            label.setForeground(selected ? selFg : fgMain);
            label.setFont(plainFont);
          }
          label.setIcon(circIcon);
        } else {
          final var icon = ComponentGlyphCache.getIcon(tool, AppPreferences.getScaled(20));
          label.setIcon(icon != null ? icon : new ToolIcon(tool));
          label.setForeground(selected ? selFg : fgMain);
          label.setFont(plainFont);
        }

        label.setText(highlightFilterMatches(tool.getDisplayName(), selected));
        setToolTipText(tool.getDescription());
      } else if (value instanceof ProjectExplorerLibraryNode libNode) {
        final var lib = libNode.getValue();
        final var baseName = lib.getDisplayName();
        var text = baseName;

        if (lib.isDirty()) {
          text = baseName + " \u25cf";
        }

        int count = getModel().getChildCount(libNode);
        if (count > 0) {
          String badgeColor = selected ? "#ffffff" : (AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? "#8B949E" : "#6E7781");
          text = "<html>" + escapeHtml(text) + "&nbsp;&nbsp;<span style='color: " + badgeColor + "; font-size: 9pt;'>(" + count + ")</span></html>";
        }

        label.setText(text);
        label.setIcon(baseName != null ? moduleLibraryIcon : null);
        label.setForeground(selected ? selFg : fgMain);
        label.setFont(plainFont);
        setToolTipText(null);
      } else {
        label.setText(value != null ? value.toString() : "");
        label.setIcon(null);
      }

      return this;
    }

    private final VectorBaseIcon moduleLibraryIcon = new com.cburch.logisim.gui.icons.symbolic.CategoryModuleIcon();
  }

  private class MyListener
      implements BaseMouseListenerContract,
          BaseTreeModelListenerContract,
          TreeSelectionListener,
          ProjectListener,
          PropertyChangeListener,
          KeyListener {
    private void checkForPopup(MouseEvent e) {
      if (e.isPopupTrigger()) {
        final var path = getPathForLocation(e.getX(), e.getY());
        if (path != null && listener != null) {
          final var menu = listener.menuRequested(new Event(path));
          if (menu != null) {
            menu.show(ProjectExplorer.this, e.getX(), e.getY());
          }
        }
      }
    }

    @Override
    public void mouseClicked(MouseEvent e) {
      if (e.getClickCount() == 2) {
        final var path = getPathForLocation(e.getX(), e.getY());
        if (path != null) {
          final var node = path.getLastPathComponent();
          if (node instanceof ProjectExplorerToolNode && listener != null) {
            listener.doubleClicked(new Event(path));
          } else if (node instanceof ProjectExplorerLibraryNode) {
            if (isExpanded(path)) {
              collapsePath(path);
            } else {
              expandPath(path);
            }
          }
        }
      }
    }

    //
    // MouseListener methods
    //
    @Override
    public void mousePressed(MouseEvent e) {
      ProjectExplorer.this.requestFocus();
      checkForPopup(e);
    }

    @Override
    public void mouseReleased(MouseEvent e) {
      checkForPopup(e);
    }

    void changedNode(Object o) {
      final var model = (ProjectExplorerModel) getModel();
      if (model != null && o instanceof Tool) {
        final var node = model.findTool((Tool) o);
        if (node != null) node.fireNodeChanged();
      }
    }

    //
    // KeyListener methods
    //
    @Override
    public void keyPressed(KeyEvent e) {
      if (e.getKeyCode() == KeyEvent.VK_F2) {
        final var path = getSelectionPath();
        if (path != null && listener != null) {
          listener.renameRequested(new Event(path));
        }
      }
    }

    @Override
    public void keyReleased(KeyEvent e) {}

    @Override
    public void keyTyped(KeyEvent e) {}

    //
    // project/library file/circuit listener methods
    //
    @Override
    public void projectChanged(ProjectEvent event) {
      final var act = event.getAction();
      if (act == ProjectEvent.ACTION_SET_CURRENT || act == ProjectEvent.ACTION_SET_TOOL) {
        changedNode(event.getOldData());
        changedNode(event.getData());
      }
    }

    //
    // PropertyChangeListener methods
    //
    @Override
    public void propertyChange(PropertyChangeEvent event) {
      if (AppPreferences.GATE_SHAPE.isSource(event)
          || AppPreferences.UI_ANTIALIASING.isSource(event)
          || AppPreferences.COMPONENT_ICON_COLOR.isSource(event)) {
        ProjectExplorer.this.repaint();
      }
    }

    //
    // TreeModelListener methods
    //
    @Override
    public void treeStructureChanged(TreeModelEvent event) {
      if (((ProjectExplorerModel) getModel()).isFiltering()) {
        SwingUtilities.invokeLater(ProjectExplorer.this::expandAllNodes);
      }
    }

    //
    // TreeSelectionListener methods
    //
    @Override
    public void valueChanged(TreeSelectionEvent e) {
      final var path = e.getNewLeadSelectionPath();
      if (listener != null) {
        listener.selectionChanged(new Event(path));
      }
    }
  }

  private static class MySelectionModel extends DefaultTreeSelectionModel {

    private static final long serialVersionUID = 1L;

    @Override
    public void addSelectionPath(TreePath path) {
      if (isPathValid(path)) super.addSelectionPath(path);
    }

    @Override
    public void addSelectionPaths(TreePath[] paths) {
      paths = getValidPaths(paths);

      if (paths != null) super.addSelectionPaths(paths);
    }

    private TreePath[] getValidPaths(TreePath[] paths) {
      var count = 0;
      for (final var treePath : paths) {
        if (isPathValid(treePath)) ++count;
      }

      if (count == 0) {
        return null;
      } else if (count == paths.length) {
        return paths;
      } else {
        final var ret = new TreePath[count];
        int j = 0;

        for (final var path : paths) {
          if (isPathValid(path)) ret[j++] = path;
        }

        return ret;
      }
    }

    private boolean isPathValid(TreePath path) {
      return isTool(path);
    }

    @Override
    public void setSelectionPath(TreePath path) {
      if (isPathValid(path)) {
        clearSelection();
        super.setSelectionPath(path);
      }
    }

    @Override
    public void setSelectionPaths(TreePath[] paths) {
      paths = getValidPaths(paths);
      if (paths != null) {
        clearSelection();
        super.setSelectionPaths(paths);
      }
    }
  }

  private static boolean isTool(TreePath path) {
    return path != null && path.getLastPathComponent() instanceof ProjectExplorerToolNode;
  }

  private class ToolIcon implements Icon {
    final Tool tool;
    Circuit circ = null;
    VhdlContent vhdl = null;

    ToolIcon(Tool tool) {
      this.tool = tool;
      if (tool instanceof AddTool addTool) {
        final var fact = addTool.getFactory(false);
        if (fact instanceof SubcircuitFactory sub) {
          circ = sub.getSubcircuit();
        } else if (fact instanceof VhdlEntity vhdlEntity) {
          vhdl = vhdlEntity.getContent();
        }
      }
    }

    @Override
    public int getIconHeight() {
      return AppPreferences.getScaled(AppPreferences.BOX_SIZE);
    }

    @Override
    public int getIconWidth() {
      return AppPreferences.getScaled(AppPreferences.BOX_SIZE);
    }

    @Override
    public void paintIcon(java.awt.Component c, Graphics g, int x, int y) {
      boolean viewed =
          (proj.getFrame().getHdlEditorView() == null)
              ? (circ != null && circ == proj.getCurrentCircuit())
              : (vhdl != null && vhdl == proj.getFrame().getHdlEditorView());
      final var haloed = !viewed && (tool == haloedTool && AppPreferences.ATTRIBUTE_HALO.getBoolean());
      // draw halo if appropriate
      if (haloed) {
        final var s = g.getClip();
        g.clipRect(
            x,
            y,
            AppPreferences.getScaled(AppPreferences.BOX_SIZE),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE));
        g.setColor(Canvas.HALO_COLOR);
        g.setColor(Color.BLACK);
        g.setClip(s);
      }

      // draw tool icon
      g.setColor((AppPreferences.isDarkTheme(AppPreferences.LookAndFeel.get()) ? new Color(220, 220, 220) : new Color(40, 40, 40)));
      final var gfxIcon = g.create();
      final var context = new ComponentDrawContext(ProjectExplorer.this, null, null, g, gfxIcon);
      tool.paintIcon(
          context,
          x + AppPreferences.getScaled(AppPreferences.ICON_BORDER),
          y + AppPreferences.getScaled(AppPreferences.ICON_BORDER));
      gfxIcon.dispose();

      // draw magnifying glass if appropriate
      if (viewed) {
        final var tx = x + AppPreferences.getScaled(AppPreferences.BOX_SIZE - 7);
        final var ty = y + AppPreferences.getScaled(AppPreferences.BOX_SIZE - 7);
        int[] xp = {
          tx - 1,
          x + AppPreferences.getScaled(AppPreferences.BOX_SIZE - 2),
          x + AppPreferences.getScaled(AppPreferences.BOX_SIZE),
          tx + 1
        };
        int[] yp = {
          ty + 1,
          y + AppPreferences.getScaled(AppPreferences.BOX_SIZE),
          y + AppPreferences.getScaled(AppPreferences.BOX_SIZE - 2),
          ty - 1
        };
        g.setColor(MAGNIFYING_INTERIOR);
        g.fillOval(
            x + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            y + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1));
        g.setColor(new Color(139, 69, 19));
        g.drawOval(
            x + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            y + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1));
        g.fillPolygon(xp, yp, xp.length);
      }
    }
  }

  public interface Listener {
    default void deleteRequested(Event event) {
      // no-op implementation
    }

    default void doubleClicked(Event event) {
      // no-op implementation
    }

    default void renameRequested(Event event) {
      // no-op implementation
    }

    JPopupMenu menuRequested(Event event);

    default void moveRequested(Event event, AddTool dragged, AddTool target) {
      // no-op implementation
    }

    default void selectionChanged(Event event) {
      // no-op implementation
    }
  }

  public static class Event {
    private final TreePath path;

    public Event(TreePath p) {
      path = p;
    }

    public TreePath getTreePath() {
      return path;
    }

    public Object getTarget() {
      return path == null ? null : path.getLastPathComponent();
    }
  }
}
