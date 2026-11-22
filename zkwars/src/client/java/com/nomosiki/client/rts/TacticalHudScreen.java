package com.nomosiki.client.rts;

import com.nomosiki.client.NomosikiModClient;
import com.nomosiki.client.SquadClientState;
import com.nomosiki.client.SquadCommandClient;
import com.nomosiki.client.gui.SakuraStyle;
import com.nomosiki.client.match.MatchClient;
import com.nomosiki.client.match.MatchClientState;
import com.nomosiki.config.NomosikiConfig;
import com.nomosiki.entity.SquadOrder;
import com.nomosiki.match.MatchPhase;
import com.nomosiki.match.MatchRecruitment;
import com.nomosiki.match.entity.BuildingHeartEntity;
import com.nomosiki.network.match.payload.c2s.MatchBuildPlacePayload;
import com.nomosiki.network.squad.payload.c2s.command.SquadDeployFormationPayload;
import com.nomosiki.network.squad.payload.s2c.ClanArmyRosterPayload;
import com.nomosiki.network.squad.payload.s2c.SquadArmyStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Transparent command overlay opened with the tactical camera so vanilla releases the mouse.
 */
public class TacticalHudScreen extends Screen {
	private static final int STRIP_MARGIN = 8;
	private static final int ARMY_REFRESH_INTERVAL = 10;
	private static final long DOUBLE_CLICK_MS = 280L;

	private int cardScroll;
	private int watchScroll;
	private int rosterScroll;
	private @Nullable UUID pendingGiveSquad;
	private int armyRefreshCooldown;
	private int lastCardIndex = -1;
	private long lastCardClickMs;

	private int pressButton = -1;
	private double pressX;
	private double pressY;
	private double dragX;
	private double dragY;
	private Vec3 pressWorld;
	private boolean dragging;
	private boolean boxSelect;
	private @Nullable UUID pressEnemySquadId;
	private boolean pressEnemyIsPlayer;
	private boolean pressFriendlyBanner;

	public TacticalHudScreen() {
		super(Component.translatable("overlay.nomosiki.rts.tactical_active"));
	}

	public static boolean isOpen(Minecraft mc) {
		return mc.screen instanceof TacticalHudScreen;
	}

	public static boolean shouldConsumeScroll(Minecraft mc) {
		if (!(mc.screen instanceof TacticalHudScreen hud)) {
			return false;
		}
		double mx = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getWidth());
		double my = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getHeight());
		return SquadCardRenderer.hitStrip(hud.cardLayout(), mx, my);
	}

	@Override
	protected void init() {
		SquadCommandClient.requestArmyState();
		SquadCommandClient.requestClanRoster();
		this.armyRefreshCooldown = ARMY_REFRESH_INTERVAL;
		this.releaseGameCursor();
	}

	@Override
	public void tick() {
		if (!TacticalCameraController.isActive()) {
			this.onClose();
			return;
		}
		this.armyRefreshCooldown--;
		if (this.armyRefreshCooldown <= 0) {
			this.armyRefreshCooldown = ARMY_REFRESH_INTERVAL;
			SquadCommandClient.requestArmyState();
		}
		this.releaseGameCursor();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		TacticalResourceBar.render(graphics, this.font, this.width);
		this.renderHint(graphics);
		this.renderSquadBanners(graphics, mouseX, mouseY);
		this.renderConsole(graphics);
		TacticalMinimap.render(graphics, this.minecraft);
		this.renderInspector(graphics, mouseX, mouseY);
		this.renderSquadCards(graphics, mouseX, mouseY);
		this.renderRoster(graphics, mouseX, mouseY);
		this.renderGivePicker(graphics, mouseX, mouseY);
		this.renderCommandBar(graphics, mouseX, mouseY);
		this.renderSelectionBox(graphics);
		this.updateGhost(mouseX, mouseY);
		List<Component> resourceTip = TacticalResourceBar.tooltip(this.width, mouseX, mouseY);
		if (!resourceTip.isEmpty()) {
			graphics.renderComponentTooltip(this.font, resourceTip, mouseX, mouseY);
		}
		this.renderCursor(graphics, mouseX, mouseY);
	}

	private void renderConsole(GuiGraphics graphics) {
		int x = TacticalChrome.consoleLeft();
		int y = TacticalChrome.consoleTop(this.height);
		int w = TacticalChrome.leftConsoleWidth(this.width);
		int h = TacticalChrome.consoleHeight();
		TacticalFrame.draw(graphics, x, y, w, h);
		int top = y + 10;
		int bottom = y + h - 10;
		if (bottom <= top) {
			return;
		}
		int mapSplit = TacticalChrome.mapLeft() + TacticalChrome.MAP + TacticalChrome.GAP / 2;
		graphics.fill(mapSplit, top, mapSplit + 1, bottom, TacticalFrame.GOLD);
		int cardSplit = TacticalChrome.cardLeft(this.width) - TacticalChrome.GAP / 2;
		if (cardSplit > mapSplit + 8 && cardSplit < x + w) {
			graphics.fill(cardSplit, top, cardSplit + 1, bottom, TacticalFrame.GOLD);
		}
	}

	private void renderInspector(GuiGraphics graphics, int mouseX, int mouseY) {
		TacticalInspector.render(
			graphics,
			this.font,
			this.minecraft,
			this.width,
			this.height,
			this.shownRows(),
			this.activeSquadId(),
			mouseX,
			mouseY
		);
	}

	private void renderHint(GuiGraphics graphics) {
		int y = TacticalChrome.hintY();
		if (!TacticalChrome.matchRunning()) {
			SakuraStyle.drawCentered(
				graphics,
				this.font,
				Component.translatable("overlay.nomosiki.rts.tactical_active"),
				this.width / 2,
				y,
				TacticalFrame.TEXT
			);
			y += 12;
		}
		Component special = this.specialHint();
		if (special != null) {
			SakuraStyle.drawCentered(graphics, this.font, special, this.width / 2, y, TacticalFrame.TEXT);
			return;
		}
		if (!TacticalInspector.hasSubject(this.minecraft, this.shownRows(), this.activeSquadId())) {
			SakuraStyle.drawCentered(
				graphics,
				this.font,
				Component.translatable("overlay.nomosiki.rts.hint_tactical_mouse"),
				this.width / 2,
				y,
				TacticalFrame.TEXT_MUTED
			);
		}
	}

	@Nullable
	private Component specialHint() {
		if (MatchClientState.buildPlaceMode()) {
			return Component.translatable("screen.nomosiki.match.build.place_hint");
		}
		if (RtsClientState.bombardDesignate()) {
			return Component.translatable("overlay.nomosiki.rts.bombard_hint", RtsClientState.bombardRadius());
		}
		return null;
	}

	private java.util.Optional<UUID> activeSquadId() {
		return ClanArmyClientState.watching()
			? java.util.Optional.empty()
			: SquadClientState.activeSquadId();
	}

	private void renderSquadBanners(GuiGraphics graphics, int mouseX, int mouseY) {
		Minecraft mc = this.minecraft;
		if (mc == null) {
			return;
		}
		List<SquadBannerRenderer.Banner> banners = SquadBannerRenderer.collect(mc);
		SquadBannerRenderer.render(graphics, this.font, banners, mouseX, mouseY);
		if (this.chromeBlocksTooltip(mouseX, mouseY)
			|| (RtsClientState.hudVisible() && SquadCardRenderer.hitStrip(this.cardLayout(), mouseX, mouseY))) {
			return;
		}
		SquadBannerRenderer.hit(banners, mouseX, mouseY).ifPresent(banner ->
			graphics.renderComponentTooltip(this.font, SquadBannerRenderer.tooltip(banner), mouseX, mouseY));
	}

	private void renderCommandBar(GuiGraphics graphics, int mouseX, int mouseY) {
		if (this.minecraft == null) {
			return;
		}
		List<TacticalProductionGrid.Cell> cells = this.productionCells();
		if (cells != null) {
			TacticalProductionGrid.Layout layout = TacticalProductionGrid.layout(this.width, this.height, Math.max(1, cells.size()));
			int hovered = TacticalProductionGrid.render(graphics, this.font, layout, cells, mouseX, mouseY);
			if (hovered >= 0 && hovered < cells.size()) {
				graphics.renderComponentTooltip(this.font, cells.get(hovered).tooltip(), mouseX, mouseY);
			}
			return;
		}
		TacticalCommandBar.Layout layout = TacticalCommandBar.layout(this.width, this.height);
		int hovered = TacticalCommandBar.render(graphics, this.font, this.minecraft, layout, mouseX, mouseY);
		if (hovered >= 0) {
			List<Component> tooltip = TacticalCommandBar.tooltip(hovered, this.minecraft);
			if (!tooltip.isEmpty()) {
				graphics.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
			}
		}
	}

	private void renderSquadCards(GuiGraphics graphics, int mouseX, int mouseY) {
		if (!RtsClientState.hudVisible()) {
			return;
		}
		List<SquadArmyStatePayload.SquadRow> rows = this.shownRows();
		java.util.Optional<UUID> active = ClanArmyClientState.watching()
			? java.util.Optional.empty()
			: SquadClientState.activeSquadId();
		SquadCardRenderer.StripLayout layout = this.cardLayout(rows, active);
		this.storeScroll(layout.scroll());
		if (rows.isEmpty()) {
			return;
		}
		boolean badge = ClanArmyClientState.watching() ? ClanArmyClientState.admin() : ClanArmyClientState.canTransfer();
		int hovered = SquadCardRenderer.renderStrip(
			graphics, this.font, Minecraft.getInstance(), layout, rows, mouseX, mouseY, active, badge, SquadCardRenderer.Style.IRON);
		if (hovered >= 0) {
			graphics.renderComponentTooltip(this.font, SquadCardRenderer.cardTooltip(rows.get(hovered)), mouseX, mouseY);
		}
	}

	private void renderSelectionBox(GuiGraphics graphics) {
		if (!this.boxSelect || this.pressButton != 0 || !this.dragging) {
			return;
		}
		int x0 = (int) Math.min(this.pressX, this.dragX);
		int y0 = (int) Math.min(this.pressY, this.dragY);
		int x1 = (int) Math.max(this.pressX, this.dragX);
		int y1 = (int) Math.max(this.pressY, this.dragY);
		graphics.fill(x0, y0, x1, y1, 0x4433AAFF);
		graphics.renderOutline(x0, y0, x1 - x0, y1 - y0, 0xFF66CCFF);
	}

	private void updateGhost(int mouseX, int mouseY) {
		if (RtsClientState.bombardDesignate()) {
			this.trackBombardDrag(mouseX, mouseY);
			FormationGhostRenderer.clear();
			return;
		}
		if (this.pressButton != 1 || this.pressWorld == null || !this.dragging) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Vec3 now = TacticalCursorPicking.hitLocation(mc, mouseX, mouseY);
		if (now == null || FormationDragMath.isClick(pixelDrag(), this.pressWorld, now)) {
			FormationGhostRenderer.clear();
			return;
		}
		List<SquadArmyStatePayload.SquadRow> selected = selectedRowsInCardOrder();
		if (selected.isEmpty()) {
			FormationGhostRenderer.clear();
			return;
		}
		List<FormationDragMath.Placement> placements = FormationDragMath.placementsAlongFront(
			this.pressWorld, now, selected, TacticalCameraController.getCameraLookVector());
		List<Vec3> slots = new ArrayList<>();
		if (mc.level != null) {
			for (FormationDragMath.Placement placement : placements) {
				slots.addAll(FormationDragMath.previewSlots(mc.level, placement));
			}
		}
		FormationGhostRenderer.setPreview(slots, this.pressWorld, now);
	}

	private void trackBombardDrag(int mouseX, int mouseY) {
		Minecraft mc = this.minecraft;
		if (mc == null) {
			return;
		}
		Vec3 now = TacticalCursorPicking.hitLocation(mc, mouseX, mouseY);
		if (now != null) {
			RtsClientState.setBombardHover(BlockPos.containing(now));
		}
		if (this.pressButton != 1 || this.pressWorld == null || now == null) {
			return;
		}
		RtsOrderInputHandler.stretchBombardRadius(BlockPos.containing(now));
	}

	private SquadCardRenderer.StripLayout cardLayout() {
		return this.cardLayout(this.shownRows(), this.activeSquadId());
	}

	private SquadCardRenderer.StripLayout cardLayout(
		List<SquadArmyStatePayload.SquadRow> rows,
		java.util.Optional<UUID> preferredPrimaryId
	) {
		return SquadCardRenderer.layoutStrip(
			TacticalChrome.cardLeft(this.width),
			TacticalChrome.cardTop(this.height),
			TacticalChrome.cardWidth(this.width),
			rows,
			preferredPrimaryId,
			this.shownScroll());
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0 && this.clickGivePicker(mouseX, mouseY)) {
			return true;
		}
		if (button == 0 && this.clickRoster(mouseX, mouseY)) {
			return true;
		}
		if (this.clickCommandGrid(mouseX, mouseY, button)) {
			return true;
		}
		if (TacticalChrome.hitMap(this.height, mouseX, mouseY)) {
			if (button == 0) {
				TacticalMinimap.click(this.height, mouseX, mouseY);
			}
			return true;
		}
		if (TacticalChrome.hitTop(this.width, mouseX, mouseY)) {
			return true;
		}
		SquadCardRenderer.StripLayout layout = this.cardLayout();
		if (button == 0 && RtsClientState.hudVisible()) {
			if (SquadCardRenderer.hitLeftChevron(layout, mouseX, mouseY)) {
				this.storeScroll(Math.max(0, layout.scroll() - 1));
				return true;
			}
			if (SquadCardRenderer.hitRightChevron(layout, mouseX, mouseY)) {
				this.storeScroll(Math.min(layout.maxScroll(), layout.scroll() + 1));
				return true;
			}
			List<SquadArmyStatePayload.SquadRow> rows = this.shownRows();
			boolean badge = ClanArmyClientState.watching() ? ClanArmyClientState.admin() : ClanArmyClientState.canTransfer();
			int badgeIndex = badge ? SquadCardRenderer.transferBadgeAt(layout, mouseX, mouseY) : -1;
			if (badgeIndex >= 0 && badgeIndex < rows.size()) {
				this.pendingGiveSquad = rows.get(badgeIndex).squadId();
				return true;
			}
			int cardIndex = SquadCardRenderer.cardIndexAt(layout, mouseX, mouseY);
			if (cardIndex >= 0 && cardIndex < rows.size()) {
				if (!ClanArmyClientState.watching()) {
					this.handleCardClick(rows, cardIndex);
				}
				return true;
			}
		}
		if (button == 1 && RtsClientState.hudVisible() && SquadCardRenderer.hitStrip(layout, mouseX, mouseY)) {
			return true;
		}
		if (TacticalChrome.hitLeftConsole(this.width, this.height, mouseX, mouseY)) {
			return true;
		}
		this.pressButton = button;
		this.pressX = mouseX;
		this.pressY = mouseY;
		this.dragX = mouseX;
		this.dragY = mouseY;
		this.pressWorld = TacticalCursorPicking.hitLocation(this.minecraft, mouseX, mouseY);
		if (button == 1 && RtsClientState.bombardDesignate() && this.pressWorld != null && this.minecraft != null) {
			long time = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
			RtsClientState.beginBombardDrag(BlockPos.containing(this.pressWorld), time);
		}
		this.dragging = false;
		Optional<SquadBannerRenderer.Banner> banner = this.minecraft == null
			? Optional.empty()
			: SquadBannerRenderer.hitAt(this.minecraft, mouseX, mouseY);
		this.pressEnemySquadId = banner.filter(SquadBannerRenderer.Banner::allowsAttack)
			.map(SquadBannerRenderer.Banner::squadId)
			.orElse(null);
		this.pressEnemyIsPlayer = banner.filter(SquadBannerRenderer.Banner::allowsAttack)
			.map(SquadBannerRenderer.Banner::isPlayerMark)
			.orElse(false);
		this.pressFriendlyBanner = banner.filter(b -> b.stance().isFriendly()).isPresent();
		this.boxSelect = button == 0 && banner.isEmpty() && !RtsClientState.bombardDesignate();
		return true;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (button != this.pressButton) {
			return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
		}
		this.dragX = mouseX;
		this.dragY = mouseY;
		if (pixelDrag() >= FormationDragMath.CLICK_PIXEL_THRESHOLD) {
			this.dragging = true;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (button != this.pressButton) {
			return super.mouseReleased(mouseX, mouseY, button);
		}
		this.dragX = mouseX;
		this.dragY = mouseY;
		boolean wasDrag = this.dragging && pixelDrag() >= FormationDragMath.CLICK_PIXEL_THRESHOLD;
		if (RtsClientState.bombardDesignate() && button == 1) {
			this.releaseBombardDrag();
		} else if (button == 0) {
			this.handleLeftRelease(mouseX, mouseY, wasDrag);
		} else if (button == 1) {
			this.handleRightRelease(mouseX, mouseY, wasDrag);
		}
		this.resetPointer();
		FormationGhostRenderer.clear();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		SquadCardRenderer.StripLayout layout = this.cardLayout();
		if (SquadCardRenderer.hitStrip(layout, mouseX, mouseY) && layout.maxScroll() > 0) {
			this.storeScroll(Mth.clamp(layout.scroll() - (int) Math.round(scrollY), 0, layout.maxScroll()));
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			TacticalCameraController.deactivate(this.minecraft);
			return true;
		}
		if (this.minecraft != null && NomosikiModClient.handleTacticalHudKey(this.minecraft, keyCode, scanCode)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void onClose() {
		if (TacticalCameraController.isActive() && this.minecraft != null
			&& this.minecraft.screen == this) {
			this.minecraft.setScreen(null);
		}
	}

	@Override
	public void removed() {
		FormationGhostRenderer.clear();
		this.pendingGiveSquad = null;
		TacticalSelection.clearBuilding();
		ClanArmyClientState.clearWatch();
		super.removed();
	}

	private List<SquadArmyStatePayload.SquadRow> shownRows() {
		List<SquadArmyStatePayload.SquadRow> raw = ClanArmyClientState.watching()
			? ClanArmyClientState.watchedSquads()
			: RtsClientState.armySquads();
		return SquadCardRenderer.aliveRows(raw);
	}

	private int shownScroll() {
		return ClanArmyClientState.watching() ? this.watchScroll : this.cardScroll;
	}

	private void storeScroll(int value) {
		if (ClanArmyClientState.watching()) {
			this.watchScroll = value;
		} else {
			this.cardScroll = value;
		}
	}

	private void renderRoster(GuiGraphics graphics, int mouseX, int mouseY) {
		if (!ClanArmyClientState.showsRoster()) {
			return;
		}
		int top = TacticalChrome.rosterTop(this.height);
		int left = TacticalChrome.cardLeft(this.width);
		TacticalFrame.draw(graphics, left, top, TacticalChrome.cardWidth(this.width), ClanArmyClientState.ROSTER_H);
		for (NameButton button : this.rosterButtons()) {
			ClanArmyRosterPayload.Member member = ClanArmyClientState.members().get(button.index);
			boolean selected = ClanArmyClientState.watchedId().map(id -> id.equals(member.id())).orElse(false);
			if (!ClanArmyClientState.watching() && this.minecraft != null && this.minecraft.player != null
				&& member.id().equals(this.minecraft.player.getUUID())) {
				selected = true;
			}
			boolean hovered = button.hit(mouseX, mouseY);
			if (selected || hovered) {
				int fill = selected ? 0xFF6E5434 : 0xFF3A2C1E;
				graphics.fill(button.x, button.y, button.x + button.w, button.y + button.h, fill);
			}
			int color = member.online() ? TacticalFrame.TEXT : TacticalFrame.TEXT_MUTED;
			graphics.drawString(this.font, this.rosterLabel(member), button.x + 3, button.y + 2, color, false);
		}
	}

	private void renderGivePicker(GuiGraphics graphics, int mouseX, int mouseY) {
		if (this.pendingGiveSquad == null) {
			return;
		}
		List<ClanArmyRosterPayload.Member> targets = this.giveTargets();
		GivePanel panel = this.givePanel(targets.size());
		TacticalFrame.draw(graphics, panel.x, panel.y, panel.w, panel.h);
		if (targets.isEmpty()) {
			graphics.drawString(
				this.font,
				Component.translatable("overlay.nomosiki.rts.transfer_empty"),
				panel.x + 6,
				panel.y + 6,
				TacticalFrame.TEXT
			);
			return;
		}
		for (int i = 0; i < targets.size(); i++) {
			int rowY = panel.y + 5 + i * panel.rowH;
			boolean hovered = mouseX >= panel.x && mouseX < panel.x + panel.w && mouseY >= rowY && mouseY < rowY + panel.rowH;
			if (hovered) {
				graphics.fill(panel.x + 4, rowY, panel.x + panel.w - 4, rowY + panel.rowH, 0x66C4A574);
			}
			graphics.drawString(this.font, targets.get(i).name(), panel.x + 6, rowY + 2, TacticalFrame.TEXT, false);
		}
	}

	private boolean clickGivePicker(double mouseX, double mouseY) {
		if (this.pendingGiveSquad == null) {
			return false;
		}
		List<ClanArmyRosterPayload.Member> targets = this.giveTargets();
		GivePanel panel = this.givePanel(targets.size());
		if (mouseX < panel.x || mouseX >= panel.x + panel.w || mouseY < panel.y || mouseY >= panel.y + panel.h) {
			this.pendingGiveSquad = null;
			return true;
		}
		if (targets.isEmpty()) {
			this.pendingGiveSquad = null;
			return true;
		}
		int row = (int) ((mouseY - panel.y - 5) / panel.rowH);
		if (row >= 0 && row < targets.size()) {
			SquadCommandClient.giveSquad(this.pendingGiveSquad, targets.get(row).id());
		}
		this.pendingGiveSquad = null;
		return true;
	}

	private GivePanel givePanel(int targetCount) {
		int rowH = 12;
		int rows = Math.max(1, targetCount);
		int panelH = rows * rowH + 10;
		int x = TacticalChrome.cardLeft(this.width);
		int y = Math.max(TacticalChrome.hintY() + 14, TacticalCommandBar.layout(this.width, this.height).top() - panelH - 4);
		return new GivePanel(x, y, 148, panelH, rowH);
	}

	private boolean clickRoster(double mouseX, double mouseY) {
		if (!ClanArmyClientState.showsRoster() || this.minecraft == null || this.minecraft.player == null) {
			return false;
		}
		int top = TacticalChrome.rosterTop(this.height);
		int left = TacticalChrome.cardLeft(this.width);
		int right = left + TacticalChrome.cardWidth(this.width);
		if (mouseY < top || mouseY >= top + ClanArmyClientState.ROSTER_H || mouseX < left || mouseX >= right) {
			return false;
		}
		if (this.rosterOverflow()) {
			if (mouseX >= left && mouseX < left + 12 && this.rosterScroll > 0) {
				this.rosterScroll--;
				return true;
			}
			if (mouseX >= right - 12 && mouseX < right) {
				this.rosterScroll++;
				return true;
			}
		}
		for (NameButton button : this.rosterButtons()) {
			if (!button.hit(mouseX, mouseY)) {
				continue;
			}
			ClanArmyRosterPayload.Member member = ClanArmyClientState.members().get(button.index);
			this.pendingGiveSquad = null;
			this.watchScroll = 0;
			if (member.id().equals(this.minecraft.player.getUUID())) {
				ClanArmyClientState.clearWatch();
				SquadCommandClient.watchClan(Optional.empty());
			} else {
				SquadCommandClient.watchClan(Optional.of(member.id()));
			}
			return true;
		}
		return true;
	}

	private List<ClanArmyRosterPayload.Member> giveTargets() {
		if (this.minecraft == null || this.minecraft.player == null) {
			return List.of();
		}
		UUID commander = ClanArmyClientState.watchedId().orElse(this.minecraft.player.getUUID());
		return ClanArmyClientState.onlineExcept(commander);
	}

	private String rosterLabel(ClanArmyRosterPayload.Member member) {
		return member.online() ? member.name() : member.name() + " ·";
	}

	private boolean rosterOverflow() {
		int total = 0;
		for (ClanArmyRosterPayload.Member member : ClanArmyClientState.members()) {
			total += this.font.width(this.rosterLabel(member)) + 10;
		}
		return total > TacticalChrome.cardWidth(this.width);
	}

	private List<NameButton> rosterButtons() {
		List<ClanArmyRosterPayload.Member> members = ClanArmyClientState.members();
		List<NameButton> buttons = new ArrayList<>();
		if (members.isEmpty()) {
			return buttons;
		}
		int top = TacticalChrome.rosterTop(this.height);
		boolean overflow = this.rosterOverflow();
		int left = TacticalChrome.cardLeft(this.width);
		int x = left + (overflow ? 14 : 0);
		int limit = left + TacticalChrome.cardWidth(this.width) - (overflow ? 14 : 0);
		int start = Mth.clamp(this.rosterScroll, 0, Math.max(0, members.size() - 1));
		this.rosterScroll = start;
		for (int i = start; i < members.size(); i++) {
			int w = this.font.width(this.rosterLabel(members.get(i))) + 8;
			if (x + w > limit) {
				break;
			}
			buttons.add(new NameButton(i, x, top + 2, w, ClanArmyClientState.ROSTER_H - 4));
			x += w + 2;
		}
		return buttons;
	}

	private record GivePanel(int x, int y, int w, int h, int rowH) {
	}

	private record NameButton(int index, int x, int y, int w, int h) {
		boolean hit(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.w && mouseY >= this.y && mouseY < this.y + this.h;
		}
	}

	private void handleCardClick(List<SquadArmyStatePayload.SquadRow> rows, int cardIndex) {
		TacticalSelection.clearBuilding();
		UUID squadId = rows.get(cardIndex).squadId();
		long now = System.currentTimeMillis();
		boolean doubleClick = cardIndex == this.lastCardIndex && now - this.lastCardClickMs <= DOUBLE_CLICK_MS;
		this.lastCardIndex = cardIndex;
		this.lastCardClickMs = now;
		if (doubleClick) {
			RtsClientState.selectAllOfType(rows.get(cardIndex).typeId());
			SquadCommandClient.setActiveSquad(squadId);
			return;
		}
		if (Screen.hasShiftDown() && this.lastExclusiveIndex() >= 0) {
			RtsClientState.selectRange(this.lastExclusiveIndex(), cardIndex);
			SquadCommandClient.setActiveSquad(squadId);
			return;
		}
		if (Screen.hasControlDown()) {
			RtsClientState.toggleSelected(squadId);
			if (RtsClientState.isSelected(squadId)) {
				SquadCommandClient.setActiveSquad(squadId);
			}
			return;
		}
		RtsClientState.selectExclusive(squadId);
		RtsClientState.markRangeAnchor(cardIndex);
		SquadCommandClient.setActiveSquad(squadId);
	}

	private int lastExclusiveIndex() {
		return RtsClientState.rangeAnchorIndex();
	}

	private void handleLeftRelease(double mouseX, double mouseY, boolean wasDrag) {
		if (RtsClientState.bombardDesignate()) {
			return;
		}
		if (MatchClientState.buildPlaceMode() && this.minecraft != null) {
			this.tryPlaceBuilding(mouseX, mouseY);
			return;
		}
		if (wasDrag && this.boxSelect) {
			this.selectSquadsInBox(mouseX, mouseY);
			return;
		}
		Optional<SquadBannerRenderer.Banner> banner = this.minecraft == null
			? Optional.empty()
			: SquadBannerRenderer.hitAt(this.minecraft, mouseX, mouseY);
		if (banner.isPresent()) {
			if (banner.get().owned()) {
				TacticalSelection.clearBuilding();
				UUID squadId = banner.get().squadId();
				if (Screen.hasControlDown()) {
					RtsClientState.toggleSelected(squadId);
				} else {
					RtsClientState.selectExclusive(squadId);
				}
				SquadCommandClient.setActiveSquad(squadId);
			}
			return;
		}
		Optional<UUID> squad = TacticalCursorPicking.ownedSquadAt(this.minecraft, mouseX, mouseY);
		if (squad.isPresent()) {
			TacticalSelection.clearBuilding();
			if (Screen.hasControlDown()) {
				RtsClientState.toggleSelected(squad.get());
			} else {
				RtsClientState.selectExclusive(squad.get());
			}
			SquadCommandClient.setActiveSquad(squad.get());
			return;
		}
		BuildingHeartEntity building = this.minecraft == null
			? null
			: TacticalCursorPicking.ownedBuildingAt(this.minecraft, mouseX, mouseY);
		if (building != null
			&& MatchClient.last().phase() == MatchPhase.RUNNING.id()) {
			TacticalSelection.selectBuilding(building);
			return;
		}
		TacticalSelection.clearBuilding();
		RtsClientState.clearSelection();
	}

	private void tryPlaceBuilding(double mouseX, double mouseY) {
		Minecraft mc = this.minecraft;
		String buildingId = MatchClientState.pendingBuildingId();
		if (mc == null || buildingId == null) {
			MatchClientState.clearBuildPlace();
			return;
		}
		Vec3 hit = TacticalCursorPicking.hitLocation(mc, mouseX, mouseY);
		if (hit == null) {
			return;
		}
		BlockPos pos = BlockPos.containing(hit);
		ClientPlayNetworking.send(new MatchBuildPlacePayload(buildingId, pos));
		MatchClientState.clearBuildPlace();
	}

	private void releaseBombardDrag() {
		Minecraft mc = this.minecraft;
		if (mc == null) {
			return;
		}
		BlockPos center = RtsClientState.bombardDragCenter();
		if (center == null && this.pressWorld != null) {
			center = BlockPos.containing(this.pressWorld);
		}
		if (center == null) {
			RtsClientState.clearBombardDrag();
			return;
		}
		RtsOrderInputHandler.confirmBombard(mc, center);
	}

	private void selectSquadsInBox(double mouseX, double mouseY) {
		Minecraft mc = this.minecraft;
		if (mc == null) {
			return;
		}
		double x0 = Math.min(this.pressX, mouseX);
		double y0 = Math.min(this.pressY, mouseY);
		double x1 = Math.max(this.pressX, mouseX);
		double y1 = Math.max(this.pressY, mouseY);
		TacticalSelection.clearBuilding();
		List<UUID> hit = new ArrayList<>();
		for (SquadArmyStatePayload.SquadRow row : RtsClientState.armySquads()) {
			if (row.alive() <= 0) {
				continue;
			}
			Vec2 screen = TacticalCursorPicking.worldToScreen(mc, new Vec3(row.centerX(), row.centerY(), row.centerZ()));
			if (screen == null) {
				continue;
			}
			if (screen.x >= x0 && screen.x <= x1 && screen.y >= y0 && screen.y <= y1) {
				hit.add(row.squadId());
			}
		}
		if (Screen.hasControlDown() || Screen.hasShiftDown()) {
			for (UUID id : hit) {
				if (!RtsClientState.isSelected(id)) {
					RtsClientState.toggleSelected(id);
				}
			}
		} else {
			RtsClientState.replaceSelection(hit);
		}
		if (!hit.isEmpty()) {
			SquadCommandClient.setActiveSquad(hit.get(0));
		}
	}

	private void handleRightRelease(double mouseX, double mouseY, boolean wasDrag) {
		Minecraft mc = this.minecraft;
		if (mc == null || mc.player == null) {
			return;
		}
		if (this.pressFriendlyBanner) {
			mc.player.displayClientMessage(Component.translatable("message.nomosiki.rts.cannot_attack_allies"), true);
			return;
		}
		if (this.pressEnemySquadId != null) {
			this.issueAttackTarget(mc, this.pressEnemySquadId, this.pressEnemyIsPlayer);
			return;
		}
		Vec3 now = TacticalCursorPicking.hitLocation(mc, mouseX, mouseY);
		if (now == null) {
			return;
		}
		List<UUID> targets = RtsClientState.orderTargetSquads();
		if (targets.isEmpty() || RtsClientState.totalAliveInSquads(targets) <= 0) {
			mc.player.displayClientMessage(Component.translatable("message.nomosiki.rts.no_squads_selected"), true);
			return;
		}
		if (!wasDrag || this.pressWorld == null || FormationDragMath.isClick(pixelDrag(), this.pressWorld, now)) {
			BlockPos anchor = BlockPos.containing(now.x, now.y, now.z);
			RtsOrderInputHandler.issueCursorOrder(mc, anchor);
			return;
		}
		List<SquadArmyStatePayload.SquadRow> selected = selectedRowsInCardOrder();
		List<FormationDragMath.Placement> placements = FormationDragMath.placementsAlongFront(
			this.pressWorld, now, selected, TacticalCameraController.getCameraLookVector());
		if (placements.isEmpty()) {
			return;
		}
		SquadOrder order = Screen.hasControlDown() ? SquadOrder.ATTACK_ZONE : SquadOrder.MOVE_TO;
		int zoneRadius = Mth.clamp(NomosikiConfig.INSTANCE.defaultAttackZoneRadius, 4, 24);
		List<SquadDeployFormationPayload.Entry> entries = new ArrayList<>();
		for (FormationDragMath.Placement placement : placements) {
			entries.add(new SquadDeployFormationPayload.Entry(
				placement.squadId(),
				placement.anchorBlock(),
				placement.facingYaw(),
				placement.spacing(),
				placement.maxInRow(),
				order.id(),
				zoneRadius
			));
		}
		SquadCommandClient.sendDeployFormation(entries);
		int members = Math.max(1, RtsClientState.totalAliveInSquads(targets));
		RtsClientState.onLocalOrderIssued(order, placements.get(0).anchorBlock(), zoneRadius, members);
		OrderMarkerRenderer.spawnParticles(mc, placements.get(0).anchorBlock());
		mc.player.displayClientMessage(
			Component.translatable("message.nomosiki.rts.formation_deployed", placements.size()),
			true
		);
	}

	private void issueAttackTarget(Minecraft mc, UUID targetId, boolean targetIsPlayer) {
		if (mc.player == null) {
			return;
		}
		List<UUID> attackers = RtsClientState.orderTargetSquads();
		if (attackers.isEmpty() || RtsClientState.totalAliveInSquads(attackers) <= 0) {
			mc.player.displayClientMessage(Component.translatable("message.nomosiki.rts.no_squads_selected"), true);
			return;
		}
		int zoneRadius = Mth.clamp(NomosikiConfig.INSTANCE.defaultAttackZoneRadius, 4, 24);
		int members = Math.max(1, RtsClientState.totalAliveInSquads(attackers));
		SquadCommandClient.sendAttackTarget(attackers, targetId, zoneRadius, targetIsPlayer);
		RtsClientState.onLocalOrderIssued(SquadOrder.ATTACK_TARGET, BlockPos.ZERO, zoneRadius, members);
		mc.player.displayClientMessage(
			Component.translatable(targetIsPlayer
				? "message.nomosiki.rts.attack_player_sent"
				: "message.nomosiki.rts.attack_target_sent"),
			true
		);
	}

	private List<SquadArmyStatePayload.SquadRow> selectedRowsInCardOrder() {
		List<SquadArmyStatePayload.SquadRow> out = new ArrayList<>();
		for (UUID id : RtsClientState.orderTargetSquads()) {
			RtsClientState.squadRow(id).ifPresent(out::add);
		}
		return out;
	}

	private double pixelDrag() {
		double dx = this.dragX - this.pressX;
		double dy = this.dragY - this.pressY;
		return Math.sqrt(dx * dx + dy * dy);
	}

	private void resetPointer() {
		this.pressButton = -1;
		this.pressWorld = null;
		this.dragging = false;
		this.boxSelect = false;
		this.pressEnemySquadId = null;
		this.pressEnemyIsPlayer = false;
		this.pressFriendlyBanner = false;
	}

	private boolean chromeBlocksTooltip(int mouseX, int mouseY) {
		if (TacticalChrome.hitLeftConsole(this.width, this.height, mouseX, mouseY)
			|| TacticalChrome.hitTop(this.width, mouseX, mouseY)) {
			return true;
		}
		return this.commandGridHit(mouseX, mouseY);
	}

	private boolean clickCommandGrid(double mouseX, double mouseY, int button) {
		if (this.minecraft == null) {
			return false;
		}
		List<TacticalProductionGrid.Cell> cells = this.productionCells();
		if (cells != null) {
			TacticalProductionGrid.Layout layout = TacticalProductionGrid.layout(this.width, this.height, Math.max(1, cells.size()));
			if (!layout.hit(mouseX, mouseY)) {
				return false;
			}
			if (button == 0) {
				TacticalProductionGrid.click(layout, cells, mouseX, mouseY);
			}
			return true;
		}
		TacticalCommandBar.Layout commandLayout = TacticalCommandBar.layout(this.width, this.height);
		if (!commandLayout.hitBar(mouseX, mouseY)) {
			return false;
		}
		if (button == 0) {
			TacticalCommandBar.click(commandLayout, mouseX, mouseY);
		}
		return true;
	}

	private boolean commandGridHit(double mouseX, double mouseY) {
		if (this.minecraft == null) {
			return false;
		}
		List<TacticalProductionGrid.Cell> cells = this.productionCells();
		if (cells != null) {
			int count = Math.max(1, cells.size());
			return TacticalProductionGrid.layout(this.width, this.height, count).hit(mouseX, mouseY);
		}
		return TacticalCommandBar.layout(this.width, this.height).hitBar(mouseX, mouseY);
	}

	/**
	 * Right-hand production grid: the selected building, or build cells when the active squad is workers.
	 * Null keeps the squad command bar.
	 */
	@Nullable
	private List<TacticalProductionGrid.Cell> productionCells() {
		if (this.minecraft == null || !TacticalChrome.matchRunning()) {
			return null;
		}
		BuildingHeartEntity building = TacticalSelection.building(this.minecraft);
		if (building != null) {
			return TacticalProductionGrid.cells(building);
		}
		boolean worker = RtsClientState.activeRow()
			.map(row -> MatchRecruitment.Role.fromId(row.matchRole()) == MatchRecruitment.Role.WORKER)
			.orElse(false);
		if (worker) {
			return TacticalProductionGrid.buildCells();
		}
		return null;
	}

	private void releaseGameCursor() {
		if (this.minecraft == null) {
			return;
		}
		this.minecraft.mouseHandler.releaseMouse();
		long window = this.minecraft.getWindow().getWindow();
		GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
	}

	private void renderCursor(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, 0.0F, 400.0F);
		int s = 2;
		int[][] outline = {
			{0, 0}, {0, 1}, {0, 2}, {0, 3}, {0, 4}, {0, 5}, {0, 6}, {0, 7}, {0, 8}, {0, 9}, {0, 10},
			{1, 10}, {2, 9}, {3, 8}, {4, 9}, {5, 10}, {6, 11}, {4, 7}, {5, 7}, {6, 7}, {7, 7},
			{1, 1}, {2, 2}, {3, 3}, {4, 4}, {5, 5}, {3, 6}
		};
		int[][] fill = {
			{1, 2}, {1, 3}, {1, 4}, {1, 5}, {1, 6}, {1, 7}, {1, 8}, {1, 9},
			{2, 3}, {2, 4}, {2, 5}, {2, 6}, {2, 7}, {2, 8},
			{3, 4}, {3, 5}, {3, 7},
			{4, 5}, {4, 6},
			{5, 6}
		};
		for (int[] p : outline) {
			int x = mouseX + p[0] * s;
			int y = mouseY + p[1] * s;
			graphics.fill(x, y, x + s, y + s, TacticalFrame.GOLD);
		}
		for (int[] p : fill) {
			int x = mouseX + p[0] * s;
			int y = mouseY + p[1] * s;
			graphics.fill(x, y, x + s, y + s, TacticalFrame.GOLD_HI);
		}
		graphics.pose().popPose();
	}
}
