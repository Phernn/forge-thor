package forge.deck;

import com.badlogic.gdx.utils.Align;

import forge.Forge;
import forge.Graphics;
import forge.assets.FSkinColor;
import forge.assets.FSkinColor.Colors;
import forge.assets.FSkinFont;
import forge.assets.FSkinTexture;
import forge.card.CardRenderer;
import forge.card.CardRenderer.CardStackPosition;
import forge.deck.FDeckEditor.CardManagerPage;
import forge.deck.FDeckEditor.CatalogPage;
import forge.deck.FDeckEditor.DeckSectionPage;
import forge.item.PaperCard;
import forge.toolbox.FCardPanel;
import forge.toolbox.FContainer;
import forge.toolbox.FLabel;
import forge.util.Utils;

/**
 * The second (bottom) display of a dual-screen device while a deck is edited on the main display: the card selected
 * there, how many copies of it are in the deck and in the sideboard, and big buttons to add or remove one copy.
 * <p>
 * The card stays here after its last copy was removed (the list on the main display then selects another card), so
 * a removal can be undone with the add button; it changes when another card is selected on the main display.
 */
final class FDeckEditorSecondPanel extends FContainer {
    private static final float PADDING = Utils.scale(8);
    private static final float HEADER_HEIGHT = Math.round(Utils.AVG_FINGER_HEIGHT * 0.9f);
    private static final float BUTTON_SIZE = Math.round(Utils.AVG_FINGER_HEIGHT * 1.5f);
    private static final FSkinFont TITLE_FONT = FSkinFont.get(16);
    private static final FSkinFont NAME_FONT = FSkinFont.get(18);
    private static final FSkinFont ROW_FONT = FSkinFont.get(14);
    private static final FSkinFont COUNT_FONT = FSkinFont.get(26);
    private static final FSkinFont BUTTON_FONT = FSkinFont.get(26);
    private static final FSkinFont HINT_FONT = FSkinFont.get(12);
    private static final long OWN_CHANGE_MILLIS = 500; //a selection change this soon after a button is the list reacting to it

    private final FDeckEditor editor;
    private final FLabel btnDeckRemove, btnDeckAdd, btnSideRemove, btnSideAdd;

    private PaperCard card; //the card shown here
    private PaperCard lastSelection; //what was selected on the main display when last looked at
    private long lastOwnChange;

    //what the buttons act on right now, worked out by update()
    private CardManagerPage sourcePage;
    private DeckSectionPage deckPage, sidePage;
    private boolean canDeckAdd, canDeckRemove, canSideAdd, canSideRemove, showSideRow, showSideButtons;
    private float rowsLeft, deckRowTop, sideRowTop, buttonHeight;

    FDeckEditorSecondPanel(FDeckEditor editor0) {
        editor = editor0;
        btnDeckRemove = add(new FLabel.ButtonBuilder().text("-").font(BUTTON_FONT).command(e -> removeFromDeck()).build());
        btnDeckAdd = add(new FLabel.ButtonBuilder().text("+").font(BUTTON_FONT).command(e -> addToDeck()).build());
        btnSideRemove = add(new FLabel.ButtonBuilder().text("-").font(BUTTON_FONT).command(e -> removeFromSideboard()).build());
        btnSideAdd = add(new FLabel.ButtonBuilder().text("+").font(BUTTON_FONT).command(e -> addToSideboard()).build());
    }

    /** Adds one copy of the shown card to the deck (also the controller's X button); false if that is not possible. */
    boolean addToDeck() {
        update();
        if (!canDeckAdd) {
            return false;
        }
        lastOwnChange = System.currentTimeMillis();
        sourcePage.moveCard(card, deckPage);
        return true;
    }

    private void removeFromDeck() {
        update();
        if (canDeckRemove) {
            lastOwnChange = System.currentTimeMillis();
            deckPage.ejectCard(card);
        }
    }

    private void addToSideboard() {
        update();
        if (canSideAdd) {
            lastOwnChange = System.currentTimeMillis();
            sourcePage.moveCard(card, sidePage);
        }
    }

    private void removeFromSideboard() {
        update();
        if (canSideRemove) {
            lastOwnChange = System.currentTimeMillis();
            sidePage.ejectCard(card);
        }
    }

    //follows the selection on the main display and works out what can be done with the shown card
    private void update() {
        PaperCard selection = null;
        if (editor.getSelectedPage() instanceof CardManagerPage) {
            selection = ((CardManagerPage) editor.getSelectedPage()).cardManager.getSelectedItem();
        }
        if (selection != lastSelection) {
            lastSelection = selection;
            boolean ownChange = System.currentTimeMillis() - lastOwnChange < OWN_CHANGE_MILLIS;
            if (selection != null && (card == null || !ownChange)) {
                card = selection;
            }
        }

        canDeckAdd = canDeckRemove = canSideAdd = canSideRemove = showSideRow = showSideButtons = false;
        sourcePage = editor.getCardSourcePage();
        deckPage = null;
        sidePage = editor.getSideboardPage();
        if (card != null && editor.getDeck() != null) {
            DeckSection section = DeckSection.matchingSection(card);
            deckPage = editor.getPageForSection(section);
            if (deckPage != null && isPlainSection(section)) {
                canDeckRemove = deckPage.cardManager.getItemCount(card) > 0;
                if (sourcePage != null && sourcePage != deckPage) {
                    canDeckAdd = editor.getMaxMovable(card, sourcePage, deckPage) > 0 && !needsCommanderChoice(card);
                }
            }
            if (sidePage != null && sidePage != deckPage && (editor.isLimitedEditor() || section == DeckSection.Main)) {
                showSideRow = true;
                if (sourcePage != null && sourcePage != sidePage) { //in a draft or sealed deck the sideboard is the pool itself
                    showSideButtons = true;
                    canSideRemove = sidePage.cardManager.getItemCount(card) > 0;
                    canSideAdd = editor.getMaxMovable(card, sourcePage, sidePage) > 0 && !needsCommanderChoice(card);
                }
            }
        }
        btnDeckRemove.setEnabled(canDeckRemove);
        btnDeckAdd.setEnabled(canDeckAdd);
        btnSideRemove.setEnabled(canSideRemove);
        btnSideAdd.setEnabled(canSideAdd);
        boolean hasCard = card != null && deckPage != null;
        btnDeckRemove.setVisible(hasCard);
        btnDeckAdd.setVisible(hasCard);
        btnSideRemove.setVisible(hasCard && showSideButtons);
        btnSideAdd.setVisible(hasCard && showSideButtons);
    }

    //sections a card simply goes in and out of; a commander or avatar is chosen on the main display
    private static boolean isPlainSection(DeckSection section) {
        switch (section) {
            case Main:
            case Planes:
            case Schemes:
            case Attractions:
            case Contraptions:
            case Stickers:
            case Sideboard:
                return true;
            default:
                return false;
        }
    }

    //a commander deck without a commander, or a card that could only be a partner: decided on the main display
    private boolean needsCommanderChoice(PaperCard card0) {
        if (sourcePage instanceof CatalogPage) {
            CatalogPage catalog = (CatalogPage) sourcePage;
            return catalog.needsCommander() || catalog.canOnlyBePartnerCommander(card0);
        }
        return false;
    }

    private static int count(DeckSectionPage page, PaperCard card0) {
        return page == null ? 0 : page.cardManager.getItemCount(card0);
    }

    private float footerHeight() {
        return Math.round(HINT_FONT.getLineHeight() * 2.2f);
    }

    @Override
    protected void doLayout(float width, float height) {
        //the card on the left, as tall as fits; the name and the two rows of buttons to its right
        float cardHeight = height - HEADER_HEIGHT - footerHeight() - 2 * PADDING;
        float cardWidth = Math.min(cardHeight / FCardPanel.ASPECT_RATIO, width * 0.45f);
        rowsLeft = PADDING + cardWidth + 2 * PADDING;

        //two lines for the name, then the two rows share what is left above the hint
        float labelHeight = ROW_FONT.getLineHeight();
        float rowsTop = HEADER_HEIGHT + PADDING + nameHeight() + PADDING;
        float rowSpace = (height - footerHeight() - PADDING - rowsTop - PADDING) / 2;
        buttonHeight = Math.max(labelHeight, Math.min(BUTTON_SIZE, rowSpace - labelHeight - PADDING));
        deckRowTop = rowsTop;
        sideRowTop = rowsTop + rowSpace + PADDING;

        float removeX = rowsLeft;
        float addX = width - PADDING - BUTTON_SIZE;
        float y = deckRowTop + labelHeight + PADDING / 2;
        btnDeckRemove.setBounds(removeX, y, BUTTON_SIZE, buttonHeight);
        btnDeckAdd.setBounds(addX, y, BUTTON_SIZE, buttonHeight);
        y = sideRowTop + labelHeight + PADDING / 2;
        btnSideRemove.setBounds(removeX, y, BUTTON_SIZE, buttonHeight);
        btnSideAdd.setBounds(addX, y, BUTTON_SIZE, buttonHeight);
    }

    private static float nameHeight() {
        return NAME_FONT.getLineHeight() * 2;
    }

    @Override
    protected void drawBackground(Graphics g) {
        update();
        float w = getWidth(), h = getHeight();
        FSkinColor text = FSkinColor.get(Colors.CLR_TEXT);
        FSkinColor bar = FSkinColor.get(Colors.CLR_THEME2);
        g.drawImage(FSkinTexture.BG_TEXTURE, 0, 0, w, h);

        //deck name and size
        g.fillRect(bar, 0, 0, w, HEADER_HEIGHT);
        Deck deck = editor.getDeck();
        if (deck != null) {
            String title = deck.getName() + "   " + sectionName(DeckSection.Main) + " " + deck.getMain().countAll();
            if (sidePage != null && deck.get(DeckSection.Sideboard) != null) {
                title += "   " + sectionName(DeckSection.Sideboard) + " " + deck.get(DeckSection.Sideboard).countAll();
            }
            g.drawText(title, TITLE_FONT, text, PADDING, 0, w - 2 * PADDING, HEADER_HEIGHT, false, Align.center, true);
        }

        float footerTop = h - footerHeight();
        g.fillRect(bar, 0, footerTop, w, h - footerTop);
        g.drawText(hint(), HINT_FONT, text, PADDING, footerTop, w - 2 * PADDING, h - footerTop, false, Align.center, true);

        float areaTop = HEADER_HEIGHT + PADDING;
        float areaHeight = footerTop - PADDING - areaTop;
        if (card == null || deckPage == null) {
            g.drawText("Select a card on the top screen", NAME_FONT, text, PADDING, areaTop, w - 2 * PADDING, areaHeight, true, Align.center, true);
            return;
        }

        float cardWidth = rowsLeft - 3 * PADDING;
        float cardHeight = Math.min(areaHeight, cardWidth * FCardPanel.ASPECT_RATIO);
        CardRenderer.drawCard(g, card, PADDING, areaTop + (areaHeight - cardHeight) / 2, cardWidth, cardHeight, CardStackPosition.Top);

        float rowsWidth = w - PADDING - rowsLeft;
        g.drawText(card.getName(), NAME_FONT, text, rowsLeft, areaTop, rowsWidth, nameHeight(), true, Align.left, true);
        drawRow(g, sectionName(deckPage.deckSection), count(deckPage, card), deckRowTop, rowsWidth, text);
        if (showSideRow) {
            drawRow(g, sectionName(DeckSection.Sideboard), count(sidePage, card), sideRowTop, rowsWidth, text);
        }
    }

    //the name of a deck section over its row, and the number of copies between the - and + buttons
    private void drawRow(Graphics g, String name, int copies, float top, float width, FSkinColor text) {
        float labelHeight = ROW_FONT.getLineHeight();
        g.drawText(name, ROW_FONT, text, rowsLeft, top, width, labelHeight, false, Align.left, true);
        g.drawText(String.valueOf(copies), COUNT_FONT, text, rowsLeft + BUTTON_SIZE, top + labelHeight + PADDING / 2,
                width - 2 * BUTTON_SIZE, buttonHeight, false, Align.center, true);
    }

    private static String sectionName(DeckSection section) {
        return section.getLocalizedShortName();
    }

    private String hint() {
        if (card == null) {
            return "";
        }
        if (!Forge.hasGamepad()) {
            return "Tap + or - to add or remove a copy";
        }
        return "X: add a copy to the deck      A: add or remove on the top screen";
    }
}
