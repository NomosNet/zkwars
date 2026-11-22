package com.nomosiki.client.rts;

import com.nomosiki.client.match.MatchClient;
import com.nomosiki.match.MatchPhase;

/**
 * Shared rectangles for the tactical command chrome. Clicks inside these stay on the panels.
 */
public final class TacticalChrome {
	public static final int MARGIN = 8;
	public static final int MAP = 96;
	public static final int FRAME = 8;
	public static final int GAP = 4;
	public static final int INSPECTOR_W = 148;
	public static final int GRID_CELL = 36;
	public static final int GRID_PAD = 6;
	public static final int GRID_COLS = 3;
	public static final int BUTTON = 32;
	public static final int PLAQUE_Y = 6;
	public static final int PLAQUE_H = 24;
	public static final int PLAQUE_W = 92;
	public static final int PLAQUE_GAP = 4;
	public static final int PLAQUE_COUNT = 3;
	public static final int CLOCK_W = 72;
	public static final int CLOCK_H = 28;

	private TacticalChrome() {
	}

	public static int consoleHeight() {
		return MAP + FRAME * 2;
	}

	public static int consoleLeft() {
		return MARGIN;
	}

	public static int consoleTop(int screenHeight) {
		return screenHeight - MARGIN - consoleHeight();
	}

	public static int consoleBottom(int screenHeight) {
		return screenHeight - MARGIN;
	}

	public static int mapLeft() {
		return consoleLeft() + FRAME;
	}

	public static int mapTop(int screenHeight) {
		return consoleTop(screenHeight) + FRAME;
	}

	public static int inspectorLeft(int screenWidth) {
		return mapLeft() + MAP + GAP;
	}

	public static int inspectorTop(int screenHeight) {
		return mapTop(screenHeight);
	}

	public static int inspectorWidth(int screenWidth) {
		int room = leftConsoleWidth(screenWidth) - FRAME - MAP - GAP * 2 - 48;
		return Math.max(64, Math.min(INSPECTOR_W, room));
	}

	public static int cardLeft(int screenWidth) {
		return inspectorLeft(screenWidth) + inspectorWidth(screenWidth) + GAP;
	}

	public static int cardTop(int screenHeight) {
		return mapTop(screenHeight) + Math.max(0, (MAP - SquadCardRenderer.CARD_H) / 2);
	}

	public static int cardWidth(int screenWidth) {
		return Math.max(40, gridLeft(screenWidth) - GAP - cardLeft(screenWidth));
	}

	public static int rosterTop(int screenHeight) {
		return consoleTop(screenHeight) - ClanArmyClientState.ROSTER_H - 2;
	}

	public static int gridWidth() {
		return GRID_PAD * 2 + GRID_COLS * GRID_CELL;
	}

	public static int gridContentHeight(int cells) {
		int rows = Math.max(1, (Math.max(1, cells) + GRID_COLS - 1) / GRID_COLS);
		return GRID_PAD * 2 + rows * GRID_CELL;
	}

	public static int gridPanelHeight(int cells) {
		return Math.max(consoleHeight(), gridContentHeight(cells));
	}

	public static int gridLeft(int screenWidth) {
		return screenWidth - MARGIN - gridWidth();
	}

	public static int leftConsoleWidth(int screenWidth) {
		return Math.max(0, gridLeft(screenWidth) - consoleLeft());
	}

	public static int gridTop(int screenHeight, int cells) {
		int top = consoleBottom(screenHeight) - gridPanelHeight(cells);
		return Math.max(topLimit(), top);
	}

	public static int gridContentTop(int screenHeight, int cells) {
		int slack = Math.max(0, gridPanelHeight(cells) - gridContentHeight(cells));
		return gridTop(screenHeight, cells) + slack / 2;
	}

	public static int plaqueWidth(int screenWidth) {
		int natural = PLAQUE_COUNT * PLAQUE_W + (PLAQUE_COUNT - 1) * PLAQUE_GAP;
		int avail = clockLeft(screenWidth) - GAP - MARGIN;
		if (natural <= avail) {
			return PLAQUE_W;
		}
		int width = (avail - (PLAQUE_COUNT - 1) * PLAQUE_GAP) / PLAQUE_COUNT;
		return Math.max(28, width);
	}

	public static int plaqueLeft(int screenWidth, int index) {
		return MARGIN + index * (plaqueWidth(screenWidth) + PLAQUE_GAP);
	}

	public static int clockLeft(int screenWidth) {
		return (screenWidth - CLOCK_W) / 2;
	}

	public static int clockY() {
		return PLAQUE_Y + (PLAQUE_H - CLOCK_H) / 2;
	}

	public static int hintY() {
		if (!matchRunning()) {
			return 8;
		}
		return clockY() + CLOCK_H + 4;
	}

	public static boolean matchRunning() {
		return MatchClient.last().phase() == MatchPhase.RUNNING.id();
	}

	public static boolean hitTop(int screenWidth, double mouseX, double mouseY) {
		if (!matchRunning()) {
			return false;
		}
		if (contains(mouseX, mouseY, clockLeft(screenWidth), clockY(), CLOCK_W, CLOCK_H)) {
			return true;
		}
		int width = plaqueWidth(screenWidth);
		for (int i = 0; i < PLAQUE_COUNT; i++) {
			if (contains(mouseX, mouseY, plaqueLeft(screenWidth, i), PLAQUE_Y, width, PLAQUE_H)) {
				return true;
			}
		}
		return false;
	}

	public static boolean hitMap(int screenHeight, double mouseX, double mouseY) {
		return contains(mouseX, mouseY, mapLeft(), mapTop(screenHeight), MAP, MAP);
	}

	public static boolean hitLeftConsole(int screenWidth, int screenHeight, double mouseX, double mouseY) {
		return contains(
			mouseX,
			mouseY,
			consoleLeft(),
			consoleTop(screenHeight),
			leftConsoleWidth(screenWidth),
			consoleHeight()
		);
	}

	private static int topLimit() {
		if (!matchRunning()) {
			return 4;
		}
		return clockY() + CLOCK_H + 2;
	}

	private static boolean contains(double mouseX, double mouseY, int x, int y, int w, int h) {
		return w > 0 && h > 0 && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}
}
