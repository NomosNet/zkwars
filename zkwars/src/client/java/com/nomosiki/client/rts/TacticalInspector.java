package com.nomosiki.client.rts;

import com.nomosiki.client.match.MatchClient;
import com.nomosiki.entity.NomosikEntity;
import com.nomosiki.entity.NomosikRace;
import com.nomosiki.match.BuildingHeartType;
import com.nomosiki.match.MatchBuildingCatalog;
import com.nomosiki.match.entity.BuildingHeartEntity;
import com.nomosiki.network.squad.payload.s2c.SquadArmyStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Selection plaque between the minimap and the squad slots. */
public final class TacticalInspector {
	private TacticalInspector() {
	}

	public static boolean hasSubject(
		Minecraft mc,
		List<SquadArmyStatePayload.SquadRow> rows,
		Optional<UUID> activeId
	) {
		if (mc != null && TacticalSelection.building(mc) != null) {
			return true;
		}
		return selectedSquad(rows, activeId) != null;
	}

	public static void render(
		GuiGraphics graphics,
		Font font,
		Minecraft mc,
		int screenWidth,
		int screenHeight,
		List<SquadArmyStatePayload.SquadRow> rows,
		Optional<UUID> activeId,
		int mouseX,
		int mouseY
	) {
		int x = TacticalChrome.inspectorLeft(screenWidth);
		int y = TacticalChrome.inspectorTop(screenHeight);
		int w = TacticalChrome.inspectorWidth(screenWidth);
		int h = TacticalChrome.MAP;
		if (mc != null) {
			BuildingHeartEntity building = TacticalSelection.building(mc);
			if (building != null) {
				drawBuilding(graphics, font, building, x, y, w, h);
				return;
			}
		}
		SquadArmyStatePayload.SquadRow squad = selectedSquad(rows, activeId);
		if (squad != null && mc != null) {
			drawSquad(graphics, font, mc, squad, x, y, w, h, mouseX, mouseY);
			return;
		}
		drawEmpty(graphics, font, x, y, w, h);
	}

	private static void drawBuilding(
		GuiGraphics graphics,
		Font font,
		BuildingHeartEntity building,
		int x,
		int y,
		int w,
		int h
	) {
		Component title = buildingTitle(building);
		String name = font.plainSubstrByWidth(title.getString(), w - 12);
		graphics.drawString(font, name, x + 6, y + 6, TacticalFrame.TEXT, false);
		float max = building.getMaxHealth();
		float pct = max <= 0.0F ? 0.0F : Mth.clamp(building.getHealth() / max, 0.0F, 1.0F);
		int barX = x + 6;
		int barW = w - 12;
		int barY = y + 22;
		drawBar(graphics, barX, barY, barW, 6, pct);
		String hp = Math.round(building.getHealth()) + " / " + Math.round(max);
		graphics.drawString(font, hp, barX, barY + 8, TacticalFrame.TEXT_MUTED, false);
	}

	private static void drawSquad(
		GuiGraphics graphics,
		Font font,
		Minecraft mc,
		SquadArmyStatePayload.SquadRow row,
		int x,
		int y,
		int w,
		int h,
		int mouseX,
		int mouseY
	) {
		int barY = y + h - 12;
		boolean wide = w >= 110;
		int portraitX1 = x + 4;
		int portraitY1 = y + 4;
		int portraitX2 = wide ? portraitX1 + 52 : x + w - 4;
		int portraitY2 = wide ? barY - 4 : y + 36;
		NomosikEntity member = SquadCardRenderer.portrait(mc, row.squadId());
		SquadCardRenderer.drawPortrait(graphics, row, member, portraitX1, portraitY1, portraitX2, portraitY2, mouseX, mouseY);

		int textX = wide ? portraitX2 + 4 : x + 6;
		int textY = wide ? y + 6 : portraitY2 + 2;
		int textW = Math.max(8, x + w - 6 - textX);
		String name = font.plainSubstrByWidth(SquadCardRenderer.displayName(row).getString(), textW);
		graphics.drawString(font, name, textX, textY, TacticalFrame.TEXT, false);
		String count = row.alive() + "/" + row.total();
		graphics.drawString(font, count, textX, textY + 11, TacticalFrame.TEXT_MUTED, false);
		drawBar(graphics, x + 6, barY, w - 12, 5, row.avgHealthPct());
	}

	private static void drawEmpty(GuiGraphics graphics, Font font, int x, int y, int w, int h) {
		List<FormattedCharSequence> lines = font.split(
			Component.translatable("overlay.nomosiki.rts.tactical_no_selection"),
			Math.max(8, w - 12)
		);
		int lineY = y + 8;
		int limit = y + h - 4;
		for (FormattedCharSequence line : lines) {
			if (lineY > limit - 8) {
				break;
			}
			graphics.drawString(font, line, x + 6, lineY, TacticalFrame.TEXT_MUTED, false);
			lineY += 10;
		}
	}

	private static void drawBar(GuiGraphics graphics, int x, int y, int w, int h, float pct) {
		graphics.fill(x, y, x + w, y + h, TacticalFrame.HP_TRACK);
		int fill = Mth.clamp(Math.round(Mth.clamp(pct, 0.0F, 1.0F) * w), 0, w);
		if (fill > 0) {
			graphics.fill(x, y, x + fill, y + h, TacticalFrame.HP);
		}
	}

	private static Component buildingTitle(BuildingHeartEntity building) {
		String kind = building.buildKind();
		if (kind == null || kind.isBlank() || "hq".equalsIgnoreCase(kind) || building.buildingType() == BuildingHeartType.HQ) {
			return Component.translatable("entity.zkwars.building_heart.hq");
		}
		MatchBuildingCatalog.Kind catalog = MatchBuildingCatalog.Kind.fromId(kind);
		if (catalog == null) {
			return building.getName();
		}
		return switch (catalog) {
			case BARRACKS -> Component.translatable("entity.zkwars.building_heart.barracks");
			case OUTPOST -> Component.translatable("entity.zkwars.building_heart.outpost");
			case TOWER -> Component.translatable("entity.zkwars.building_heart.tower");
			default -> Component.translatable(
				"screen.nomosiki.match.build." + catalog.id(),
				catalog.cost(NomosikRace.fromId(MatchClient.last().raceId()))
			);
		};
	}

	@Nullable
	private static SquadArmyStatePayload.SquadRow selectedSquad(
		List<SquadArmyStatePayload.SquadRow> rows,
		Optional<UUID> activeId
	) {
		if (activeId.isPresent()) {
			UUID id = activeId.get();
			for (SquadArmyStatePayload.SquadRow row : rows) {
				if (row.squadId().equals(id) && RtsClientState.isSelected(id)) {
					return row;
				}
			}
		}
		for (SquadArmyStatePayload.SquadRow row : rows) {
			if (RtsClientState.isSelected(row.squadId())) {
				return row;
			}
		}
		return null;
	}
}
