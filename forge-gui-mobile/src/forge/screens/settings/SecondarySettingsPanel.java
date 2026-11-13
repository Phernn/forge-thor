package forge.screens.settings;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.utils.Align;

import forge.Forge;
import forge.Graphics;
import forge.SecondaryDisplay;
import forge.assets.FSkinColor;
import forge.assets.FSkinColor.Colors;
import forge.assets.FSkinFont;
import forge.assets.FSkinTexture;
import forge.screens.settings.SettingsPage.CustomSelectSetting;
import forge.screens.settings.SettingsPage.Setting;
import forge.toolbox.ControllerFocus;
import forge.toolbox.FContainer;
import forge.toolbox.FDisplayObject;
import forge.toolbox.FLabel;
import forge.toolbox.FScrollPane;
import forge.util.Utils;

/**
 * The settings on the second (bottom) display of a dual-screen device, shown while the main menu or a lobby screen is
 * on the main display. Same settings as {@link SettingsPage}, laid out for touch and for the controller:
 * one group at a time (L1 / R1), big rows, and a setting with a list of values is chosen in place instead of on
 * another screen. SELECT moves the controller here and back (see Forge.dispatchControllerKey).
 */
public final class SecondarySettingsPanel extends FContainer implements SecondaryDisplay.ControllerTarget {
    private static final float HEADER_HEIGHT = Math.round(Utils.AVG_FINGER_HEIGHT * 1.1f);
    private static final float OPTION_HEIGHT = Math.round(Utils.AVG_FINGER_HEIGHT * 1.1f);
    private static final float PADDING = Utils.scale(6);
    private static final int PAGE_ROWS = 5; //rows L2 / R2 jump
    private static final FSkinFont TITLE_FONT = FSkinFont.get(16);
    private static final FSkinFont ROW_FONT = FSkinFont.get(14);
    private static final FSkinFont HINT_FONT = FSkinFont.get(12);

    private static SecondarySettingsPanel instance;
    private static boolean failed;

    /** The panel, created on first use; null if the settings could not be built. */
    public static SecondarySettingsPanel get() {
        if (instance == null && !failed) {
            try {
                instance = new SecondarySettingsPanel(SettingsScreen.getSharedSettingsPage(), SettingsScreen.getSharedFilesPage());
            } catch (Exception e) {
                failed = true; //the idle panel is shown instead
                e.printStackTrace();
            }
        }
        return instance;
    }

    /**
     * Called by a setting with a list of values when it is selected: if that happened on this panel, the values are
     * listed here and true is returned; otherwise (selected on the main display) false.
     */
    static boolean showPickerFor(CustomSelectSetting setting) {
        if (instance == null || instance.activating != setting) {
            return false;
        }
        instance.openPicker(setting);
        return true;
    }

    private final SettingsPage page;
    private final FilesPage filesPage; //shown as one more group after the groups of settings
    private final FLabel btnPrev, btnNext;
    private final RowList list = add(new RowList());
    private final List<Row> rows = new ArrayList<>();
    private int group;
    private int index;
    private boolean focus;
    private Setting activating; //the setting whose select() is running because of this panel
    private CustomSelectSetting picker; //the setting whose values are listed instead of the settings, or null
    private int indexBeforePicker;

    private SecondarySettingsPanel(SettingsPage page0, FilesPage filesPage0) {
        page = page0;
        filesPage = filesPage0;
        btnPrev = add(new FLabel.ButtonBuilder().text("Prev").font(TITLE_FONT).command(e -> {
            if (picker != null) {
                closePicker();
            } else {
                changeGroup(-1);
            }
        }).build());
        btnNext = add(new FLabel.ButtonBuilder().text("Next").font(TITLE_FONT).command(e -> changeGroup(1)).build());
        showGroup(0);
    }

    private int groupCount() {
        return page.getGroupNames().size() + 1;
    }

    private boolean isFilesGroup(int group0) {
        return group0 == page.getGroupNames().size();
    }

    private void changeGroup(int delta) {
        int count = groupCount();
        if (picker != null || count == 0) {
            return;
        }
        showGroup((group + delta + count) % count);
    }

    private void showGroup(int group0) {
        group = group0;
        rows.clear();
        list.clear();
        if (isFilesGroup(group)) {
            //backup, downloads and storage locations: the sections of the Files page, one under the other
            List<String> sections = filesPage.getGroupNames();
            for (int i = 0; i < sections.size(); i++) {
                List<FilesPage.FilesItem> items = filesPage.getGroupItems(i);
                if (items.isEmpty()) {
                    continue;
                }
                rows.add(list.add(new SectionRow(sections.get(i))));
                for (FilesPage.FilesItem item : items) {
                    rows.add(list.add(new FilesRow(item)));
                }
            }
        } else {
            for (Setting setting : page.getGroupItems(group)) {
                rows.add(list.add(new SettingRow(setting)));
            }
        }
        index = firstSelectable();
        refreshList();
        list.scrollToTop();
    }

    private void openPicker(CustomSelectSetting setting) {
        picker = setting;
        indexBeforePicker = index;
        rows.clear();
        list.clear();
        String current = setting.getDisplayValue();
        index = 0;
        for (String option : setting.getOptions()) {
            if (option.equals(current)) {
                index = rows.size();
            }
            rows.add(list.add(new OptionRow(option)));
        }
        refreshList();
        if (!rows.isEmpty()) {
            list.scrollIntoView(rows.get(index));
        }
    }

    private void closePicker() {
        if (picker == null) {
            return;
        }
        picker = null;
        int restore = indexBeforePicker;
        showGroup(group);
        index = Math.min(restore, Math.max(0, rows.size() - 1));
        if (!rows.isEmpty()) {
            list.scrollIntoView(rows.get(index));
        }
    }

    private void refreshList() {
        updateHeaderButtons();
        list.revalidate(true);
        revalidate(true);
    }

    private void updateHeaderButtons() {
        boolean pad = Forge.hasGamepad();
        if (picker != null) {
            btnPrev.setText(pad ? "B" : "Back");
            btnNext.setVisible(false);
        } else {
            btnPrev.setText(pad ? "L1" : "Prev");
            btnNext.setText(pad ? "R1" : "Next");
            btnNext.setVisible(true);
        }
    }

    private void activate(Row row) {
        index = rows.indexOf(row);
        row.activate();
    }

    private int firstSelectable() {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).isSelectable()) {
                return i;
            }
        }
        return 0;
    }

    //moves to the row at this index, or the nearest one after it (before it when moving up) that can be selected
    private void moveTo(int index0) {
        if (rows.isEmpty()) {
            return;
        }
        int step = index0 < index ? -1 : 1;
        int i = Math.max(0, Math.min(rows.size() - 1, index0));
        while (i >= 0 && i < rows.size() && !rows.get(i).isSelectable()) {
            i += step;
        }
        if (i < 0 || i >= rows.size()) {
            //nothing selectable further that way: stay, but bring the section title above the first row into view
            if (step < 0) {
                list.scrollToTop();
            }
            return;
        }
        index = i;
        list.scrollIntoView(rows.get(index));
        if (index == firstSelectable()) {
            list.scrollToTop();
        }
    }

    //ControllerTarget
    @Override
    public boolean hasControllerFocus() {
        return focus;
    }

    @Override
    public void setControllerFocus(boolean focus0) {
        focus = focus0;
        if (focus && !rows.isEmpty()) {
            moveTo(index);
        }
    }

    @Override
    public boolean controllerKey(int key) {
        switch (key) {
            case Keys.DPAD_UP:
                moveTo(index - 1);
                return true;
            case Keys.DPAD_DOWN:
                moveTo(index + 1);
                return true;
            case Keys.PAGE_UP: //L2
                moveTo(index - PAGE_ROWS);
                return true;
            case Keys.PAGE_DOWN: //R2
                moveTo(index + PAGE_ROWS);
                return true;
            case Keys.DPAD_LEFT:
            case Keys.BUTTON_L1:
                changeGroup(-1);
                return true;
            case Keys.DPAD_RIGHT:
            case Keys.BUTTON_R1:
                changeGroup(1);
                return true;
            case Keys.BUTTON_A:
                if (index >= 0 && index < rows.size()) {
                    rows.get(index).activate();
                }
                return true;
            case Keys.BUTTON_B:
                if (picker != null) {
                    closePicker();
                    return true;
                }
                return false; //the controller goes back to the main display
            default:
                return false;
        }
    }

    @Override
    public String describeControllerState() {
        StringBuilder sb = new StringBuilder("second-screen settings: ");
        if (picker != null) {
            sb.append("choosing ").append(picker.label);
        } else {
            sb.append("group ").append(group + 1).append('/').append(groupCount()).append(' ').append(title());
        }
        for (int i = 0; i < rows.size(); i++) {
            sb.append('\n').append(i == index ? "* " : "  ").append(rows.get(i).describe());
        }
        return sb.toString();
    }

    private String title() {
        if (picker != null) {
            return picker.label;
        }
        if (groupCount() == 0) {
            return "";
        }
        if (isFilesGroup(group)) {
            return Forge.getLocalizer().getMessage("lblFiles");
        }
        return page.getGroupNames().get(group);
    }

    private String hint() {
        if (!Forge.hasGamepad()) {
            return picker != null ? "Tap a value to choose it" : "Tap a setting to change it";
        }
        if (!focus) {
            return "SELECT: use the controller here";
        }
        if (picker != null) {
            return "D-pad: move      A: choose      B: cancel";
        }
        return "D-pad: move      A: " + (isFilesGroup(group) ? "open" : "change") + "      L1 / R1: group      B: back to the menu";
    }

    @Override
    protected void doLayout(float width, float height) {
        updateHeaderButtons();
        float buttonWidth = HEADER_HEIGHT * 1.8f;
        float buttonHeight = HEADER_HEIGHT - 2 * PADDING;
        btnPrev.setBounds(PADDING, PADDING, buttonWidth, buttonHeight);
        btnNext.setBounds(width - buttonWidth - PADDING, PADDING, buttonWidth, buttonHeight);
        float footerHeight = Math.round(HINT_FONT.getLineHeight() * 2.2f);
        list.setBounds(0, HEADER_HEIGHT, width, height - HEADER_HEIGHT - footerHeight);
    }

    @Override
    protected void drawBackground(Graphics g) {
        float w = getWidth(), h = getHeight();
        g.drawImage(FSkinTexture.BG_TEXTURE, 0, 0, w, h);
        g.fillRect(headerColor(), 0, 0, w, HEADER_HEIGHT);

        String title = title();
        if (picker == null && groupCount() > 1) {
            title += "  (" + (group + 1) + "/" + groupCount() + ")";
        }
        float titleX = btnPrev.getRight() + PADDING;
        g.drawText(title, TITLE_FONT, textColor(), titleX, 0, w - 2 * titleX, HEADER_HEIGHT, false, Align.center, true);

        float footerTop = list.getBottom();
        g.fillRect(headerColor(), 0, footerTop, w, h - footerTop);
        g.drawText(hint(), HINT_FONT, textColor(), PADDING, footerTop, w - 2 * PADDING, h - footerTop, false, Align.center, true);
    }

    @Override
    protected void drawOverlay(Graphics g) {
        float w = getWidth();
        g.drawLine(1, lineColor(), 0, HEADER_HEIGHT, w, HEADER_HEIGHT);
        g.drawLine(1, lineColor(), 0, list.getBottom(), w, list.getBottom());
    }

    //colors are looked up when drawing, so a changed skin shows at once
    private static FSkinColor headerColor() {
        return FSkinColor.get(Colors.CLR_THEME2);
    }
    private static FSkinColor textColor() {
        return FSkinColor.get(Colors.CLR_TEXT);
    }
    private static FSkinColor lineColor() {
        return FSkinColor.get(Colors.CLR_BORDERS);
    }
    private static FSkinColor focusColor() {
        return FSkinColor.get(Colors.CLR_ACTIVE).alphaColor(0.6f);
    }

    private class RowList extends FScrollPane {
        @Override
        protected ScrollBounds layoutAndGetScrollBounds(float visibleWidth, float visibleHeight) {
            float y = 0;
            for (Row row : rows) {
                float rowHeight = row.getPreferredHeight();
                row.setBounds(0, y, visibleWidth, rowHeight);
                y += rowHeight;
            }
            return new ScrollBounds(visibleWidth, y);
        }
    }

    private abstract class Row extends FDisplayObject {
        abstract float getPreferredHeight();
        abstract void activate();
        abstract String describe();
        abstract void drawContent(Graphics g, float x, float y, float w, float h);

        boolean isSelectable() {
            return true;
        }

        boolean isFocused() {
            return focus && Forge.hasGamepad() && index >= 0 && index < rows.size() && rows.get(index) == this;
        }

        @Override
        public boolean tap(float x, float y, int count) {
            if (isSelectable()) {
                SecondarySettingsPanel.this.activate(this);
            }
            return true;
        }

        @Override
        public void draw(Graphics g) {
            float w = getWidth(), h = getHeight();
            boolean focused = isFocused();
            if (focused) {
                g.fillRect(focusColor(), 0, 0, w, h);
            }
            float insets = SettingsScreen.getInsets(w);
            drawContent(g, insets, insets, w - 2 * insets, h - 2 * insets);
            g.drawLine(1, lineColor(), 0, h, w, h);
            if (focused) {
                float ring = Utils.scale(2);
                ControllerFocus.drawRing(g, ring, ring, w - 2 * ring, h - 2 * ring);
            }
        }
    }

    private class SettingRow extends Row {
        private final Setting setting;

        private SettingRow(Setting setting0) {
            setting = setting0;
        }

        @Override
        float getPreferredHeight() {
            return SettingsScreen.SETTING_HEIGHT;
        }

        @Override
        void activate() {
            if (!setting.isEnabled()) {
                return;
            }
            activating = setting;
            try {
                setting.select();
            } finally {
                activating = null;
            }
        }

        @Override
        String describe() {
            return setting.label;
        }

        @Override
        void drawContent(Graphics g, float x, float y, float w, float h) {
            //same arrangement as the list on the settings screen: name and value, the description under them
            float totalHeight = h;
            h = ROW_FONT.getMultiLineBounds(setting.label).height + SettingsScreen.SETTING_PADDING;
            FSkinColor labelColor = setting.isEnabled() ? textColor() : SettingsScreen.DESC_COLOR;
            g.drawText(setting.label, ROW_FONT, labelColor, x, y, w, h, false, Align.left, false);
            setting.drawPrefValue(g, ROW_FONT, labelColor, x, y, w, h);
            h += SettingsScreen.SETTING_PADDING;
            g.drawText(setting.description, SettingsScreen.DESC_FONT, SettingsScreen.DESC_COLOR, x, y + h, w, totalHeight - h + SettingsScreen.getInsets(w), true, Align.left, false);
        }
    }

    /** An item of the Files page: a backup, download or storage location; selecting it opens its dialog on the main display. */
    private class FilesRow extends Row {
        private final FilesPage.FilesItem item;

        private FilesRow(FilesPage.FilesItem item0) {
            item = item0;
        }

        @Override
        float getPreferredHeight() {
            return SettingsScreen.SETTING_HEIGHT;
        }

        @Override
        void activate() {
            item.select();
        }

        @Override
        String describe() {
            return item.label;
        }

        @Override
        void drawContent(Graphics g, float x, float y, float w, float h) {
            float totalHeight = h;
            h = ROW_FONT.getMultiLineBounds(item.label).height + 2 * SettingsScreen.SETTING_PADDING;
            g.drawText(item.label, ROW_FONT, textColor(), x, y, w, h, false, Align.left, false);
            g.drawText(item.description, SettingsScreen.DESC_FONT, SettingsScreen.DESC_COLOR, x, y + h, w, totalHeight - h + SettingsScreen.getInsets(w), true, Align.left, false);
        }
    }

    /** The title of a section inside a group; the controller skips it. */
    private class SectionRow extends Row {
        private final String caption;

        private SectionRow(String caption0) {
            caption = caption0;
        }

        @Override
        boolean isSelectable() {
            return false;
        }

        @Override
        float getPreferredHeight() {
            return Math.round(Utils.AVG_FINGER_HEIGHT * 0.6f);
        }

        @Override
        void activate() {
        }

        @Override
        String describe() {
            return "[" + caption + "]";
        }

        @Override
        public void draw(Graphics g) {
            g.fillRect(headerColor(), 0, 0, getWidth(), getHeight());
            super.draw(g);
        }

        @Override
        void drawContent(Graphics g, float x, float y, float w, float h) {
            g.drawText(caption, ROW_FONT, textColor(), x, 0, w, getHeight(), false, Align.left, true);
        }
    }

    private class OptionRow extends Row {
        private final String option;

        private OptionRow(String option0) {
            option = option0;
        }

        @Override
        float getPreferredHeight() {
            return OPTION_HEIGHT;
        }

        @Override
        void activate() {
            CustomSelectSetting setting = picker;
            if (setting == null) {
                return;
            }
            boolean changed = !option.equals(setting.getDisplayValue());
            closePicker();
            if (changed) {
                setting.valueChanged(option);
            }
        }

        @Override
        String describe() {
            return option;
        }

        @Override
        void drawContent(Graphics g, float x, float y, float w, float h) {
            g.drawText(option, ROW_FONT, textColor(), x, y, w, h, false, Align.left, true);
            float radius = h / 3;
            float cx = x + w - radius;
            float cy = y + h / 2;
            g.drawCircle(Utils.scale(1), SettingsScreen.DESC_COLOR, cx, cy, radius);
            if (picker != null && option.equals(picker.getDisplayValue())) {
                g.fillCircle(textColor(), cx, cy, radius / 2);
            }
        }
    }
}
