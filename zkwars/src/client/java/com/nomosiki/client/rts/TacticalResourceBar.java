package com.nomosiki.client.rts;

import com.nomosiki.client.match.MatchClient;
import com.nomosiki.network.match.payload.s2c.MatchHudPayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Match authority, points, population and the clock. Hidden outside a running match. */
public final class TacticalResourceBar {
	private TacticalResourceBar() {
	}

	public static void render(GuiGraphics graphics, Font font, int screenWidth) {
		if (!TacticalChrome.matchRunning()) {
			return;
		}
		MatchHudPayload hud = MatchClient.last();
		int enemyPoints = Math.max(0, hud.totalPoints() - hud.ownPoints());
		int width = TacticalChrome.plaqueWidth(screenWidth);
		drawPlaque(
			graphics,
			font,
			TacticalChrome.plaqueLeft(screenWidth, 0),
			width,
			TacticalFrame.ICON_AUTHORITY,
			Integer.toString(hud.authority()),
			"+" + hud.income(),
			TacticalFrame.INCOME
		);
		drawPlaque(
			graphics,
			font,
			TacticalChrome.plaqueLeft(screenWidth, 1),
			width,
			TacticalFrame.ICON_POINTS,
			Integer.toString(hud.ownPoints()),
			"| " + enemyPoints,
			TacticalFrame.ENEMY
		);
		drawPlaque(
			graphics,
			font,
			TacticalChrome.plaqueLeft(screenWidth, 2),
			width,
			TacticalFrame.ICON_POP,
			hud.pop() + "/" + hud.popCap(),
			"",
			TacticalFrame.TEXT
		);
		drawClock(graphics, font, screenWidth, hud.remainingSeconds());
	}

	public static List<Component> tooltip(int screenWidth, int mouseX, int mouseY) {
		if (!TacticalChrome.matchRunning()) {
			return List.of();
		}
		MatchHudPayload hud = MatchClient.last();
		int width = TacticalChrome.plaqueWidth(screenWidth);
		if (hit(mouseX, mouseY, TacticalChrome.plaqueLeft(screenWidth, 0), width)) {
			return List.of(Component.translatable("hud.nomosiki.match.authority", hud.authority(), hud.income()));
		}
		if (hit(mouseX, mouseY, TacticalChrome.plaqueLeft(screenWidth, 1), width)) {
			int enemyPoints = Math.max(0, hud.totalPoints() - hud.ownPoints());
			return List.of(Component.translatable("hud.nomosiki.match.points_split", hud.ownPoints(), enemyPoints));
		}
		if (hit(mouseX, mouseY, TacticalChrome.plaqueLeft(screenWidth, 2), width)) {
			return List.of(Component.translatable("hud.nomosiki.match.pop", hud.pop(), hud.popCap()));
		}
		if (mouseX >= TacticalChrome.clockLeft(screenWidth)
			&& mouseX < TacticalChrome.clockLeft(screenWidth) + TacticalChrome.CLOCK_W
			&& mouseY >= TacticalChrome.clockY()
			&& mouseY < TacticalChrome.clockY() + TacticalChrome.CLOCK_H) {
			int min = hud.remainingSeconds() / 60;
			int sec = hud.remainingSeconds() % 60;
			return List.of(Component.translatable("hud.nomosiki.match.timer", String.format("%d:%02d", min, sec)));
		}
		return List.of();
	}

	private static void drawPlaque(
		GuiGraphics graphics,
		Font font,
		int x,
		int width,
		ResourceLocation icon,
		String primary,
		String extra,
		int extraColor
	) {
		int y = TacticalChrome.PLAQUE_Y;
		TacticalFrame.draw(graphics, x, y, width, TacticalChrome.PLAQUE_H);
		graphics.blit(icon, x + 6, y + 4, 0, 0, 16, 16, 16, 16);
		int textX = x + 24;
		int textY = y + (TacticalChrome.PLAQUE_H - 8) / 2;
		int limit = Math.max(8, width - 30);
		String shown = font.plainSubstrByWidth(primary, limit);
		graphics.drawString(font, shown, textX, textY, TacticalFrame.TEXT, false);
		if (!extra.isEmpty()) {
			int extraX = textX + font.width(shown) + 3;
			int room = x + width - 6 - extraX;
			if (room > 6) {
				graphics.drawString(font, font.plainSubstrByWidth(extra, room), extraX, textY, extraColor, false);
			}
		}
	}

	private static void drawClock(GuiGraphics graphics, Font font, int screenWidth, int remainingSeconds) {
		int x = TacticalChrome.clockLeft(screenWidth);
		int y = TacticalChrome.clockY();
		TacticalFrame.draw(graphics, x, y, TacticalChrome.CLOCK_W, TacticalChrome.CLOCK_H);
		int min = remainingSeconds / 60;
		int sec = remainingSeconds % 60;
		String text = String.format("%d:%02d", min, sec);
		int textX = x + (TacticalChrome.CLOCK_W - font.width(text)) / 2;
		int textY = y + (TacticalChrome.CLOCK_H - 8) / 2;
		graphics.drawString(font, text, textX, textY, TacticalFrame.GOLD_HI, false);
	}

	private static boolean hit(int mouseX, int mouseY, int x, int width) {
		return mouseX >= x && mouseX < x + width
			&& mouseY >= TacticalChrome.PLAQUE_Y
			&& mouseY < TacticalChrome.PLAQUE_Y + TacticalChrome.PLAQUE_H;
	}
}
