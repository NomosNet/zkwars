package com.nomosiki.client.rts;

import com.nomosiki.NomosikiMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Wrought-iron nine-slice for the tactical camera. Menu themes stay on {@code SakuraStyle}.
 */
public final class TacticalFrame {
	public static final int INTERIOR = 0xF0100C08;
	public static final int TEXT = 0xFFE8D7A1;
	public static final int TEXT_MUTED = 0xFFB7AA96;
	public static final int HP = 0xFF5CDB3A;
	public static final int HP_TRACK = 0xFF2A1C12;
	public static final int INCOME = 0xFF7DDE4A;
	public static final int ENEMY = 0xFFE57373;
	public static final int GOLD = 0xFFC4A574;
	public static final int GOLD_HI = 0xFFFFE1A8;

	public static final ResourceLocation ICON_AUTHORITY = NomosikiMod.id("textures/gui/rts/chrome/icon_authority.png");
	public static final ResourceLocation ICON_POINTS = NomosikiMod.id("textures/gui/rts/chrome/icon_points.png");
	public static final ResourceLocation ICON_POP = NomosikiMod.id("textures/gui/rts/chrome/icon_pop.png");

	private static final int CORNER = 8;
	private static final int EDGE = 4;
	private static final int TILE = 8;
	private static final int PLATE = 32;

	private static final ResourceLocation CORNER_TL = NomosikiMod.id("textures/gui/rts/chrome/corner_tl.png");
	private static final ResourceLocation CORNER_TR = NomosikiMod.id("textures/gui/rts/chrome/corner_tr.png");
	private static final ResourceLocation CORNER_BL = NomosikiMod.id("textures/gui/rts/chrome/corner_bl.png");
	private static final ResourceLocation CORNER_BR = NomosikiMod.id("textures/gui/rts/chrome/corner_br.png");
	private static final ResourceLocation EDGE_TOP = NomosikiMod.id("textures/gui/rts/chrome/edge_top.png");
	private static final ResourceLocation EDGE_BOTTOM = NomosikiMod.id("textures/gui/rts/chrome/edge_bottom.png");
	private static final ResourceLocation EDGE_LEFT = NomosikiMod.id("textures/gui/rts/chrome/edge_left.png");
	private static final ResourceLocation EDGE_RIGHT = NomosikiMod.id("textures/gui/rts/chrome/edge_right.png");
	private static final ResourceLocation PLATE_TEX = NomosikiMod.id("textures/gui/rts/chrome/plate.png");

	private TacticalFrame() {
	}

	public static void draw(GuiGraphics graphics, int x, int y, int w, int h) {
		if (w <= 1 || h <= 1) {
			return;
		}
		graphics.fill(x, y, x + w, y + h, INTERIOR);
		if (w < CORNER * 2 || h < CORNER * 2) {
			drawThinBorder(graphics, x, y, w, h);
			return;
		}
		int spanW = w - CORNER * 2;
		int spanH = h - CORNER * 2;
		if (spanW > 0) {
			tileHorizontal(graphics, EDGE_TOP, x + CORNER, y, spanW);
			tileHorizontal(graphics, EDGE_BOTTOM, x + CORNER, y + h - EDGE, spanW);
		}
		if (spanH > 0) {
			tileVertical(graphics, EDGE_LEFT, x, y + CORNER, spanH);
			tileVertical(graphics, EDGE_RIGHT, x + w - EDGE, y + CORNER, spanH);
		}
		blit(graphics, CORNER_TL, x, y, CORNER, CORNER);
		blit(graphics, CORNER_TR, x + w - CORNER, y, CORNER, CORNER);
		blit(graphics, CORNER_BL, x, y + h - CORNER, CORNER, CORNER);
		blit(graphics, CORNER_BR, x + w - CORNER, y + h - CORNER, CORNER, CORNER);
	}

	public static void drawPlate(GuiGraphics graphics, int x, int y, boolean active, boolean hovered, boolean selected) {
		if (!active) {
			graphics.setColor(0.42F, 0.40F, 0.38F, 1.0F);
		} else if (selected || hovered) {
			graphics.setColor(1.0F, 0.94F, 0.75F, 1.0F);
		}
		graphics.blit(PLATE_TEX, x, y, 0, 0, PLATE, PLATE, PLATE, PLATE);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		if (active && (selected || hovered)) {
			graphics.renderOutline(x, y, PLATE, PLATE, selected ? GOLD_HI : GOLD);
		}
	}

	private static void drawThinBorder(GuiGraphics graphics, int x, int y, int w, int h) {
		graphics.fill(x, y, x + w, y + 1, GOLD_HI);
		graphics.fill(x, y + h - 1, x + w, y + h, GOLD);
		graphics.fill(x, y, x + 1, y + h, GOLD_HI);
		graphics.fill(x + w - 1, y, x + w, y + h, GOLD);
		if (w <= 3 || h <= 3) {
			return;
		}
		graphics.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF5A3E20);
		graphics.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF5A3E20);
		graphics.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFF5A3E20);
		graphics.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, 0xFF5A3E20);
	}

	private static void tileHorizontal(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width) {
		for (int dx = 0; dx < width; ) {
			int slice = Math.min(TILE, width - dx);
			graphics.blit(texture, x + dx, y, 0, 0, slice, EDGE, TILE, EDGE);
			dx += slice;
		}
	}

	private static void tileVertical(GuiGraphics graphics, ResourceLocation texture, int x, int y, int height) {
		for (int dy = 0; dy < height; ) {
			int slice = Math.min(TILE, height - dy);
			graphics.blit(texture, x, y + dy, 0, 0, EDGE, slice, EDGE, TILE);
			dy += slice;
		}
	}

	private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int w, int h) {
		graphics.blit(texture, x, y, 0, 0, w, h, w, h);
	}
}
