package com.ranorat.app;

import java.util.ArrayList;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.List;

public class StereoHistoryManager {
    
    // 1レイヤーあたりの不変ステート
    public static class LayerState {
        public final int parallax;
        public final int offsetX;
        public final int offsetY;
        public final boolean visible;

        public LayerState(int parallax, int offsetX, int offsetY, boolean visible) {
            this.parallax = parallax;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.visible = visible;
        }

        public boolean equalsState(StereoLayer layer) {
            return this.parallax == layer.getParallax() &&
                   this.offsetX == layer.getOffsetX() &&
                   this.offsetY == layer.getOffsetY() &&
                   this.visible == layer.isVisible();
        }
    }

    // 全レイヤーのまとめステート
    public static class Snapshot {
        private final List<LayerState> states;

        public Snapshot(List<StereoLayer> layers) {
            this.states = new ArrayList<>(layers.size());
            for (StereoLayer layer : layers) {
                states.add(new LayerState(
                    layer.getParallax(),
                    layer.getOffsetX(),
                    layer.getOffsetY(),
                    layer.isVisible()
                ));
            }
        }

        public boolean matches(List<StereoLayer> layers) {
            if (states.size() != layers.size()) return false;
            for (int i = 0; i < layers.size(); i++) {
                if (!states.get(i).equalsState(layers.get(i))) {
                    return false;
                }
            }
            return true;
        }

        public void restore(List<StereoLayer> layers) {
            for (int i = 0; i < layers.size() && i < states.size(); i++) {
                LayerState s = states.get(i);
                StereoLayer layer = layers.get(i);
                layer.setParallax(s.parallax);
                layer.setOffsetX(s.offsetX);
                layer.setOffsetY(s.offsetY);
                layer.setVisible(s.visible);
            }
        }
    }

    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();
    private static final int MAX_HISTORY = 20;

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    // 現在の状態を記録（直前と同じなら保存しない最適化）
    public void pushState(List<StereoLayer> layers) {
        if (!undoStack.isEmpty() && undoStack.peek().matches(layers)) {
            return; // 変更がない場合は無視
        }
        undoStack.push(new Snapshot(layers));
        if (undoStack.size() > MAX_HISTORY) {
            undoStack.removeLast();
        }
        redoStack.clear(); // 新規操作でRedoはクリア
    }

    public boolean canUndo() { return !undoStack.isEmpty(); }
    public boolean canRedo() { return !redoStack.isEmpty(); }
    public int getUndoSize() { return undoStack.size(); }
    public int getRedoSize() { return redoStack.size(); }

    public void undo(List<StereoLayer> layers, Runnable onRestored) {
        if (!canUndo()) return;
        redoStack.push(new Snapshot(layers));
        Snapshot snapshot = undoStack.pop();
        snapshot.restore(layers);
        if (onRestored != null) onRestored.run();
    }

    public void redo(List<StereoLayer> layers, Runnable onRestored) {
        if (!canRedo()) return;
        undoStack.push(new Snapshot(layers));
        Snapshot snapshot = redoStack.pop();
        snapshot.restore(layers);
        if (onRestored != null) onRestored.run();
    }
}
