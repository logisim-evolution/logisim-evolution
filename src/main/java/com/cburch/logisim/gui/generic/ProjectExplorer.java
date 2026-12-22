/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.generic;

import com.cburch.contracts.BaseMouseListenerContract;
import com.cburch.contracts.BaseTreeModelListenerContract;
import com.cburch.logisim.Main;
import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.SubcircuitFactory;
import com.cburch.logisim.comp.ComponentDrawContext;
import com.cburch.logisim.gui.icons.TreeIcon;
import com.cburch.logisim.gui.main.Canvas;
import com.cburch.logisim.prefs.AppPreferences;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.proj.ProjectEvent;
import com.cburch.logisim.proj.ProjectListener;
import com.cburch.logisim.tools.AddTool;
import com.cburch.logisim.tools.Tool;
import com.cburch.logisim.util.ColorUtil;
import com.cburch.logisim.util.FontUtil;
import com.cburch.logisim.util.LocaleListener;
import com.cburch.logisim.util.LocaleManager;
import com.cburch.logisim.util.StringUtil;
import com.cburch.logisim.vhdl.base.VhdlContent;
import com.cburch.logisim.vhdl.base.VhdlEntity;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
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
import javax.swing.Icon;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultTreeCellRenderer;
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
    super();
    this.proj = proj;

    setModel(new ProjectExplorerModel(proj, this, showMouseTools));
    getModel().addTreeModelListener(myListener);
    setRootVisible(true);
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

    proj.addProjectListener(myListener);
    AppPreferences.GATE_SHAPE.addPropertyChangeListener(myListener);
    AppPreferences.COMPONENT_ICON_COLOR.addPropertyChangeListener(myListener);
    AppPreferences.UI_ANTIALIASING.addPropertyChangeListener(myListener);
    LocaleManager.addLocaleListener(this);
    DefaultTreeCellRenderer renderer = (DefaultTreeCellRenderer) getCellRenderer();
    renderer.setClosedIcon(new TreeIcon(true));
    renderer.setOpenIcon(new TreeIcon(false));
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

  /**
   * Shows only the elements matching filter texts, Matching is done on component and library names,
   * and is case insensitive. Filter treats each word separately so word order does not matter
   * as long as all words are present in the subject (i.e. "foo bar" and "bar foo" would both match
   * the "foo and bar" name). Empty text disables filtering and and brings the whole tree back
   * along with the expansion state it had before filtering started.
   */
  public void setFilterText(String text) {
    final var model = (ProjectExplorerModel) getModel();
    if (!model.isFiltering()) unfilteredExpandedPaths = getExpandedPaths();

    model.setFilter(text);

    if (model.isFiltering()) {
      expandAllRows();
    } else if (unfilteredExpandedPaths != null) {
      for (final var path : unfilteredExpandedPaths) {
        expandPath(path);
      }
      unfilteredExpandedPaths = null;
    }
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

  private void expandAllRows() {
    // Row count grows as rows get expanded, so this walks down the whole (filtered) tree.
    for (var row = 0; row < getRowCount(); row++) {
      expandRow(row);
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
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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

  private class MyCellRenderer extends DefaultTreeCellRenderer {

    private static final long serialVersionUID = 1L;

    @Override
    public java.awt.Component getTreeCellRendererComponent(
        JTree tree,
        Object value,
        boolean selected,
        boolean expanded,
        boolean leaf,
        int row,
        boolean hasFocus) {
      java.awt.Component ret = super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
      final var plainFont = AppPreferences.getScaledFont(ret.getFont());
      ret.setFont(plainFont);
      if (ret instanceof JComponent comp) {
        comp.setToolTipText(null);
        if (comp instanceof JLabel label) {
          if (value instanceof ProjectExplorerToolNode toolNode) {
            final var tool = toolNode.getValue();
            var viewed = false;
            if (tool instanceof AddTool && proj != null && proj.getFrame() != null) {
              Circuit circ = null;
              VhdlContent vhdl = null;
              final var fact = ((AddTool) tool).getFactory(false);
              if (fact instanceof SubcircuitFactory sub) {
                circ = sub.getSubcircuit();
              } else if (fact instanceof VhdlEntity vhdlEntity) {
                vhdl = vhdlEntity.getContent();
              }
              viewed =
                  (proj.getFrame().getHdlEditorView() == null)
                      ? (circ != null && circ == proj.getCurrentCircuit())
                      : (vhdl != null && vhdl == proj.getFrame().getHdlEditorView());
            }
            final var font = viewed ? new Font(plainFont.getFontName(), Font.BOLD, plainFont.getSize()) : plainFont;
            label.setFont(font);
            label.setText(
                highlightFilterMatches(
                    viewed ? tool.getDisplayName() + " " + FontUtil.getDisplayableString(font, CURRENT_VIEW_SUFFIX_UNICODE, CURRENT_VIEW_SUFFIX) : tool.getDisplayName(), selected));
            label.setIcon(new ToolIcon(tool));
            label.setToolTipText(tool.getDescription());

            if (viewed) {
              label.setForeground(ColorUtil.getThemeAccentColor());
            } else {
              label.setForeground(selected ? getTextSelectionColor() : getTextNonSelectionColor());
            }
          } else if (value instanceof ProjectExplorerLibraryNode libNode) {
            final var lib = libNode.getValue();
            var text = "";
            if (lib.isDirty()) {
              text = FontUtil.getDisplayableString(plainFont, Main.DIRTY_MARKER_UNICODE, Main.DIRTY_MARKER) + " ";
            }
            text += lib.getDisplayName();

            label.setText(highlightFilterMatches(text, selected));
          }
        }
      }
      return ret;
    }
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
        if (path != null && listener != null) {
          listener.doubleClicked(new Event(path));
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
      // Tree struct change collapses the tree but while filtering the change
      // is expected so we enforce tree expansion to keep all matches visible.
      if (((ProjectExplorerModel) getModel()).isFiltering()) {
        SwingUtilities.invokeLater(ProjectExplorer.this::expandAllRows);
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
      return path != null && path.getLastPathComponent() instanceof ProjectExplorerToolNode;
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
      g.setColor(new Color(AppPreferences.COMPONENT_ICON_COLOR.get()));
      final var gfxIcon = g.create();
      if (gfxIcon instanceof java.awt.Graphics2D g2d && AppPreferences.UI_ANTIALIASING.getBoolean()) {
        g2d.setRenderingHint(
            java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(
            java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
      }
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
        final var magFill = ColorUtil.getMagnifyingInterior(ProjectExplorer.this);
        final var magBorder = ColorUtil.getThemeAccentColor();

        final var gfxMag = g.create();
        if (gfxMag instanceof java.awt.Graphics2D g2d && AppPreferences.UI_ANTIALIASING.getBoolean()) {
          g2d.setRenderingHint(
              java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
          g2d.setRenderingHint(
              java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
        }
        gfxMag.setColor(magFill);
        gfxMag.fillOval(
            x + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            y + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1));
        gfxMag.setColor(magBorder);
        gfxMag.drawOval(
            x + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            y + AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 2),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1),
            AppPreferences.getScaled(AppPreferences.BOX_SIZE >> 1));
        gfxMag.fillPolygon(xp, yp, xp.length);
        gfxMag.dispose();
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
