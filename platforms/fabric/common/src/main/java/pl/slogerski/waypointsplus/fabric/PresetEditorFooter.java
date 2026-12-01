package pl.slogerski.waypointsplus.fabric;

record PresetEditorFooter(int resetX, int resetWidth, int scaleX, int saveX, int exitX,
                          int actionWidth, int restoreX, int restoreWidth) {
    static final int SCALE_WIDTH = 52;

    static PresetEditorFooter layout(int left, int right, int resetLabelWidth, int restoreLabelWidth) {
        int resetX = left + 8;
        int resetWidth = Math.min(92, resetLabelWidth + 12);
        int scaleX = resetX + resetWidth + 4;
        int restoreWidth = restoreLabelWidth < 0 ? 0 : Math.min(114, restoreLabelWidth + 12);
        int restoreX = right - 8 - restoreWidth;
        int actionLeft = scaleX + SCALE_WIDTH + 8;
        int actionRight = restoreX - (restoreWidth == 0 ? 0 : 8);
        int actionWidth = Math.max(1, Math.min(80, (actionRight - actionLeft - 8) / 2));
        int pairWidth = 2 * actionWidth + 8;
        int saveX = Math.max(actionLeft, Math.min((left + right - pairWidth) / 2, actionRight - pairWidth));
        return new PresetEditorFooter(resetX, resetWidth, scaleX, saveX, saveX + actionWidth + 8,
                actionWidth, restoreX, restoreWidth);
    }
}
