package forge.screens.match.views;

import forge.Graphics;
import forge.screens.match.MatchScreen;
import forge.toolbox.FDisplayObject;
import forge.toolbox.FScrollPane;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public abstract class VDisplayArea extends FScrollPane {
    private FDisplayObject selectedChild;
    private int selectedIndex = -1;
    public VDisplayArea() {
        setVisible(false); //hide by default
    }
    @Override
    protected void drawBackground(Graphics g) {
        //compact zone tabs: the zone opens over the battlefield, so it paints its own backing above the field's cards
        if (VPlayerPanel.isZoneOverlay()) {
            //only as wide as the cards themselves, so the battlefield background stays visible around them
            float left = Float.MAX_VALUE, right = 0;
            for (FDisplayObject child : getChildren()) { left = Math.min(left, child.getLeft()); right = Math.max(right, child.getRight()); }
            left = Math.max(0, left);
            right = Math.min(right, getWidth());
            if (right <= left) { left = 0; right = getWidth(); } //empty zone: the whole (one card wide) box
            VPlayerPanel.fillOverlayZone(g, left, right - left, getHeight());
        }
    }

    /**
     * Keeps controller selection valid after the cards changed: follows the selected card to its new position, or,
     * when it left this area (played, discarded...), moves the highlight to the card that took its place.
     */
    protected void syncControllerSelection() {
        if (selectedChild == null) {
            return;
        }
        int index = indexOfChild(this, selectedChild);
        if (index >= 0) {
            selectedIndex = index;
            return;
        }
        boolean active = selectedChild.isHovered();
        selectedChild.setHovered(false);
        selectedChild = null;
        if (!active || getChildCount() == 0) {
            selectedIndex = -1;
            if (active) {
                MatchScreen.nullPotentialListener();
            }
            return;
        }
        selectedIndex = Math.min(Math.max(selectedIndex, 0), getChildCount() - 1);
        selectedChild = getChildAt(selectedIndex);
        selectedChild.setHovered(true);
        MatchScreen.setPotentialListener(Arrays.asList(selectedChild));
    }

    static int indexOfChild(FScrollPane area, FDisplayObject child) {
        for (int i = 0; i < area.getChildCount(); i++) {
            if (area.getChildAt(i) == child) {
                return i;
            }
        }
        return -1;
    }

    public abstract int getCount();
    public abstract void update();
    public void setNextSelected(int val) {
        moveSelection(val);
    }
    public void setPreviousSelected(int val) {
        moveSelection(-val);
    }

    /**
     * Moves the controller highlight by {@code delta} cards in the order they appear on screen (top to bottom, then
     * left to right). Steps by position rather than child index: the child list can end up in a different order
     * than the cards are drawn in, and then the highlight jumped over cards.
     */
    private void moveSelection(int delta) {
        if (getChildCount() < 1) {
            selectedIndex = -1;
            return;
        }
        refreshSelectedChild();
        List<FDisplayObject> order = new ArrayList<>();
        for (FDisplayObject child : getChildren()) {
            order.add(child);
        }
        order.sort(Comparator.comparingDouble(FDisplayObject::getTop).thenComparingDouble(FDisplayObject::getLeft));
        int pos = selectedChild == null ? -1 : order.indexOf(selectedChild);
        int target;
        if (pos < 0) {
            if (delta < 0) {
                return; //nothing highlighted yet: only moving forward starts at the first card
            }
            target = 0;
        } else {
            target = pos + delta;
            if (target < 0 || target >= order.size()) {
                return; //at the end: stay on the current card
            }
        }
        FDisplayObject next = order.get(target);
        if (selectedChild != null && selectedChild != next) {
            selectedChild.setHovered(false);
        }
        selectedChild = next;
        selectedIndex = indexOfChild(this, next);
        next.setHovered(true);
        scrollIntoView(next);
        MatchScreen.setPotentialListener(Arrays.asList(next));
    }
    /** Debug (test tools): the controller index and the cards in child order with their x positions. */
    public String describeSelection() {
        StringBuilder sb = new StringBuilder("index=").append(selectedIndex).append(" [");
        for (int i = 0; i < getChildCount(); i++) {
            FDisplayObject c = getChildAt(i);
            sb.append(c instanceof VCardDisplayArea.CardAreaPanel p ? p.getCard().toString() : c.getClass().getSimpleName())
                    .append('@').append((int) c.getLeft()).append(c == selectedChild ? "*" : "").append(", ");
        }
        return sb.append(']').toString();
    }

    /** Highlights the current card for controller navigation (the first one if none was selected yet). */
    public void selectCurrent() {
        if (selectedChild != null && selectedIndex >= 0 && selectedIndex < getChildCount() && getChildAt(selectedIndex) == selectedChild) {
            selectedChild.setHovered(true);
            scrollIntoView(selectedChild);
            MatchScreen.setPotentialListener(Arrays.asList(selectedChild));
        } else {
            selectedIndex = -1;
            selectedChild = null;
            setNextSelected(1);
        }
    }

    /** Whether the controller highlight is on the first card (or nothing is highlighted). */
    public boolean isSelectionAtStart() {
        return selectedIndex <= 0;
    }

    /** Removes the controller highlight. */
    public void unselectCurrent() {
        if (selectedChild != null) {
            selectedChild.setHovered(false);
            MatchScreen.nullPotentialListener();
        }
    }

    //a display that builds new panels on refresh drops the selected one, so switch to the same card's new panel
    private void refreshSelectedChild() {
        if (!(selectedChild instanceof VCardDisplayArea.CardAreaPanel selected)) { return; }
        for (FDisplayObject child : getChildren()) {
            if (child instanceof VCardDisplayArea.CardAreaPanel panel && panel.getCard().getId() == selected.getCard().getId()) {
                if (panel != selected) {
                    selected.setHovered(false);
                    selectedChild = panel;
                    panel.setHovered(true);
                    MatchScreen.setPotentialListener(Arrays.asList(panel));
                }
                return;
            }
        }
    }
    public void tapChild() {
        refreshSelectedChild();
        if (selectedChild instanceof VCardDisplayArea.CardAreaPanel panel)
            panel.controllerTap();
        else if (selectedChild instanceof VManaPool.ManaLabel)
            ((VManaPool.ManaLabel) selectedChild).activate();
    }
    public void showZoom() {
        refreshSelectedChild();
        if (selectedChild instanceof VCardDisplayArea.CardAreaPanel panel)
            panel.showZoom();
    }
}
